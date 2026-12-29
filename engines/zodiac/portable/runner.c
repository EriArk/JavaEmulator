// SPDX-License-Identifier: GPL-3.0-only
// Direct TNA launch. The guest performs its own relocation on the first call.
#include "zodiac.h"
#include "arm.h"
#include <stdarg.h>
#include <stdlib.h>
#include <unistd.h>
#include <zlib.h>

// Retained after stripping so the isolated builder can identify this PIE.
__attribute__((visibility("default"))) const unsigned abyssme_zodiac_portable_v1 = 1;

#if __BYTE_ORDER__ != __ORDER_LITTLE_ENDIAN__
#error The guest bus and handheld protocol require a little-endian host.
#endif

enum { MAX_PRC = 32 << 20, MAX_CODE = 16 << 20, HEAP_END = STACK - (2 << 20) };
_Alignas(8) uint8_t memory[RAM_SIZE];
uint16_t display[PIXELS];
bool trace, scumm;
uint32_t creator;
char title[33];

void packet(int type, const void *data, unsigned length) {
    if (putchar(type) == EOF || fwrite(&length, 4, 1, stdout) != 1 ||
        (length && fwrite(data, 1, length, stdout) != length) || fflush(stdout))
        exit(0);
}

_Noreturn void fail(const char *format, ...) {
    char message[256];
    va_list args;
    va_start(args, format);
    vsnprintf(message, sizeof message, format, args);
    va_end(args);
    fprintf(stderr, "%s\n", message);
    packet('E', message, strlen(message));
    exit(1);
}

static bool fits(uint32_t offset, uint32_t len, uint32_t limit) {
    return offset < limit && len <= limit - offset;
}

void *span(uint32_t address, uint32_t size) {
    if (fits(address - RAM, size, RAM_SIZE)) return memory + (address - RAM);
    if (fits(address - DISPLAY, size, sizeof display)) return (uint8_t *)display + (address - DISPLAY);
    fail("Invalid Zodiac address %08x (length %u, PC %08x)", address, size, arm_registers()[15]);
}

uint32_t read32(uint32_t address) {
    uint32_t v;
    memcpy(&v, span(address, 4), 4);
    return v;
}
uint16_t read16(uint32_t address) {
    uint16_t v;
    memcpy(&v, span(address, 2), 2);
    return v;
}
void write32(uint32_t address, uint32_t value) { memcpy(span(address, 4), &value, 4); }
void write16(uint32_t address, uint16_t value) { memcpy(span(address, 2), &value, 2); }

// Keep allocation metadata outside guest memory. The gaps in this sorted
// list are the free blocks, so free() never has to merge guest pointers.
static struct Block { uint32_t start, size; } blocks[16384];
static uint32_t heap_start;
static unsigned used;

uint32_t reserve(uint32_t size) {
    if (!size || size > HEAP_END - heap_start || used == sizeof blocks / sizeof *blocks) return 0;
    uint32_t start = heap_start;
    unsigned i = 0;
    while (i < used && start + size > blocks[i].start) {
        start = (blocks[i].start + blocks[i].size + 7) & ~7u;
        i++;
    }
    if (start + size > HEAP_END) return 0;
    memmove(blocks + i + 1, blocks + i, (used - i) * sizeof *blocks);
    blocks[i] = (struct Block){start, size};
    used++;
    memset(span(start, size), 0, size);
    return start;
}
void release(uint32_t address) {
    for (unsigned i = 0; i < used; ++i) {
        if (address == blocks[i].start) {
            --used;
            memmove(blocks + i, blocks + i + 1, (used - i) * sizeof *blocks);
            return;
        }
    }
}
uint32_t allocation_size(uint32_t address) {
    for (unsigned i = 0; i < used; ++i)
        if (blocks[i].start == address) return blocks[i].size;
    return 0;
}

static uint32_t be(const uint8_t *p) {
    return (uint32_t)p[0] << 24 | (uint32_t)p[1] << 16 | (uint32_t)p[2] << 8 | p[3];
}
static unsigned short_be(const uint8_t *p) { return (p[0] << 8) | p[1]; }

