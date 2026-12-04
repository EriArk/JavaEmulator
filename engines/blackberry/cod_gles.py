# SPDX-License-Identifier: GPL-3.0-only
"""Offscreen OpenGL ES 1.x for the BlackBerry GameCanvas JSR-239 binding."""

import ctypes as C
import struct
from PIL import Image
from midp_host import Instance, VOID

I, U, F, B, P = C.c_int, C.c_uint, C.c_float, C.c_ubyte, C.c_void_p
IP = C.POINTER(I)
EGL = "javax.microedition.khronos.egl."
GL = "javax.microedition.khronos.opengles.GL10"
END = 0x3038
SIGNATURES = {
    "glActiveTexture": [U],
    "glAlphaFunc": [U, F],
    "glBindTexture": [U, U],
    "glBlendFunc": [U, U],
    "glClear": [U],
    "glClearColor": [F] * 4,
    "glClearColorx": [I] * 4,
    "glClientActiveTexture": [U],
    "glColor4f": [F] * 4,
    "glColorMask": [B] * 4,
    "glCullFace": [U],
    "glDepthMask": [B],
    "glDisable": [U],
    "glEnable": [U],
    "glEnableClientState": [U],
    "glDisableClientState": [U],
    "glDrawArrays": [U, I, I],
    "glDrawElements": [U, I, U, P],
    "glFlush": [],
    "glFogx": [U, I],
    "glFrontFace": [U],
    "glGenTextures": [I, P],
    "glGetIntegerv": [U, P],
    "glLoadIdentity": [],
    "glLoadMatrixf": [P],
    "glMultMatrixf": [P],
    "glMatrixMode": [U],
    "glPixelStorei": [U, I],
    "glPolygonOffset": [F, F],
    "glPopMatrix": [],
    "glPushMatrix": [],
    "glScalef": [F] * 3,
    "glScissor": [I] * 4,
    "glShadeModel": [U],
    "glTexCoordPointer": [I, U, I, P],
    "glTexEnvx": [U, U, I],
    "glTexImage2D": [U, I, I, I, I, I, U, U, P],
    "glCompressedTexImage2D": [U, I, U, I, I, I, I, P],
    "glTexParameterx": [U, U, I],
    "glTranslatef": [F] * 3,
    "glVertexPointer": [I, U, I, P],
    "glViewport": [I] * 4,
}


def library(*names):
    for name in names:
        try:
            return C.CDLL(name)
        except OSError:
            pass
    raise RuntimeError(f"Cannot load {names[0]}")


def bind(lib, name, returns, *args):
    f = getattr(lib, name)
    f.restype = returns
    f.argtypes = args
    return f


def jfloat(value):
    return struct.unpack(">f", struct.pack(">I", value & 0xFFFFFFFF))[0]


def buffer_view(buf):
    fields = buf.fields
    offset = fields["offset"] + fields["position"] * fields["unit"]
    data = fields["data"]
    return (B * (len(data) - offset)).from_buffer(data, offset)


