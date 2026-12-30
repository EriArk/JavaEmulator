/* SPDX-License-Identifier: GPL-3.0-only */
#include "machine.h"
#include <stdio.h>
#include <string.h>
#include <strings.h>
#include <zlib.h>

// Little-endian, fixed-width, no interpreter pointers. Bump the version on
// any change to the state layout or emulated system service addresses.
typedef struct {
    uint32_t magic, version, kind, source, boot, card, bytes, checksum;
} Header;
_Static_assert(sizeof(Header) == 32, "GP32 state header");
static Header session;
enum { FIRMWARE = 1, SMARTMEDIA, HOMEBREW, HOMEBREW_CARD };

static size_t image(const char *path, uint8_t *out, size_t capacity) {
    FILE *file = fopen(path, "rb");
    if (!file) return 0;
    size_t size = fread(out, 1, capacity, file);
    if (fgetc(file) != EOF || ferror(file)) size = 0;
    fclose(file);
    return size;
}

static bool firmware(const char *path) {
    size_t size = image(path, gp_boot, sizeof(gp_boot));
    uint32_t vector;
    memcpy(&vector, gp_boot, sizeof(vector));
    return size >= 32 && ((vector & 0x0e000000) == 0x0a000000 ||
                          (vector & 0x0f7ff000) == 0x051ff000);
}

static uint32_t homebrew(const char *path, uint32_t *id) {
    size_t size = image(path, gp.ram, sizeof(gp.ram));
    if (size < 32) return 0;
    uint32_t words[5];
    memcpy(words, gp.ram, sizeof(words));
    uint32_t base = words[1];
    if ((words[0] & 0xff000000) != 0xea000000 || (base & 3) ||
        base - GP_RAM > GP_RAM_SIZE - size ||
        words[2] < base || words[2] > base + size ||
        words[3] < base || words[4] < words[3] || words[4] > GP_RAM + GP_RAM_SIZE)
        return 0;
    *id = crc32(0, gp.ram, size);
    if (base != GP_RAM) {
        memmove(gp.ram + (base - GP_RAM), gp.ram, size);
        memset(gp.ram, 0, base - GP_RAM);
    }
    return base;
}

bool gp_open(const char *path, const char *saves) {
    if (session.kind || !path || !saves) return false;
    const char *ext = strrchr(path, '.');
    if (!ext) return false;
    memset(&gp, 0, sizeof(gp));
    memset(gp_boot, 0, sizeof(gp_boot));
    uint32_t kind, entry = 0, source = 0;
    if (!strcasecmp(ext, ".bin")) {
        if (!firmware(path)) return false;
        kind = FIRMWARE;
    } else if (!strcasecmp(ext, ".smc")) {
        char file[4096];
        if (snprintf(file, sizeof(file), "%s/../../system/gp32166m.bin", saves)
                >= (int)sizeof(file) || !firmware(file) || !card_open(path, saves)) return false;
        kind = SMARTMEDIA;
    } else if (!strcasecmp(ext, ".gxb") || !strcasecmp(ext, ".fxe")) {
        entry = homebrew(path, &source);
        if (!entry || !card_open_homebrew(saves)) return false;
        kind = card_present() ? HOMEBREW_CARD : HOMEBREW;
    } else return false;
    gp_begin(entry);
    session = (Header){0x32335047, 1, kind, source, crc32(0, gp_boot, sizeof(gp_boot)),
                       0, sizeof(gp), 0};
    return true;
}

void gp_close(void) {
    card_close();
    session = (Header){0};
}

size_t retro_serialize_size(void) {
    return session.kind ? sizeof(Header) + sizeof(gp) : 0;
}

bool retro_serialize(void *out, size_t bytes) {
    if (!out || !session.kind || bytes != retro_serialize_size() || !card_checkpoint()) return false;
    Header h = session;
    h.card = card_crc();
    arm_save(&gp.cpu);
    h.checksum = crc32(0, (const uint8_t *)&gp, sizeof(gp));
    memcpy(out, &h, sizeof(h));
    memcpy((uint8_t *)out + sizeof(h), &gp, sizeof(gp));
    return true;
}

bool retro_unserialize(const void *in, size_t bytes) {
    if (!in || !session.kind || bytes != retro_serialize_size()) return false;
    Header h;
    memcpy(&h, in, sizeof(h));
    const uint8_t *payload = (const uint8_t *)in + sizeof(h);
    // Do not roll back persistent media when a newer card save exists.
    if (h.magic != session.magic || h.version != session.version || h.kind != session.kind ||
        h.source != session.source || h.boot != session.boot || h.bytes != sizeof(gp) ||
        h.card != card_crc() || h.checksum != crc32(0, payload, sizeof(gp))) return false;
    // Only examine the fixed-size control data before committing the RAM image.
    // Copy fields separately to allow unaligned buffers from host tools.
    ArmState cpu;
    memcpy(&cpu, payload + offsetof(GpBoard, cpu), sizeof(cpu));
#define READ(field) __typeof__(gp.field) field; memcpy(&field, payload + offsetof(GpBoard, field), sizeof(field))
    READ(direct);
    READ(depth);
    READ(cpuPhase);
    READ(peripheralPhase);
    READ(audioPhase);
    READ(dma);
    READ(nand);
#undef READ
    if (direct != gp.direct || (depth != 0 && depth != 8 && depth != 16) ||
        cpuPhase >= 88200 || peripheralPhase >= 44100 || audioPhase >= 44100ull * 32 * 384 ||
        nand.column > GP_PAGE || nand.cycles > 5 || nand.area > 512) return false;
    for (unsigned i = 3; i < 32; i += 8) if (dma[i] > 0xfffff) return false;
    if (!arm_restore(&cpu)) return false;
    memcpy(&gp, payload, sizeof(gp));
    return true;
}
