/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "mre.h"
#include "../../arm/sky/arm.h"
#include <string.h>

enum {
    VM_BASE = 0x100000, VM_SIZE = 8 * 1024 * 1024, VM_TOP = VM_BASE + VM_SIZE,
    STACK_BYTES = 256 * 1024, VM_LIMIT = VM_TOP - STACK_BYTES,
    VM_GATE = 0xff0000, VXP_LIMIT = 32 * 1024 * 1024,
    SOUND_FRAMES = 16 * 44100, LAYERS = 16, TIMERS = 32, BLOCKS = 1024
};

typedef struct {
    uint32_t address, size;
} Allocation;
typedef struct {
    int32_t x, y;
    // Valid widths were 1..1024. The upper two bytes of that little-endian
    // word are zero in earlier states, preserving ordinary layers on load.
    int16_t width;
    uint8_t prefix, owner;
    int32_t height, transparent;
    uint32_t data;
} Layer;
_Static_assert(sizeof(Layer) == 24, "Keep the original checkpoint layout");
typedef struct {
    uint32_t period, callback;
    uint64_t next;
} Timer;

typedef struct {
    uint32_t rate, frames;
    uint16_t channels, width;
} WaveFormat;

// Length and position count 44.1 kHz output frames. For longer WAVs the
// same slot holds the original PCM, with no host decoder or open file.
typedef struct {
    uint32_t length, position, callback, paused, volume;
    union {
        int16_t stereo[2 * SOUND_FRAMES];
        struct {
            WaveFormat format;
            uint8_t data[4 * SOUND_FRAMES - sizeof(WaveFormat)];
        } wave;
    };
} Voice;
_Static_assert(sizeof(Voice) == 20 + 4 * SOUND_FRAMES, "Keep the original voice size");

typedef struct {
    ArmState cpu;
    Voice voice;
    uint32_t image_end, rw_base, heap, count, random;
    uint32_t resources, resource_size, resource_offset;
    Allocation blocks[BLOCKS];
    uint32_t system, key, pen;
    Timer timer[TIMERS];
    uint64_t elapsed;
    int32_t clip[4];
    uint32_t foreground, current;
    Layer layer[LAYERS];
    uint16_t frame[MRE_HEIGHT * MRE_WIDTH];
    uint8_t ram[VM_SIZE];
} Machine;

extern Machine vm;
static inline uint32_t u32(const void *p) {
    uint32_t v;
    memcpy(&v, p, 4);
    return v;
}
static inline uint16_t u16(const void *p) {
    uint16_t v;
    memcpy(&v, p, 2);
    return v;
}
static inline bool range(uint32_t addr, uint32_t bytes) {
    return bytes <= VM_SIZE && addr - VM_BASE <= VM_SIZE - bytes;
}
static inline uint8_t *mem(uint32_t addr) { return vm.ram + (addr - VM_BASE); }
static inline uint32_t read32(uint32_t addr) { return range(addr, 4) ? u32(mem(addr)) : 0; }
static inline uint16_t read16(uint32_t addr) { return range(addr, 2) ? u16(mem(addr)) : 0; }
static inline void write32(uint32_t addr, uint32_t value) {
    if (range(addr, 4)) memcpy(mem(addr), &value, 4);
}
static inline void write16(uint32_t addr, uint16_t value) {
    if (range(addr, 2)) memcpy(mem(addr), &value, 2);
}
static inline bool program(uint32_t addr) {
    return addr >= VM_BASE && addr < vm.image_end;
}

uint32_t vm_alloc(uint32_t bytes);
void vm_free(uint32_t addr);
uint32_t vm_resize(uint32_t addr, uint32_t bytes);
bool vm_allocations_valid(const Machine *m);
bool vm_load(const char *file, uint32_t *entry, uint32_t *identity);
void vm_fail(const char *message);
