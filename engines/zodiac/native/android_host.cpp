// SPDX-License-Identifier: GPL-3.0-only
#include "android_host.h"

#include <poll.h>
#include <unistd.h>

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <vector>

#include "host.h"
#include "palmos.h"

namespace {
HostInput input;
bool paused;
uint32_t keys;
int16_t analogX, analogY;
void send(char type, const void* data, uint32_t size) {
    if (fputc(type, stdout) == EOF || fwrite(&size, 4, 1, stdout) != 1 ||
        (size && fwrite(data, 1, size, stdout) != size) || fflush(stdout))
        _exit(0);
}
}  // namespace

void android_input(HostInput& out) {
    pollfd fd{STDIN_FILENO, POLLIN, 0};
    while (poll(&fd, 1, paused ? -1 : 0) > 0) {
        if (!(fd.revents & POLLIN)) _exit(0);
        int32_t cmd[3];
        if (read(STDIN_FILENO, cmd, sizeof(cmd)) != sizeof(cmd)) _exit(0);
        switch (cmd[0]) {
            case 'K':
                if (cmd[2])
                    keys |= cmd[1];
                else
                    keys &= ~cmd[1];
                break;
            case 'J':
                analogX = cmd[1];
                analogY = cmd[2];
                break;
            case 'T':
                input.pen_down = cmd[1] >= 0;
                if (input.pen_down) {
                    input.pen_x = cmd[1];
                    input.pen_y = cmd[2];
                }
                break;
            case 'P':
                paused = cmd[1];
                if (paused) {
                    keys = 0;
                    analogX = analogY = 0;
                    input.pen_down = false;
                    dm::save_all();
                    send('P', nullptr, 0);
                }
                break;
            case 'S':
                dm::save_all();
                send('s', nullptr, 0);
                break;
        }
    }
    input.keys = keys;
    input.joy_x = analogX ? analogX : (keys & 0x40000) ? -32767 : (keys & 0x80000) ? 32767 : 0;
    input.joy_y = analogY ? analogY : (keys & 0x10000) ? -32767 : (keys & 0x20000) ? 32767 : 0;
    out = input;
}

void android_frame(const uint8_t* pixels, int width, int height) {
    if (!pixels) return;
    static int previousWidth;
    static std::vector<uint32_t> frame;
    static std::vector<uint8_t> previous;
    if (width != previousWidth) {
        int size[] = {width, height};
        send('R', size, sizeof(size));
        previousWidth = width;
        frame.resize(width * height);
        previous.clear();
    }
    size_t bytes = frame.size() * 2;
    if (previous.size() == bytes && !memcmp(previous.data(), pixels, bytes)) return;
    previous.assign(pixels, pixels + bytes);
    for (size_t i = 0; i < frame.size(); ++i) {
        uint16_t p;
        memcpy(&p, pixels + 2 * i, 2);
        uint32_t r = p >> 11, g = (p >> 5) & 63, b = p & 31;
        frame[i] = 0xff000000 | ((r << 3 | r >> 2) << 16) | ((g << 2 | g >> 4) << 8) | (b << 3 | b >> 2);
    }
    send('F', frame.data(), frame.size() * 4);
}
void android_pcm(const int16_t* pcm, size_t samples) { send('A', pcm, samples * 2); }

void android_failed(const char* message) {
    send('E', message, strlen(message));
    _exit(1);
}
void android_exit(bool failed) {
    if (failed) android_failed("The Zodiac application stopped responding.");
    send('X', nullptr, 0);
}