static struct Resource { uint32_t type, id, handle; } resources[8192];
static size_t resource_count;

// Bind the whole GPL ScummVM client function _TwGfxOpen to the ordinary
// two-argument TwGlue API before it runs. These are application-relative
// symbols in the 0.11.1 Zodiac build. There is no device ROM mapping.
static uint32_t scumm_open;
static void bind_scummvm(const uint8_t *code, uint32_t size) {
    static const struct { uint32_t size, crc, open; } modules[] = {
        {0x102c08, 0x08807674, 0x4a778},  // agi
        {0x158ce0, 0x712a736e, 0x5a994},  // agos
        {0x0e32c8, 0xcd82f1f6, 0x73700},  // cine
        {0x0dff80, 0x7b212582, 0x63754},  // cruise
        {0x1022a8, 0xffcf4525, 0x5793c},  // drascula
        {0x179320, 0xc7108e98, 0xc42ec},  // gob
        {0x0e227c, 0xc9526908, 0x5bc6c},  // igor
        {0x0fec44, 0x5a98fdc2, 0x62a98},  // lure
        {0x1021c4, 0x7525717e, 0x64ab8},  // parallaction
        {0x122c80, 0x39f57e6b, 0x64d58},  // queen
        {0x134a30, 0x8297949b, 0x5967c},  // saga
        {0x2a0e78, 0xd623c864, 0x1b9d80}, // scumm
        {0x0c69b0, 0x8e55e9e0, 0x52b5c},  // sky
        {0x0fa708, 0x84f869a6, 0x664e4},  // sword1
        {0x10d38c, 0xa9501fa7, 0x4ef24},  // sword2
        {0x10b0e8, 0xecbea7b5, 0x638d8},  // touche
    };
    for (unsigned i = 0; i < sizeof modules / sizeof *modules; ++i) {
        if (modules[i].size == size && modules[i].crc == crc32(0, code, size)) {
            scumm_open = CODE + modules[i].open;
            return;
        }
    }
    fail("Expected a ScummVM 0.11.1 Zodiac module");
}

uint32_t resource(uint32_t type, uint16_t id) {
    for (size_t i = 0; i < resource_count; ++i)
        if (resources[i].type == type && resources[i].id == id) return resources[i].handle;
    return 0;
}

static uint32_t load_code(const uint8_t *src, unsigned len, bool compressed) {
    uint8_t *out = span(CODE, MAX_CODE);
    if (compressed) {
        z_stream stream = {.next_in = (Bytef *)src, .avail_in = len,
                           .next_out = out, .avail_out = MAX_CODE};
        if (inflateInit2(&stream, MAX_WBITS + 16) != Z_OK) fail("Cannot initialize gzip");
        int status = inflate(&stream, Z_FINISH);
        inflateEnd(&stream);
        if (status != Z_STREAM_END || stream.avail_in) fail("Invalid or oversized Zodiac ARMZ module");
        len = stream.total_out;
    } else {
        if (len > MAX_CODE) fail("Oversized Zodiac ARMC module");
        memcpy(out, src, len);
    }
    if (len < 72 || memcmp(out + 28, "ANWT", 4) || read32(CODE + 32) != 1 ||
        out[3] != 0xea || ((read32(CODE) & 0xffffff) + 2) * 4 >= len)
        fail("Expected a version 1 Tapwave Native Application");
    if (scumm) bind_scummvm(out, len);
    if (trace) fprintf(stderr, "TNA %s %u bytes, creator %08x\n", compressed ? "ARMZ" : "ARMC", len, creator);
    return len;
}

