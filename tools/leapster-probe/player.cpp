// SPDX-License-Identifier: GPL-3.0-only
// Read-only, bounded host probe. No saves, captures or automatic file search.
#include "leapster/leapster.h"
#include <algorithm>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <zlib.h>

using namespace pocket;
namespace {
int number(const char *arg, unsigned limit) {
    char *end;
    errno = 0;
    auto n = std::strtoul(arg, &end, 0);
    return errno || !*arg || *end || n > limit ? -1 : int(n);
}
int usage() {
    std::fputs("Usage: check.sh original|second|cip3|connected SYSTEM GAME|- [frames [buttons [x y]]]\n"
               "Use authorized raw files only. Frames 1..120, buttons 0..0x3fff, x and y 0..159.\n", stderr);
    return 2;
}
}

int main(int argc, char **argv) {
    if (argc < 4 || argc > 8 || argc == 7) return usage();
    LeapsterModel model;
    if (!std::strcmp(argv[1], "original")) model = LeapsterModel::Original;
    else if (!std::strcmp(argv[1], "second")) model = LeapsterModel::Second;
    else if (!std::strcmp(argv[1], "cip3")) model = LeapsterModel::Cip3;
    else if (!std::strcmp(argv[1], "connected")) model = LeapsterModel::Connected;
    else return usage();
    int frames = argc >= 5 ? number(argv[4], 120) : 1;
    int buttons = argc >= 6 ? number(argv[5], 0x3fff) : 0;
    int x = argc == 8 ? number(argv[6], 159) : 0;
    int y = argc == 8 ? number(argv[7], 159) : 0;
    if (frames < 1 || buttons < 0 || x < 0 || y < 0) return usage();
    LeapsterMedia id{};
    Board b = leapster(argv[2], std::strcmp(argv[3], "-") ? argv[3] : "", model, nullptr, nullptr, id);
    if (!b.frame) {
        std::fputs("Check the model, input format, file permissions and sizes.\n", stderr);
        return 2;
    }
    uint32_t pixels[160 * 160]{};
    int16_t audio[samples * 2]{};
    int peak = 0;
    leapster_pen(argc == 8 ? y * 256 + x : -1);
    for (int i = 0; i < frames; ++i) {
        b.frame(buttons, pixels, audio);
        for (int v : audio) peak = std::max(peak, std::abs(v));
        if (leapster_status().fault != LeapsterFault::None) break;
    }
    auto s = leapster_status();
    std::printf("model=%u firmware=%08x cart=%08x bytes=%u frames=%llu instructions=%llu "
                "pc=%08x opcode=%08x IRQ=%u sleep=%u fault=%u video=%08lx peak=%d\n",
                unsigned(id.model), id.firmware, id.cartCRC, id.cartBytes, (unsigned long long)s.frames,
                (unsigned long long)s.instructions, s.pc, s.opcode, s.interrupts, unsigned(s.sleeping),
                unsigned(s.fault), crc32(0, reinterpret_cast<const Bytef *>(pixels), sizeof(pixels)), peak);
    leapster_close();
    return s.fault == LeapsterFault::None ? 0 : 1;
}
