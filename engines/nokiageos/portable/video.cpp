// SPDX-License-Identifier: GPL-3.0-only
// Derive VGA parameter records from DOSBox's mode geometry and live emulated registers.
// No stored register images. Only activated modes have a complete register record.
#include "dosbox.h"
#include "mem.h"
#include "inout.h"
#include "ints/int10.h"
#include "colours.h"

namespace {
constexpr unsigned record = 64, count = 29;
PhysPt table;

void geometry(unsigned slot, const VideoModeBlock &mode) {
    const PhysPt out = table + slot * record;
    phys_writeb(out, mode.twidth);
    phys_writeb(out + 1, mode.theight - 1);
    phys_writeb(out + 2, mode.cheight);
    phys_writew(out + 3, mode.plength);
}

unsigned slotFor(const VideoModeBlock &mode) {
    if (mode.mode <= 3) {
        if (mode.cheight == 16) return 23 + (mode.mode >> 1);
        if (mode.cheight == 14) return 19 + mode.mode;
    }
    if (mode.mode == 7 && mode.cheight == 16) return 25;
    if (mode.mode == 15 || mode.mode == 16) return mode.mode + 2;
    if (mode.mode >= 17 && mode.mode <= 19) return mode.mode + 9;
    return mode.mode < 15 ? mode.mode : count;
}
}

Bit16u INT10_SetupVideoParameterTable(PhysPt base) {
    table = base;
    for (unsigned i = 0; i < count * record; ++i)
        phys_writeb(base + i, 0);
    for (auto mode = ModeList_VGA; mode->mode != 0xffff; ++mode) {
        const unsigned slot = slotFor(*mode);
        if (slot < count) geometry(slot, *mode);
    }
    return count * record;
}

void INT10_SetupBasicVideoParameterTable() {
    // Keep the legacy pointer and dimensions. CGA timing profiles are unsupported.
    constexpr PhysPt base = 0xff0a4;
    RealSetVec(0x1d, RealMake(0xf000, 0xf0a4));
    for (unsigned i = 0; i < 88; ++i)
        phys_writeb(base + i, 0);
    for (unsigned mode = 0; mode < 8; ++mode) {
        phys_writeb(base + 72 + mode, ModeList_VGA[mode].twidth);
        if (mode % 2 == 0)
            phys_writew(base + 64 + mode, ModeList_VGA[mode].plength);
    }
}

void GeosRecordMode(Bitu crtc, const Bit8u *seq, Bit8u misc, const Bit8u *attr, const Bit8u *gfx) {
    if (!table || !IS_VGA_ARCH || !CurMode) return;
    const unsigned slot = slotFor(*CurMode);
    if (slot >= count) return;
    geometry(slot, *CurMode);
    PhysPt out = table + slot * record + 5;
    for (unsigned i = 1; i <= 4; ++i) phys_writeb(out++, seq[i]);
    phys_writeb(out++, misc);
    const auto savedIndex = IO_ReadB(crtc);
    for (unsigned i = 0; i < 25; ++i) {
        IO_WriteB(crtc, i);
        phys_writeb(out++, IO_ReadB(crtc + 1));
    }
    IO_WriteB(crtc, savedIndex);
    for (unsigned i = 0; i < 20; ++i) phys_writeb(out++, attr[i]);
    for (unsigned i = 0; i < 9; ++i) phys_writeb(out++, gfx[i]);
    INT10_SetupRomMemoryChecksum();
}