static void database(const char *path, bool primary) {
    FILE *file = fopen(path, "rb");
    if (!file || fseek(file, 0, SEEK_END)) fail("Cannot open Zodiac database");
    long total = ftell(file);
    if (total < 78 || total > MAX_PRC) fail("Invalid Zodiac database size");
    rewind(file);
    uint8_t *data = malloc(total);
    if (!data || fread(data, 1, total, file) != (size_t)total) fail("Cannot read Zodiac database");
    fclose(file);
    bool res = data[33] & 1;
    unsigned count = short_be(data + 76), stride = res ? 10 : 8;
    unsigned end = 78 + count * stride;
    if (end > (unsigned)total || be(data + 72)) fail("Invalid Zodiac directory");
    if (primary) {
        creator = be(data + 64);
        scumm = creator == SCVM && (be(data + 60) == SCMD || !memcmp(data + 60, "appl", 4));
        if (!res || (!scumm && memcmp(data + 60, "appl", 4)))
            fail("Expected a Zodiac application database");
        memcpy(title, data, 32);
    }
    const uint8_t *module = NULL;
    for (unsigned i = 0; i < count; ++i) {
        const uint8_t *item = data + 78 + i * stride;
        unsigned start = be(item + (res ? 6 : 0));
        if (start < end || start > (unsigned)total) fail("Invalid Zodiac resource offset");
        end = start;
        if (primary && short_be(item + 4) == 1 && (!memcmp(item, "ARMC", 4) || !memcmp(item, "ARMZ", 4))) {
            if (module) fail("Ambiguous Zodiac entry module");
            module = item;
        }
    }
    if (primary && !module) fail("Missing Zodiac ARMC or ARMZ resource 1");
    if (module) {
        unsigned start = be(module + 6);
        unsigned limit = module + 10 == data + 78 + count * 10 ? (unsigned)total : be(module + 16);
        uint32_t size = load_code(data + start, limit - start, module[3] == 'Z');
        heap_start = (CODE + size + 31) & ~31u;
    }
    if (!res && trace) fprintf(stderr, "Record databases are not implemented\n");
    for (unsigned i = 0; res && i < count; ++i) {
        const uint8_t *item = data + 78 + i * 10;
        unsigned start = be(item + 6);
        unsigned limit = i + 1 == count ? (unsigned)total : be(item + 16);
        if (limit == start) continue;
        if (resource_count == sizeof resources / sizeof *resources) fail("Too many Zodiac resources");
        uint32_t loc = reserve(limit - start), handle = reserve(4);
        if (!loc || !handle) fail("Zodiac resources exceed guest memory");
        memcpy(span(loc, limit - start), data + start, limit - start);
        write32(handle, loc);
        resources[resource_count++] = (struct Resource){be(item), short_be(item + 4), handle};
    }
    free(data);
}

static uint32_t bus_read(uint32_t addr, unsigned bytes) {
    addr &= ~(bytes - 1);
    uint32_t value = 0;
    if (fits(addr - RAM, bytes, RAM_SIZE)) {
        // The two-word HLE veneer redirects the client API to our own gate.
        if (bytes == 4 && addr == scumm_open) return 0xe51ff004; // LDR PC, [PC, #-4]
        if (bytes == 4 && addr == scumm_open + 4) return GATES + 350 * 8;
        memcpy(&value, memory + (addr - RAM), bytes);
    } else if (bytes == 4 && addr - GATES < (DAL + 1026) * 8u) {
        // Every synthetic entry is SVC followed by BX LR, with room for prefetch.
        value = (addr & 4) ? 0xe12fff1e : 0xef000000 | ((addr - GATES) >> 3);
    } else if (addr - 0x20000000u < 0x800000u) {
        fail("Direct Zodiac ROM access is unsupported");
    } else if (addr >= 65536) {
        memcpy(&value, span(addr, bytes), bytes);
    }
    return value;
}
static void bus_write(uint32_t address, uint32_t value, unsigned bytes) {
    address &= ~(bytes - 1);
    memcpy(span(address, bytes), &value, bytes);
}

// Leave the interpreter before handling a service. Guest callbacks can then
// run recursively without replacing the interrupted instruction's pipeline.
static int pending;
static bool service(uint32_t number, uint32_t *r) {
    if (number >= DAL + 1024 || r[15] != GATES + number * 8 + 4)
        fail("Unknown Zodiac supervisor call %x at %08x", number, r[15]);
    pending = number;
    arm_suspend();
    return true;
}

