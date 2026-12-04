# SPDX-License-Identifier: GPL-3.0-only
"""MIDP and CLDC services exercised by the COD execution probe."""

from abc import ABC, abstractmethod
from collections import Counter
from dataclasses import dataclass, field
from io import BytesIO
import struct
import time
import threading
import zlib
from PIL import Image, ImageDraw, ImageFont

from cod_runtime import word
from cod_threads import GuestTask


@dataclass(eq=False)
class Instance:
    name: str
    fields: dict = field(default_factory=dict)


VOID = object()


def transform_region(source, x, y, width, height, transform):
    image = source.crop((x, y, x + width, y + height))
    operations = (
        None,
        Image.Transpose.FLIP_TOP_BOTTOM,
        Image.Transpose.FLIP_LEFT_RIGHT,
        Image.Transpose.ROTATE_180,
        Image.Transpose.TRANSPOSE,
        Image.Transpose.ROTATE_270,
        Image.Transpose.ROTATE_90,
        Image.Transpose.TRANSVERSE,
    )
    return image.transpose(operations[transform]) if transform else image


class GuestException(Exception):
    def __init__(self, throwable, message=""):
        if isinstance(throwable, Instance):
            self.value = throwable
        else:
            self.value = Instance(throwable, {"message": message})
        detail = self.value.fields.get("message")
        super().__init__(f"{self.value.name}: {detail}" if detail else self.value.name)
        for site in getattr(self.value, "throw_sites", ()):
            self.add_note(site)

    def matches(self, caught):
        parents = {
            "java.lang.NullPointerException": "java.lang.RuntimeException",
            "java.lang.ClassCastException": "java.lang.RuntimeException",
            "java.lang.InstantiationException": "java.lang.Exception",
            "java.lang.IllegalStateException": "java.lang.RuntimeException",
            "java.lang.IllegalArgumentException": "java.lang.RuntimeException",
            "java.util.NoSuchElementException": "java.lang.RuntimeException",
            "java.lang.ArithmeticException": "java.lang.RuntimeException",
            "java.lang.ArrayIndexOutOfBoundsException": "java.lang.IndexOutOfBoundsException",
            "java.lang.IndexOutOfBoundsException": "java.lang.RuntimeException",
            "java.lang.RuntimeException": "java.lang.Exception",
            "javax.microedition.rms.RecordStoreNotFoundException": "javax.microedition.rms.RecordStoreException",
            "javax.microedition.rms.InvalidRecordIDException": "javax.microedition.rms.RecordStoreException",
            "javax.microedition.rms.RecordStoreException": "java.lang.Exception",
            "java.io.EOFException": "java.io.IOException",
            "java.io.IOException": "java.lang.Exception",
            "java.lang.Exception": "java.lang.Throwable",
        }
        name = self.value.name
        while name:
            if caught is None or name == caught:
                return True
            name = parents.get(name)
        return False


class Long(int):
    """A two-slot guest stack value."""


class SessionEnded(Exception):
    """The application or its host ended the emulated session."""


class FrameReady(Exception):
    """The guest presented the requested nonblack frame."""


GAME_ACTIONS = {
    -1: 1,
    -2: 6,
    -3: 2,
    -4: 5,
    -5: 8,
    50: 1,
    56: 6,
    52: 2,
    54: 5,
    53: 8,
    49: 9,
    51: 10,
    55: 11,
    57: 12,
}


