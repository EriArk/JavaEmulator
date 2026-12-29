/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// One interpreter per private Android core process. All guest address
// translation is performed by the embedding device's bus functions.
typedef struct {
    uint32_t (*read)(uint32_t address, unsigned bytes);
    void (*write)(uint32_t address, uint32_t value, unsigned bytes);
    bool (*service)(uint32_t number, uint32_t *registers);
} ArmBus;

typedef struct {
    uint32_t reg[37], prefetch[5], next, phase, operation, opcode;
    uint32_t block[6], cp15[16], waiting, sequential;
} ArmState;

void arm_begin(ArmBus bus, uint32_t entry, uint32_t mode, uint32_t stack);
void arm_jump(uint32_t address);
void arm_suspend(void);
uint32_t *arm_registers(void);
void arm_step(unsigned clocks, bool irq);
void arm_save(ArmState *out);
bool arm_restore(const ArmState *in);
#ifdef __cplusplus
}
#endif
