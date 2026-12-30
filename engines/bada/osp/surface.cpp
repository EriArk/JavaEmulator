// SPDX-License-Identifier: GPL-3.0-only
#include "devices.h"
#include <GLES2/gl2.h>
#include <algorithm>

namespace wave {
namespace {
// GLES 1.x fixed-function calls on an ES 2 context. Shader sources belong
// to the host. No guest code or pointer is passed to the shader compiler.
constexpr u32 model_view = 0x1700, projection = 0x1701;
constexpr u32 vertices = 0x8074, coords = 0x8078;
constexpr char vertex[] = R"(
attribute vec4 position;
attribute vec2 uv;
uniform vec3 scale, offset;
varying vec2 texcoord;
void main() {
    texcoord = uv;
    gl_Position = vec4(position.xyz * scale + position.w * offset, position.w);
}
)";
constexpr char fragment[] = R"(
precision mediump float;
varying vec2 texcoord;
uniform sampler2D source;
uniform vec4 tint;
uniform bool textured;
void main() {
    gl_FragColor = textured ? texture2D(source, texcoord) * tint : tint;
}
)";
bool attach(u32 program, u32 type, const char* text) {
    u32 shader = glCreateShader(type);
    if (!shader) return false;
    glShaderSource(shader, 1, &text, nullptr);
    glCompileShader(shader);
    GLint ok = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
    if (ok) glAttachShader(program, shader);
    glDeleteShader(shader);
    return ok != 0;
}

// The number of indices does not bound accesses to the vertex and UV arrays.
u32 last_index(const u8* indices, u32 count, bool wide) {
    if (!wide) return *std::max_element(indices, indices + count);
    u16 last = 0;
    for (u32 i = 0; i < count; ++i) {
        u16 index;
        memcpy(&index, indices + i * sizeof(index), sizeof(index));
        last = std::max(last, index);
    }
    return last;
}
} // namespace
Surface::Surface() : rgba(width * height) {
    const EGLint attrs[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE};
    const EGLint dims[] = {EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE};
    const EGLint context_attrs[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
    EGLConfig cfg;
    EGLint count = 0;
    display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (display == EGL_NO_DISPLAY || !eglInitialize(display, nullptr, nullptr) ||
        !eglBindAPI(EGL_OPENGL_ES_API) || !eglChooseConfig(display, attrs, &cfg, 1, &count) || !count ||
        (surface = eglCreatePbufferSurface(display, cfg, dims)) == EGL_NO_SURFACE ||
        (context = eglCreateContext(display, cfg, EGL_NO_CONTEXT, context_attrs)) == EGL_NO_CONTEXT ||
        !eglMakeCurrent(display, surface, surface, context)) {
        shutdown();
        throw std::runtime_error("Cannot open an OpenGL ES 2 surface for bada");
    }
    program = glCreateProgram();
    GLint ok = 0;
    if (program && attach(program, GL_VERTEX_SHADER, vertex) && attach(program, GL_FRAGMENT_SHADER, fragment)) {
        glBindAttribLocation(program, 0, "position");
        glBindAttribLocation(program, 1, "uv");
        glLinkProgram(program);
        glGetProgramiv(program, GL_LINK_STATUS, &ok);
    }
    if (!ok) {
        shutdown();
        throw std::runtime_error("Could not prepare the OSP shader");
    }
    glUseProgram(program);
    // This surface keeps one linked program for the lifetime of its context.
    uniforms.scale = glGetUniformLocation(program, "scale");
    uniforms.offset = glGetUniformLocation(program, "offset");
    uniforms.tint = glGetUniformLocation(program, "tint");
    uniforms.textured = glGetUniformLocation(program, "textured");
}
Surface::~Surface() { shutdown(); }
void Surface::shutdown() {
    if (display == EGL_NO_DISPLAY) return;
    if (program) glDeleteProgram(program);
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
    if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
    eglTerminate(display);
    eglReleaseThread();
}

void Surface::capture(u32* pixels) {
    glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, rgba.data());
    require(!glGetError(), "Could not read the OSP frame");
    for (unsigned y = 0; y < height; ++y) {
        const u32* line = rgba.data() + (height - 1 - y) * width;
        for (unsigned x = 0; x < width; ++x) {
            u32 c = line[x];
            *pixels++ = 0xff000000 | ((c & 255) << 16) | (c & 0xff00) | ((c >> 16) & 255);
        }
    }
}