class MidpHost(ABC):
    @abstractmethod
    def callback(self, receiver, method, *args):
        """Invoke a game method on the VM from a platform event."""

    def __init__(self, width, height, presentation):
        self.resources = {}
        self.application = Instance("net.rim.device.api.system.Application")
        self.display = Instance("javax.microedition.lcdui.Display")
        self.canvas = None
        self.threads = []
        self.background = []
        self.current_task = threading.local()
        self.in_primary = False
        self.calls = Counter()
        self.width, self.height = width, height
        self.buffer = Image.new("RGB", (width, height))
        self.clip = (0, 0, width, height)
        self.font = ImageFont.load_default()
        self.color = 0
        self.graphics = Instance("javax.microedition.lcdui.Graphics")
        self.key_events = []
        self.held_keys = set()
        self.latched_actions = 0
        self.elapsed_sleep = 0
        self.presents = 0
        self.presentation = presentation
        self.device = None
        self.input_frame = -1
        self.playing_with_listeners = set()
        self.media_events = []

    def system_call(self, owner, name, args, parameter_types):
        if getattr(self, "rim", None) and owner.startswith("net.rim."):
            result = self.rim.call(owner, name, args)
            if result is not NotImplemented:
                return result
        if owner.startswith("javax.microedition.khronos."):
            from cod_gles import GameGL
            if not hasattr(self, "gles"):
                self.gles = GameGL(self)
            if ".egl." in owner:
                return self.gles.egl_call(name, args)
            return self.gles.draw(name, args[1:])
        if owner == "net.rim.device.api.ui.TouchEvent":
            member = {"getEvent":"event","getX":"x","getY":"y","getGlobalX":"x","getGlobalY":"y"}.get(name)
            if member:
                return args[0].fields[member]
        if owner == "net.rim.device.api.system.Alert" and name == "startVibrate":
            if self.device is not None and args[0] > 0:
                vibrator = self.device.getSystemService("vibrator")
                if vibrator is not None and vibrator.hasVibrator():
                    vibrator.vibrate(int(args[0]))
            return VOID
        if owner == "net.rim.device.api.system.Backlight" and name in ("setTimeout", "enable"):
            self.backlight = (name, args[0])
            return VOID
        if owner == "java.util.Hashtable" and name in ("keys", "elements"):
            items = args[0].fields
            if name == "keys":
                originals = getattr(args[0], "boxed_keys", {})
                items = [originals.get(key, key) for key in items]
            else:
                items = list(items.values())
            return Instance("java.util.Enumeration", {"items": items, "pos": 0})
        if owner == "java.util.Enumeration":
            fields = args[0].fields
            pos = fields["pos"]
            if name == "hasMoreElements":
                return int(pos < len(fields["items"]))
            if name == "nextElement":
                if pos >= len(fields["items"]):
                    raise GuestException("java.util.NoSuchElementException")
                fields["pos"] += 1
                return fields["items"][pos]
        if owner == "net.rim.device.api.system.CodeModuleGroupManager" and name == "loadAll":
            # COD sideloads carry no installed module-group descriptor.
            return []
        if owner == "java.nio.ByteBuffer" and name == "allocateDirect":
            size = args[0]
            if size < 0:
                raise GuestException("java.lang.IllegalArgumentException")
            return Instance(owner, {"data": bytearray(size), "offset": 0, "position": 0, "unit": 1})
        if owner == "net.rim.device.api.lcdui.game.BlackBerryGameCanvas" and name == "getControl":
            if args[1].endswith("VirtualKeyboardControl"):
                return Instance("net.rim.device.api.lcdui.control.VirtualKeyboardControl")
            return None
        if owner == "net.rim.device.api.lcdui.control.VirtualKeyboardControl" and name == "setKeyboardVisibility":
            args[0].fields["keyboardVisibility"] = args[1]
            return VOID
        if owner == "javax.microedition.lcdui.Display" and name == "setAcceptableScreenDirections":
            args[0].fields["directions"] = args[1]
            return VOID
        if owner == "net.rim.device.api.system.AccelerometerSensor" and name == "openRawDataChannel":
            if self.device is not None:
                self.device.useAccelerometer(True)
            return Instance(owner + "$Channel", {"open": True})
        if owner == "net.rim.device.api.system.AccelerometerSensor$Channel":
            channel = args[0].fields
            if name == "close":
                if channel["open"] and self.device is not None:
                    self.device.useAccelerometer(False)
                channel["open"] = False
                return VOID
            if name == "getLastAccelerationData":
                if not channel["open"]:
                    raise GuestException("java.lang.IllegalStateException")
                if not isinstance(args[1], list) or len(args[1]) != 3:
                    raise GuestException("java.lang.IllegalArgumentException")
                sample = list(self.device.accelerationSample()) if self.device is not None else [0, 0, 1000]
                args[1][:] = sample
                return VOID
        if owner == "java.lang.Throwable" and name == "printStackTrace":
            error = GuestException(args[0])
            print(error, *getattr(error, "__notes__", ()), sep="\n")
            return VOID
        if owner == "java.io.PrintStream" and name in ("print", "println"):
            print(*args[1:], end="\n" if name == "println" else "")
            return VOID
        if owner == "net.rim.device.api.system.Application" and name == "getApplication":
            if not hasattr(self, "midp_application"):
                self.midp_application = Instance(owner)
            return self.midp_application
        if owner == "net.rim.device.api.system.Application" and name == "addKeyListener":
            args[0].fields["keyListener"] = args[1]
            return VOID
        if owner.startswith("java.nio.") and name in ("rewind", "put", "asShortBuffer"):
            buf = args[0]
            fields = buf.fields
            data = fields["data"]
            unit = fields["unit"]
            offset = fields["offset"] + fields["position"] * unit
            if name == "asShortBuffer":
                return Instance("java.nio.ShortBuffer", {"data": data, "offset": offset, "position": 0, "unit": 2})
            if name == "rewind":
                fields["position"] = 0
                return buf
            values = args[1]
            if isinstance(values, int):
                values = [values]
            if len(args) == 4:
                start, count = args[2:]
                if start < 0 or count < 0 or start + count > len(values):
                    raise GuestException("java.lang.IndexOutOfBoundsException")
                values = values[start:start + count]
            end = offset + len(values) * unit
            if end > len(data):
                raise GuestException("java.nio.BufferOverflowException")
            if unit == 2:
                raw = b"".join(struct.pack("=H", n & 65535) for n in values)
            else:
                raw = bytes(n & 255 for n in values)
            data[offset:end] = raw
            fields["position"] += len(values)
            return buf
        if owner == "java.lang.String" and name == "<init>":
            obj, *values = args
            if not values:
                value = ""
            elif isinstance(values[0], Instance):
                value = values[0].fields["text"]
            elif isinstance(values[0], str):
                value = values[0]
            elif parameter_types[1] == (1, 2):
                data = bytes(b & 255 for b in values[0])
                start, size = (
                    (values[1], values[2]) if len(values) >= 3 else (0, len(data))
                )
                if start < 0 or size < 0 or start + size > len(data):
                    raise GuestException("java.lang.IndexOutOfBoundsException")
                encoding = values[-1] if isinstance(values[-1], str) else "utf-8"
                value = data[start : start + size].decode(encoding, "replace")
            elif parameter_types[1] == (1, 3):
                units = values[0]
                if len(values) == 3:
                    start, size = values[1:]
                    if start < 0 or size < 0 or start + size > len(units):
                        raise IndexError("Invalid String character slice")
                    units = units[start : start + size]
                value = b"".join(struct.pack(">H", unit) for unit in units).decode(
                    "utf-16be", "surrogatepass"
                )
            else:
                raise NotImplementedError(f"String constructor {parameter_types}")
            obj.fields["text"] = value
            return VOID
        args = [
            v.fields["text"]
            if isinstance(v, Instance) and v.name == "java.lang.String"
            else v
            for v in args
        ]
        self.calls[(owner, name)] += 1
        simple = owner.rsplit(".", 1)[-1]
        if owner == "net.rim.device.api.lcdui.game.BlackBerryGameCanvas":
            simple = "GameCanvas"
            if name == "<init>":
                args[0].fields["rimGameCanvas"] = True
        if name == "<init>" and simple in (
            "Hashtable",
            "Random",
            "Thread",
            "MIDlet",
            "GameCanvas",
            "Canvas",
            "Object",
            "Resource",
            "StringBuffer",
            "Vector",
        ):
            if simple == "Random":
                seed = args[1] if len(args) > 1 else time.time_ns()
                args[0].fields["seed"] = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)
            if simple == "StringBuffer":
                args[0].fields["text"] = (
                    args[1] if len(args) > 1 and isinstance(args[1], str) else ""
                )
            if simple == "Vector":
                args[0].fields["items"] = []
            if simple == "Thread":
                args[0].fields["target"] = args[1]
            return VOID
        if simple == "String" and name == "toCharArray":
            data = args[0].encode("utf-16be", "surrogatepass")
            return [c for c, in struct.iter_unpack(">H", data)]
        if simple == "MIDlet" and name == "getAppProperty":
            return self.manifest.get(args[1])
        if owner == "net.rim.device.api.system.DeviceInfo" and name == "getDeviceName":
            return "9000"
        if owner == "net.rim.device.api.servicebook.ServiceBook":
            if name == "getSB":
                return Instance(owner)
            if name == "findRecordsByCid":
                return []  # An offline handset has no carrier provisioning records.
        if owner == self.application.name:
            if name == "getApplication":
                return self.application
            if name in (
                "addKeyListener",
                "addGlobalEventListener",
                "addSystemListener",
                "addTrackwheelListener",
            ):
                self.application.fields[name] = args[1]
                return VOID
            if name == "isForeground":
                return 1
        if owner == "java.lang.Runtime":
            if name == "getRuntime":
                if not hasattr(self, "java_runtime"):
                    self.java_runtime = Instance(owner)
                return self.java_runtime
            if name in ("freeMemory", "totalMemory"):
                if self.device is not None:
                    from java import jclass
                    runtime = jclass("java.lang.Runtime").getRuntime()
                    return Long(getattr(runtime, name)())
                import os
                pages = "SC_AVPHYS_PAGES" if name == "freeMemory" else "SC_PHYS_PAGES"
                return Long(os.sysconf(pages) * os.sysconf("SC_PAGE_SIZE"))
        if (simple, name) == ("Manager", "createPlayer"):
            stream, mime = args
            if not stream:
                raise GuestException("java.io.IOException", "Missing audio resource")
            samples = stream.fields["stream"].read()
            player = self.device.createAudio(samples, mime) if self.device else None
            return Instance(
                "javax.microedition.media.Player",
                {"player": player, "type": mime, "state": 100, "mediaTime": 0},
            )
        if simple == "Player":
            player = args[0].fields["player"]
            fields = args[0].fields
            if name in ("addPlayerListener", "removePlayerListener"):
                listeners = fields.setdefault("listeners", [])
                if args[1] is not None and name == "addPlayerListener" and args[1] not in listeners:
                    listeners.append(args[1])
                elif name == "removePlayerListener" and args[1] in listeners:
                    listeners.remove(args[1])
                return VOID
            if name == "getState":
                return player.getState() if player is not None else fields["state"]
            if name == "getDuration":
                return Long(player.getDuration() if player is not None else -1)
            if name == "getMediaTime":
                return Long(
                    player.getMediaTime() if player is not None else fields["mediaTime"]
                )
            if name == "getContentType":
                return fields["type"]
            if name == "getControl" and args[1].split(".")[-1] == "VolumeControl":
                control = player.getControl(args[1]) if player is not None else None
                return (
                    Instance(
                        "javax.microedition.media.control.VolumeControl",
                        {"control": control},
                    )
                    if control is not None or self.device is None
                    else None
                )
            if name == "close":
                self.playing_with_listeners.discard(args[0])
                self.queue_media_event(args[0], "closed", None)
                fields["state"] = 0
                if player is not None:
                    self.device.disposeAudio(player)
                return VOID
            if name in (
                "realize",
                "prefetch",
                "start",
                "stop",
                "deallocate",
                "setLoopCount",
                "setMediaTime",
            ):
                if player is not None:
                    result = getattr(player, name)(*args[1:])
                else:
                    current = fields["state"]
                    if name == "setMediaTime":
                        fields["mediaTime"] = args[1]
                    fields["state"] = {
                        "realize": max(current, 200),
                        "prefetch": max(current, 300),
                        "start": 400,
                        "stop": min(current, 300),
                        "deallocate": min(current, 200),
                    }.get(name, current)
                    result = args[1] if name == "setMediaTime" else None
                if name in ("start", "stop") and fields.get("listeners"):
                    time_us = player.getMediaTime() if player is not None else fields["mediaTime"]
                    self.queue_media_event(args[0], "started" if name == "start" else "stopped",
                                          Instance("java.lang.Long", {"value": Long(time_us)}))
                    if name == "start" and player is not None:
                        self.playing_with_listeners.add(args[0])
                    else:
                        self.playing_with_listeners.discard(args[0])
                return Long(result) if name == "setMediaTime" else VOID
        if (simple, name) == ("VolumeControl", "setLevel"):
            control = args[0].fields["control"]
            return (
                control.setLevel(args[1])
                if control is not None
                else min(100, max(0, args[1]))
            )
        if owner == "net.rim.device.api.compress.ZLibInputStream" and name == "<init>":
            source = args[1].fields["stream"]
            decoder = zlib.decompressobj(-15 if len(args) > 2 and args[2] else 15)
            try:
                data = decoder.decompress(source.read())
                if not decoder.eof:
                    raise GuestException("java.io.IOException", "Incomplete compressed stream")
                if decoder.unused_data:
                    source.seek(-len(decoder.unused_data), 1)
            except zlib.error as error:
                raise GuestException("java.io.IOException", str(error)) from error
            args[0].fields["stream"] = BytesIO(data)
            return VOID
        if owner.startswith("java.io."):
            return self.stream_call(simple, name, args)
        if (simple, name) == ("System", "arraycopy"):
            source, start, dest, target, n = args
            if (
                min(start, target, n) < 0
                or start + n > len(source)
                or target + n > len(dest)
            ):
                raise GuestException("java.lang.ArrayIndexOutOfBoundsException")
            values = source[start : start + n]
            dest[target : target + n] = (
                bytes(x & 255 for x in values)
                if isinstance(dest, bytearray)
                else values
            )
            return VOID
        if (simple, name) == ("Object", "getClass"):
            return Instance(
                "java.lang.Class",
                {
                    "type": "java.lang.String"
                    if isinstance(args[0], str)
                    else args[0].name
                },
            )
        if (simple, name) == ("Class", "newInstance"):
            target = args[0].fields["type"]
            module = self.owners.get(target)
            if module is not None:
                for constructor in module.methods.values():
                    if (constructor.owner == target and constructor.name == "<init>"
                            and len(module.types(constructor.prototype)) == 1):
                        self.initialize(target)
                        instance = Instance(target)
                        self.execute(module, constructor.entry, [instance])
                        return instance
            raise GuestException("java.lang.InstantiationException", target)
        if (simple, name) == ("Class", "getResourceAsStream"):
            path = args[1]
            if not path.startswith("/"):
                pkg = args[0].fields["type"].rpartition(".")[0].replace(".", "/")
                path = f"{pkg}/{path}" if pkg else path
            value = self.resources.get(path.lstrip("/"))
            return (
                None
                if value is None
                else Instance("java.io.InputStream", {"stream": BytesIO(value)})
            )
        if (simple, name) in (("Byte", "parseByte"), ("Integer", "parseInt")):
            value = int(args[0], args[1] if len(args) > 1 else 10)
            bits = 8 if simple == "Byte" else 32
            if not -(1 << (bits - 1)) <= value < (1 << (bits - 1)):
                raise ValueError(f"Out of range for {simple}")
            return value
        if (simple, name) in (("Math", "max"), ("Math", "min")):
            return max(args) if name == "max" else min(args)
        if simple == "Math" and name in ("sqrt", "sin", "cos", "tan"):
            import math
            from run_cod import real_value, real_bits
            value = real_value(args[0], True)
            try:
                result = getattr(math, name)(value)
            except ValueError:
                result = math.nan
            return real_bits(result, True)
        if (simple, name) == ("Math", "abs"):
            return abs(args[0]) if args[0] != -(1 << 31) else args[0]
        if (simple, name) == ("Random", "nextInt"):
            def bits(count):
                seed = (args[0].fields["seed"] * 0x5DEECE66D + 11) & ((1 << 48) - 1)
                args[0].fields["seed"] = seed
                return seed >> (48 - count)
            if len(args) == 1:
                return (bits(32) ^ 0x80000000) - 0x80000000
            bound = args[1]
            if bound <= 0:
                raise GuestException("java.lang.IllegalArgumentException")
            if bound & (bound - 1) == 0:
                return (bound * bits(31)) >> 31
            while True:
                draw = bits(31)
                value = draw % bound
                if draw - value + bound - 1 < (1 << 31):
                    return value
        if (simple, name) == ("StringBuffer", "append"):
            kind = parameter_types[-1][1]
            value = chr(args[1]) if kind == 3 else str(args[1])
            args[0].fields["text"] += value
            return args[0]
        if (simple, name) == ("StringBuffer", "setLength"):
            text, length = args[0].fields["text"], args[1]
            if length < 0:
                raise ValueError("Invalid string length")
            args[0].fields["text"] = text[:length].ljust(length, "\0")
            return VOID
        if (simple, name) == ("StringBuffer", "length"):
            return len(args[0].fields["text"])
        if (simple, name) == ("StringBuffer", "toString"):
            return args[0].fields["text"]
        if (simple, name) == ("Vector", "addElement"):
            args[0].fields["items"].append(args[1])
            return VOID
        if (simple, name) == ("Vector", "removeElement"):
            try:
                args[0].fields["items"].remove(args[1])
                return 1
            except ValueError:
                return 0
        if (simple, name) == ("Vector", "contains"):
            return int(args[1] in args[0].fields["items"])
        if (simple, name) == ("Vector", "indexOf"):
            start = args[2] if len(args) > 2 else 0
            if start < 0:
                raise GuestException("java.lang.IndexOutOfBoundsException")
            try:
                return args[0].fields["items"].index(args[1], start)
            except ValueError:
                return -1
        if (simple, name) == ("Vector", "elementAt"):
            return args[0].fields["items"][args[1]]
        if (simple, name) in (("Float", "intBitsToFloat"), ("Float", "floatToRawIntBits"),
                              ("Double", "longBitsToDouble"), ("Double", "doubleToRawLongBits")):
            return args[0]
        if (simple, name) in (("Float", "floatToIntBits"), ("Double", "doubleToLongBits")):
            from run_cod import real_value
            import math
            if math.isnan(real_value(args[0], simple == "Double")):
                return Long(0x7ff8000000000000) if simple == "Double" else 0x7fc00000
            return args[0]
        if (simple, name) == ("Integer", "toHexString"):
            return format(args[0] & 0xffffffff, "x")
        if simple in ("Character", "Integer", "Byte"):
            if name == "<init>":
                args[0].fields["value"] = args[1]
                return VOID
            if name in ("charValue", "intValue", "byteValue"):
                return args[0].fields["value"]
        if (simple, name) == ("Vector", "size"):
            return len(args[0].fields["items"])
        if simple == "RecordStore":
            if name == "openRecordStore":
                try:
                    self.stores.open(args[0], args[1])
                except LookupError as exc:
                    raise GuestException(
                        "javax.microedition.rms.RecordStoreNotFoundException"
                    ) from exc
                return Instance(owner, {"store": args[0]})
            if name == "deleteRecordStore":
                self.stores.delete(args[0])
                return VOID
            if name == "listRecordStores":
                return self.stores.names() or None
            store = args[0].fields["store"]
            if name == "getNextRecordID":
                return self.stores.next_id(store)
            if name == "getNumRecords":
                return self.stores.count(store)
            try:
                if name == "deleteRecord":
                    self.stores.remove(store, args[1])
                    return VOID
                if name == "setRecord":
                    self.stores.replace(store, *args[1:])
                    return VOID
                if name in ("getRecord", "getRecordSize"):
                    value = self.stores.get(store, args[1])
                    if name == "getRecordSize":
                        return len(value)
                    if len(args) == 2:
                        return value
                    buffer, offset = args[2:]
                    if offset < 0 or offset + len(value) > len(buffer):
                        raise GuestException("java.lang.ArrayIndexOutOfBoundsException")
                    buffer[offset : offset + len(value)] = value
                    return len(value)
            except LookupError as exc:
                raise GuestException(
                    "javax.microedition.rms.InvalidRecordIDException"
                ) from exc
            if name == "addRecord":
                return self.stores.add(store, *args[1:])
            if name == "closeRecordStore":
                del args[0].fields["store"]
                return VOID
        if (simple, name) == ("Image", "createRGBImage"):
            colors, w, h, alpha = args
            if min(w, h) < 1 or w * h > len(colors):
                raise ValueError("Invalid RGB image dimensions")
            raw = b"".join(
                struct.pack("<I", (c if alpha else c | 0xFF000000) & 0xFFFFFFFF)
                for c in colors[: w * h]
            )
            return Image.frombytes("RGBA", (w, h), raw, "raw", "BGRA")
        if (simple, name) == ("Image", "createImage"):
            if isinstance(args[0], Image.Image):
                return transform_region(*args) if len(args) == 6 else args[0].copy()
            if len(args) == 2 and all(isinstance(v, int) for v in args):
                w, h = args
                if min(w, h) < 1 or w * h > 16_777_216:
                    raise ValueError("Invalid mutable image dimensions")
                return Image.new("RGBA", (w, h), "white")
            if len(args) == 3:
                data, offset, count = args
                if offset < 0 or count < 0 or offset + count > len(data):
                    raise GuestException("java.lang.ArrayIndexOutOfBoundsException")
                return Image.open(
                    BytesIO(bytes(x & 255 for x in data[offset : offset + count]))
                ).convert("RGBA")
            path = args[0].lstrip("/")
            if path not in self.resources:
                raise GuestException("java.io.IOException", path)
            return Image.open(BytesIO(self.resources[path])).convert("RGBA")
        if (simple, name) == ("Image", "getGraphics"):
            image = args[0]
            return Instance(
                "javax.microedition.lcdui.Graphics",
                {
                    "target": image,
                    "clip": (0, 0, *image.size),
                    "color": 0,
                    "font": self.font,
                },
            )
        if (simple, name) in (("Image", "getWidth"), ("Image", "getHeight")):
            return args[0].width if name == "getWidth" else args[0].height
        if simple == "Font" and name in ("getFont", "getDefaultFont"):
            return ImageFont.load_default()
        if (simple, name) == ("Font", "getHeight"):
            return args[0].getbbox("Mg")[3]
        if simple == "Font" and name in (
            "stringWidth",
            "substringWidth",
            "charWidth",
            "charsWidth",
        ):
            value = args[1]
            if name == "charWidth":
                value = chr(value)
            elif name == "charsWidth":
                value = "".join(map(chr, value))
            if len(args) == 4:
                value = value[args[2] : args[2] + args[3]]
            return round(args[0].getlength(value))
        if (simple, name) == ("System", "getProperty"):
            return {
                "microedition.locale": "en-US",
                "microedition.profiles": "MIDP-2.0",
                "microedition.configuration": "CLDC-1.1",
            }.get(args[0])
        if owner == "java.lang.System" and name == "exit":
            raise SessionEnded()
        if (simple, name) == ("System", "currentTimeMillis"):
            return Long(int(time.time() * 1000) + self.elapsed_sleep)
        if (
            simple in ("Displayable", "Canvas", "GameCanvas")
            and name == "setCommandListener"
        ):
            args[0].fields["commandListener"] = args[1]
            return VOID
        if simple == "Thread" and name in ("sleep", "yield"):
            if name == "yield":
                args = [0]
            if args[0] < 0:
                raise ValueError("Negative Java sleep duration")
            task = getattr(self.current_task, "task", None)
            if task is not None:
                task.sleep_until(self.guest_clock() + args[0])
                return VOID
            if self.in_primary:
                self.step_background()
            else:
                self.run_threads()
            if self.device is None:
                self.elapsed_sleep += args[0]
            else:
                if not self.device.waitForGame(int(args[0])):
                    raise SessionEnded()
                self.poll_input()
            while (
                self.canvas is not None
                and self.key_events
                and self.key_events[0][0] <= self.presents
            ):
                _, method, key = self.key_events.pop(0)
                canvas = self.canvas
                self.callback(canvas, method, key)
            return VOID
        if simple in ("Canvas", "GameCanvas") and name in (
            "hasPointerEvents",
            "hasPointerMotionEvents",
            "hasRepeatEvents",
        ):
            return 1
        if simple in ("GameCanvas", "Canvas"):
            if name == "getGameAction":
                if args[0].fields.get("rimGameCanvas") and args[1] in (1, 2, 5, 6, 8):
                    return args[1]
                return GAME_ACTIONS.get(args[1], 0)
            if name == "getKeyCode":
                if args[0].fields.get("rimGameCanvas") and args[1] in (1, 2, 5, 6, 8):
                    return args[1]
                for key, action in GAME_ACTIONS.items():
                    if action == args[1]:
                        return key
                raise GuestException("java.lang.IllegalArgumentException")
            if name == "getKeyStates":
                mask = self.latched_actions
                self.latched_actions = 0
                for key in self.held_keys:
                    if key in GAME_ACTIONS:
                        mask |= 1 << GAME_ACTIONS[key]
                return mask
            if name == "getGraphics":
                return self.graphics
            if name == "repaint":
                args[0].fields["repaint"] = True
                return VOID
            if name == "serviceRepaints":
                if args[0].fields.pop("repaint", False):
                    canvas = args[0]
                    self.callback(canvas, "paint", self.graphics)
                    if simple == "Canvas":
                        self.present_frame()
                return VOID
            if name == "flushGraphics":
                self.present_frame()
                return VOID
        if simple == "Graphics":
            g = args[0].fields
            if "target" not in g:
                return self.draw(name, args[1:])
            saved = (
                self.buffer,
                self.width,
                self.height,
                self.clip,
                self.color,
                self.font,
            )
            self.buffer = g["target"]
            self.width, self.height = self.buffer.size
            self.clip, self.color, self.font = g["clip"], g["color"], g["font"]
            try:
                return self.draw(name, args[1:])
            finally:
                g.update(clip=self.clip, color=self.color, font=self.font)
                (
                    self.buffer,
                    self.width,
                    self.height,
                    self.clip,
                    self.color,
                    self.font,
                ) = saved
        if (simple, name) == ("Vector", "removeAllElements"):
            args[0].fields["items"].clear()
            return VOID
        if (simple, name) == ("Hashtable", "size"):
            return len(args[0].fields)
        if (simple, name) == ("Hashtable", "clear"):
            args[0].fields.clear()
            args[0].boxed_keys = {}
            return VOID
        if simple == "Hashtable" and name in ("get", "remove", "containsKey"):
            key = args[1]
            if isinstance(key, Instance) and "value" in key.fields:
                key = (key.name, key.fields["value"])
            if name == "containsKey":
                return int(key in args[0].fields)
            if name == "remove":
                getattr(args[0], "boxed_keys", {}).pop(key, None)
                return args[0].fields.pop(key, None)
            return args[0].fields.get(key)
        if (simple, name) == ("Hashtable", "put"):
            target, key, value = args
            if isinstance(key, Instance) and "value" in key.fields:
                key = (key.name, key.fields["value"])
                if not hasattr(target, "boxed_keys"):
                    target.boxed_keys = {}
                target.boxed_keys.setdefault(key, args[1])
            previous = target.fields.get(key)
            target.fields[key] = value
            return previous
        if simple == "String":
            text = args[0]
            if name == "valueOf":
                rank, kind = parameter_types[0]
                if (rank, kind) == (1, 3):
                    start, size = args[1:] if len(args) == 3 else (0, len(text))
                    if start < 0 or size < 0 or start + size > len(text):
                        raise GuestException("java.lang.IndexOutOfBoundsException")
                    return b"".join(struct.pack(">H", x) for x in text[start:start + size]).decode("utf-16be", "surrogatepass")
                if kind == 1:
                    return "true" if text else "false"
                if kind == 3:
                    return chr(text)
                if isinstance(text, Instance):
                    if text.name in self.owners and self.has_callback(text, "toString"):
                        return self.callback(text, "toString")
                    return str(text.fields.get("value", f"{text.name}@{id(text) & 0xffffffff:x}"))
                return "null" if text is None or (isinstance(kind,str) and text == 0) else str(text)
            if name in ("indexOf", "lastIndexOf"):
                needle = chr(args[1]) if isinstance(args[1], int) else args[1]
                if name == "indexOf":
                    return text.find(needle, max(0, args[2]) if len(args) > 2 else 0)
                end = (
                    min(len(text), args[2] + len(needle))
                    if len(args) > 2
                    else len(text)
                )
                return text.rfind(needle, 0, max(0, end))
            if name == "equalsIgnoreCase":
                other = args[1]
                return int(isinstance(other, str) and len(text) == len(other)
                           and all(a == b or a.upper() == b.upper() or a.lower() == b.lower()
                                   for a, b in zip(text, other)))
            if name == "compareTo":
                left = text.encode("utf-16be", "surrogatepass")
                right = args[1].encode("utf-16be", "surrogatepass")
                for (a,), (b,) in zip(
                    struct.iter_unpack(">H", left), struct.iter_unpack(">H", right)
                ):
                    if a != b:
                        return a - b
                return (len(left) - len(right)) // 2
            if name == "trim":
                return text.strip("".join(map(chr, range(33))))
            if name == "charAt":
                return word(text.encode("utf-16le", "surrogatepass"), 2 * args[1])
            if name == "substring":
                return text[args[1] : args[2] if len(args) > 2 else None]
            if name == "startsWith":
                return int(text.startswith(args[1], args[2] if len(args) > 2 else 0))
            if name in ("toLowerCase", "toUpperCase"):
                return text.lower() if name == "toLowerCase" else text.upper()
            if name == "getBytes":
                return bytearray(
                    text.encode(args[1] if len(args) > 1 else "utf-8", "replace")
                )
            if name == "endsWith":
                return int(text.endswith(args[1]))
            if name == "length":
                return len(text.encode("utf-16le", "surrogatepass")) // 2
        if (simple, name) == ("String", "equals"):
            return int(args[0] == args[1])
        if (simple, name) == ("Display", "getDisplay"):
            return self.display
        if (simple, name) == ("Display", "setCurrent"):
            self.canvas = args[1]
            return VOID
        if (simple, name) == ("Thread", "start"):
            self.threads.append(args[0].fields["target"])
            return VOID
        if (simple, name) in (
            ("GameCanvas", "setFullScreenMode"),
            ("Canvas", "setFullScreenMode"),
            ("System", "gc"),
        ):
            return VOID
        if simple in ("Displayable", "Canvas", "GameCanvas") and name in ("getWidth", "getHeight"):
            return self.width if name == "getWidth" else self.height
        raise NotImplementedError(f"host method {owner}.{name}")

    def poll_input(self):
        if (self.canvas is None and not getattr(self, "rim", None)) or self.input_frame == self.presents:
            return
        self.input_frame = self.presents
        events = iter(self.device.takeEvents())
        callbacks = (
            "keyReleased",
            "keyPressed",
            "keyRepeated",
            "pointerPressed",
            "pointerDragged",
            "pointerReleased",
        )
        for kind, x, y in zip(events, events, events):
            if getattr(self, "rim", None):
                self.rim.input(kind, x, y)
                continue
            if kind in (3, 4, 5) and self.has_callback(self.canvas, "touchEvent"):
                self.touch_canvas(kind, x, y)
                continue
            if kind in (1, 2):
                self.held_keys.add(x)
                if x in GAME_ACTIONS:
                    self.latched_actions |= 1 << GAME_ACTIONS[x]
            elif kind == 0:
                self.held_keys.discard(x)
            if kind < 3 and -5 <= x <= -1 and self.canvas.fields.get("rimGameCanvas"):
                x = GAME_ACTIONS[x]
            method = callbacks[kind]
            if self.has_callback(self.canvas, method):
                self.callback(self.canvas, method, *([x] if kind < 3 else [x, y]))

    def touch_canvas(self, kind, x, y):
        for event in {3:(13569,13573), 4:(13571,), 5:(13574,13570)}[kind]:
            touch = Instance("net.rim.device.api.ui.TouchEvent", {"event":event, "x":x, "y":y})
            self.callback(self.canvas, "touchEvent", touch)

    def guest_clock(self):
        return time.monotonic() * 1000 + self.elapsed_sleep

    def run_threads(self):
        self.in_primary = True
        try:
            while self.threads:
                self.callback(self.threads.pop(0), "run")
        finally:
            self.in_primary = False

    def step_background(self):
        if getattr(self.current_task, "task", None) is not None:
            return
        while self.threads:
            target = self.threads.pop(0)
            def run(task, target=target):
                self.current_task.task = task
                self.callback(target, "run")
            self.background.append(GuestTask(run))
        now = self.guest_clock()
        for task in list(self.background):
            if task.wake <= now:
                task.step()
                if task.finished:
                    self.background.remove(task)

    def close_threads(self):
        for task in self.background:
            task.close()
        self.background.clear()

    def queue_media_event(self, player, event, value):
        for listener in player.fields.get("listeners", ()):
            self.media_events.append((listener, player, event, value))

    def present_frame(self):
        if self.in_primary and (self.threads or self.background):
            self.step_background()
        for guest in tuple(self.playing_with_listeners):
            player = guest.fields["player"]
            if player.getState() == 300:
                self.playing_with_listeners.remove(guest)
                self.queue_media_event(guest, "endOfMedia",
                                      Instance("java.lang.Long", {"value": Long(player.getMediaTime())}))
        pending, self.media_events = self.media_events, []
        for listener, guest, event, value in pending:
            self.callback(listener, "playerUpdate", guest, event, value)
        self.presents += 1
        if self.device is not None:
            # A busy game can omit Thread.sleep for every frame on a slow device.
            if not self.device.waitForGame(0):
                raise SessionEnded()
            self.device.present(self.buffer.tobytes("raw", "BGRX"))
            self.poll_input()
        elif self.presents >= self.presentation and self.buffer.getbbox():
            raise FrameReady()

    def stream_call(self, owner, name, args):
        obj = args[0]
        if name == "<init>":
            if owner.startswith("Data"):
                stream = args[1].fields["stream"] if args[1] is not None else None
            elif owner == "ByteArrayOutputStream":
                stream = BytesIO()
            elif owner == "ByteArrayInputStream":
                stream = BytesIO(bytes(v & 255 for v in args[1]))
            else:
                raise NotImplementedError(f"{owner}.{name}")
            obj.fields["stream"] = stream
            return VOID
        if obj is None:
            raise GuestException("java.lang.NullPointerException")
        stream = obj.fields["stream"]
        if stream is None and name != "close":
            raise GuestException("java.lang.NullPointerException")
        if name in ("skip", "skipBytes", "available"):
            available = len(stream.getbuffer()) - stream.tell()
            if name == "available":
                return available
            count = min(max(0, args[1]), available)
            stream.seek(count, 1)
            return Long(count) if name == "skip" else count
        if name in (
            "readShort",
            "readUnsignedShort",
            "readChar",
            "readUnsignedByte",
            "readBoolean",
        ):
            fmt = {
                "readShort": ">h",
                "readUnsignedShort": ">H",
                "readChar": ">H",
                "readUnsignedByte": "B",
                "readBoolean": "?",
            }[name]
            raw = stream.read(struct.calcsize(fmt))
            if len(raw) != struct.calcsize(fmt):
                raise GuestException("java.io.EOFException")
            return int(struct.unpack(fmt, raw)[0])
        if name == "readFully":
            dest = args[1]
            start, length = args[2:] if len(args) == 4 else (0, len(dest))
            if start < 0 or length < 0 or start + length > len(dest):
                raise GuestException("java.lang.IndexOutOfBoundsException")
            data = stream.read(length)
            dest[start:start + len(data)] = data
            if len(data) != length:
                raise GuestException("java.io.EOFException")
            return VOID
        if name in ("flush", "close"):
            # Underlying memory streams remain readable after close in Java.
            return VOID
        if name == "toByteArray":
            return bytearray(stream.getvalue())
        if name == "writeUTF":
            units = args[1].encode("utf-16be", "surrogatepass")
            chars = "".join(chr(unit) for (unit,) in struct.iter_unpack(">H", units))
            data = chars.encode("utf-8", "surrogatepass").replace(b"\0", b"\xc0\x80")
            stream.write(struct.pack(">H", len(data)) + data)
        elif name == "readUTF":
            length = struct.unpack(">H", stream.read(2))[0]
            data = stream.read(length)
            if len(data) != length:
                raise EOFError("Incomplete Java UTF string")
            chars = data.replace(b"\xc0\x80", b"\0").decode("utf-8", "surrogatepass")
            return chars.encode("utf-16be", "surrogatepass").decode(
                "utf-16be", "surrogatepass"
            )
        elif name == "writeBoolean":
            stream.write(bytes([int(bool(args[1]))]))
        elif name == "writeChar":
            stream.write(struct.pack(">H", args[1] & 65535))
        elif name == "writeInt":
            stream.write(struct.pack(">i", args[1]))
        elif name == "writeByte" or (
            name == "write" and len(args) == 2 and isinstance(args[1], int)
        ):
            stream.write(bytes([args[1] & 255]))
        elif name == "write":
            data = bytes(v & 255 for v in args[1])
            stream.write(data[args[2] : args[2] + args[3]] if len(args) == 4 else data)
        elif name == "readInt":
            return struct.unpack(">i", stream.read(4))[0]
        elif name == "readByte":
            return struct.unpack("b", stream.read(1))[0]
        elif name == "read" and len(args) == 1:
            data = stream.read(1)
            return data[0] if data else -1
        elif name == "read":
            target = args[1]
            start, length = (args[2], args[3]) if len(args) == 4 else (0, len(target))
            data = stream.read(length)
            target[start : start + len(data)] = data
            return len(data) if data or length == 0 else -1
        else:
            raise NotImplementedError(f"{owner}.{name}")
        return VOID

    def draw(self, name, args):
        if name == "setClip":
            x, y, w, h = args
            self.clip = (
                max(0, x),
                max(0, y),
                min(self.width, x + w),
                min(self.height, y + h),
            )
        elif name.startswith("getClip"):
            x, y, r, b = self.clip
            return {
                "getClipX": x,
                "getClipY": y,
                "getClipWidth": max(0, r - x),
                "getClipHeight": max(0, b - y),
            }[name]
        elif name == "getColor":
            return self.color
        elif name == "setColor":
            self.color = (
                args[0]
                if len(args) == 1
                else (args[0] << 16) | (args[1] << 8) | args[2]
            ) & 0xFFFFFF
        elif name == "getFont":
            return self.font
        elif name == "setFont":
            self.font = args[0] or ImageFont.load_default()
        else:
            left, top, right, bottom = self.clip
            if left >= right or top >= bottom:
                return VOID
            layer = (
                self.buffer
                if self.clip == (0, 0, self.width, self.height)
                or name in ("drawImage", "drawRegion")
                else self.buffer.copy()
            )
            draw = ImageDraw.Draw(layer)
            color = f"#{self.color:06x}"
            if name in ("fillRect", "drawRect"):
                x, y, w, h = args
                if name == "fillRect" and w > 0 and h > 0:
                    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=color)
                elif name == "drawRect" and w >= 0 and h >= 0:
                    draw.rectangle((x, y, x + w, y + h), outline=color)
            elif name in ("drawRoundRect", "fillRoundRect"):
                x, y, w, h, aw, ah = args
                filled = name == "fillRoundRect"
                right = x + w - int(filled)
                bottom = y + h - int(filled)
                if right >= x and bottom >= y:
                    aw, ah = min(max(0, aw), right - x), min(max(0, ah), bottom - y)
                    if not aw or not ah:
                        draw.rectangle(
                            (x, y, right, bottom),
                            fill=color if filled else None,
                            outline=None if filled else color,
                        )
                    else:
                        if filled:
                            draw.rectangle(
                                (x + aw // 2, y, right - aw // 2, bottom), fill=color
                            )
                            draw.rectangle(
                                (x, y + ah // 2, right, bottom - ah // 2), fill=color
                            )
                        else:
                            for edge in (y, bottom):
                                draw.line(
                                    (x + aw // 2, edge, right - aw // 2, edge),
                                    fill=color,
                                )
                            for edge in (x, right):
                                draw.line(
                                    (edge, y + ah // 2, edge, bottom - ah // 2),
                                    fill=color,
                                )
                        for cx, cy, angle in (
                            (x, y, 180),
                            (right - aw, y, 270),
                            (right - aw, bottom - ah, 0),
                            (x, bottom - ah, 90),
                        ):
                            arc = draw.pieslice if filled else draw.arc
                            arc(
                                (cx, cy, cx + aw, cy + ah),
                                angle,
                                angle + 90,
                                fill=color,
                            )
            elif name in ("drawString", "drawChar", "drawSubstring", "drawChars"):
                text, x, y, anchor = args[0], *args[-3:]
                if name == "drawChar":
                    text = chr(text)
                if name == "drawChars":
                    text = "".join(map(chr, text))
                if name in ("drawSubstring", "drawChars"):
                    text = text[args[1] : args[1] + args[2]]
                advance = round(self.font.getlength(text))
                if anchor & 1:
                    x -= advance // 2
                elif anchor & 8:
                    x -= advance
                if anchor & 32:
                    y -= self.font.getbbox("Mg")[3]
                if anchor & 64:
                    y -= self.font.getbbox("M")[3]
                draw.text((x, y), text, fill=color, font=self.font)
            elif name == "drawLine":
                draw.line(tuple(args), fill=color)
            elif name in ("drawImage", "drawRegion"):
                if name == "drawRegion":
                    source, sx, sy, w, h, transform, x, y, anchor = args
                    image = transform_region(source, sx, sy, w, h, transform)
                else:
                    image, x, y, anchor = args
                if anchor & 1:
                    x -= image.width // 2
                elif anchor & 8:
                    x -= image.width
                if anchor & 2:
                    y -= image.height // 2
                elif anchor & 32:
                    y -= image.height
                bounds = (
                    max(x, left),
                    max(y, top),
                    min(x + image.width, right),
                    min(y + image.height, bottom),
                )
                x1, y1, x2, y2 = bounds
                if x2 > x1 and y2 > y1:
                    if bounds != (x, y, x + image.width, y + image.height):
                        image = image.crop((x1 - x, y1 - y, x2 - x, y2 - y))
                    self.buffer.paste(image, (x1, y1), image)
                return VOID
            else:
                raise NotImplementedError(f"Graphics.{name}")
            left, top, right, bottom = self.clip
            if layer is not self.buffer:
                self.buffer.paste(layer.crop(self.clip), (left, top))
        return VOID
