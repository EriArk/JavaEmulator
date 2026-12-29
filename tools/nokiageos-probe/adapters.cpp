// SPDX-License-Identifier: GPL-3.0-only
// Exercise replacement code using the register and flag types from the selected sources.
#include "dosbox.h"
#include "cpu/lazyflags.h"
#include "support.h"
#include "keys.h"
#include "adjust.h"
#include "colours.h"
#include <cassert>
#include <cstdio>
#include <cstring>

#define CURSORX 16
#define CURSORY 16
#include "pointer.h"

CPU_Regs cpu_regs{};
LazyFlags lflags{};
Bit16u parity_lookup[256]{};
extern Bit8u int10_font_08[], int10_font_14[], int10_font_16[];
void GeosBuildFonts();
char DOS_ToUpper(char);

#define READ_REGISTER(value) (value)
#define WRITE_REGISTER(dst,value) ((dst) = (value))

static void instructions() {
    parity_lookup[0] = FLAG_PF;
    reg_ax = 0x0203;
    reg_flags = FLAG_IF | FLAG_CF;
    AAD(10);
    assert(reg_ax == 23 && reg_flags == FLAG_IF);
    reg_ax = 0x1000;
    AAD(16);
    assert(reg_ax == 0 && reg_flags == (FLAG_IF | FLAG_ZF | FLAG_PF));

    Bit16u w = 0x8001;
    unsigned count = 1;
    DSHLW(w, 0x0001, count++, READ_REGISTER, WRITE_REGISTER);
    assert(count == 2 && w == 2 && lflags.type == t_DSHLw);
    assert((lf_var1d >> 31) == 1 && ((lf_var1w ^ lf_resw) & 0x8000));
    DSHRW(w, 0x0001, 1, READ_REGISTER, WRITE_REGISTER);
    assert(w == 0x8001 && (lf_var1d & 1) == 0 && lflags.type == t_DSHRw);
    DSHLW(w, 0x4567, 16, READ_REGISTER, WRITE_REGISTER);
    assert(w == 0x4567 && lf_var2b == 16);
    Bit32u d = 0x12345678;
    DSHRD(d, 0xabcdef01, 32, READ_REGISTER, WRITE_REGISTER);
    assert(d == 0x12345678 && lflags.type == t_DSHLw && lf_var2b == 16);
    DSHLD(d, 0x89abcdef, 4, READ_REGISTER, WRITE_REGISTER);
    assert(d == 0x23456788 && lf_var1d == 0x12345678 && lflags.type == t_DSHLd);
    DSHRD(d, 0x89abcdef, 4, READ_REGISTER, WRITE_REGISTER);
    assert(d == 0xf2345678 && lf_var1d == 0x23456788 && lflags.type == t_DSHRd);
}

int main() {
    instructions();
    assert(GeosBiosKey(72).normal == 0x4800 && GeosBiosKey(80).normal == 0x5000);
    assert(GeosBiosKey(28).normal == 0x1c0d && GeosBiosKey(59).normal == 0x3b00);
    assert(GeosBiosKey(88).normal == 0x8600 && GeosBiosKey(30).control == 0x1e01);
    assert(GeosBiosKey(13).shift == 0x0d2b && !GeosBiosKey(255).normal);
    char line[] = " /foo /f \"two words\"  tail ";
    assert(ScanCMDBool(line, "F") && !ScanCMDBool(line, "f"));
    char *next = line;
    assert(!std::strcmp(StripWord(next), "/foo"));
    assert(!std::strcmp(StripWord(next), "two words"));
    assert(!std::strcmp(StripWord(next), "tail") && !*next);
    assert(DOS_ToUpper('c') == 'C' && DOS_ToUpper(char(129)) == char(154));

    GeosPointer();
    assert(defaultScreenMask[0] == 0x7fff && defaultScreenMask[15] == 0xffff);
    assert(defaultCursorMask[6] && !(defaultScreenMask[6] & defaultCursorMask[6]));
    GeosBuildFonts();
    for (unsigned c = 32; c <= 126; ++c) {
        unsigned ink = 0;
        for (unsigned i = 0; i < 16; ++i) {
            assert(int10_font_16[c * 16 + i] == int10_font_08[c * 8 + i / 2]);
            if (i < 14) assert(int10_font_14[c * 14 + i] == int10_font_08[c * 8 + i * 8 / 14]);
            ink |= int10_font_16[c * 16 + i];
        }
        assert((ink == 0) == (c == 32));
    }
    for (unsigned i = 0; i < 256; ++i)
        for (unsigned channel = 0; channel < 3; ++channel)
            assert(vga_palette[i][channel] <= 63);
    assert(text_palette[63].r == 63 && text_palette[0].g == 0);
    std::puts("Replacement instruction, key, command, pointer, font and palette checks passed");
}
