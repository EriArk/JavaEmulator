/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "../../arm/sky/arm.h"
#include "card.h"

enum { GP_RAM = 0xc000000, GP_RAM_SIZE = 0x800000, GP_ROM_SIZE = 0x80000,
       GP_WIDTH = 320, GP_HEIGHT = 240, GP_SAMPLES = 735 };

typedef struct {
    ArmState cpu;
    GpNand nand;
    uint32_t irq[6], dma[32], clock[6], lcd[256], palette[256];
    uint32_t gpio[24], pwm[17], iis[5], iic[4], uart[2][11], rtc[35], watchdog[3];
    uint32_t count[5], phase[5], scanline;
    uint32_t keys, menu, soundIndex, direct, frame;
    uint32_t depth, timerCallback[2], soundCallback;
    uint64_t audioPhase, cpuPhase, peripheralPhase;
    int16_t sound[2];
    uint8_t ram[GP_RAM_SIZE];
} GpBoard;

extern GpBoard gp;
extern uint8_t gp_boot[GP_ROM_SIZE];

void gp_begin(uint32_t entry);
void gp_frame(unsigned buttons, uint32_t *video, int16_t *audio);
