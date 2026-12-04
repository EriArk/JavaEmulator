// SPDX-License-Identifier: LGPL-2.1-or-later
// Included by SDL 1.2's dummy video backend inside the ARM Linux guest.
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <unistd.h>
static int channel = -1;
static SDL_Surface *rgb, *panel;
static SDL_Rect viewport;
static Uint8 *packed;
static Uint32 deadline;
static int redraw;
static void phone_close(void) {
    if (channel >= 0) close(channel);
    channel = -1;
    SDL_free(packed); packed = NULL;
    SDL_FreeSurface(rgb); rgb = NULL;
    SDL_FreeSurface(panel); panel = NULL;
    deadline = redraw = 0;
}
static void phone_present(SDL_Surface *screen) {
    if (!screen || !screen->pixels || !redraw || (Sint32)(SDL_GetTicks() - deadline) < 0) return;
    if (channel < 0) {
        const char *path = SDL_getenv("ABYSS_DISPLAY");
        if (!path || (channel = open(path, O_RDWR)) < 0) return;
    }
    if (!rgb || rgb->w != screen->w || rgb->h != screen->h) {
        SDL_FreeSurface(rgb);
        rgb = SDL_CreateRGBSurface(0, screen->w, screen->h, 16, 0xf800, 0x07e0, 0x001f, 0);
        if (!panel) panel = SDL_CreateRGBSurface(0, SDL_atoi(SDL_getenv("ABYSS_WIDTH")),
                SDL_getenv("ABYSS_HEIGHT") ? SDL_atoi(SDL_getenv("ABYSS_HEIGHT")) : 480, 16, 0xf800, 0x07e0, 0x001f, 0);
        if (!rgb || !panel) return;
        SDL_FillRect(panel, NULL, 0);
        viewport.w = panel->w;
        viewport.h = viewport.w * rgb->h / rgb->w;
        if (viewport.h > panel->h) {
            viewport.h = panel->h;
            viewport.w = viewport.h * rgb->w / rgb->h;
        }
        viewport.x = (panel->w - viewport.w) / 2;
        viewport.y = (panel->h - viewport.h) / 2;
    }
    if (!panel || SDL_BlitSurface(screen, NULL, rgb, NULL) < 0 || SDL_SoftStretch(rgb, NULL, panel, &viewport) < 0) return;
    const Uint8 *p = panel->pixels;
    size_t stride = panel->w * 2, remaining = stride * panel->h;
    if (panel->pitch != stride) {
        if (!packed) packed = SDL_malloc(remaining);
        if (!packed) return;
        int y;
        for (y = 0; y < panel->h; ++y) SDL_memcpy(packed + y * stride, p + y * panel->pitch, stride);
        p = packed;
    }
    while (remaining) {
        ssize_t n = write(channel, p, remaining);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return;
        remaining -= n; p += n;
    }
    deadline = SDL_GetTicks() + 30;
    redraw = 0;
}
static void phone_event(Uint32 v) {
    if (v == 0x10000000u) { redraw = 1; return; }
    if (v & 0x80000000u) {
        if (!rgb || !viewport.w || !viewport.h) return;
        int x = ((int)(v & 1023) - viewport.x) * rgb->w / viewport.w;
        int y = ((int)((v >> 10) & 1023) - viewport.y) * rgb->h / viewport.h;
        x = x < 0 ? 0 : x >= rgb->w ? rgb->w-1 : x;
        y = y < 0 ? 0 : y >= rgb->h ? rgb->h-1 : y;
        int down = !!(v & (1u<<24));
        SDL_PrivateMouseMotion(0, 0, x, y);
        SDL_PrivateMouseButton(down ? SDL_PRESSED : SDL_RELEASED, SDL_BUTTON_LEFT, x, y);
    } else if (v & 0x20000000u) {
        SDL_keysym key = {0};
        if ((v & 0xffff) >= SDLK_LAST) return;
        key.sym = (SDLKey)(v & 0xffff);
        key.unicode = key.sym < 128 ? key.sym : 0;
        SDL_PrivateKeyboard(v & (1u<<24) ? SDL_PRESSED : SDL_RELEASED, &key);
    }
}
static void phone_pump(SDL_Surface *screen) {
    phone_present(screen);
    if (channel < 0) return;
    static Uint32 packet;
    static unsigned used;
    struct pollfd fd = {channel, POLLIN, 0};
    while (poll(&fd, 1, 0) == 1 && (fd.revents & POLLIN)) {
        ssize_t n = read(channel, (Uint8 *)&packet + used, sizeof(packet) - used);
        if (n <= 0) break;
        used += n;
        if (used == sizeof(packet)) { phone_event(packet); used = 0; }
    }
}
