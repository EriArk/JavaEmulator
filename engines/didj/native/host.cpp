// SPDX-License-Identifier: GPL-3.0-only
// Private Didj process using the shared AbyssME framebuffer, PCM and input protocol.
#include "host.h"
#include "hle.h"
#include <EGL/egl.h>
#include <GL/gl.h>
#include <gl4esinit.h>
#include <array>
#include <chrono>
#include <poll.h>
#include <thread>
#include <unistd.h>

HostConfig g_host;
static constexpr int width = 320, height = 240;
static EGLDisplay display;
static FILE *channel;
static uint32_t buttons;
static bool paused;
static int speed = 100;
using Clock = std::chrono::steady_clock;
static Clock::time_point audioTime;
extern void didjMix(int16_t *samples, int frames);

static void packet(char type, const void *data, uint32_t length) {
    if (fputc(type, channel) == EOF || fwrite(&length, 4, 1, channel) != 1 ||
        (length && fwrite(data, 1, length, channel) != length) || fflush(channel)) _exit(1);
}

bool host_init() {
    channel = fdopen(dup(STDOUT_FILENO), "wb");
    if (!channel || dup2(STDERR_FILENO, STDOUT_FILENO) < 0) return false;
    setvbuf(stdin, nullptr, _IONBF, 0);
    display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint count;
    EGLConfig config;
    const EGLint attrs[] = {EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_DEPTH_SIZE,16,EGL_STENCIL_SIZE,8,EGL_NONE};
    const EGLint shape[] = {EGL_WIDTH,width,EGL_HEIGHT,height,EGL_NONE};
    const EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE};
    if (!eglInitialize(display,nullptr,nullptr) || !eglChooseConfig(display,attrs,&config,1,&count) || !count) return false;
    auto surface = eglCreatePbufferSurface(display,config,shape);
    auto context = eglCreateContext(display,config,EGL_NO_CONTEXT,version);
    if (!eglMakeCurrent(display,surface,surface,context)) return false;
    setenv("LIBGL_ES","2",1);
    initialize_gl4es();
    if (!eglMakeCurrent(display,surface,surface,context)) { fprintf(stderr,"EGL rebind %x\n",eglGetError()); return false; }
    glViewport(0,0,width,height);
    g_host.scale = 1;
    fprintf(stderr,"Didj graphics: %s\n",glGetString(GL_RENDERER));
    const int32_t size[] = {width,height};
    packet('R',size,sizeof(size));
    audioTime = Clock::now();
    return true;
}
void host_finished() { packet('X',nullptr,0); }
void host_shutdown() { close_gl4es(); eglTerminate(display); }

void host_poll_input(Emu &emu) {
    const uint32_t before = buttons;
    for (;;) {
        pollfd event{STDIN_FILENO,POLLIN,0};
        int available = poll(&event,1,paused ? -1 : 0);
        if (available < 0 && errno == EINTR) continue;
        if (available == 0) break;
        int32_t cmd[3];
        if (available < 0 || !(event.revents & POLLIN) || fread(cmd,sizeof(cmd),1,stdin) != 1 || cmd[0]=='Q') {
            emu.exited = true;
#ifndef ABYSSME_DIDJ_PORTABLE
            uc_emu_stop(emu.uc);
#endif
            return;
        }
        if (cmd[0]=='K' && cmd[1]>=0 && cmd[1]<12) {
            const uint32_t bit = 1u << cmd[1];
            buttons = cmd[2] ? buttons | bit : buttons & ~bit;
            if (buttons != before) { brio_post_button(buttons,buttons ^ before); return; }
        } else if (cmd[0]=='P') {
            paused = cmd[1] != 0;
            if (paused) packet('P',nullptr,0);
            audioTime = Clock::now();
        } else if (cmd[0]=='V') speed = std::clamp(cmd[1],10,800);
    }
    auto now = Clock::now();
    int frames = std::min<int64_t>(4096,std::chrono::duration_cast<std::chrono::microseconds>(now-audioTime).count()*44100/1000000);
    if (frames >= 256) {
        std::array<int16_t,8192> samples{};
        didjMix(samples.data(),frames);
        packet('A',samples.data(),frames*4);
        audioTime = now;
    }
}
void host_keepalive(Emu &emu) { host_poll_input(emu); }
void host_idle(Emu &emu) {
    if (!display_has_layers() || hostMillis()-g_host.lastPresentMs < 30) return;
    glClearColor(0,0,0,1); glClear(GL_COLOR_BUFFER_BIT); host_frame(emu);
}
void host_frame(Emu &emu) {
    static Clock::time_point next;
    auto now = Clock::now();
    if (next > now) std::this_thread::sleep_until(next);
    next = Clock::now() + std::chrono::microseconds(int(100000000 / (speed * g_host.fps)));
    g_host.frame++;
    g_host.lastPresentMs = hostMillis();
    video_pump(emu);
    display_composite();
    static std::array<uint32_t,width*height> rgba, out;
    glReadPixels(0,0,width,height,GL_RGBA,GL_UNSIGNED_BYTE,rgba.data());
    for (int y=0;y<height;++y) for(int x=0;x<width;++x) {
        uint32_t p=rgba[(height-1-y)*width+x];
        out[y*width+x]=0xff000000u | ((p&255)<<16) | (p&0xff00) | ((p>>16)&255);
    }
    packet('F',out.data(),out.size()*4);
    host_poll_input(emu);
    brio_pump_events(emu); audio_pump(emu); threads_yield(emu,8);
}
