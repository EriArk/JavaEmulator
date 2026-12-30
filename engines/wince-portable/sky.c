/* SPDX-License-Identifier: GPL-3.0-only */
#define _POSIX_C_SOURCE 200809L
#include "sky.h"
#include <pthread.h>
#include <setjmp.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#define FORCE_INLINE inline
#define SB_LIKELY(x) __builtin_expect(!!(x), 1)
#define SB_UNLIKELY(x) __builtin_expect(!!(x), 0)
#define SB_BFE(x, off, bits) ARM7_BFE((x), (off), (bits))
#define printf(...) ((void)0)
#include "arm7.h"
#undef printf

enum { PAGE = 4096, PRESENT = 8, ALL = WCE_READ | WCE_WRITE | WCE_EXEC };
typedef struct {
    uint8_t *bytes;
    uint8_t flags;
} Page;

typedef struct {
    uint32_t first, last;
} Hook;

struct WceCpu {
    arm7_t core;
    Page *tables[1024];
    Hook *hooks;
    size_t count, capacity;
    uint32_t current;
    WceStop fault;
    int error;
    jmp_buf abort_instruction;
};

static Page *lookup(const WceCpu *cpu, uint32_t va) {
    Page *table = cpu->tables[va >> 22];
    return table ? &table[(va >> 12) & 1023] : NULL;
}

static bool fits(uint32_t va, uint32_t size) {
    return (uint64_t)va + size <= UINT64_C(0x100000000);
}

int wce_check(const WceCpu *cpu, uint32_t va, uint32_t size, uint32_t required) {
    if ((required & ~ALL) || !fits(va, size)) return WCE_MEMORY;
    for (uint64_t a = va & ~(PAGE - 1u); size && a < (uint64_t)va + size; a += PAGE) {
        Page *p = lookup(cpu, a);
        if (!p || (p->flags & (PRESENT | required)) != (PRESENT | required)) return WCE_MEMORY;
    }
    return WCE_OK;
}

static bool aligned_range(uint32_t va, uint32_t size) {
    return size && !((va | size) & (PAGE - 1)) && fits(va, size);
}

int wce_map(WceCpu *cpu, uint32_t va, uint32_t size, uint32_t prot) {
    if (!aligned_range(va, size) || (prot & ~ALL)) return WCE_MEMORY;
    /* Reserve metadata first. A rejected overlapping map leaves no partial mapping. */
    for (uint64_t a = va; a < (uint64_t)va + size; a += PAGE) {
        Page **table = &cpu->tables[a >> 22];
        if (!*table && !(*table = calloc(1024, sizeof(Page)))) return WCE_NOMEM;
        if (lookup(cpu, a)->flags) return WCE_MEMORY;
    }
    for (uint64_t a = va; a < (uint64_t)va + size; a += PAGE)
        lookup(cpu, a)->flags = PRESENT | prot;
    return WCE_OK;
}

int wce_unmap(WceCpu *cpu, uint32_t va, uint32_t size) {
    if (!aligned_range(va, size) || wce_check(cpu, va, size, 0)) return WCE_MEMORY;
    for (uint64_t a = va; a < (uint64_t)va + size; a += PAGE) {
        Page *p = lookup(cpu, a);
        free(p->bytes);
        *p = (Page){0};
    }
    return WCE_OK;
}

int wce_protect(WceCpu *cpu, uint32_t va, uint32_t size, uint32_t prot) {
    if (!aligned_range(va, size) || (prot & ~ALL) || wce_check(cpu, va, size, 0))
        return WCE_MEMORY;
    for (uint64_t a = va; a < (uint64_t)va + size; a += PAGE)
        lookup(cpu, a)->flags = PRESENT | prot;
    return WCE_OK;
}

/* PocketHLE 0.3.2 uses an explicit cache flush to publish generated code. */
int wce_make_executable(WceCpu *cpu, uint32_t va, uint32_t size) {
    if (!va || !size) return WCE_OK;
    if (wce_check(cpu, va, size, 0)) return WCE_MEMORY;
    for (uint64_t a = va & ~(PAGE - 1u); a < (uint64_t)va + size; a += PAGE)
        lookup(cpu, a)->flags |= WCE_EXEC;
    return WCE_OK;
}

