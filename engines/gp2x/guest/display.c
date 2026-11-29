// SPDX-License-Identifier: GPL-3.0-only
// GP2X peripheral companion inside the guest. Android exchanges frames, PCM and buttons over virtio.
#define _FILE_OFFSET_BITS 64
#define _POSIX_C_SOURCE 200809L
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <sys/ioctl.h>
#include <poll.h>
#include <linux/fb.h>
#include <linux/uinput.h>
#include <time.h>
#include <unistd.h>

enum { VRAM_BASE = 0x02000000, VRAM_SIZE = 32 << 20, WIDTH = 320, HEIGHT = 240 };
#define IO_BASE 0xc0000000ULL
#define BLITTER_BASE 0xe0020000ULL

static uint64_t micros(void) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (uint64_t)now.tv_sec * 1000000 + now.tv_nsec / 1000;
}

static uint8_t *video_row(uint8_t *vram, uint64_t addr, size_t bytes) {
    if (addr < VRAM_BASE || bytes > VRAM_SIZE || addr - VRAM_BASE > VRAM_SIZE - bytes) return NULL;
    return vram + addr - VRAM_BASE;
}

static void blit(uint8_t *vram, volatile uint32_t *regs) {
    unsigned size = regs[11], width = size & 0x7ff, height = (size >> 16) & 0x7ff;
    unsigned pixel_size = (regs[0] & 0x20) ? 2 : 1;
    uint32_t dest = (regs[1] & ~3u) + ((regs[0] & 31) >> 3);
    uint32_t source = (regs[4] & ~3u) + ((regs[3] & 31) >> 3);
    unsigned source_stride = regs[5], dest_stride = regs[2];
    unsigned src_enabled = regs[3] & 0x80;
    uint32_t control = regs[12], fill = regs[10];
    for (unsigned y = 0; y < height; y++) {
        size_t bytes = width * pixel_size;
        uint8_t *dst = video_row(vram, dest + (uint64_t)y * dest_stride, bytes);
        if (!dst) break;
        if (src_enabled) {
            uint8_t *src = video_row(vram, source + (uint64_t)y * source_stride, bytes);
            if (!src) break;
            if (!(control & 0x800)) {
                memmove(dst, src, bytes);
                continue;
            }
            for (unsigned x = 0; x < bytes; x += pixel_size) {
                uint16_t pixel = 0;
                memcpy(&pixel, src + x, pixel_size);
                if (pixel != (control >> 16)) memcpy(dst + x, &pixel, pixel_size);
            }
        } else {
            for (unsigned x = 0; x < bytes; x += pixel_size) memcpy(dst + x, &fill, pixel_size);
        }
    }
    __atomic_store_n(&regs[13], 0, __ATOMIC_RELEASE);
}


static int write_all(int fd, const void *data, size_t length) {
    const uint8_t *p = data;
    while (length) {
        ssize_t n = write(fd, p, length);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return -1;
        p += n;
        length -= n;
    }
    return 0;
}

static int send_frame(int fd, uint8_t *vram, volatile uint16_t *io) {
    static uint8_t frame[WIDTH * HEIGHT * 2], last[sizeof frame];
    uint32_t base = io[0x2912/2] | ((uint32_t)io[0x2914/2] << 16);
    unsigned stride = io[0x290c/2];
    if (((io[0x28da/2] >> 9) & 3) != 2 || stride < WIDTH * 2) return 0;
    for (unsigned y = 0; y < HEIGHT; y++) {
        uint8_t *row = video_row(vram, base + (uint64_t)y * stride, WIDTH * 2);
        if (!row) return 0;
        memcpy(frame + WIDTH * 2 * y, row, WIDTH * 2);
    }
    if (memcmp(frame, last, sizeof frame) == 0) return 0;
    memcpy(last, frame, sizeof last);
    return write_all(fd, frame, sizeof frame);
}

