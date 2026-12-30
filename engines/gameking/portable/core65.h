// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif
// Mark a suspended CPU so older v1 readers reject unfinished transfers.
enum { CPU65_DMA_ACTIVE = 0x80 };
struct Cpu65 {
    uint16_t pc, instruction;
    // The v1 temporary address was always zero with the W65C02 opcode table.
    uint16_t dmaCycles;
    uint8_t a, x, y, sp, flags, opcode, clocks, waiting, stopped;
    // The board keeps its DAC timer phase in the v1 trailing padding byte.
    uint8_t dacOvershoot;
};

bool core65_reset(struct Cpu65 *);
void core65_load(const struct Cpu65 *);
void core65_save(struct Cpu65 *);
bool core65_instruction_complete(void);
void core65_tick(bool irq);
void core65_close(void);

uint8_t st_read(uint16_t address, bool debug);
void st_write(uint16_t address, uint8_t value);
uint16_t st_vector(uint16_t address, bool irq);
void st_return(void);
#ifdef __cplusplus
}
#endif