def atc_rgba(data, width, height, alpha):
    """Expand ATC RGB or explicit-alpha blocks for drivers without GL_AMD_compressed_ATC_texture."""
    stride = 16 if alpha else 8
    if (
        width < 1
        or height < 1
        or ((width + 3) // 4) * ((height + 3) // 4) * stride != len(data)
    ):
        raise ValueError("Invalid ATC image size")
    image = bytearray(width * height * 4)
    offset = 0
    for y in range(0, height, 4):
        for x in range(0, width, 4):
            opacity = (
                int.from_bytes(data[offset : offset + 8], "little")
                if alpha
                else (1 << 64) - 1
            )
            a, b, indices = struct.unpack_from("<HHI", data, offset + stride - 8)
            offset += stride

            def expand(v, bits):
                return (v << (8 - bits)) | (v >> (2 * bits - 8))

            lo = (
                expand((a >> 10) & 31, 5),
                expand((a >> 5) & 31, 5),
                expand(a & 31, 5),
            )
            hi = (expand(b >> 11, 5), expand((b >> 5) & 63, 6), expand(b & 31, 5))
            if a & 0x8000:
                rgb = [
                    (0, 0, 0),
                    tuple(max(0, l - h // 4) for l, h in zip(lo, hi)),
                    lo,
                    hi,
                ]
            else:
                rgb = [
                    lo,
                    tuple((5 * l + 3 * h) // 8 for l, h in zip(lo, hi)),
                    tuple((3 * l + 5 * h) // 8 for l, h in zip(lo, hi)),
                    hi,
                ]
            palette = [bytes(c) for c in rgb]
            for row in range(min(4, height - y)):
                for col in range(min(4, width - x)):
                    pixel = row * 4 + col
                    dest = ((y + row) * width + x + col) * 4
                    image[dest : dest + 3] = palette[(indices >> (pixel * 2)) & 3]
                    image[dest + 3] = ((opacity >> (pixel * 4)) & 15) * 17
    return image


class GameGL:
    def __init__(self, vm):
        self.vm = vm
        self.width, self.height = vm.width, vm.height
        self.egl = library("libEGL.so", "libEGL.so.1")
        self.gl = library("libGLESv1_CM.so", "libGLESv1_CM.so.1")
        self.enabled, self.arrays = set(), {}
        self.client_unit = 0x84C0
        self.unpack = 4
        self.pack = 4
        self.functions = {
            k: bind(self.gl, k, None, *types) for k, types in SIGNATURES.items()
        }
        self.display = self.surface = self.context = None
        try:
            self.open()
            self.get_error = bind(self.gl, "glGetError", U)
            self.pending_error = 0
            extensions = bind(self.gl, "glGetString", C.c_char_p, U)(0x1F03) or b""
            self.native_atc = b"GL_AMD_compressed_ATC_texture" in extensions.split()
            units = I()
            self.functions["glGetIntegerv"](0x84E2, C.byref(units))
            self.client_units = units.value
        except Exception:
            self.close()
            raise

    def open(self):
        e = self.egl
        self.display = bind(e, "eglGetDisplay", P, P)(None)
        if not bind(e, "eglInitialize", U, P, IP, IP)(self.display, None, None):
            raise RuntimeError("Cannot initialize an EGL display for BlackBerry")
        attrib = (I * 15)(
            0x3033, 1, 0x3040, 1, 0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3025, 16, END
        )
        config, count = P(), I()
        if (
            not bind(e, "eglChooseConfig", U, P, IP, C.POINTER(P), I, IP)(
                self.display, attrib, C.byref(config), 1, C.byref(count)
            )
            or not count.value
        ):
            raise RuntimeError("No GLES 1.x pbuffer configuration")
        self.surface = bind(e, "eglCreatePbufferSurface", P, P, P, IP)(
            self.display, config, (I * 5)(0x3057, self.width, 0x3056, self.height, END)
        )
        self.context = bind(e, "eglCreateContext", P, P, P, P, IP)(
            self.display, config, None, (I * 3)(0x3098, 1, END)
        )
        if (
            not self.context
            or not self.surface
            or not bind(e, "eglMakeCurrent", U, P, P, P, P)(
                self.display, self.surface, self.surface, self.context
            )
        ):
            raise RuntimeError("Cannot activate a GLES 1.x context for BlackBerry")

    def close(self):
        if self.context:
            bind(self.egl, "eglMakeCurrent", U, P, P, P, P)(
                self.display, None, None, None
            )
            bind(self.egl, "eglDestroyContext", U, P, P)(self.display, self.context)
            self.context = None
        if self.surface:
            bind(self.egl, "eglDestroySurface", U, P, P)(self.display, self.surface)
            self.surface = None
        if self.display:
            bind(self.egl, "eglTerminate", U, P)(self.display)
            self.display = None

    def capture(self):
        data = (B * (self.width * self.height * 4))()
        self.functions["glPixelStorei"](0xD05, 1)
        bind(self.gl, "glReadPixels", None, I, I, I, I, U, U, P)(
            0, 0, self.width, self.height, 0x1908, 0x1401, data
        )
        self.functions["glPixelStorei"](0xD05, self.pack)
        image = Image.frombytes("RGBA", (self.width, self.height), bytes(data))
        self.vm.buffer.paste(image.transpose(Image.Transpose.FLIP_TOP_BOTTOM))

    def egl_call(self, name, args):
        if name in (
            "getEGL",
            "getGL",
            "eglGetDisplay",
            "eglCreateContext",
            "eglCreateWindowSurface",
        ):
            cls = {
                "getEGL": EGL + "EGL10",
                "getGL": GL,
                "eglGetDisplay": EGL + "EGLDisplay",
                "eglCreateContext": EGL + "EGLContext",
                "eglCreateWindowSurface": EGL + "EGLSurface",
            }[name]
            return Instance(cls)
        if name in ("eglGetConfigs", "eglChooseConfig"):
            configs, size, count = args[-3:]
            if configs and size:
                configs[0] = Instance(EGL + "EGLConfig")
            count[0] = 1
            return 1
        if name == "eglInitialize":
            if args[-1]:
                args[-1][:2] = [1, 4]
            return 1
        if name in ("eglSwapBuffers", "eglWaitGL"):
            self.capture()
            return 1
        if name in (
            "eglMakeCurrent",
            "eglWaitNative",
            "eglDestroyContext",
            "eglDestroySurface",
            "eglTerminate",
        ):
            return 1
        if name == "eglGetError":
            return 0x3000
        raise NotImplementedError(name)

    def array_key(self, kind):
        return (kind, self.client_unit if kind == 0x8078 else 0)

    def check_draw(self, last):
        for key in self.enabled:
            if key not in self.arrays:
                raise ValueError("Missing enabled GLES client array")
            data, pitch, vertex = self.arrays[key]
            if last >= 0 and last * pitch + vertex > len(data):
                raise ValueError(
                    f"Draw index {last} exceeds {len(data)}-byte client array (stride {pitch}, element {vertex})"
                )

    def draw(self, name, args):
        if name == "glGetError":
            error = self.pending_error or self.get_error()
            self.pending_error = 0
            return error
        if name not in self.functions:
            raise NotImplementedError(name)
        call = self.functions[name]
        if name in ("glVertexPointer", "glTexCoordPointer"):
            size, kind, stride, buf = args
            unit = {0x1400: 1, 0x1402: 2, 0x1406: 4, 0x140C: 4}[kind]
            if size not in (2, 3, 4) or stride < 0:
                raise ValueError("Invalid GLES client array layout")
            data = buffer_view(buf)
            key = self.array_key(0x8074 if name == "glVertexPointer" else 0x8078)
            prior = self.get_error()
            self.pending_error = self.pending_error or prior
            call(size, kind, stride, data)
            error = self.get_error()
            if error:
                self.pending_error = self.pending_error or error
                return VOID
            self.arrays[key] = data, stride or unit * size, unit * size
        elif name in ("glEnableClientState", "glDisableClientState"):
            if name == "glEnableClientState" and args[0] not in (0x8074, 0x8078):
                raise NotImplementedError(f"GLES client array {args[0]:#x}")
            key = self.array_key(args[0])
            if name == "glEnableClientState":
                self.enabled.add(key)
            else:
                self.enabled.discard(key)
            call(*args)
        elif name == "glDrawArrays":
            mode, first, count = args
            if first < 0 or count < 0:
                raise ValueError("Invalid GLES draw range")
            self.check_draw(first + count - 1)
            call(*args)
        elif name == "glDrawElements":
            mode, count, kind, buf = args
            data = buffer_view(buf)
            unit = {0x1401: 1, 0x1403: 2}[kind]
            if count < 0 or count * unit > len(data):
                raise ValueError("Invalid GLES index array")
            indices = (
                memoryview(data)
                .cast("B")[: count * unit]
                .cast("B" if unit == 1 else "H")
            )
            self.check_draw(max(indices, default=-1))
            call(mode, count, kind, data)
        elif name in ("glLoadMatrixf", "glMultMatrixf"):
            values, offset = args
            if offset < 0 or offset + 16 > len(values):
                raise ValueError("Short GLES matrix")
            call((F * 16)(*(jfloat(v) for v in values[offset : offset + 16])))
        elif name == "glGenTextures":
            count, out, offset = args
            if count < 0 or offset < 0 or offset + count > len(out):
                raise ValueError("Short texture array")
            names = (U * count)()
            call(count, names)
            out[offset : offset + count] = names[:]
        elif name == "glGetIntegerv":
            param, out, offset = args
            # Accept state with a known return length; the driver writes into this buffer.
            lengths = {0xD33: 1, 0x84E2: 1, 0x86A2: 1, 0xD3A: 2, 0xBA2: 4, 0xC10: 4}
            if param == 0x86A3:
                num = I()
                call(0x86A2, C.byref(num))
                length = num.value
            else:
                length = lengths[param]
            if offset < 0 or length < 0 or offset + length > len(out):
                raise ValueError("Short GLES query array")
            values = (I * length)()
            call(param, values)
            out[offset : offset + length] = values[:]
        elif name in ("glTexImage2D", "glCompressedTexImage2D"):
            buf = args[-1]
            data = buffer_view(buf) if buf else None
            if data is not None:
                w, h = args[3:5]
                if name == "glTexImage2D":
                    fmt, kind = args[6:8]
                    components = {
                        0x1906: 1,
                        0x1907: 3,
                        0x1908: 4,
                        0x1909: 1,
                        0x190A: 2,
                    }[fmt]
                    pixel = {0x1401: components, 0x8033: 2, 0x8034: 2, 0x8363: 2}[kind]
                    pitch = (w * pixel + self.unpack - 1) // self.unpack * self.unpack
                    required = max(0, h - 1) * pitch + (w * pixel if h else 0)
                else:
                    required = args[6]
                if w < 0 or h < 0 or not 0 <= required <= len(data):
                    raise ValueError("Short GLES texture buffer")
            elif name == "glCompressedTexImage2D" and args[6]:
                raise ValueError("Missing compressed texture buffer")
            if (
                name == "glCompressedTexImage2D"
                and not self.native_atc
                and args[2] in (0x8C92, 0x8C93)
            ):
                rgba = atc_rgba(
                    bytes(data)[: args[6]], args[3], args[4], args[2] == 0x8C93
                )
                self.functions["glPixelStorei"](0xCF5, 1)
                self.functions["glTexImage2D"](
                    args[0],
                    args[1],
                    0x1908,
                    args[3],
                    args[4],
                    args[5],
                    0x1908,
                    0x1401,
                    (B * len(rgba)).from_buffer(rgba),
                )
                self.functions["glPixelStorei"](0xCF5, self.unpack)
            else:
                call(*args[:-1], data)
        else:
            if name == "glPixelStorei" and (
                args[0] not in (0xCF5, 0xD05) or args[1] not in (1, 2, 4, 8)
            ):
                raise ValueError("Unsupported GLES pixel storage")
            if name == "glPixelStorei" and args[0] == 0xCF5 and args[1] in (1, 2, 4, 8):
                self.unpack = args[1]
            if name == "glPixelStorei" and args[0] == 0xD05 and args[1] in (1, 2, 4, 8):
                self.pack = args[1]
            if name == "glClientActiveTexture":
                if not 0x84C0 <= args[0] < 0x84C0 + self.client_units:
                    raise ValueError("Invalid client texture unit")
                self.client_unit = args[0]
            call(
                *(
                    jfloat(v) if t is F else v
                    for v, t in zip(args, SIGNATURES[name], strict=True)
                )
            )
        return VOID
