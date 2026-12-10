// SPDX-License-Identifier: GPL-3.0-only
// Send the guest X server's RGB565 framebuffer and inject input on its local display.
#define _DEFAULT_SOURCE
#include <X11/Xlib.h>
#include <X11/XWDFile.h>
#include <X11/extensions/XTest.h>
#include <X11/keysym.h>
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

enum { WIDTH = 800, HEIGHT = 480 };
static uint16_t frame[WIDTH * HEIGHT], previous[WIDTH * HEIGHT];

static int send_all(int fd, const void *data, size_t size) {
    const uint8_t *p = data;
    while (size) {
        ssize_t n = write(fd, p, size);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return -1;
        p += n;
        size -= (size_t)n;
    }
    return 0;
}

static int audio(const char *port) {
    int out = open(port, O_WRONLY);
    int in = open("/tmp/qt-audio", O_RDONLY);
    if (in < 0 || out < 0) return 1;
    uint8_t pcm[2048];
    for (;;) {
        ssize_t n = read(in, pcm, sizeof pcm);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) break;
        uint32_t header[] = {(uint32_t)n, 22050, 2, 16};
        if (send_all(out, header, sizeof header) || send_all(out, pcm, (size_t)n)) return 1;
    }
    return 0;
}

static void input(Display *d, uint32_t event, int rotated, int *pressed) {
    if (event & 0x80000000u) {
        int x = event & 1023, y = (event >> 10) & 1023;
        if (x >= WIDTH || y >= HEIGHT) return;
        XTestFakeMotionEvent(d, -1, rotated ? HEIGHT-1-y : x, rotated ? x : y, CurrentTime);
        int down = (event >> 24) & 1;
        if (down != *pressed) XTestFakeButtonEvent(d, 1, down, CurrentTime);
        *pressed = down;
    } else if (event & 0x20000000u) {
        unsigned sym = event & 0xffff;
        static const KeySym arrows[] = {XK_Up, XK_Down, XK_Right, XK_Left};
        KeySym key = sym >= 273 && sym <= 276 ? arrows[sym-273] :
                     sym == 13 ? XK_Return : sym == 27 ? XK_Escape :
                     sym == 8 ? XK_BackSpace : sym;
        KeyCode code = XKeysymToKeycode(d, key);
        if (code) XTestFakeKeyEvent(d, code, (event >> 24) & 1, CurrentTime);
    }
    XFlush(d);
}

int main(int argc, char **argv) {
    if (argc == 3 && !strcmp(argv[1], "audio")) return audio(argv[2]);
    if (argc != 3) return 1;
    int rotated = !strcmp(argv[2], "portrait-rotated");
    int width = rotated ? HEIGHT : WIDTH, height = rotated ? WIDTH : HEIGHT;
    Display *d = XOpenDisplay(NULL);
    if (!d) return 1;
    Window root = DefaultRootWindow(d);
    XSelectInput(d, root, SubstructureNotifyMask);
    XSync(d, False);
    int fd = open("/tmp/fb/Xvfb_screen0", O_RDONLY);
    struct stat st;
    XWDFileHeader h;
    if (fd < 0 || fstat(fd, &st) || read(fd, &h, sizeof h) != sizeof h) return 1;
    size_t offset = ntohl(h.header_size) + (size_t)ntohl(h.ncolors) * sizeof(XWDColor);
    if (ntohl(h.file_version) != XWD_FILE_VERSION || ntohl(h.pixmap_width) != (unsigned)width ||
        ntohl(h.pixmap_height) != (unsigned)height || ntohl(h.bits_per_pixel) != 16 ||
        ntohl(h.byte_order) != LSBFirst || ntohl(h.red_mask) != 0xf800 ||
        ntohl(h.green_mask) != 0x7e0 || ntohl(h.blue_mask) != 31 ||
        ntohl(h.bytes_per_line) != (unsigned)width * 2 ||
        offset + sizeof frame > (size_t)st.st_size) return 1;
    const uint8_t *map = mmap(NULL, st.st_size, PROT_READ, MAP_SHARED, fd, 0);
    if (map == MAP_FAILED) return 1;
    const uint16_t *pixels = (const uint16_t *)(map + offset);
    int screen = open(argv[1], O_RDWR);
    if (screen < 0) return 1;
    int ready = creat("/tmp/qt-panel-ready", 0600);
    if (ready < 0) return 1;
    close(ready);
    int pressed = 0, first = 1;
    uint32_t word = 0;
    size_t received = 0;
    for (;;) {
        while (XPending(d)) {
            XEvent e;
            XNextEvent(d, &e);
            if (e.type == MapNotify && !e.xmap.override_redirect) {
                Window transient;
                if (!XGetTransientForHint(d, e.xmap.window, &transient)) {
                    XMoveResizeWindow(d, e.xmap.window, 0, 0, width, height);
                    XSetInputFocus(d, e.xmap.window, RevertToParent, CurrentTime);
                    XFlush(d);
                }
            }
        }
        struct pollfd p = { .fd = screen, .events = POLLIN };
        while (poll(&p, 1, 0) > 0 && (p.revents & POLLIN)) {
            ssize_t n = read(screen, (uint8_t *)&word + received, sizeof word - received);
            if (n <= 0) return 1;
            received += (size_t)n;
            if (received == sizeof word) { input(d, word, rotated, &pressed); received = 0; }
        }
        if (first || memcmp(previous, pixels, sizeof previous)) {
            memcpy(previous, pixels, sizeof previous);
            if (rotated) {
                for (int y = 0; y < height; ++y)
                    for (int x = 0; x < width; ++x) frame[(width-1-x)*WIDTH+y] = previous[y*width+x];
            }
            if (send_all(screen, rotated ? frame : previous, sizeof frame)) return 1;
            first = 0;
        }
        usleep(33000);
    }
}