// fbdev also exposes the page selected by FBIOPAN_DISPLAY to double-buffered games.
static int send_wiz_frame(int screen, int fb, uint8_t *memory, size_t length) {
    static uint16_t frame[WIDTH * HEIGHT], last[WIDTH * HEIGHT];
    struct fb_var_screeninfo mode;
    struct fb_fix_screeninfo fixed;
    if (ioctl(fb, FBIOGET_VSCREENINFO, &mode) || ioctl(fb, FBIOGET_FSCREENINFO, &fixed)) return -1;
    unsigned bytes = (mode.bits_per_pixel + 7) / 8;
    if (mode.xres != WIDTH || mode.yres != HEIGHT || bytes < 2 || bytes > 4) return 0;
    uint64_t start = (uint64_t)mode.yoffset * fixed.line_length + (uint64_t)mode.xoffset * bytes;
    if (start + (HEIGHT-1) * (uint64_t)fixed.line_length + WIDTH * bytes > length) return 0;
    if (!mode.red.length || !mode.green.length || !mode.blue.length ||
        mode.red.length > 8 || mode.green.length > 8 || mode.blue.length > 8) return 0;
    for (unsigned y = 0; y < HEIGHT; y++) {
        uint8_t *row = memory + start + y * fixed.line_length;
        if (bytes == 2 && mode.red.offset == 11 && mode.green.length == 6 &&
            mode.green.offset == 5 && mode.blue.offset == 0) {
            memcpy(frame + y * WIDTH, row, WIDTH * 2);
            continue;
        }
        for (unsigned x = 0; x < WIDTH; x++) {
            uint32_t pixel = 0;
            memcpy(&pixel, row + x * bytes, bytes);
            unsigned r = ((pixel >> mode.red.offset) << (8-mode.red.length)) & 255;
            unsigned g = ((pixel >> mode.green.offset) << (8-mode.green.length)) & 255;
            unsigned b = ((pixel >> mode.blue.offset) << (8-mode.blue.length)) & 255;
            frame[y*WIDTH+x] = ((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3);
        }
    }
    if (!memcmp(frame, last, sizeof frame)) return 0;
    memcpy(last, frame, sizeof frame);
    return write_all(screen, frame, sizeof frame);
}

static int open_wiz_touch(void) {
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) return -1;
    struct uinput_user_dev pad = {0};
    strcpy(pad.name, "AbyssME Wiz touchscreen");
    pad.id.bustype = BUS_VIRTUAL;
    pad.absmax[ABS_X] = WIDTH-1;
    pad.absmax[ABS_Y] = HEIGHT-1;
    pad.absmax[ABS_PRESSURE] = 1;
    if (ioctl(fd, UI_SET_EVBIT, EV_ABS) || ioctl(fd, UI_SET_EVBIT, EV_KEY) ||
        ioctl(fd, UI_SET_KEYBIT, BTN_TOUCH) || ioctl(fd, UI_SET_ABSBIT, ABS_X) ||
        ioctl(fd, UI_SET_ABSBIT, ABS_Y) || ioctl(fd, UI_SET_ABSBIT, ABS_PRESSURE) ||
        write(fd, &pad, sizeof pad) != sizeof pad || ioctl(fd, UI_DEV_CREATE)) {
        close(fd); return -1;
    }
    return fd;
}

static void wiz_pen(int fd, uint32_t message) {
    if (fd < 0) return;
    int down = !!(message & (1u << 24));
    struct input_event batch[] = {
        {.type=EV_ABS, .code=ABS_X, .value=message & 511},
        {.type=EV_ABS, .code=ABS_Y, .value=(message >> 9) & 255},
        {.type=EV_ABS, .code=ABS_PRESSURE, .value=down},
        {.type=EV_KEY, .code=BTN_TOUCH, .value=down},
        {.type=EV_SYN, .code=SYN_REPORT}
    };
    if (write(fd, batch, sizeof batch) != sizeof batch) perror("Wiz touchscreen");
}

// The Caanoo kernel publishes its stick and buttons through the Linux joystick ABI.
static int open_caanoo_pad(void) {
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) return -1;
    struct uinput_user_dev pad = {0};
    strcpy(pad.name, "Caanoo Joystick");
    pad.id.bustype = BUS_VIRTUAL;
    pad.absmin[ABS_X] = pad.absmin[ABS_Y] = -32767;
    pad.absmax[ABS_X] = pad.absmax[ABS_Y] = 32767;
    if (ioctl(fd, UI_SET_EVBIT, EV_ABS) || ioctl(fd, UI_SET_EVBIT, EV_KEY) ||
        ioctl(fd, UI_SET_ABSBIT, ABS_X) || ioctl(fd, UI_SET_ABSBIT, ABS_Y)) goto fail;
    for (unsigned i = 0; i <= 10; i++)
        if (ioctl(fd, UI_SET_KEYBIT, BTN_JOYSTICK + i)) goto fail;
    if (write(fd, &pad, sizeof pad) == sizeof pad && !ioctl(fd, UI_DEV_CREATE)) return fd;
