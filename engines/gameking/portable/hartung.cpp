// SPDX-License-Identifier: GPL-3.0-only
#include "early_state.h"
#include "machine.h"

namespace {
void run(unsigned buttons, uint32_t *pixels, int16_t *stereo) {
    // HartungGameActivity exchanges A and B to retain the original key layout.
    static const uint8_t keys[] = {7, 6, 5, 4, 8, 0, 2, 3};
    machine.cpu.buttons = pocket::activeLow(buttons, keys, 8);
    machine.frame(pixels, stereo);
}
bool valid(const Machine &s) {
    for (const auto &lcd : s.lcd) if (lcd.page > 3 || lcd.column >= 128 || lcd.old_column >= 128) return false;
    return s.clock_phase < 48000 && s.cpu.m_icount <= 0 && s.cpu.m_icount >= -256 &&
           s.cpu.m_ovc0 >= 0 && s.cpu.m_ovc0 < 128 && s.cpu.m_ovc1 >= 0 && s.cpu.m_ovc1 < 128 &&
           s.cpu.m_ovce >= 0 && s.cpu.m_ovce < 4 && s.cpu.m_ovcf == 0 &&
           s.cpu.m_ovcs >= 0 && s.cpu.m_ovcs < 4096 &&
           s.cpu.m_adin >= 0 && s.cpu.m_adin < 8 && s.cpu.m_adout >= 0 && s.cpu.m_adout < 4;
}
}

bool pocket::validHartungState(const uint8_t *data) {
    return validCopy(data, valid);
}

pocket::Board pocket::hartung(const uint8_t *boot, const uint8_t *cart) {
    static_assert(SamplesPerFrame == samples);
    std::memcpy(bios, boot, sizeof(bios));
    std::memcpy(cartridge, cart, sizeof(cartridge));
    machine.reset();
    return snapshot<machine, valid>(Width, Height, run);
}
