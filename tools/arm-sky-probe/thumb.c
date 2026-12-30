/* SPDX-License-Identifier: GPL-3.0-only */
/* Generated Thumb guest for the shared ARM adapter and its Motorola build. */
#include "arm.h"
#include <stdio.h>
#include <stdlib.h>

enum { Code = 0x1000, Table = 0x2000, Target = 0x3000, PC = 15, CPSR = 16 };
static ArmState start;
static uint32_t instruction;
static unsigned reads, writes;

#define CHECK(test) do { if (!(test)) { \
    fprintf(stderr, "Line %d failed for %08x: %s\n", __LINE__, instruction, #test); \
    exit(2); \
} } while (0)

static uint32_t read_bus(uint32_t a, unsigned bytes) {
    if (a >= Code && a < Code + 16) {
        if (a >= Code + 4) return 0;
        return bytes == 4 ? instruction : (instruction >> ((a - Code) * 8)) & 0xffff;
    }
    CHECK(bytes == 4 && a == Table + reads * 4 && reads < 8);
    return Target + reads++ * 4;
}

static void write_bus(uint32_t a, uint32_t value, unsigned bytes) {
    CHECK(bytes == 4 && a == Table + writes * 4 && writes < 2);
    CHECK(value == (writes ? Target : Table));
    ++writes;
}

static uint32_t *setup(uint32_t word, unsigned base, bool thumb) {
    instruction = word;
    CHECK(arm_restore(&start));
    reads = writes = 0;
    uint32_t *r = arm_registers();
    r[base] = Table;
    arm_jump(Code | thumb);
    return r;
}

int main(void) {
    arm_begin((ArmBus){read_bus, write_bus, NULL}, Code, 0xa0000010, 0x8000);
    arm_save(&start);
    uint32_t *r = setup(0xc011, 0, true);  // STMIA r0!, {r0,r4}
    r[4] = Target;
    arm_step(7, false);
    CHECK(writes == 2 && !reads && r[0] == Table + 8 && r[PC] == Code + 2);
    r = setup(0xe8b00012, 0, false);  // ARM LDMIA r0!, {r1,r4}
    arm_step(7, false);
    CHECK(!writes && reads == 2 && r[0] == Table + 8 && r[PC] == Code + 4);
    CHECK(r[1] == Target && r[4] == Target + 4);

    unsigned failures = 0;
    for (unsigned base = 0; base < 8; ++base) {
        for (unsigned mask = 1; mask < 256; ++mask) {
            r = setup(0xc800 | (base << 8) | mask, base, true);
            unsigned count = __builtin_popcount(mask);
            arm_step(5 + count, false);  // Four fetches, one step per word, completion.
            CHECK(!writes && reads == count && r[PC] == Code + 2 && r[CPSR] == 0xa0000030);
            unsigned index = 0;
            for (unsigned i = 0; i < 8; ++i) {
                uint32_t expected = i == base ? Table + count * 4 : 0;
                if (mask & (1u << i)) expected = Target + index++ * 4;
                if (i == base && (mask & (1u << i))) failures += r[i] != expected;
                else CHECK(r[i] == expected);
            }
        }
    }

    r = setup(0x4700c811, 0, true);  // LDMIA r0, {r0,r4} then BX r0 (ARMv4T).
    arm_step(5, false);
    ArmState middle;
    arm_save(&middle);
    CHECK(reads == 1);
    for (unsigned pass = 0; pass < 2; ++pass) {
        if (pass) {
            CHECK(arm_restore(&middle));
            reads = 1;
        }
        arm_step(4, false);
        CHECK(reads == 2 && !writes && r[4] == Target + 4 && r[CPSR] == 0xa0000010);
        CHECK(r[PC] == r[0]);
        printf("%s BX target %08x\n", pass ? "restored" : "direct", r[PC]);
        if (!failures) CHECK(middle.reg[0] == Target && r[PC] == Target);
    }
    printf("Thumb LDMIA: %u/1024 wrong base loads, 1016 writebacks passed\n", failures);
    return failures ? 1 : 0;
}
