/* SPDX-License-Identifier: GPL-3.0-only */
/* Generated guest instructions for the shared SkyEmu adapter and its Motorola build. */
#include "arm.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { Code = 0x1000, Last = 0x2ffc, S0 = 0x03c20000, PC = 15, CPSR = 16 };
static uint32_t program[12], s0, copied, address;
static unsigned reads, width, writes;
static ArmState start;

#define CHECK(test) do { if (!(test)) { \
    fprintf(stderr, "Line %d failed: %s\n", __LINE__, #test); \
    exit(2); \
} } while (0)

static uint32_t read_bus(uint32_t a, unsigned bytes) {
    if (a >= Code && a < Code + sizeof(program) && (bytes == 4 || bytes == 2)) {
        uint32_t word = program[(a - Code) / 4];
        return bytes == 4 ? word : (word >> ((a & 2) * 8)) & 0xffff;
    }
    ++reads;
    address = a;
    width = bytes;
    if (a == Last - 16 && bytes == 1) return 0xa5;
    if (a == Last && bytes == 4) return 0x11223345;
    if (a == S0 && bytes == 4) return s0;
    CHECK(a == Last + 16 && bytes == 1);
    return 0;  // Record the out-of-page read without aborting the probe.
}

static void write_bus(uint32_t a, uint32_t value, unsigned bytes) {
    ++writes;
    CHECK(bytes == 4 && (a == Last - 4 || a == S0));
    if (a == S0) s0 = value;
    else copied = value;
}

static void reset_bus(void) {
    reads = width = writes = address = copied = s0 = 0;
}

static uint32_t *single(uint32_t word, bool thumb) {
    CHECK(arm_restore(&start));
    if (thumb) arm_jump(Code | 1);
    reset_bus();
    program[0] = word;
    arm_step(5, false);  // Four fetches to fill the pipeline, then one instruction.
    return arm_registers();
}

static void controls(bool motorola) {
    uint32_t *r = single(0xe5d03010, false);  // LDRB r3, [r0, #16]
    CHECK(reads == 1 && width == 1 && address == Last + 16 && r[PC] == Code + 4);
    r = single(0xe7503102, false);  // LDRB r3, [r0, -r2, LSL #2]
    CHECK(reads == 1 && width == 1 && address == Last - 16 && r[3] == 0xa5);
    r = single(0x05503010, false);  // LDRBEQ with Z clear
    CHECK(!reads && !r[3] && r[PC] == Code + 4);
    r = single(0xe590f000, false);  // LDR pc, [r0] selects Thumb
    CHECK(reads == 1 && width == 4 && r[PC] == 0x11223345 && (r[CPSR] & 32));
    r = single(0xf750f112, false);  // Bit 4 set in the register form
    CHECK(!reads && r[PC] == 4 && (r[CPSR] & 31) == 0x1b);
    r = single(0x780b, true);  // Thumb LDRB r3, [r1]
    CHECK(reads == 1 && r[3] == 0xa5 && r[PC] == Code + 2 && (r[CPSR] & 32));
    if (motorola) {
        program[1] = 0xee004a10;  // VMOV s0, r4
        program[2] = 0xee300a00;  // VADD.F32 s0, s0, s0
        program[3] = 0xee106a10;  // VMOV r6, s0
        r = single(0xe6ef5071, false);  // UXTB r5, r1
        arm_step(3, false);
        CHECK(r[5] == 0xec && r[6] == 0x40000000 && r[PC] == Code + 16);
    }
}

static unsigned hints(void) {
    const uint32_t words[] = {0xf5d0f010, 0xf550f010, 0xf7d0f102, 0xf750f102};
    ArmState expected, actual;
    single(0xe1a00000, false);  // MOV r0, r0
    arm_save(&expected);
    unsigned failures = 0;
    for (unsigned i = 0; i < sizeof(words) / sizeof(words[0]); ++i) {
        uint32_t *r = single(words[i], false);
        arm_save(&actual);
        if (reads || writes || memcmp(&actual, &expected, sizeof(actual))) {
            fprintf(stderr, "%08x: reads=%u address=%08x width=%u pc=%08x cpsr=%08x\n",
                    words[i], reads, address, width, r[PC], r[CPSR]);
            ++failures;
        }
    }
    if (failures) return failures;

    memcpy(program, words, sizeof(words));
    program[4] = 0xe5903000;  // LDR r3, [r0]
    program[5] = 0xe5003004;  // STR r3, [r0, #-4]
    CHECK(arm_restore(&start));
    arm_step(6, false);
    CHECK(!reads && !writes && arm_registers()[PC] == Code + 8);
    ArmState middle;
    arm_save(&middle);
    for (unsigned pass = 0; pass < 2; ++pass) {
        if (pass) CHECK(arm_restore(&middle));
        reset_bus();
        arm_step(5, false);  // Two hints, a two-clock load and a store.
        arm_save(&actual);
        CHECK(reads == 1 && address == Last && width == 4 && writes == 1);
        CHECK(copied == 0x11223345 && actual.reg[PC] == Code + 24);
        if (pass) CHECK(!memcmp(&actual, &expected, sizeof(actual)));
        else expected = actual;
    }
    return 0;
}

int main(int argc, char **argv) {
    CHECK(argc == 2 && (!strcmp(argv[1], "arm") || !strcmp(argv[1], "moto")));
    unsigned failures = 0;
    for (unsigned run = 0; run < 2; ++run) {
        arm_begin((ArmBus){read_bus, write_bus, NULL}, Code, 0xa0000010, 0x8000);
        uint32_t *r = arm_registers();
        r[0] = Last;
        r[1] = Last - 16;
        r[2] = 4;
        r[4] = 0x3f800000;  // 1.0f
        arm_save(&start);
        controls(!strcmp(argv[1], "moto"));
        failures += hints();
    }
    printf("%s: controls passed twice, %u of 8 PLD failures\n", argv[1], failures);
    return failures ? 1 : 0;
}
