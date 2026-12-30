/* SPDX-License-Identifier: GPL-3.0-only */
/* Pass a prefetched SMLALxy from a baseline process to a new interpreter. */
#include "arm.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { Code = 0x1000, PC = 15, CPSR = 16, R8_FIQ = 17, LR_UND = 31, SPSR_UND = 36 };
static const uint32_t program[] = {
    0xee010f10,  // MCR p15,0,r0,c1,c0,0 selects high vectors
    0x11498baa,  // SMLALTBNE r8,r9,r10,r11 in the FIQ bank
    0xe1498baf,  // PC as a source
    0, 0
};

#define CHECK(test) do { if (!(test)) { \
    fprintf(stderr, "Line %d failed: %s\n", __LINE__, #test); \
    exit(2); \
} } while (0)

static uint32_t read_bus(uint32_t a, unsigned bytes) {
    CHECK(bytes == 4 && !(a & 3) && a >= Code && a < Code + sizeof(program));
    return program[(a - Code) / 4];
}

int main(int argc, char **argv) {
    CHECK(argc == 2);
    ArmState state, restored;
    arm_begin((ArmBus){read_bus, NULL, NULL}, Code, 0x20000011, 0x8000);
    uint32_t *r = arm_registers(), *bank = r + R8_FIQ;
    if (!strcmp(argv[1], "save")) {
        r[0] = 0x2078;
        bank[0] = 0xc0000000;
        bank[1] = 0x12345678;
        bank[2] = 0x80000000;
        bank[3] = 0x00008000;
        arm_step(5, false);
        arm_save(&state);
        CHECK(state.cp15[1] == r[0] && state.prefetch[0] == program[1] && r[PC] == Code + 4);
        CHECK(fwrite(&state, sizeof(state), 1, stdout) == 1);
        return 0;
    }
    CHECK(!strcmp(argv[1], "resume"));
    CHECK(fread(&state, sizeof(state), 1, stdin) == 1 && fgetc(stdin) == EOF);
    CHECK(arm_restore(&state));
    arm_save(&restored);
    CHECK(!memcmp(&state, &restored, sizeof(state)));
    arm_step(2, false);
    CHECK(r[PC] == Code + 8 && r[CPSR] == 0x20000011 && !r[8] && !r[9]);
    CHECK(bank[0] == 0 && bank[1] == 0x12345679);
    arm_step(2, false);
    CHECK(r[PC] == 0xffff0004 && r[CPSR] == 0x2000009b);
    CHECK(r[LR_UND] == Code + 8 && r[SPSR_UND] == 0x20000011);
    CHECK(bank[0] == 0 && bank[1] == 0x12345679);
    printf("Restored %zu bytes, FIQ pair %08x%08x, vector %08x\n",
           sizeof(state), bank[1], bank[0], r[PC]);
    return 0;
}