int wce_read(const WceCpu *cpu, uint32_t va, uint8_t *dst, uint32_t size) {
    if (wce_check(cpu, va, size, 0)) return WCE_MEMORY;
    while (size) {
        Page *p = lookup(cpu, va);
        uint32_t off = va % PAGE, n = PAGE - off;
        if (n > size) n = size;
        if (p->bytes) memcpy(dst, p->bytes + off, n);
        else memset(dst, 0, n);
        dst += n;
        va += n;
        size -= n;
    }
    return WCE_OK;
}

int wce_write(WceCpu *cpu, uint32_t va, const uint8_t *src, uint32_t size) {
    if (wce_check(cpu, va, size, 0)) return WCE_MEMORY;
    while (size) {
        Page *p = lookup(cpu, va);
        uint32_t off = va % PAGE, n = PAGE - off;
        if (n > size) n = size;
        if (!p->bytes && !(p->bytes = calloc(1, PAGE))) return WCE_NOMEM;
        memcpy(p->bytes + off, src, n);
        src += n;
        va += n;
        size -= n;
    }
    return WCE_OK;
}

/* SkyEmu callbacks have no error return. Unwind only the current C slice,
 * never a Rust frame. A fault is terminal for that guest instruction. */
static _Noreturn void fault(WceCpu *cpu, int code, uint32_t va, uint32_t size) {
    cpu->fault = (WceStop){va, size};
    cpu->error = code;
    longjmp(cpu->abort_instruction, 1);
}

static void unsupported(void *user) {
    WceCpu *cpu = user;
    fault(cpu, WCE_OPCODE, cpu->current, arm7_get_thumb_bit(&cpu->core) ? 2 : 4);
}

static uint32_t load(WceCpu *cpu, uint32_t va, unsigned bytes, unsigned access) {
    Page *p = lookup(cpu, va);
    if (!p || !(p->flags & access)) fault(cpu, WCE_MEMORY, va, bytes);
    if (!p->bytes) return 0;
    /* Aligned ARM9 bus accesses. The instruction handlers rotate LDR data. */
    uint8_t *src = p->bytes + ((va % PAGE) & ~(bytes - 1));
    uint32_t value = src[0];
    if (bytes >= 2) value |= (uint32_t)src[1] << 8;
    if (bytes == 4) value |= (uint32_t)src[2] << 16 | (uint32_t)src[3] << 24;
    return value;
}

static void store(WceCpu *cpu, uint32_t va, uint32_t value, unsigned bytes) {
    Page *p = lookup(cpu, va);
    if (!p || !(p->flags & WCE_WRITE)) fault(cpu, WCE_MEMORY, va, bytes);
    if (!p->bytes && !(p->bytes = calloc(1, PAGE))) fault(cpu, WCE_NOMEM, va, bytes);
    uint8_t *dst = p->bytes + ((va % PAGE) & ~(bytes - 1));
    for (unsigned i = 0; i < bytes; i++) dst[i] = value >> (8 * i);
}

static uint8_t read8(void *u, uint32_t a) { return load(u, a, 1, WCE_READ); }
static uint32_t read16(void *u, uint32_t a) { return load(u, a, 2, WCE_READ); }
static uint32_t read32(void *u, uint32_t a) { return load(u, a, 4, WCE_READ); }
static uint32_t read_seq(void *u, uint32_t a, bool seq) {
    (void)seq;
    return read32(u, a);
}
static void write8(void *u, uint32_t a, uint8_t v) { store(u, a, v, 1); }
static void write16(void *u, uint32_t a, uint16_t v) { store(u, a, v, 2); }
static void write32(void *u, uint32_t a, uint32_t v) { store(u, a, v, 4); }

static void init_decoder(void) {
    /* Only the decoded handler tables are shared, read-only after this call. */
    (void)arm7_init(NULL);
}