u32 Surface::call(Phone& p, std::string_view name, const Args& a) {
    auto f = [&](unsigned index){ return p.floating(a, index); };
    // One display, config, context and window surface per emulated phone.
    if (name == "sglGetDisplay" || name == "sglBindAPI" || name == "sglCreateContext" ||
        name == "sglCreateWindowSurface" || name == "sglMakeCurrent") return 1;
    if (name == "sglGetError") return EGL_SUCCESS;
    if (name == "sglChooseConfig") {
        if (a[2] && a[3]) p.write(a[2], 1u);
        if (a[4]) p.write(a[4], 1u);
        return 1;
    }
    if (name == "sglInitialize") {
        if (a[1]) p.write(a[1], 1u);
        if (a[2]) p.write(a[2], 4u);
        return 1;
    }
    if (name == "sglQuerySurface") {
        if (a[2] != EGL_WIDTH && a[2] != EGL_HEIGHT) return 0;
        p.write(a[3], a[2] == EGL_WIDTH ? width : height);
        return 1;
    }
    if (name.ends_with("_1")) name.remove_suffix(2);
    if (name == "glClearColor") glClearColor(f(0), f(1), f(2), f(3));
    else if (name == "glClear") glClear(a[0]);
    else if (name == "glColor4f") {
        for (unsigned i = 0; i < 4; ++i) {
            float value = f(i);
            if (tint[i] != value) tint_dirty = true;
            tint[i] = value;
        }
    }
    else if (name == "glLineWidth") glLineWidth(f(0));
    else if (name == "glBlendFunc") glBlendFunc(a[0], a[1]);
    else if (name == "glViewport") glViewport(a[0], a[1], a[2], a[3]);
    else if (name == "glMatrixMode") {
        require(a[0] == model_view || a[0] == projection, "Unsupported OSP matrix");
        matrix = a[0];
    } else if (name == "glLoadIdentity") {
        if (matrix == projection) {
            for (int i = 0; i < 3; ++i) { scale[i] = 1; offset[i] = 0; }
            projection_dirty = true;
        }
    } else if (name == "glOrthof") {
        require(matrix == projection, "Unsupported OSP model view");
        for (int i = 0; i < 3; ++i) {
            float lo = f(i * 2), hi = f(i * 2 + 1);
            require(hi != lo, "Invalid OSP projection");
            offset[i] -= scale[i] * (hi + lo) / (hi - lo);
            scale[i] *= (i == 2 ? -2 : 2) / (hi - lo);
        }
        projection_dirty = true;
    } else if (name == "glEnable" || name == "glDisable") {
        bool enabled = name == "glEnable";
        if (a[0] == GL_TEXTURE_2D) {
            if (textured != enabled) texture_dirty = true;
            textured = enabled;
        } else if (enabled) glEnable(a[0]);
        else glDisable(a[0]);
    }
    else if (name == "glGenTextures") {
        require(a[0] && a[0] <= 64, "Bad OSP texture count");
        GLuint ids[64];
        glGenTextures(a[0], ids);
        memcpy(p.memory(a[1], a[0] * 4), ids, a[0] * 4);
    } else if (name == "glBindTexture") glBindTexture(a[0], a[1]);
    else if (name == "glTexParameterf") glTexParameterf(a[0], a[1], f(p.hard_float() ? 0 : 2));
    else if (name == "glTexParameteri") glTexParameteri(a[0], a[1], a[2]);
    else if (name == "glTexImage2D" || name == "glTexSubImage2D") {
        bool sub = name == "glTexSubImage2D";
        u32 w = a[sub ? 4 : 3], h = a[sub ? 5 : 4];
        require(w && h && w <= 2048 && h <= 2048 && a[6] == GL_RGBA && a[7] == GL_UNSIGNED_BYTE,
                "Unsupported OSP texture");
        void* src = a[8] || sub ? p.memory(a[8], w * h * 4) : nullptr;
        if (sub) glTexSubImage2D(a[0], a[1], a[2], a[3], w, h, a[6], a[7], src);
        else glTexImage2D(a[0], a[1], a[2], w, h, a[5], a[6], a[7], src);
    } else if (name == "glEnableClientState" || name == "glDisableClientState") {
        require(a[0] == vertices || a[0] == coords, "Unsupported GLES array");
        bool enabled = name == "glEnableClientState";
        (a[0] == vertices ? position : uv).enabled = enabled;
        if (enabled) glEnableVertexAttribArray(a[0] == vertices ? 0 : 1);
        else glDisableVertexAttribArray(a[0] == vertices ? 0 : 1);
    } else if (name == "glVertexPointer" || name == "glTexCoordPointer") {
        require(a[0] >= 2 && a[0] <= 4 && a[1] == GL_FLOAT && a[2] <= 65536 && !(a[2] & 3) && !(a[3] & 3),
                "Unsupported OSP array layout");
        auto& arr = name == "glVertexPointer" ? position : uv;
        arr = {a[0], a[1], a[2], a[3], arr.enabled};
    } else if (name == "glDrawArrays" || name == "glDrawElements") {
        const u8* indices = nullptr;
        u32 last;
        if (name == "glDrawElements") {
            bool wide = a[2] == GL_UNSIGNED_SHORT;
            require(wide || a[2] == GL_UNSIGNED_BYTE, "Unsupported OSP index type");
            if (!a[1]) return 0;
            require(position.enabled && a[1] <= 65536, "Invalid OSP draw range");
            require(!wide || !(a[3] & 1), "Misaligned OSP indices");
            indices = p.memory(a[3], a[1] * (wide ? 2 : 1));
            last = last_index(indices, a[1], wide);
        } else {
            require(position.enabled && a[1] < 65536 && a[2] && a[2] <= 65536, "Invalid OSP draw range");
            last = a[1] + a[2] - 1;
        }
        auto pointer = [&](Array arr){
            size_t step = arr.stride ? arr.stride : arr.count * 4;
            return p.memory(arr.address, last * step + arr.count * 4);
        };
        if (projection_dirty) {
            glUniform3fv(uniforms.scale, 1, scale);
            glUniform3fv(uniforms.offset, 1, offset);
            projection_dirty = false;
        }
        if (tint_dirty) {
            glUniform4fv(uniforms.tint, 1, tint);
            tint_dirty = false;
        }
        if (texture_dirty) {
            glUniform1i(uniforms.textured, textured);
            texture_dirty = false;
        }
        glVertexAttribPointer(0, position.count, position.type, GL_FALSE, position.stride, pointer(position));
        if (uv.enabled) glVertexAttribPointer(1, uv.count, uv.type, GL_FALSE, uv.stride, pointer(uv));
        if (indices) glDrawElements(a[0], a[1], a[2], indices);
        else glDrawArrays(a[0], a[1], a[2]);
    } else throw std::runtime_error("Unsupported OSP graphics call " + std::string(name));
    if (glGetError()) throw std::runtime_error("OpenGL ES rejected " + std::string(name));
    return 0;
}
} // namespace wave
