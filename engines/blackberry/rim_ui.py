# SPDX-License-Identifier: GPL-3.0-only
"""BlackBerry native screen services for COD applications."""
import time
from io import BytesIO
from PIL import Image, ImageDraw
from midp_host import Instance, VOID


class RimUi:
    def __init__(self, vm):
        self.vm = vm
        self.screen = None
        self.application = None
        self.engine = Instance("net.rim.device.api.ui.UiEngineInstance")
        self.rotated = vm.width > vm.height
        self.surface = (Image.new("RGB", (vm.height, vm.width)) if self.rotated else vm.buffer)
        # Older library cards stored the MIDP fallback 480x320 for Storm suites.
        # Keep the native LCD and touch coordinates intact inside that host view.
        if (vm.width, vm.height) == (480, 320) and any(m.touch_screen for m in vm.modules.values()):
            self.surface = Image.new("RGB", (360, 480))
        width, height = self.surface.size[::-1] if self.rotated else self.surface.size
        scale = min(vm.width / width, vm.height / height)
        self.viewport = (round(width * scale), round(height * scale))
        self.origin = ((vm.width - self.viewport[0]) // 2, (vm.height - self.viewport[1]) // 2)
        self.graphics = Instance("net.rim.device.api.ui.Graphics", {"image": self.surface})

    def call(self, owner, name, args):
        cls = owner.rsplit(".", 1)[-1]
        vm = self.vm
        if cls == "UiApplication":
            if name == "<init>":
                self.application = args[0]
                return VOID
            if name == "getUiApplication":
                return self.application
            if name == "pushScreen":
                self.screen = args[1]
                if vm.has_callback(self.screen, "onExposed"):
                    vm.callback(self.screen, "onExposed")
                if vm.has_callback(self.screen, "onVisibilityChange"):
                    vm.callback(self.screen, "onVisibilityChange", 1)
                return VOID
            if name == "repaint":
                if self.screen:
                    vm.callback(self.screen, "paint", self.graphics)
                    if self.rotated:
                        frame = self.surface.transpose(Image.Transpose.ROTATE_90)
                        if frame.size != self.viewport:
                            frame = frame.resize(self.viewport, Image.Resampling.NEAREST)
                        vm.buffer.paste(frame, self.origin)
                    vm.present_frame()
                return VOID
        if cls in ("Application", "UiApplication"):
            if name == "enableKeyUpEvents":
                self.application.fields["keyUpEvents"] = bool(args[1])
                return VOID
            if name == "getEventLock":
                return self.application
            if name == "enterEventDispatcher":
                while vm.threads:
                    vm.callback(vm.threads.pop(0), "run")
                return VOID
        if cls in ("Screen", "MainScreen", "Field"):
            if name in ("<init>", "onExposed", "onObscured", "onVisibilityChange"):
                return VOID
            if name in ("keyDown", "keyUp"):
                return 0
            if name == "isVisible":
                return int(args[0] is self.screen)
        if cls == "TouchEvent":
            return args[0].fields[{"getEvent": "event", "getX": "x", "getY": "y"}[name]]
        if cls == "Keypad" and name == "key":
            return (args[0] >> 16) & 0xff
        if cls == "Keypad" and name == "getHardwareLayout":
            return 1414738226
        if cls == "Display":
            if name == "<init>":
                return VOID
            if name == "getWidth":
                return self.surface.width
            if name == "getHeight":
                return self.surface.height
            if name == "getOrientation":
                return 32 if self.surface.width <= self.surface.height else 16
        if cls == "Ui" and name == "getUiEngineInstance":
            return self.engine
        if cls == "UiEngineInstance" and name == "setAcceptableDirections":
            self.engine.fields["directions"] = args[-1]
            return VOID
        if cls == "Fixed32":
            if name == "toFP":
                return args[0] << 16
            if name == "abs":
                return abs(args[0])
        if cls == "Bitmap":
            if name == "<init>":
                args[0].fields["image"] = Image.new("RGBA", tuple(args[1:3]), (0, 0, 0, 255))
                return VOID
            if name == "getBitmapResource":
                data = vm.resources.get(args[0].lstrip("/"))
                if data is None:
                    return None
                return Instance(owner, {"image": Image.open(BytesIO(data)).convert("RGBA")})
            im = args[0].fields["image"]
            if name == "getWidth":
                return im.width
            if name == "getHeight":
                return im.height
            if name in ("getARGB", "setARGB"):
                pixels, offset, stride, x, y, width, height = args[1:]
                if name == "getARGB":
                    rgba = im.crop((x, y, x + width, y + height)).convert("RGBA")
                    for row in range(height):
                        start = offset + row * stride
                        pixels[start:start + width] = [
                            int.from_bytes(bytes((a, r, g, b)), "big", signed=True)
                            for r, g, b, a in rgba.crop((0, row, width, row + 1)).getdata()
                        ]
                else:
                    raw = bytearray()
                    for row in range(height):
                        start = offset + row * stride
                        for value in pixels[start:start + width]:
                            raw.extend((value & 0xffffffff).to_bytes(4, "big"))
                    im.paste(Image.frombytes("RGBA", (width, height), bytes(raw), "raw", "ARGB"), (x, y))
                return VOID
        if cls == "Graphics":
            if name == "<init>":
                args[0].fields["image"] = args[1].fields["image"]
                return VOID
            return self.draw(args[0].fields, name, args[1:])
        return NotImplemented

    def input(self, kind, x, y):
        if self.screen is None:
            return
        vm = self.vm
        if kind >= 3:
            if not vm.has_callback(self.screen, "touchEvent"):
                return
            if self.rotated:
                col = (x - self.origin[0]) * self.surface.height // self.viewport[0]
                row = (y - self.origin[1]) * self.surface.width // self.viewport[1]
                x, y = self.surface.width - 1 - row, col
            # A Storm press includes the mechanical click and unclick.
            for event in {3: (13569, 13573), 4: (13571,), 5: (13574, 13570)}[kind]:
                touch = Instance("net.rim.device.api.ui.TouchEvent", {"event": event, "x": x, "y": y})
                vm.callback(self.screen, "touchEvent", touch)
            return
        stamp = int(time.monotonic() * 1000) & 0x7fffffff
        if x == -5:
            method = "navigationClick" if kind else "navigationUnclick"
            if vm.has_callback(self.screen, method):
                vm.callback(self.screen, method, 0, stamp)
                return
        # BlackBerry games read the physical letter key under each phone digit.
        # On the QWERTY game layout the 1–9 grid is WER / SDF / ZXC.
        digits = dict(zip(b"123456789", b"WERSDFZXC"))
        key = {-1: ord("E"), -2: ord("X"), -3: ord("S"), -4: ord("F"),
               -5: ord("D"), -6: 13, -7: 27}.get(x, digits.get(x, x))
        method = "keyDown" if kind else "keyUp"
        if vm.has_callback(self.screen, method):
            vm.callback(self.screen, method, key << 16, stamp)

    def draw(self, fields, name, args):
        image = fields["image"]
        states = fields.setdefault("states", [(0, 0, image.width, image.height, 0, 0)])
        left, top, right, bottom, tx, ty = states[-1]
        if name == "pushContext":
            x, y, w, h, dx, dy = args
            states.append((max(left, x + tx), max(top, y + ty), min(right, x + tx + w),
                           min(bottom, y + ty + h), tx + dx, ty + dy))
            return len(states)
        if name == "popContext":
            states.pop()
            return VOID
        if name == "getContextStackSize":
            return len(states)
        if name == "getClippingRect":
            rect = args[0] if args else Instance("net.rim.device.api.ui.XYRect")
            for k, value in zip(("x", "y", "width", "height"),
                                (left - tx, top - ty, right - left, bottom - top)):
                rect.fields[(rect.name, k)] = value
            return VOID if args else rect
        if name in ("getColor", "getFont"):
            return fields.get(name[3:], 0)
        if name in ("setColor", "setFont"):
            fields[name[3:]] = args[0]
            return VOID
        if name == "drawBitmap":
            x, y, w, h, bitmap, sx, sy = args
            x += tx
            y += ty
            x1, y1 = max(x, left), max(y, top)
            x2, y2 = min(x + w, right), min(y + h, bottom)
            if x2 > x1 and y2 > y1:
                tile = bitmap.fields["image"].crop((sx+x1-x, sy+y1-y, sx+x2-x, sy+y2-y))
                image.paste(tile, (x1, y1), tile.getchannel("A"))
            return VOID
        if name in ("fillRect", "drawRect", "drawLine"):
            x, y, a, b = args
            rgb = fields.get("Color", 0)
            color = (rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255)
            if right <= left or bottom <= top:
                return VOID
            target = image.crop((left, top, right, bottom))
            painter = ImageDraw.Draw(target)
            x, y = x + tx - left, y + ty - top
            if name == "drawLine":
                painter.line((x, y, a + tx - left, b + ty - top), fill=color)
            elif a > 0 and b > 0:
                painter.rectangle((x, y, x+a-1, y+b-1),
                                  **{"fill" if name == "fillRect" else "outline": color})
            image.paste(target, (left, top))
            return VOID
        if name == "drawTexturedPath":
            xs, ys, types, contours, ox, oy, dux, dvx, duy, dvy, bitmap = args
            if types or contours:
                return NotImplemented
            source = bitmap.fields["image"]
            matrix = (dux, duy, -ox * dux - oy * duy, dvx, dvy, -ox * dvx - oy * dvy)
            if (dux, dvx, duy, dvy) == (0, -65536, 65536, 0) and ox == oy == 0:
                # The bitmap repeats when a walk vector crosses its top edge.
                matrix = (0, 65536, 0, -65536, 0, source.height * 65536)
            layer = source.transform(image.size, Image.Transform.AFFINE,
                                     tuple(c / 65536 for c in matrix))
            mask = Image.new("L", image.size)
            ImageDraw.Draw(mask).polygon(list(zip(xs, ys)), fill=255)
            image.paste(layer, (0, 0), mask)
            return VOID
        return NotImplemented