uint32_t invoke(uint32_t fn, uint32_t a, uint32_t b, uint32_t c, uint32_t d) {
    static unsigned depth;
    if (++depth > 8 || fn - CODE >= heap_start - CODE) fail("Invalid Zodiac callback %08x", fn);
    uint32_t *r = arm_registers();
    ArmState saved;
    arm_save(&saved);
    r[0] = a;
    r[1] = b;
    r[2] = c;
    r[3] = d;
    r[13] = (r[13] - 64) & ~7u;
    r[14] = GATES + RETURN * 8;
    arm_jump(fn);
    unsigned slices = 0;
    for (;;) {
        pending = -1;
        arm_step(65536, false);
        if (pending == RETURN) break;
        if (pending == CALL68K) fail("This Zodiac program requires 68k callbacks");
        if (pending < 0) {
            if (++slices > 1024 || (r[16] & 31) != 0x10) fail("Zodiac ARM stopped at %08x", r[15]);
            if (!(slices & 7)) pump(0);
            continue;
        }
        slices = 0;
        unsigned id = pending;
        uint32_t args[9] = {r[0], r[1], r[2], r[3]};
        memcpy(args + 4, span(r[13], 20), 20);
        if (trace) fprintf(stderr, "slot %u %08x %08x %08x %08x lr=%08x\n", id,
                           args[0], args[1], args[2], args[3], r[14]);
        r[0] = dispatch(id, args);
        arm_jump(r[14]);
    }
    uint32_t result = r[0];
    if (!arm_restore(&saved)) fail("Cannot resume Zodiac ARM call");
    --depth;
    return result;
}

int main(int argc, char **argv) {
    const char *argument = NULL;
    const char *dir = "ram", *prc = NULL, *extra[64];
    unsigned count = 0;
    for (int i = 1; i < argc; ++i) {
        if (!strcmp(argv[i], "--headless")) continue;
        if (!strcmp(argv[i], "--trace")) trace = true;
#ifndef __ANDROID__
        else if (!strcmp(argv[i], "--scummvm-arg") && i + 1 < argc) argument = argv[++i];
#endif
        else if (!strcmp(argv[i], "--ram") && i + 1 < argc) dir = argv[++i];
        else if (!strcmp(argv[i], "--install") && i + 1 < argc && count < 64) extra[count++] = argv[++i];
        else if (argv[i][0] != '-' && !prc) prc = argv[i];
        else fail("Unexpected Zodiac argument");
    }
    if (!prc) fail("Missing Zodiac game");
    database(prc, true);
    for (unsigned i = 0; i < count; ++i) database(extra[i], false);
    open_storage(dir);
    for (unsigned i = 0; i < SLOTS; ++i) write32(GLUE + 4 * i, GATES + 8 * i);
    ticks();
    init_services(argument);
    arm_begin((ArmBus){bus_read, bus_write, service}, CODE, 0x10, STACK - 128);
    // Palm OS native libraries also dispatch via the Boot and DAL tables.
    uint32_t r9 = STATE + 256;
    arm_registers()[9] = r9;
    write32(r9, r9);
    write32(r9 - 8, RAM + 0x2000);
    write32(r9 - 4, RAM + 0x3000);
    for (unsigned i = 0; i < 1024; ++i) {
        write32(RAM + 0x2000 + i * 4, GATES + (BOOT + i) * 8);
        write32(RAM + 0x3000 + i * 4, GATES + (DAL + i) * 8);
    }
    uint32_t status = invoke(CODE, 0, GLUE, 0, 0);
    if (trace) fprintf(stderr, "TNA init %u\n", status);
    if (status) fail("Zodiac initialization failed (%u)", status);
    status = invoke(CODE, STATE, 0, GATES + CALL68K * 8, 0);
    if (trace) fprintf(stderr, "PilotMain returned %u\n", status);
    if (status) fail("Zodiac application returned %u", status);
    if (!finish_storage()) fail("Cannot complete Zodiac save");
    packet('X', NULL, 0);
    return 0;
}
