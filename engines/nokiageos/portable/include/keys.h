// SPDX-License-Identifier: GPL-3.0-only
// US AT set 1 positions to INT 16h words. The high byte is the logical scan code.
// See https://stanislavs.org/helppc/scan_codes.html for the documented interfaces.
#pragma once
struct GeosKeyWords {
    unsigned normal, shift, control, alt;
};

inline GeosKeyWords GeosBiosKey(unsigned scan) {
    const unsigned high = scan << 8;
    auto row = [=](unsigned start, const char *normal, const char *shifted) -> GeosKeyWords {
        const unsigned key = normal[scan - start];
        const unsigned upper = shifted[scan - start];
        const bool letter = key >= 'a' && key <= 'z';
        unsigned ctrl = letter ? key & 31 : 0;
        if (key == '[' || key == '\\' || key == ']') ctrl = key & 31;
        if (key == '6') ctrl = 30;
        if (key == '-') ctrl = 31;
        return {high | key, high | upper, ctrl || key == '2' ? high | ctrl : 0,
                start == 2 ? (scan + 118) << 8 : high};
    };
    if (scan >= 2 && scan <= 13) return row(2, "1234567890-=", "!@#$%^&*()_+");
    if (scan >= 16 && scan <= 27) return row(16, "qwertyuiop[]", "QWERTYUIOP{}");
    if (scan >= 30 && scan <= 41) return row(30, "asdfghjkl;'`", "ASDFGHJKL:\"~");
    if (scan >= 44 && scan <= 53) return row(44, "zxcvbnm,./", "ZXCVBNM<>?");
    if (scan >= 59 && scan <= 68)
        return {high, high + 25 * 256, high + 35 * 256, high + 45 * 256};
    if (scan == 87 || scan == 88) {
        const unsigned fn = high + 46 * 256;
        return {fn, fn + 512, fn + 1024, fn + 1536};
    }
    if (scan >= 71 && scan <= 83) {
        if (scan == 74 || scan == 78) {
            unsigned key = scan == 74 ? '-' : '+';
            return {high | key, high | key, (scan == 74 ? 142u : 144u) << 8, high};
        }
        unsigned key = "789-456+1230."[scan - 71];
        unsigned ctrl = scan + 64;
        switch (scan) {
        case 71: ctrl = 119; break;
        case 72: ctrl = 141; break;
        case 73: ctrl = 132; break;
        case 75: ctrl = 115; break;
        case 76: ctrl = 143; break;
        case 77: ctrl = 116; break;
        case 79: ctrl = 117; break;
        case 80: ctrl = 145; break;
        case 81: ctrl = 118; break;
        }
        return {high, high | key, ctrl << 8, key == '.' ? 0u : key - '0'};
    }
    switch (scan) {
    case 1: return {high | 27, high | 27, high | 27, high};
    case 14: return {high | 8, high | 8, high | 127, high};
    case 15: return {high | 9, high, 148u << 8, 165u << 8};
    case 28: return {high | 13, high | 13, high | 10, 0};
    case 43: case 86: return row(scan, "\\", "|");
    case 55: return {high | '*', high | '*', 150u << 8, high};
    case 57: return {high | 32, high | 32, high | 32, high | 32};
    default: return {};
    }
}