fail:
    close(fd);
    return -1;
}

static void pad_axes(int fd, int x, int y) {
    struct input_event batch[] = {
        {.type=EV_ABS, .code=ABS_X, .value=x},
        {.type=EV_ABS, .code=ABS_Y, .value=y},
        {.type=EV_SYN, .code=SYN_REPORT}
    };
    if (write(fd, batch, sizeof batch) != sizeof batch) perror("Caanoo axes");
}

static void pad_buttons(int fd, uint32_t old, uint32_t mask) {
    // A, X, B, Y, L, R, Home, Hold, I, II, stick click.
    const unsigned bits[] = {12,14,13,15,10,11,16,17,8,9,18};
    struct input_event events[12] = {0};
    size_t n = 0;
    for (unsigned i = 0; i < 11; i++) {
        unsigned bit = 1u << bits[i];
        if ((mask ^ old) & bit)
            events[n++] = (struct input_event){.type=EV_KEY, .code=BTN_JOYSTICK+i, .value=!!(mask & bit)};
    }
    if (n) {
        events[n++] = (struct input_event){.type=EV_SYN, .code=SYN_REPORT};
        if (write(fd, events, n*sizeof(*events)) != (ssize_t)(n*sizeof(*events))) perror("Caanoo buttons");
    }
}
static void read_keys(int screen, int device, int touch, int pad, volatile uint16_t *io, uint64_t now) {
    static uint32_t message, requested, applied;
    static uint64_t earliest_release[19];
    static unsigned received;
    static int stick_x, stick_y;
    int axes_changed = 0;
    struct pollfd p = {.fd = screen, .events = POLLIN};
    while (poll(&p, 1, 0) > 0 && (p.revents & POLLIN)) {
        ssize_t n = read(screen, (char *)&message + received, sizeof message - received);
        if (n <= 0) break;
        received += n;
        if (received != sizeof message) continue;
        received = 0;
        if (message & 0x80000000u) { wiz_pen(touch, message); continue; }
        if (pad >= 0 && (message & 0x40000000u)) {
            stick_x = ((int)(message & 0x7fffu) - 16384) * 2;
            stick_y = ((int)((message >> 15) & 0x7fffu) - 16384) * 2;
            axes_changed = 1;
            continue;
        }
        // Android can deliver a whole tap between two reads of the guest GPIO.
        for (unsigned i = 0; i < 19; i++)
            if ((message & ~requested) & (1u << i)) earliest_release[i] = now + 45000;
        requested = message;
    }
    uint32_t mask = requested;
    for (unsigned i = 0; i < 19; i++)
        if (now < earliest_release[i]) mask |= 1u << i;
    if (pad >= 0 && (axes_changed || ((mask ^ applied) & 0x55))) {
        int dx = !!(mask & 64) - !!(mask & 4), dy = !!(mask & 16) - !!(mask & 1);
        pad_axes(pad, dx ? dx * 32767 : stick_x, dy ? dy * 32767 : stick_y);
    }
    if (mask == applied) return;
    if (pad >= 0) pad_buttons(pad, applied, mask);
    if (write(device, &mask, sizeof mask) != sizeof mask) return;
    applied = mask;
    io[0x1198/2] = 0x100 | ((~mask) & 255);
    io[0x1184/2] = (~mask) | 255;
    io[0x1186/2] = 0x373b | ((~mask >> 9) & 0x80) |
                   ((~mask >> 11) & 0x40) | ((~mask >> 7) & 0x800);
}

