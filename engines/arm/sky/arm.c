/* SPDX-License-Identifier: GPL-3.0-only */
#include "arm.h"
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define FORCE_INLINE inline
#define SB_LIKELY(x) __builtin_expect(!!(x), 1)
#define SB_UNLIKELY(x) __builtin_expect(!!(x), 0)
#define SB_BFE(x, off, bits) ARM7_BFE((x), (off), (bits))
// The application handles guest diagnostics. Do not send every interpreter
// message to stdout on the emulation thread.
#define printf(...) ((void)0)
#include "arm7.h"
#undef printf

static ArmBus bus;
static arm7_t cpu;
static uint32_t cp15[16];

static uint32_t read32(void *u, uint32_t a) { return bus.read(a, 4); }
static uint32_t read16(void *u, uint32_t a) { return bus.read(a, 2); }
static uint8_t read8(void *u, uint32_t a) { return bus.read(a, 1); }
static uint32_t seq32(void *u, uint32_t a, bool seq) { return read32(u, a); }
static uint32_t seq16(void *u, uint32_t a, bool seq) { return read16(u, a); }
static void write32(void *u, uint32_t a, uint32_t v) { bus.write(a, v, 4); }
static void write16(void *u, uint32_t a, uint16_t v) { bus.write(a, v, 2); }
static void write8(void *u, uint32_t a, uint8_t v) { bus.write(a, v, 1); }

static uint32_t cop_read(void *u, int id, int op, int n, int m, int p) {
    return id == 15 ? cp15[n] : 0;
}
static void cop_write(void *u, int id, int op, int n, int m, int p, uint32_t value) {
    if (id != 15 || n == 0) return;
    cp15[n] = value;
    if (n == 1) cpu.irq_table_address = value & 0x2000 ? 0xffff0000 : 0;
    if (n == 7 && m == 0 && p == 4) cpu.wait_for_interrupt = true;
}
static void service(arm7_t *core, uint32_t opcode) {
    uint32_t number = opcode & (arm7_get_thumb_bit(core) ? 255 : 0xffffff);
    if (!bus.service || !bus.service(number, core->registers))
        arm7_software_interrupt(core, opcode);
}
static void load_byte_or_preload(arm7_t *core, uint32_t opcode) {
    // PLD shares the offset LDRB slots. With cond and Rd both 0xf it is a
    // cache hint, so leave the advanced PC alone and never call the bus.
    if ((opcode & 0xf000f000u) == 0xf000f000u) return;
    arm9_single_word_transfer(core, opcode);
}
static void smlal_halfwords(arm7_t *core, uint32_t opcode) {
    unsigned hi = (opcode >> 16) & 15, lo = (opcode >> 12) & 15;
    unsigned rs = (opcode >> 8) & 15, rm = opcode & 15;
    if ((opcode >> 28) == 15 || hi == lo || hi == PC || lo == PC || rs == PC || rm == PC) {
        arm7_undefined(core, opcode);
        return;
    }
    // Only the selected halves are signed. SkyEmu sign-extends the low
    // accumulator word, losing the high word whenever bit 31 is set.
    int32_t a = (int16_t)(arm7_reg_read(core, rm) >> ((opcode & 0x20) ? 16 : 0));
    int32_t b = (int16_t)(arm7_reg_read(core, rs) >> ((opcode & 0x40) ? 16 : 0));
    uint64_t sum = ((uint64_t)arm7_reg_read(core, hi) << 32) | arm7_reg_read(core, lo);
    sum += (uint64_t)(a * b);
    arm7_reg_write(core, lo, (uint32_t)sum);
    arm7_reg_write(core, hi, (uint32_t)(sum >> 32));
    ++core->i_cycles;
}
static void thumb_ldmia(arm7_t *core, uint32_t opcode) {
    unsigned base = (opcode >> 8) & 7u;
    // Thumb T1 loads the base from memory when listed. SkyEmu always sets
    // W, so use the same phased LDMIA with writeback disabled in that case.
    if (opcode & (1u << base))
        arm9_block_transfer(core, 0xe8900000u | (base << 16) | (opcode & 0xffu));
    else
        arm9t_mult_ldst(core, opcode);
}

void arm_jump(uint32_t address) {
    arm7_set_thumb_bit(&cpu, address & 1);
    cpu.registers[PC] = address & ~1u;
    cpu.phased_op_id = ARM_PHASED_FILL_PIPE;
    cpu.phase = 0;
    cpu.wait_for_interrupt = false;
}