WceCpu *wce_new(void) {
    static pthread_once_t once = PTHREAD_ONCE_INIT;
    pthread_once(&once, init_decoder);
    WceCpu *cpu = calloc(1, sizeof(*cpu));
    if (!cpu) return NULL;
    arm7_t *arm = &cpu->core;
    arm->user_data = cpu;
    arm->registers[CPSR] = 0x10;
    arm->read8 = read8;
    arm->read16 = read16;
    arm->read32 = read32;
    arm->read32_seq = read_seq;
    arm->write8 = write8;
    arm->write16 = write16;
    arm->write32 = write32;
    arm->trigger_breakpoint = unsupported;
    return cpu;
}

void wce_free(WceCpu *cpu) {
    if (!cpu) return;
    for (unsigned i = 0; i < 1024; i++) {
        if (!cpu->tables[i]) continue;
        for (unsigned j = 0; j < 1024; j++) free(cpu->tables[i][j].bytes);
        free(cpu->tables[i]);
    }
    free(cpu->hooks);
    free(cpu);
}

static bool app_mode(uint32_t flags) {
    unsigned mode = flags & 31;
    return mode == 0x10 || mode == 0x1f;
}

int wce_set(WceCpu *cpu, uint32_t reg, uint32_t value) {
    if (reg > CPSR || (reg == CPSR && !app_mode(value))) return WCE_INVALID;
    if (reg == PC) {
        arm7_set_thumb_bit(&cpu->core, value & 1);
        value &= ~1u;
    }
    cpu->core.registers[reg] = value;
    return WCE_OK;
}

uint32_t wce_get(const WceCpu *cpu, uint32_t reg) {
    return reg <= CPSR ? cpu->core.registers[reg] : 0;
}

/* The export pool contains runs of trapped thunks separated by native code.
 * Keep a sorted union of inclusive intervals without filling in those gaps. */
static size_t first_hook(const WceCpu *cpu, uint32_t va) {
    size_t lo = 0, hi = cpu->count;
    while (lo < hi) {
        size_t mid = lo + (hi - lo) / 2;
        if (cpu->hooks[mid].last < va) lo = mid + 1;
        else hi = mid;
    }
    return lo;
}

int wce_hook(WceCpu *cpu, uint32_t first, uint32_t last) {
    if (first > last) return WCE_INVALID;
    size_t i = first_hook(cpu, first), j = i;
    while (j < cpu->count && cpu->hooks[j].first <= last) {
        if (cpu->hooks[j].first < first) first = cpu->hooks[j].first;
        if (cpu->hooks[j].last > last) last = cpu->hooks[j].last;
        j++;
    }
    if (i == j && cpu->count == cpu->capacity) {
        if (cpu->capacity > SIZE_MAX / sizeof(Hook) / 2) return WCE_NOMEM;
        size_t cap = cpu->capacity ? cpu->capacity * 2 : 16;
        Hook *hooks = realloc(cpu->hooks, cap * sizeof(Hook));
        if (!hooks) return WCE_NOMEM;
        cpu->hooks = hooks;
        cpu->capacity = cap;
    }
    memmove(cpu->hooks + i + 1, cpu->hooks + j, (cpu->count - j) * sizeof(Hook));
    cpu->hooks[i] = (Hook){first, last};
    cpu->count = cpu->count - (j - i) + 1;
    return WCE_OK;
}

/* ARMv5TE SMLALxy. SkyEmu sign-extends RdLo before combining it with
 * RdHi, replacing the high word whenever bit 31 of the low word is set.
 * Only the selected halfwords are signed. Accumulation wraps at 64 bits. */
static void smlal_halfwords(arm7_t *arm, uint32_t op) {
    unsigned hi = (op >> 16) & 15, lo = (op >> 12) & 15;
    unsigned rs = (op >> 8) & 15, rm = op & 15;
    if ((op >> 28) == 15 || hi == lo || hi == PC || lo == PC || rs == PC || rm == PC) {
        unsupported(arm->user_data);
        return;
    }
    int32_t a = (int16_t)(arm7_reg_read(arm, rm) >> ((op & 0x20) ? 16 : 0));
    int32_t b = (int16_t)(arm7_reg_read(arm, rs) >> ((op & 0x40) ? 16 : 0));
    uint64_t acc = ((uint64_t)arm7_reg_read(arm, hi) << 32) | arm7_reg_read(arm, lo);
    acc += (uint64_t)(a * b);
    arm7_reg_write(arm, lo, (uint32_t)acc);
    arm7_reg_write(arm, hi, (uint32_t)(acc >> 32));
    arm->i_cycles++;
}

