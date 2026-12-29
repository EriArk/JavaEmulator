// SPDX-License-Identifier: GPL-3.0-only
// Tiny bus fixture for the real storage unit. Use a new empty directory.
#include "zodiac.h"
#include <assert.h>
#include <stdlib.h>
#include <sys/stat.h>
#include <unistd.h>

#ifdef NDEBUG
#error Run with assertions enabled
#endif

bool trace, scumm = true;
uint32_t creator;
char title[33];
static uint8_t data[512];
static bool expect_error;

void *span(uint32_t p, uint32_t size) {
    assert(p && p < sizeof data && size <= sizeof data - p);
    return data + p;
}
const char *string_at(uint32_t p) { return span(p, 1); }
uint32_t read32(uint32_t p) { uint32_t v; memcpy(&v, span(p, 4), 4); return v; }
uint16_t read16(uint32_t p) { uint16_t v; memcpy(&v, span(p, 2), 2); return v; }
void write32(uint32_t p, uint32_t v) { memcpy(span(p, 4), &v, 4); }
void write16(uint32_t p, uint16_t v) { memcpy(span(p, 2), &v, 2); }

static void verify(const char *expected) {
    FILE *f = fopen("card/Demo.s01", "rb");
    char bytes[32] = {0};
    assert(f && fread(bytes, 1, sizeof bytes, f) == strlen(expected));
    assert(!strcmp(bytes, expected) && fclose(f) == 0);
}

_Noreturn void fail(const char *format, ...) {
    assert(expect_error && strstr(format, "Previous slot retained") && !slot_busy());
    verify("new state");
    puts("PASS failed write kept previous slot");
    exit(0);
}

static uint32_t call(unsigned id, uint32_t a, uint32_t b, uint32_t c, uint32_t d) {
    const uint32_t args[] = {a, b, c, d, 0, 0, 0, 0, 0};
    return storage(id, args);
}

static uint32_t begin(void) {
    strcpy(span(16, 16), "/demo.S01");
    assert(!call(219, 2, 16, 0, 0)); // delete
    assert(!call(218, 2, 16, 0, 0)); // create
    assert(!call(223, 2, 16, 0x1d, 64)); // write, create, truncate
    uint32_t file = read32(64);
    assert(file && slot_busy() && !finish_storage());
    return file;
}

int main(void) {
    assert(!mkdir("card", 0700));
    open_storage("ram");
    FILE *f = fopen("card/Demo.s01", "wbx");
    assert(f && fputs("original", f) >= 0 && !fclose(f));
    uint32_t file = begin();
    strcpy(span(96, 16), "new state");
    assert(!call(233, file, 9, 96, 0) && flush_storage());
    verify("original");
    assert(!call(217, file, 0, 0, 0) && !slot_busy() && finish_storage());
    verify("new state");
    puts("PASS overwrite published on close, original case preserved");

    strcpy(span(16, 16), "/");
    assert(!symlink("../ram", "card/linked"));
    assert(!call(223, 2, 16, 2, 64));
    file = read32(64);
    write32(136, 160);
    write16(140, 32);
    assert(!call(214, file, 120, 132, 0));
    assert(read32(120) == UINT32_MAX && read32(132) == 0x20 && !strcmp(string_at(160), "Demo.s01"));
    assert(!call(217, file, 0, 0, 0));
    assert(!unlink("card/linked"));
    puts("PASS root enumeration, final entry and linked directory exclusion");

    file = begin();
    assert(!call(233, file, 4, 96, 0));
    assert(call(233, file, UINT32_MAX, 96, 0) != 0);
    expect_error = true;
    call(217, file, 0, 0, 0);
    return 1;
}