static int send_audio(int fd, int device, uint64_t now, uint64_t *next) {
    uint32_t header[4];
    uint8_t pcm[4096];
    if (now < *next) return 0;
    if (ioctl(device, 0x4701, &header[1]) < 0) return -1;
    ssize_t n = read(device, pcm, sizeof pcm);
    if (n <= 0) { *next = now + 2000; return 0; }
    header[0] = n;
    unsigned bytes_per_second = header[1] * header[2] * (header[3] == 8 ? 1 : 2);
    if (!bytes_per_second) return -1;
    *next = now + (uint64_t)n * 1000000 / bytes_per_second;
    return write_all(fd, header, sizeof header) || write_all(fd, pcm, n) ? -1 : 0;
}

int main(int argc, char **argv) {
    if (argc != 3) return 2;
    int caanoo = access("/caanoo", F_OK) == 0;
    int wiz = caanoo || access("/wiz", F_OK) == 0;
    int pad = caanoo ? open_caanoo_pad() : -1;
    if (caanoo && pad < 0) { perror("Caanoo joystick"); return 1; }
    int touch = wiz ? open_wiz_touch() : -1;
    if (wiz && touch < 0) { perror("Wiz touchscreen setup"); return 1; }
    int fb = -1;
    uint8_t *fb_memory = NULL;
    struct fb_fix_screeninfo fixed = {0};
    if (wiz) {
        fb = open("/dev/fb0", O_RDWR);
        if (fb < 0 || ioctl(fb, FBIOGET_FSCREENINFO, &fixed) < 0) { perror("Wiz fbdev"); return 1; }
        fb_memory = mmap(NULL, fixed.smem_len, PROT_READ, MAP_SHARED, fb, 0);
        if (fb_memory == MAP_FAILED) { perror("Wiz framebuffer"); return 1; }
    }
    int fd = open("/dev/mem", O_RDWR | O_CREAT | O_EXCL, 0666);
    if (fd < 0 || ftruncate(fd, BLITTER_BASE + 4096) < 0) { perror("GP2X memory"); return 1; }
    uint8_t *vram = mmap(NULL, VRAM_SIZE, PROT_READ|PROT_WRITE, MAP_SHARED, fd, VRAM_BASE);
    volatile uint16_t *io = mmap(NULL, 65536, PROT_READ|PROT_WRITE, MAP_SHARED, fd, IO_BASE);
    volatile uint32_t *blitter = mmap(NULL, 4096, PROT_READ|PROT_WRITE, MAP_SHARED, fd, BLITTER_BASE);
    if (vram == MAP_FAILED || io == MAP_FAILED || blitter == MAP_FAILED) { perror("GP2X mappings"); return 1; }
    int screen = open(argv[1], O_RDWR), audio = open(argv[2], O_WRONLY), device = open("/dev/abyss-io", O_RDWR);
    if (screen < 0 || audio < 0 || device < 0) { perror("GP2X transport"); return 1; }
    io[0x2816/2] = WIDTH - 1;
    io[0x2818/2] = HEIGHT - 1;
    io[0x1198/2] = io[0x1184/2] = io[0x1186/2] = 0xffff;
    uint64_t start = micros(), next_frame = 0, next_audio = 0, next_keys = 0;
    struct timespec pause = {.tv_nsec = 90000};
    for (;;) {
        uint64_t now = micros(), elapsed = now - start;
        if (wiz) {
            ((volatile uint32_t *)io)[0x1980/4] = (uint32_t)elapsed;
            if (elapsed % 16667 < 1500) io[0x308c/2] |= 1u << 10;
            else io[0x308c/2] &= ~(1u << 10);
        }
        ((volatile uint32_t *)io)[0xa00/4] = (uint32_t)(elapsed * 73728 / 10000);
        io[0x1182/2] = elapsed % 16667 < 1500 ? 16 : 0;
        if (__atomic_load_n(&blitter[13], __ATOMIC_ACQUIRE) & 1) blit(vram, blitter);
        if (now >= next_keys) { read_keys(screen, device, touch, pad, io, now); next_keys = now + 2500; }
        if (now >= next_frame) {
            int rc = wiz ? send_wiz_frame(screen, fb, fb_memory, fixed.smem_len) : send_frame(screen, vram, io);
            if (rc < 0) break;
            next_frame = now + 16667;
        }
        if (send_audio(audio, device, now, &next_audio) < 0) break;
        nanosleep(&pause, NULL);
    }
    return 0;
}
