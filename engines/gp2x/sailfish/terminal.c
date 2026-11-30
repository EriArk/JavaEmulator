// SPDX-License-Identifier: GPL-3.0-only
// Transport the guest kernel's virtual console over the existing virtio display port.
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

enum { columns = 80, rows = 30, screen_size = 4 + columns * rows * 2 };
static int shift, ctrl, alt;

static void key(int tty, uint32_t event) {
    int symbol = event & 65535;
    int down = !!(event & (1u << 24));
    if (symbol == 304) { shift = down; return; }
    if (symbol == 306) { ctrl = down; return; }
    if (symbol == 308) { alt = down; return; }
    if (!down) return;
    const char *text;
    char ascii[2] = {0};
    switch (symbol) {
        case 273: text = "\033[A"; break;
        case 274: text = "\033[B"; break;
        case 275: text = "\033[C"; break;
        case 276: text = "\033[D"; break;
        case 271: text = "\r"; break;
        default:
            if (symbol < 1 || symbol > 127) return;
            if (shift && symbol >= 'a' && symbol <= 'z') symbol -= 32;
            ascii[0] = ctrl ? (symbol & 31) : symbol;
            text = ascii;
    }
    if (alt) ioctl(tty, TIOCSTI, "\033");
    while (*text) ioctl(tty, TIOCSTI, text++);
}

int main(int argc, char **argv) {
    if (argc != 2) return 1;
    int tty = open("/dev/tty1", O_RDWR | O_NOCTTY);
    int vcs = open("/dev/vcsa1", O_RDONLY);
    int channel = open(argv[1], O_RDWR);
    if (tty < 0 || vcs < 0 || channel < 0) { perror("guest console"); return 1; }
    uint8_t screen[screen_size], previous[screen_size];
    uint32_t event;
    size_t used = 0;
    int refresh = 1;
    struct pollfd fd = {channel, POLLIN, 0};
    for (;;) {
        if (pread(vcs, screen, sizeof(screen), 0) == sizeof(screen) &&
                (refresh || memcmp(screen, previous, sizeof(screen)))) {
            size_t sent = 0;
            while (sent != sizeof(screen)) {
                ssize_t n = write(channel, screen + sent, sizeof(screen) - sent);
                if (n < 0 && errno == EINTR) continue;
                if (n <= 0) return 1;
                sent += n;
            }
            memcpy(previous, screen, sizeof(screen));
            refresh = 0;
        }
        if (poll(&fd, 1, 35) <= 0 || !(fd.revents & POLLIN)) continue;
        ssize_t count = read(channel, (uint8_t *)&event + used, sizeof(event) - used);
        if (count <= 0) return 1;
        used += count;
        if (used < sizeof(event)) continue;
        used = 0;
        if (event == 0x10000000u) refresh = 1;
        if ((event >> 28) == 2) key(tty, event);
    }
}
