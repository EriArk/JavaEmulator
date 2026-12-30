// SPDX-License-Identifier: GPL-3.0-only
// The pinned CPU has no public register setter. Keep the pointer-bearing
// opcode tables in this translation unit and copy only plain guest fields.
#include "core65.h"
#include "vrEmu6502.c"

static VrEmu6502 *cpu;

bool core65_reset(struct Cpu65 *out) {
    core65_close();
    cpu = vrEmu6502New(CPU_W65C02, st_read, st_write);
    if (!cpu) return false;
    cpu->sp = 0xfd;
    out->dmaCycles = 0;
    out->dacOvershoot = 0;
    core65_save(out);
    return true;
}

void core65_load(const struct Cpu65 *in) {
    cpu->pc = in->pc;
    cpu->currentOpcodeAddr = in->instruction;
    cpu->ac = in->a;
    cpu->ix = in->x;
    cpu->iy = in->y;
    cpu->sp = in->sp;
    cpu->flags = in->flags;
    cpu->currentOpcode = in->opcode;
    cpu->step = in->clocks & ~CPU65_DMA_ACTIVE;
    cpu->wai = in->waiting;
    cpu->stp = in->stopped;
}

void core65_save(struct Cpu65 *out) {
    *out = (struct Cpu65){cpu->pc, cpu->currentOpcodeAddr, out->dmaCycles,
        cpu->ac, cpu->ix, cpu->iy, cpu->sp, cpu->flags, cpu->currentOpcode,
        cpu->step, cpu->wai, cpu->stp, out->dacOvershoot};
    if (out->dmaCycles) out->clocks |= CPU65_DMA_ACTIVE;
}

bool core65_instruction_complete(void) {
    return vrEmu6502GetOpcodeCycle(cpu) == 0;
}

void core65_tick(bool irq) {
    cpu->intPin = irq ? IntRequested : IntCleared;
    vrEmu6502Tick(cpu);
}

void core65_close(void) {
    vrEmu6502Destroy(cpu);
    cpu = NULL;
}
