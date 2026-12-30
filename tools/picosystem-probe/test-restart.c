// SPDX-License-Identifier: GPL-3.0-only
// Compare identical inputs across portable core sessions in one process.
#include "../../engines/picosystem/portable/board.h"
#include "emulator.h"
#include "rom.h"
#include "timer.h"
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

extern bool pico_open(const char *, const char *, const uint8_t *);
extern void pico_close(void);
void pico_pcm(const int16_t *pcm, size_t count) { (void)pcm; (void)count; }

// A two-block UF2 for the little-endian Linux host. Direct boot uses
// vectors at flash + 0x100. The guest never programs flash.
static bool write_fixture(void) {
    uint32_t block[128] = {
        0x0a324655, 0x9e5d5157, 0x2000, FLASH_BASE, 256, 0, 2, 0xe48bff56,
        [127] = 0x0ab16f30
    };
    FILE *file = fopen("restart.uf2", "wb");
    if (!file) return false;
    bool ok = fwrite(block, sizeof(block), 1, file) == 1;
    block[3] += 256;
    block[5] = 1;
    block[8] = RAM_TOP;
    block[9] = FLASH_BASE + 0x109;
    const uint16_t code[] = {
        0x4807, 0x4908,         // r0 = SIO base, r1 = TIMERAWL
        0x6d02,                 // r2 = FIFO_ST before sleeping
        0xbf20, 0x680b, 0x6d04, // WFE, r3 = first wake time, r4 = FIFO_ST
        0x250c,                 // movs r5, #12
        0xbf20, 0x3d01, 0xd1fc, // WFE, subs r5, #1, bne back to WFE
        0x680d, 0x6846,         // r5 = poll time, r6 = first GPIO_IN
        0xbf20, 0x6847, 0xe7fc  // keep sampling GPIO_IN in r7 after WFE
    };
    memcpy(block + 10, code, sizeof(code));
    block[18] = SIO_BASE;
    block[19] = TIMER_TIMERAWL;
    ok = ok && fwrite(block, sizeof(block), 1, file) == 1;
    return fclose(file) == 0 && ok;
}

int main(int argc, char **argv) {
    if (argc != 3) {
        fprintf(stderr, "Usage: test-restart guest.rom new-directory\n");
        return 2;
    }
    uint8_t boot[ROM_SIZE];
    FILE *rom = fopen(argv[1], "rb");
    if (!rom || fread(boot, 1, sizeof(boot), rom) != sizeof(boot) ||
        fgetc(rom) != EOF || ferror(rom) || fclose(rom)) return 2;
    if (mkdir(argv[2], 0700) || chdir(argv[2]) || !write_fixture()) return 2;

    uint32_t first_poll = 0;
    bool ok = true;
    for (unsigned run = 1; run <= 3; ++run) {
        if (!pico_open("restart.uf2", ".", boot)) return 3;
        // Hold A for four 16 ms steps, then release it. Leave the guest
        // sleeping partway through its next 5 ms wake interval at close.
        for (unsigned i = 0; i < 9; ++i)
            pico_step(i >= 4 && i < 8 ? 1 << 8 : 0);
        const uint32_t *r = cores[0].r;
        const unsigned a = 1u << 18; // active low
        printf("run %u: FIFO %u -> %u, wake %u us, poll %u us, A %u -> %u\n",
               run, r[2], r[4], r[3], r[5], !(r[6] & a), !(r[7] & a));
        // The instructions between waits also consume a few guest cycles.
        // FIFO_ST must start writable (2) and later have a word ready (3).
        if (run == 1) first_poll = r[5];
        if (r[2] != 2 || r[4] != 3 || r[3] != 5000 || r[5] != first_poll ||
            (r[6] & a) || !(r[7] & a)) ok = false;
        pico_close();
    }
    return ok ? 0 : 1;
}