void arm_begin(ArmBus bindings, uint32_t entry, uint32_t mode, uint32_t stack) {
    bus = bindings;
    cpu = arm7_init(NULL);
    for (unsigned i = 0; i < 4096; ++i) {
        if (!arm9_lookup_table[i]) arm9_lookup_table[i] = arm7_undefined;
        if (arm9_lookup_table[i] == arm7_software_interrupt) arm9_lookup_table[i] = service;
        // Key bits 11..4 select 01I1 U101. SkyEmu already requires bit 4
        // of the instruction to be clear for register-offset transfers.
        if (arm9_lookup_table[i] == arm9_single_word_transfer && (i & 0xd70) == 0x550)
            arm9_lookup_table[i] = load_byte_or_preload;
        // SMLALxy has bits 27..20 = 0x14. The handler already selects 1yx0.
        if (arm9_lookup_table[i] == arm9_signed_halfword_multiply && (i >> 4) == 0x14)
            arm9_lookup_table[i] = smlal_halfwords;
    }
    for (unsigned i = 0; i < 256; ++i) {
        if (!arm9t_lookup_table[i]) arm9t_lookup_table[i] = arm7t_unknown;
        if (arm9t_lookup_table[i] == arm7t_soft_interrupt) arm9t_lookup_table[i] = service;
        if (arm9t_lookup_table[i] == arm9t_mult_ldst && (i & 0xf8) == 0xc8)
            arm9t_lookup_table[i] = thumb_ldmia;
    }
    cpu.read32 = read32;
    cpu.read16 = read16;
    cpu.read8 = read8;
    cpu.read32_seq = seq32;
    cpu.read16_seq = seq16;
    cpu.write32 = write32;
    cpu.write16 = write16;
    cpu.write8 = write8;
    cpu.coprocessor_read = cop_read;
    cpu.coprocessor_write = cop_write;
    memset(cp15, 0, sizeof(cp15));
    cp15[0] = 0x41129200;  // ARM920T
    cp15[1] = 0x78;
    cpu.registers[CPSR] = mode;
    arm7_reg_write(&cpu, 13, stack);
    arm_jump(entry);
}

uint32_t *arm_registers(void) { return cpu.registers; }

// Stop a host-initiated guest call at its return gate. arm_jump resumes it.
void arm_suspend(void) { cpu.wait_for_interrupt = true; }

void arm_step(unsigned clocks, bool irq) {
    while (clocks) {
        if (irq && !cpu.phased_op_id) {
            arm7_process_interrupts(&cpu);
            irq = false;
        }
        if (cpu.wait_for_interrupt) return;
        cpu.i_cycles = 0;
        arm9_exec_instruction(&cpu);
        if (clocks <= cpu.i_cycles) return;
        clocks -= cpu.i_cycles + 1;
    }
}

void arm_save(ArmState *out) {
    _Static_assert(sizeof(out->block) == sizeof(cpu.block), "SkyEmu transfer layout changed");
    memcpy(out->reg, cpu.registers, sizeof(out->reg));
    memcpy(out->prefetch, cpu.prefetch_opcode, sizeof(out->prefetch));
    memcpy(out->block, &cpu.block, sizeof(out->block));
    memcpy(out->cp15, cp15, sizeof(cp15));
    out->next = cpu.prefetch_pc;
    out->phase = cpu.phase;
    out->operation = cpu.phased_op_id;
    out->opcode = cpu.phased_opcode;
    out->waiting = cpu.wait_for_interrupt;
    out->sequential = cpu.next_fetch_sequential;
}

bool arm_restore(const ArmState *in) {
    switch (in->reg[16] & 31) {
        case 0x10: case 0x11: case 0x12: case 0x13: case 0x17: case 0x1b: case 0x1f: break;
        default: return false;
    }
    if (in->operation > ARM_PHASED_BLOCK_TRANSFER || in->waiting > 1 || in->sequential > 1 ||
        (!in->operation && in->phase) || (in->operation == ARM_PHASED_FILL_PIPE && in->phase >= 4) ||
        (in->operation == ARM_PHASED_BLOCK_TRANSFER && (!in->phase || in->phase > 16 ||
            in->block[4] > in->phase || in->block[5] > 16))) return false;
    memcpy(cpu.registers, in->reg, sizeof(in->reg));
    memcpy(cpu.prefetch_opcode, in->prefetch, sizeof(in->prefetch));
    memcpy(&cpu.block, in->block, sizeof(in->block));
    memcpy(cp15, in->cp15, sizeof(cp15));
    cpu.irq_table_address = cp15[1] & 0x2000 ? 0xffff0000 : 0;
    cpu.prefetch_pc = in->next;
    cpu.phase = in->phase;
    cpu.phased_op_id = in->operation;
    cpu.phased_opcode = in->opcode;
    cpu.wait_for_interrupt = in->waiting;
    cpu.next_fetch_sequential = in->sequential;
    return true;
}
