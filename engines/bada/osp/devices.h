// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "phone.h"
#include <EGL/egl.h>

namespace wave {
class Surface {
public:
    Surface();
    ~Surface();
    u32 call(Phone& phone, std::string_view name, const Args& a);
    void capture(u32* pixels);
private:
    EGLDisplay display = EGL_NO_DISPLAY;
    EGLSurface surface = EGL_NO_SURFACE;
    EGLContext context = EGL_NO_CONTEXT;
    struct Array { u32 count, type, stride, address; bool enabled; };
    Array position{}, uv{};
    std::vector<u32> rgba;
    u32 program = 0, matrix = 0x1700;
    struct { int scale, offset, tint, textured; } uniforms{};
    bool projection_dirty = true, tint_dirty = true, texture_dirty = true;
    bool textured = false;
    float tint[4] = {1, 1, 1, 1};
    float scale[3] = {1, 1, 1}, offset[3] = {};
    void shutdown();
};

class Drive {
public:
    Drive(const std::string& resources, const std::string& saves);
    ~Drive();
    u32 open(std::string_view path, std::string_view mode);
    int close(u32 handle);
    int modify(std::string_view op, std::string_view from, std::string_view to = {});
    FILE* get(u32 handle);
private:
    int res, home;
    std::array<FILE*, 32> handles{};
};
} // namespace wave
