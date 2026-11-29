# SPDX-License-Identifier: GPL-3.0-only
"""MIDP and CLDC services exercised by the COD execution probe."""

from abc import ABC, abstractmethod
from collections import Counter
from dataclasses import dataclass, field
from io import BytesIO
import struct
import time
from PIL import Image, ImageDraw, ImageFont

from cod_runtime import word


@dataclass(eq=False)
class Instance:
    name: str
    fields: dict = field(default_factory=dict)


VOID = object()


class Long(int):
    """A two-slot guest stack value."""


class FrameReady(Exception):
    """The guest presented the requested nonblack frame."""


class MidpHost(ABC):
    @abstractmethod
    def callback(self, receiver, method, *args):
        """Invoke a game method on the VM from a platform event."""

    def __init__(self, width, height, presentation):
        self.resources = {}
        self.display = Instance("javax.microedition.lcdui.Display")
        self.canvas = None
        self.threads = []
        self.calls = Counter()
        self.width, self.height = width, height
        self.buffer = Image.new("RGB", (width, height))
        self.clip = (0, 0, width, height)
        self.font = ImageFont.load_default()
        self.color = 0
        self.graphics = Instance("javax.microedition.lcdui.Graphics")
        self.key_events = []
        self.elapsed_sleep = 0
        self.presents = 0
        self.presentation = presentation

    def system_call(self, owner, name, args, parameter_types):
        self.calls[(owner, name)] += 1
        simple = owner.rsplit(".", 1)[-1]
        if name == "<init>" and simple in (
            "Hashtable",
            "Random",
            "Thread",
            "MIDlet",
            "GameCanvas",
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
        if owner.startswith("java.io."):
            return self.stream_call(simple, name, args)
        if (simple, name) == ("Object", "getClass"):
            return Instance("java.lang.Class", {"type": args[0].name})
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
        if (simple, name) == ("Math", "abs"):
            return abs(args[0]) if args[0] != -(1 << 31) else args[0]
        if (simple, name) == ("Random", "nextInt") and len(args) == 1:
            seed = (args[0].fields["seed"] * 0x5DEECE66D + 11) & ((1 << 48) - 1)
            args[0].fields["seed"] = seed
            return ((seed >> 16) + 0x80000000) % 0x100000000 - 0x80000000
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
        if (simple, name) == ("Vector", "elementAt"):
            return args[0].fields["items"][args[1]]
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
                self.stores.open(args[0], args[1])
                return Instance(owner, {"store": args[0]})
            if name == "deleteRecordStore":
                self.stores.delete(args[0])
                return VOID
            store = args[0].fields["store"]
            if name == "getNumRecords":
                return self.stores.count(store)
            if name == "getRecord":
                return self.stores.get(store, args[1])
            if name == "addRecord":
                return self.stores.add(store, *args[1:])
            if name == "closeRecordStore":
                del args[0].fields["store"]
                return VOID
        if (simple, name) == ("Image", "createImage"):
            path = args[0].lstrip("/")
            return Image.open(BytesIO(self.resources[path])).convert("RGBA")
        if (simple, name) in (("Image", "getWidth"), ("Image", "getHeight")):
            return args[0].width if name == "getWidth" else args[0].height
        if (simple, name) == ("Font", "getFont"):
            return ImageFont.load_default()
        if (simple, name) == ("Font", "getHeight"):
            return args[0].getbbox("Mg")[3]
        if (simple, name) == ("System", "getProperty"):
            return {
                "microedition.locale": "en-US",
                "microedition.profiles": "MIDP-2.0",
                "microedition.configuration": "CLDC-1.1",
            }.get(args[0])
        if (simple, name) == ("System", "currentTimeMillis"):
            return Long(int(time.time() * 1000) + self.elapsed_sleep)
        if (
            simple in ("Displayable", "Canvas", "GameCanvas")
            and name == "setCommandListener"
        ):
            args[0].fields["commandListener"] = args[1]
            return VOID
        if (simple, name) == ("Thread", "sleep"):
            if args[0] < 0:
                raise ValueError("Negative Java sleep duration")
            self.elapsed_sleep += args[0]
            while (
                self.canvas is not None
                and self.key_events
                and self.key_events[0][0] <= self.presents
            ):
                _, method, key = self.key_events.pop(0)
                canvas = self.canvas
                self.callback(canvas, method, key)
            return VOID
        if simple == "GameCanvas":
            if name == "getGraphics":
                return self.graphics
            if name == "repaint":
                args[0].fields["repaint"] = True
                return VOID
            if name == "serviceRepaints":
                if args[0].fields.pop("repaint", False):
                    canvas = args[0]
                    self.callback(canvas, "paint", self.graphics)
                return VOID
            if name == "flushGraphics":
                self.presents += 1
                if self.presents >= self.presentation and self.buffer.getbbox():
                    raise FrameReady()
                return VOID
        if simple == "Graphics":
            return self.draw(name, args[1:])
        if (simple, name) == ("Vector", "removeAllElements"):
            args[0].fields["items"].clear()
            return VOID
        if (simple, name) == ("Hashtable", "clear"):
            args[0].fields.clear()
            return VOID
        if (simple, name) == ("Hashtable", "get"):
            key = args[1]
            if isinstance(key, Instance) and "value" in key.fields:
                key = (key.name, key.fields["value"])
            return args[0].fields.get(key)
        if (simple, name) == ("Hashtable", "put"):
            target, key, value = args
            if isinstance(key, Instance) and "value" in key.fields:
                key = (key.name, key.fields["value"])
            previous = target.fields.get(key)
            target.fields[key] = value
            return previous
        if simple == "String":
            text = args[0]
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
        if (simple, name) in (("GameCanvas", "setFullScreenMode"), ("System", "gc")):
            return VOID
        if simple in ("Canvas", "GameCanvas") and name in ("getWidth", "getHeight"):
            return self.width if name == "getWidth" else self.height
        raise NotImplementedError(f"host method {owner}.{name}")

    def stream_call(self, owner, name, args):
        obj = args[0]
        if name == "<init>":
            if owner.startswith("Data"):
                stream = args[1].fields["stream"]
            elif owner == "ByteArrayOutputStream":
                stream = BytesIO()
            elif owner == "ByteArrayInputStream":
                stream = BytesIO(bytes(v & 255 for v in args[1]))
            else:
                raise NotImplementedError(f"{owner}.{name}")
            obj.fields["stream"] = stream
            return VOID
        stream = obj.fields["stream"]
        if name == "close":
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
            self.color = args[0] & 0xFFFFFF
        elif name == "getFont":
            return self.font
        elif name == "setFont":
            self.font = args[0] or ImageFont.load_default()
        else:
            layer = self.buffer.copy()
            draw = ImageDraw.Draw(layer)
            color = f"#{self.color:06x}"
            if name in ("fillRect", "drawRect"):
                x, y, w, h = args
                if name == "fillRect" and w > 0 and h > 0:
                    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=color)
                elif name == "drawRect" and w >= 0 and h >= 0:
                    draw.rectangle((x, y, x + w, y + h), outline=color)
            elif name == "drawLine":
                draw.line(tuple(args), fill=color)
            elif name in ("drawImage", "drawRegion"):
                if name == "drawRegion":
                    source, sx, sy, w, h, transform, x, y, anchor = args
                    image = source.crop((sx, sy, sx + w, sy + h))
                    ops = (
                        None,
                        Image.Transpose.FLIP_TOP_BOTTOM,
                        Image.Transpose.FLIP_LEFT_RIGHT,
                        Image.Transpose.ROTATE_180,
                        Image.Transpose.TRANSPOSE,
                        Image.Transpose.ROTATE_270,
                        Image.Transpose.ROTATE_90,
                        Image.Transpose.TRANSVERSE,
                    )
                    if transform:
                        image = image.transpose(ops[transform])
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
                layer.paste(image, (x, y), image)
            else:
                raise NotImplementedError(f"Graphics.{name}")
            left, top, right, bottom = self.clip
            if right > left and bottom > top:
                self.buffer.paste(layer.crop(self.clip), (left, top))
        return VOID
