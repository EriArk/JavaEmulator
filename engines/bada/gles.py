# SPDX-License-Identifier: GPL-3.0-only
"""Render GLES2 calls from the S3E research host into an EGL pbuffer."""

import ctypes as C
import os
import struct
import zlib

U, I, F, B, P = C.c_uint, C.c_int, C.c_float, C.c_ubyte, C.c_void_p
TYPES = {"u": U, "i": I, "f": F, "b": B, "p": P}


def bind(lib, name, signature, result=None):
    fn = getattr(lib, name)
    fn.argtypes = [TYPES[c] for c in signature]
    fn.restype = result
    return fn


def as_float(word):
    return struct.unpack("<f", struct.pack("<I", word))[0]


def png(width, height, pixels):
    def chunk(kind, data):
        return (
            struct.pack(">I", len(data))
            + kind
            + data
            + struct.pack(">I", zlib.crc32(kind + data))
        )

    stride = width * 4
    rows = (
        b"\0" + pixels[y * stride : (y + 1) * stride] for y in reversed(range(height))
    )
    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", header)
        + chunk(b"IDAT", zlib.compress(b"".join(rows), 1))
        + chunk(b"IEND", b"")
    )


class Renderer:
    def __init__(self, width, height):
        self.width, self.height = width, height
        android = os.path.exists("/system/lib64/libEGL.so")
        if not android:
            os.environ.setdefault("EGL_PLATFORM", "surfaceless")
        self.egl = C.CDLL("libEGL.so" if android else "libEGL.so.1")
        from fixed_gles import FixedPipeline

        self.fixed = False
        self.gl = C.CDLL("libGLESv2.so" if android else "libGLESv2.so.2")
        self.display = bind(self.egl, "eglGetDisplay", "p", P)(None)
        if not bind(self.egl, "eglInitialize", "ppp", U)(self.display, None, None):
            raise RuntimeError("eglInitialize failed")
        attrs = (I * 17)(
            0x3033,
            1,
            0x3040,
            4,
            0x3024,
            8,
            0x3023,
            8,
            0x3022,
            8,
            0x3021,
            8,
            0x3025,
            16,
            0x3026,
            8,
            0x3038,
        )
        config, count = P(), I()
        choose = bind(self.egl, "eglChooseConfig", "pppip", U)
        if (
            not choose(self.display, attrs, C.byref(config), 1, C.byref(count))
            or count.value < 1
        ):
            raise RuntimeError("No EGL ES2 pbuffer configuration")
        self.pipeline = FixedPipeline(self)
        rect = (I * 5)(0x3057, width, 0x3056, height, 0x3038)
        self.surface = bind(self.egl, "eglCreatePbufferSurface", "ppp", P)(
            self.display, config, rect
        )
        self.context = bind(self.egl, "eglCreateContext", "pppp", P)(
            self.display, config, None, (I * 3)(0x3098, 2, 0x3038)
        )
        if (
            not self.context
            or not self.surface
            or not bind(self.egl, "eglMakeCurrent", "pppp", U)(
                self.display, self.surface, self.surface, self.context
            )
        ):
            raise RuntimeError("Could not create the GLES2 rendering context")
        self.enabled = set()
        self.arrays = {}
        self.unpack_alignment = 4

    def install(self, emu, on_frame, raw=False):
        handlers, gl = emu.handlers, self.gl

        def choose_config(e):
            _, _, configs, capacity, count = e.args(5)
            if configs and capacity:
                e.uc.mem_write(configs, struct.pack("<I", 1))
            if count:
                e.uc.mem_write(count, struct.pack("<i", 1))
            return 1

        def query_surface(e):
            _, _, key, out = e.args(4)
            size = {0x3057: self.width, 0x3056: self.height}.get(key)
            if size is None or not out:
                return 0
            e.uc.mem_write(out, struct.pack("<i", size))
            return 1

        handlers["eglChooseConfig"] = choose_config
        handlers["eglQuerySurface"] = query_surface

        def create_context(e):
            attr = e.reg(3)
            version = 1
            while attr:
                key = struct.unpack("<I", e.uc.mem_read(attr, 4))[0]
                if key == 0x3038:
                    break
                if key == 0x3098:
                    version = struct.unpack("<I", e.uc.mem_read(attr + 4, 4))[0]
                attr += 8
            if version == 2:
                return 1
            if version != 1:
                return 0
            return 2

        def make_current(e):
            handle = e.reg(3)
            self.fixed = handle == 2
            return 1

        handlers["eglCreateContext"] = create_context
        handlers["eglMakeCurrent"] = make_current
        handlers["eglGetCurrentContext"] = lambda e: 2 if self.fixed else 1

        def context_query(e):
            _, handle, attr, out = e.args(4)
            value = {0x3098: 1 if handle == 2 else 2, 0x3028: 1, 0x3086: 0x3084}.get(
                attr
            )
            if value is None or not out:
                return 0
            e.uc.mem_write(out, struct.pack("<i", value))
            return 1

        handlers["eglQueryContext"] = context_query

        def simple(name, signature, result=None, library=None):
            fn = bind(library or gl, name, signature, result)

            def call(e):
                args = [
                    as_float(v) if t == "f" else v
                    for t, v in zip(signature, e.args(len(signature)))
                ]
                return fn(*args)

            handlers[name] = call

        for sig, names in {
            "u": "ActiveTexture Clear CompileShader CullFace DeleteProgram DeleteShader DepthFunc Disable Enable FrontFace LinkProgram StencilMask UseProgram",
            "uu": "AttachShader BindFramebuffer BindRenderbuffer BindTexture BlendEquationSeparate BlendFunc Hint StencilMaskSeparate",
            "uuu": "StencilOp",
            "uuuu": "BlendFuncSeparate StencilOpSeparate",
            "uuiu": "StencilFuncSeparate",
            "f": "ClearDepthf LineWidth",
            "ff": "DepthRangef PolygonOffset",
            "ffff": "BlendColor ClearColor",
            "i": "ClearStencil",
            "b": "DepthMask",
            "bbbb": "ColorMask",
            "iiii": "Scissor Viewport",
            "uui": "TexParameteri",
            "ii": "Uniform1i",
            "if": "Uniform1f",
        }.items():
            for name in names.split():
                simple("gl" + name, sig)
        simple("glCreateShader", "u", U)
        simple("glCreateProgram", "", U)
        simple("glGetError", "", U)
        simple("glCheckFramebufferStatus", "u", U)
        get_string = bind(gl, "glGetString", "u", C.c_char_p)
        print("GLES renderer:", get_string(0x1F01), flush=True)

        def guest_string(e):
            # Advertise only the ES2 surface implemented by this bridge.
            fixed = {
                0x1F02: "OpenGL ES 2.0",
                0x1F03: "",
                0x8B8C: "OpenGL ES GLSL ES 1.00",
            }
            name = e.reg(0)
            value = (
                fixed[name]
                if name in fixed
                else (get_string(name) or b"").decode("ascii", "replace")
            )
            return e.static_str(value)

        handlers["glGetString"] = guest_string

        def with_string(name, sig, result=None):
            fn = bind(gl, name, sig, result)

            def call(e):
                args = e.args(len(sig))
                value = fn(*args[:-1], e.cstr(args[-1]).encode())
                return value & 0xFFFFFFFF if result is not None else None

            handlers[name] = call

        with_string("glGetAttribLocation", "up", I)
        with_string("glGetUniformLocation", "up", I)
        with_string("glBindAttribLocation", "uup")

        def shader_source(e):
            shader, count, addresses, lengths = e.args(4)
            strings = []
            for i in range(count):
                ptr = struct.unpack("<I", e.uc.mem_read(addresses + i * 4, 4))[0]
                size = (
                    struct.unpack("<i", e.uc.mem_read(lengths + i * 4, 4))[0]
                    if lengths
                    else -1
                )
                if size >= 0:
                    value = bytes(e.uc.mem_read(ptr, size))
                else:
                    value = bytearray()
                    while True:
                        part = bytes(e.uc.mem_read(ptr + len(value), 64))
                        value.extend(part.split(b"\0", 1)[0])
                        if 0 in part:
                            break
                    value = bytes(value)
                strings.append(value)
            gl.glShaderSource(
                shader,
                count,
                (C.c_char_p * count)(*strings),
                (I * count)(*(len(s) for s in strings)),
            )
            e.shaders += 1

        bind(gl, "glShaderSource", "uipp")
        handlers["glShaderSource"] = shader_source

        def query(name, sig, element):
            fn = bind(gl, name, sig)

            def call(e):
                args = e.args(len(sig))
                # ES2 state is scalar, a short vector, or a list of formats.
                pname = args[-2]
                n = {
                    0x0BA2: 4,
                    0x0C10: 4,
                    0x0C23: 4,
                    0x0D3A: 2,
                    0x846D: 2,
                    0x846E: 2,
                    0x0B70: 2,
                    0x8005: 4,
                    0x0C22: 4,
                }.get(pname, 1)
                if pname in (0x86A3, 0x8DF8, 0x87FF):
                    size = I()
                    gl.glGetIntegerv(
                        {0x86A3: 0x86A2, 0x8DF8: 0x8DF9, 0x87FF: 0x87FE}[pname],
                        C.byref(size),
                    )
                    n = max(0, size.value)
                out = (element * max(16, n))()
                fn(*args[:-1], out)
                e.uc.mem_write(args[-1], bytes(out)[: n * C.sizeof(element)])

            handlers[name] = call

        query("glGetIntegerv", "up", I)
        query("glGetBooleanv", "up", B)
        query("glGetShaderiv", "uup", I)
        query("glGetProgramiv", "uup", I)

        def object_names(name, generate):
            fn = bind(gl, name, "ip")

            def call(e):
                n, ptr = e.args(2)
                if not n:
                    return
                data = (
                    (U * n)()
                    if generate
                    else (U * n).from_buffer_copy(e.uc.mem_read(ptr, n * 4))
                )
                fn(n, data)
                if generate:
                    e.uc.mem_write(ptr, bytes(data))

            handlers[name] = call

        for kind in ("Textures", "Buffers", "Framebuffers", "Renderbuffers"):
            object_names("glGen" + kind, True)
            object_names("glDelete" + kind, False)

        def pixel_store(e):
            pname, value = e.args(2)
            gl.glPixelStorei(pname, value)
            if pname == 0x0CF5 and value in (1, 2, 4, 8):
                self.unpack_alignment = value

        bind(gl, "glPixelStorei", "ui")
        handlers["glPixelStorei"] = pixel_store

        def texture(e, subimage=False):
            args = e.args(9)
            w, h = args[4:6] if subimage else args[3:5]
            fmt, typ, addr = args[6:]
            data = None
            if addr and w and h:
                channels = {
                    0x1906: 1,
                    0x1909: 1,
                    0x190A: 2,
                    0x1907: 3,
                    0x1908: 4,
                    0x80E1: 4,
                }[fmt]
                bpp = (
                    channels
                    if typ == 0x1401
                    else {0x8363: 2, 0x8033: 2, 0x8034: 2}[typ]
                )
                packed = w * bpp
                stride = (packed + self.unpack_alignment - 1) & -self.unpack_alignment
                data = bytes(e.uc.mem_read(addr, (h - 1) * stride + packed))
            upload = gl.glTexSubImage2D if subimage else gl.glTexImage2D
            upload(*args[:-1], data)

        bind(gl, "glTexImage2D", "uiiiiiuup")
        bind(gl, "glTexSubImage2D", "uiiiiiuup")
        handlers["glTexImage2D"] = texture
        handlers["glTexSubImage2D"] = lambda e: texture(e, True)

        def uniform(name, components, matrix=False):
            fn = bind(gl, name, "iibp" if matrix else "iip")

            def call(e):
                args = e.args(4 if matrix else 3)
                data = (
                    bytes(e.uc.mem_read(args[-1], args[1] * components * 4))
                    if args[1]
                    else None
                )
                fn(*args[:-1], data)

            handlers[name] = call

        for n in range(1, 5):
            for suffix in ("fv", "iv"):
                uniform(f"glUniform{n}{suffix}", n)
        for n in (2, 3, 4):
            uniform(f"glUniformMatrix{n}fv", n * n, True)

        def array_enabled(name, enable):
            fn = bind(gl, name, "u")

            def call(e):
                idx = e.reg(0)
                (self.enabled.add if enable else self.enabled.discard)(idx)
                fn(idx)

            handlers[name] = call

        array_enabled("glEnableVertexAttribArray", True)
        array_enabled("glDisableVertexAttribArray", False)

        # Keep buffer storage alongside client arrays. Guest addresses and VBO offsets
        # have the same ABI but different lifetimes and address spaces.
        array_target, element_target = 0x8892, 0x8893
        bound = {array_target: None, element_target: None}
        storage = {}

        def bind_buffer(e):
            target, name = e.args(2)
            if target in bound:
                bound[target] = storage.setdefault(name, bytearray()) if name else None

        def buffer_data(e):
            target, size, addr = e.args(3)
            data = bound.get(target)
            if data is not None and size <= 128 * 1024 * 1024:
                data[:] = e.uc.mem_read(addr, size) if addr else bytes(size)

        def sub_data(e):
            target, offset, size, addr = e.args(4)
            data = bound.get(target)
            if data is not None and offset + size <= len(data):
                data[offset : offset + size] = e.uc.mem_read(addr, size)

        delete = handlers["glDeleteBuffers"]

        def delete_buffers(e):
            count, ptr = e.args(2)
            for (name,) in struct.iter_unpack("<I", e.uc.mem_read(ptr, count * 4)):
                data = storage.pop(name, None)
                for target, current in bound.items():
                    if current is data:
                        bound[target] = None
            delete(e)

        handlers.update(
            glBindBuffer=bind_buffer,
            glBufferData=buffer_data,
            glBufferSubData=sub_data,
            glDeleteBuffers=delete_buffers,
        )

        def pointer(e):
            idx, *spec = e.args(6)
            self.arrays[idx] = (*spec, bound[array_target])

        handlers["glVertexAttribPointer"] = pointer
        bind(gl, "glVertexAttribPointer", "uiubip")
        bind(gl, "glDrawElements", "uiup")
        bind(gl, "glDrawArrays", "uii")

        self.pipeline.install(handlers, lambda: bound[array_target])
        for name, state in (("glEnable", True), ("glDisable", False)):
            original = handlers[name]

            def flag(e, state=state, original=original):
                if self.fixed and e.reg(0) == 0x0DE1:
                    self.pipeline.textured = state
                else:
                    return original(e)

            handlers[name] = flag
        bind(gl, "glVertexAttrib4f", "uffff")
        current_program = 0

        def use_program(e):
            nonlocal current_program
            current_program = e.reg(0)
            gl.glUseProgram(current_program)

        handlers["glUseProgram"] = use_program

        def read_array(e, buffer, addr, length):
            if buffer is None:
                return bytes(e.uc.mem_read(addr, length))
            if addr + length > len(buffer):
                raise ValueError("Draw exceeds vertex or index buffer")
            return bytes(buffer[addr : addr + length])

        def vertex_data(e, components, typ, stride, addr, buffer, last):
            unit = {0x1400: 1, 0x1401: 1, 0x1402: 2, 0x1403: 2, 0x1406: 4, 0x140C: 4}[
                typ
            ]
            span = components * unit
            return read_array(e, buffer, addr, last * (stride or span) + span)

        def draw(e, indexed):
            mode, arg, typ_or_count = e.args(3)
            indices = None
            if indexed:
                count, typ = arg, typ_or_count
                size, code = {0x1401: (1, "B"), 0x1403: (2, "H"), 0x1405: (4, "I")}[typ]
                indices = (
                    read_array(e, bound[element_target], e.reg(3), count * size)
                    if count
                    else b""
                )
                last = max(memoryview(indices).cast(code), default=-1)
            else:
                count = typ_or_count
                last = arg + count - 1
            if not count:
                return
            buffers = []
            legacy = self.fixed and not current_program
            if legacy:
                for idx in self.enabled:
                    gl.glDisableVertexAttribArray(idx)
                buffers = self.pipeline.prepare(e, last, vertex_data)
            else:
                for idx in self.enabled:
                    components, typ, norm, stride, addr, buffer = self.arrays[idx]
                    data = vertex_data(e, components, typ, stride, addr, buffer, last)
                    buffers.append(data)
                    gl.glVertexAttribPointer(idx, components, typ, norm, stride, data)
            if indexed:
                gl.glDrawElements(mode, count, typ_or_count, indices)
            else:
                gl.glDrawArrays(mode, arg, count)
            if legacy:
                for idx in range(3):
                    gl.glDisableVertexAttribArray(idx)
                for idx in self.enabled:
                    gl.glEnableVertexAttribArray(idx)
                gl.glUseProgram(current_program)
            e.draws += 1

        handlers["glDrawElements"] = lambda e: draw(e, True)
        handlers["glDrawArrays"] = lambda e: draw(e, False)

        read = bind(gl, "glReadPixels", "iiiiuup")
        pixels = (B * (self.width * self.height * 4))()

        def swap(e):
            e.frames += 1
            read(0, 0, self.width, self.height, 0x1908, 0x1401, pixels)
            # Android presents the game surface as opaque, independent of EGL destination alpha.
            data = bytearray(pixels)
            data[3::4] = b"\xff" * (self.width * self.height)
            if raw:
                # Android int pixels use BGRA byte order; GLES reads bottom row first.
                data[0::4], data[2::4] = data[2::4], data[0::4]
                stride = self.width * 4
                on_frame(e.frames, b"".join(data[y:y+stride] for y in
                                            range(len(data)-stride, -1, -stride)))
            else:
                on_frame(e.frames, png(self.width, self.height, data))
            if e.frames >= e.max_frames:
                e.uc.emu_stop()
            return 1

        handlers["eglSwapBuffers"] = swap

    def close(self):
        bind(self.egl, "eglMakeCurrent", "pppp", U)(self.display, None, None, None)
        bind(self.egl, "eglDestroySurface", "pp", U)(self.display, self.surface)
        bind(self.egl, "eglDestroyContext", "pp", U)(self.display, self.context)
        bind(self.egl, "eglTerminate", "p", U)(self.display)
