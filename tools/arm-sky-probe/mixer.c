/* SPDX-License-Identifier: GPL-3.0-only */
/* Generated ARM guest for the shared and Motorola SkyEmu adapters. */
#include "arm.h"
#include <inttypes.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { Code = 0x1000, Output = 0x2000, PC = 15, CPSR = 16 };
static uint32_t program[10];
static ArmState start;
static int16_t sample;
static unsigned writes;

#define CHECK(test) do { if (!(test)) { \
    fprintf(stderr, "Line %d failed for %08x: %s\n", __LINE__, program[0], #test); \
    exit(2); \
} } while (0)

static uint32_t read_bus(uint32_t a, unsigned bytes) {
    CHECK(bytes == 4 && !(a & 3) && a >= Code && a < Code + sizeof(program));
    return program[(a - Code) / 4];
}

static void write_bus(uint32_t a, uint32_t value, unsigned bytes) {
    CHECK(a == Output && bytes == 2 && !writes);
    sample = (int16_t)value;
    ++writes;
}

static uint32_t *setup(uint32_t word) {
    CHECK(arm_restore(&start));
    program[0] = word;
    uint32_t *r = arm_registers();
    r[4] = 99;
    r[6] = 0xfffd8000;  // -3, -32768
    r[7] = 0xfffe7fff;  // -2, 32767
    return r;
}

static unsigned accumulators(void) {
    const int32_t products[] = {-32768 * 32767, -3 * 32767, 65536, 6};
    const uint64_t seeds[] = {UINT64_C(0x1234567880000000), 0, UINT64_MAX, INT64_MAX, 1ull << 63};
    unsigned wrong = 0;
    for (unsigned lane = 0; lane < 4; ++lane) {
        for (unsigned i = 0; i < sizeof(seeds) / sizeof(seeds[0]); ++i) {
            uint32_t *r = setup(0xe1454786 | (lane << 5));  // SMLALxy r4,r5,r6,r7
            program[1] = program[0] & 0x0fffffff;  // EQ with Z clear
            r[4] = (uint32_t)seeds[i];
            r[5] = seeds[i] >> 32;
            arm_step(6, false);  // Four pipeline clocks, two for SMLALxy.
            CHECK(r[PC] == Code + 4 && r[CPSR] == start.reg[CPSR]);
            uint64_t actual = ((uint64_t)r[5] << 32) | r[4];
            uint64_t expected = seeds[i] + (uint64_t)products[lane];
            if (actual != expected) {
                if (!wrong) printf("%08x: got %016" PRIx64 ", expected %016" PRIx64 "\n",
                                   program[0], actual, expected);
                ++wrong;
            }
            arm_step(1, false);
            CHECK(r[PC] == Code + 8 && r[CPSR] == start.reg[CPSR]);
            CHECK(r[4] == (uint32_t)actual && r[5] == actual >> 32);
        }
    }
    printf("SMLALxy: %u/20 wrong, 20 EQ skips passed\n", wrong);
    return wrong;
}

static unsigned controls(void) {
    const int32_t bb = -32768 * 32767, wb = -81918;
    const uint32_t words[] = {0xe1054786, 0xe1254786, 0xe12507a6, 0xe1650786};
    const int32_t results[] = {bb + 99, wb + 99, wb, bb};
    for (unsigned i = 0; i < 4; ++i) {
        uint32_t *r = setup(words[i]);  // SMLABB, SMLAWB, SMULWB, SMULBB
        arm_step(5, false);
        CHECK(r[4] == 99 && r[5] == (uint32_t)results[i] && r[PC] == Code + 4);
    }

    // Compare malformed forms with the adjacent undefined slot, including
    // its banked return address, saved flags and pending pipeline refill.
    const uint32_t invalid[] = {0xf1454786, 0xe1444786, 0xe14f4786, 0xe145f786, 0xe1454f86, 0xe145478f};
    ArmState reference, actual;
    setup(0xe1454776);
    arm_step(6, false);
    arm_save(&reference);
    CHECK(reference.reg[PC] == 4 && reference.reg[CPSR] == 0xa800009b);
    CHECK(reference.reg[31] == Code && reference.reg[36] == start.reg[CPSR]);
    unsigned missed = 0;
    for (unsigned i = 0; i < sizeof(invalid) / sizeof(invalid[0]); ++i) {
        setup(invalid[i]);
        arm_step(6, false);
        arm_save(&actual);
        missed += memcmp(&reference, &actual, sizeof(actual)) != 0;
    }
    CHECK(!writes);
    printf("Four neighbours passed, %u/6 invalid forms missed the undefined vector\n", missed);
    return missed;
}

static int wave(int t) {
    int value = abs(t % 32 - 16) * 4096 - 32768;
    return value > 32767 ? 32767 : value;
}

static uint32_t pack(int bottom, int top) {
    return (uint16_t)bottom | ((uint32_t)(uint16_t)top << 16);
}

static unsigned mixer(void) {
    // One four-voice Q15 sample. The guest shifts the 64-bit sum by 17
    // and writes its low halfword to the bus.
    const uint32_t mix[] = {
        0xe1454386, 0xe1454ca6, 0xe14543c7, 0xe1454ce7,  // BB, TB, BT, TT
        0xe1a048a4, 0xe1844785, 0xe1ca40b0,              // LSR, ORR, STRH r4,[r10]
    };
    memcpy(program, mix, sizeof(mix));
    unsigned wrong = 0;
    for (int t = 0; t < 32; ++t) {
        CHECK(arm_restore(&start));
        uint32_t *r = arm_registers();
        r[3] = pack(32767, 30720);
        r[12] = pack(28672, 24576);
        r[6] = pack(wave(t), wave(t + 1));
        r[7] = pack(wave(t + 2), wave(t + 4));
        r[10] = Output;
        int64_t sum = 32767LL * wave(t) + 28672LL * wave(t + 1)
                    + 30720LL * wave(t + 2) + 24576LL * wave(t + 4);
        int expected = sum / 131072 - (sum % 131072 < 0);
        writes = 0;
        arm_step(10, false);
        CHECK(!writes && r[PC] == Code + 12);
        ArmState middle, end, replay;
        if (!t) {
            arm_save(&middle);
            CHECK(r[5] == 0 && r[4] == 0x9dff0001 && middle.prefetch[0] == mix[3]);
        }
        arm_step(5, false);
        CHECK(writes == 1 && r[PC] == Code + 28 && r[CPSR] == start.reg[CPSR]);
        if (sample != expected) {
            printf("PCM[%d]: got %d, expected %d\n", t, sample, expected);
            ++wrong;
        }
        if (!t) {
            int16_t direct = sample;
            arm_save(&end);
            CHECK(arm_restore(&middle));
            writes = 0;
            arm_step(5, false);
            arm_save(&replay);
            CHECK(writes == 1 && sample == direct && !memcmp(&end, &replay, sizeof(end)));
        }
    }
    printf("PCM: %u/32 wrong, first sample replay matched\n", wrong);
    return wrong;
}

int main(void) {
    ArmBus bus = {read_bus, write_bus, NULL};
    arm_begin(bus, Code, 0xa8000010, 0x8000);
    arm_save(&start);
    unsigned failures = controls();
    failures += accumulators();
    arm_begin(bus, Code, 0xa0000010, 0x8000);
    arm_save(&start);
    failures += mixer();
    return failures ? 1 : 0;
}