/* Dispatch one validated fetch at a time. SkyEmu's normal pipeline reads
 * ahead across page boundaries and uses the same bus for LDM and fetch.
 * A CE hook must fire before execution, even at the last word in a page. */
static void execute(WceCpu *cpu, uint32_t opcode, bool thumb) {
    arm7_t *arm = &cpu->core;
    arm->registers[PC] += thumb ? 2 : 4;
    arm7_handler_t handler;
    if (thumb) {
        handler = arm9t_lookup_table[opcode >> 8];
        if (!handler || handler == arm7t_unknown || handler == arm7t_soft_interrupt ||
            (opcode >> 8) == 0xde) unsupported(cpu);
        /* Thumb LDMIA loads the base from memory when it is in the list.
         * arm9t_mult_ldst always requests writeback. Use the same block
         * transfer with W clear so the end address cannot replace that load. */
        if ((opcode & 0xf800u) == 0xc800u) {
            unsigned base = (opcode >> 8) & 7u;
            if (opcode & (1u << base)) {
                opcode = 0xe8900000u | (base << 16) | (opcode & 0xffu);
                handler = arm9_block_transfer;
            }
        }
    } else {
        if (!arm7_check_cond_code(arm, opcode)) return;
        /* ARMv5TE PLD is a non-faulting cache hint. The ARM9 table otherwise
         * treats it as LDRB into PC. Only the register form fixes bit 4. */
        if ((opcode & 0xff70f000u) == 0xf550f000u ||
            (opcode & 0xff70f010u) == 0xf750f000u) return;
        handler = arm9_lookup_table[((opcode >> 4) & 15) | ((opcode >> 16) & 0xff0)];
        if (!handler || handler == arm7_undefined || handler == arm7_software_interrupt ||
            handler == arm7_coproc_reg_transfer || handler == arm7_coproc_data_op ||
            handler == arm7_coproc_data_transfer) unsupported(cpu);
        if (handler == arm9_signed_halfword_multiply && ((opcode >> 21) & 3) == 2)
            handler = smlal_halfwords;
    }
    handler(arm, opcode);
    /* Finish every register in a multiword transfer before yielding. */
    while (arm->phased_op_id == ARM_PHASED_BLOCK_TRANSFER)
        arm9_block_transfer(arm, arm->phased_opcode);
    if (!app_mode(arm->registers[CPSR])) unsupported(cpu);
    arm->registers[PC] &= arm7_get_thumb_bit(arm) ? ~1u : ~3u;
}

static uint64_t monotonic_us(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000 + ts.tv_nsec / 1000;
}

static int run_slice(WceCpu *cpu, uint64_t budget, uint64_t timeout_us, WceStop *stop) {
    uint64_t began = timeout_us ? monotonic_us() : 0;
    for (uint64_t n = 0; !budget || n < budget; n++) {
        if (timeout_us && n && !(n % 256) && monotonic_us() - began >= timeout_us) break;
        uint32_t pc = cpu->current = cpu->core.registers[PC];
        bool thumb = arm7_get_thumb_bit(&cpu->core);
        uint32_t op = load(cpu, pc, thumb ? 2 : 4, WCE_EXEC);
        size_t i = first_hook(cpu, pc);
        if (i < cpu->count && cpu->hooks[i].first <= pc) {
            *stop = (WceStop){pc, 0};
            return WCE_HOOK;
        }
        execute(cpu, op, thumb);
    }
    return WCE_LIMIT;
}

int wce_run(WceCpu *cpu, uint32_t start, uint64_t budget, uint64_t timeout_us, WceStop *stop) {
    *stop = (WceStop){0};
    if (!(start & 1) && (start & 2)) return WCE_INVALID;
    wce_set(cpu, PC, start);
    if (setjmp(cpu->abort_instruction)) {
        cpu->core.registers[PC] = cpu->current;
        cpu->core.phase = cpu->core.phased_op_id = 0;
        *stop = cpu->fault;
        return cpu->error;
    }
    return run_slice(cpu, budget, timeout_us, stop);
}
