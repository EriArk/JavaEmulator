# SPDX-License-Identifier: GPL-3.0-only
"""The textured vertex/color/UV pipeline used by ES1 guest applications."""

import ctypes as C
import math
import struct


def identity():
    return [float(i % 5 == 0) for i in range(16)]


def product(a, b):
    return [
        sum(a[k * 4 + r] * b[c * 4 + k] for k in range(4))
        for c in range(4)
        for r in range(4)
    ]


class FixedPipeline:
    def __init__(self, renderer):
        self.gl = renderer.gl
        self.program = None
        self.mode = 0x1700
        self.matrices = {k: [identity()] for k in (0x1700, 0x1701, 0x1702)}
        self.color = (1.0, 1.0, 1.0, 1.0)
        self.textured = False
        self.enabled = set()
        self.arrays = {}

    def initialize(self):
        gl = self.gl
        program = gl.glCreateProgram()
        for kind, source in (
            (
                0x8B31,
                b"attribute vec4 pos,col;attribute vec2 uv;uniform mat4 m,t;varying vec4 v;varying vec2 st;void main(){gl_Position=m*pos;v=col;st=(t*vec4(uv,0.,1.)).xy;}",
            ),
            (
                0x8B30,
                b"precision mediump float;varying vec4 v;varying vec2 st;uniform sampler2D tex;uniform bool useTex;void main(){gl_FragColor=useTex?v*texture2D(tex,st):v;}",
            ),
        ):
            shader = gl.glCreateShader(kind)
            gl.glShaderSource(shader, 1, (C.c_char_p * 1)(source), None)
            gl.glCompileShader(shader)
            gl.glAttachShader(program, shader)
            gl.glDeleteShader(shader)
        for i, name in enumerate((b"pos", b"col", b"uv")):
            gl.glBindAttribLocation(program, i, name)
        gl.glLinkProgram(program)
        valid = C.c_int()
        gl.glGetProgramiv(program, 0x8B82, C.byref(valid))
        if not valid.value:
            raise RuntimeError("Could not link the fixed-function shader")
        self.program = program
        self.uniforms = {
            k: gl.glGetUniformLocation(program, k.encode())
            for k in ("m", "t", "useTex")
        }

    def transform(self, b):
        stack = self.matrices[self.mode]
        stack[-1] = product(stack[-1], b)

    def install(self, handlers, array_buffer):
        def floats(e, n):
            return struct.unpack("<" + "f" * n, struct.pack("<" + "I" * n, *e.args(n)))

        def matrix(e, multiply):
            m = list(struct.unpack("<16f", e.uc.mem_read(e.reg(0), 64)))
            if multiply:
                self.transform(m)
            else:
                self.matrices[self.mode][-1] = m

        def mode(e):
            if e.reg(0) in self.matrices:
                self.mode = e.reg(0)

        def ortho(e):
            l, r, b, t, n, f = floats(e, 6)
            if r != l and t != b and f != n:
                self.transform(
                    [
                        2 / (r - l),
                        0,
                        0,
                        0,
                        0,
                        2 / (t - b),
                        0,
                        0,
                        0,
                        0,
                        -2 / (f - n),
                        0,
                        -(r + l) / (r - l),
                        -(t + b) / (t - b),
                        -(f + n) / (f - n),
                        1,
                    ]
                )

        def rotate(e):
            angle, x, y, z = floats(e, 4)
            length = math.sqrt(x * x + y * y + z * z)
            if not length:
                return
            x, y, z = x / length, y / length, z / length
            c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            d = 1 - c
            self.transform(
                [
                    c + x * x * d,
                    y * x * d + z * s,
                    z * x * d - y * s,
                    0,
                    x * y * d - z * s,
                    c + y * y * d,
                    z * y * d + x * s,
                    0,
                    x * z * d + y * s,
                    y * z * d - x * s,
                    c + z * z * d,
                    0,
                    0,
                    0,
                    0,
                    1,
                ]
            )

        def scale(e):
            x, y, z = floats(e, 3)
            self.transform([x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1])

        def translate(e):
            m = identity()
            m[12:15] = floats(e, 3)
            self.transform(m)

        def load_identity(e):
            self.matrices[self.mode][-1] = identity()

        def pop_matrix(e):
            if len(self.matrices[self.mode]) > 1:
                self.matrices[self.mode].pop()

        handlers.update(
            glMatrixMode=mode,
            glLoadIdentity=load_identity,
            glMultMatrixf=lambda e: matrix(e, True),
            glLoadMatrixf=lambda e: matrix(e, False),
            glPushMatrix=lambda e: self.matrices[self.mode].append(
                self.matrices[self.mode][-1][:]
            ),
            glPopMatrix=pop_matrix,
            glOrthof=ortho,
            glRotatef=rotate,
            glScalef=scale,
            glTranslatef=translate,
            glColor4f=lambda e: setattr(self, "color", floats(e, 4)),
            glEnableClientState=lambda e: self.enabled.add(e.reg(0)),
            glDisableClientState=lambda e: self.enabled.discard(e.reg(0)),
        )
        for key, name in (
            (0x8074, "glVertexPointer"),
            (0x8076, "glColorPointer"),
            (0x8078, "glTexCoordPointer"),
        ):
            handlers[name] = lambda e, key=key: self.arrays.__setitem__(
                key, (*e.args(4), array_buffer())
            )

    def prepare(self, e, last, vertex_data):
        if self.program is None:
            self.initialize()
        gl = self.gl
        gl.glUseProgram(self.program)
        mat = C.c_float * 16
        gl.glUniformMatrix4fv(
            self.uniforms["m"],
            1,
            0,
            mat(*product(self.matrices[0x1701][-1], self.matrices[0x1700][-1])),
        )
        gl.glUniformMatrix4fv(self.uniforms["t"], 1, 0, mat(*self.matrices[0x1702][-1]))
        gl.glUniform1i(self.uniforms["useTex"], self.textured)
        held = []
        for i, key in enumerate((0x8074, 0x8076, 0x8078)):
            if key in self.enabled:
                size, typ, stride, addr, buffer = self.arrays[key]
                data = vertex_data(e, size, typ, stride, addr, buffer, last)
                held.append(data)
                gl.glEnableVertexAttribArray(i)
                gl.glVertexAttribPointer(
                    i, size, typ, key == 0x8076 and typ != 0x1406, stride, data
                )
            else:
                gl.glDisableVertexAttribArray(i)
                if key == 0x8076:
                    gl.glVertexAttrib4f(i, *self.color)
        return held
