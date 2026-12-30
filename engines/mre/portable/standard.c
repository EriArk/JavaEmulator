/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <stdio.h>
#include <stdlib.h>

// Keep allocation metadata outside guest RAM. A guest address is never a
// host pointer, including after restoring a saved phone session.
bool vm_allocations_valid(const Machine *m) {
    if (m->count > BLOCKS) return false;
    uint32_t end = m->heap;
    for (unsigned i = 0; i < m->count; ++i) {
        Allocation b = m->blocks[i];
        if (!b.size || b.size > VM_LIMIT || b.address < end || b.address > VM_LIMIT - b.size ||
            ((b.address | b.size) & 7)) return false;
        end = b.address + b.size;
    }
    return true;
}

uint32_t vm_alloc(uint32_t size) {
    if (vm.count >= BLOCKS || !size || size > VM_SIZE) return 0;
    size = (size + 7) & ~7u;
    uint32_t at = vm.heap;
    for (unsigned i = 0; i <= vm.count; ++i) {
        Allocation *block = vm.blocks + i;
        uint32_t limit = i == vm.count ? VM_LIMIT : block->address;
        if (limit - at >= size) {
            memmove(block + 1, block, (vm.count - i) * sizeof(*block));
            *block = (Allocation){at, size};
            ++vm.count;
            memset(mem(at), 0, size);
            return at;
        }
        if (i < vm.count) at = block->address + block->size;
    }
    return 0;
}

static bool surface(uint32_t address) {
    for (unsigned i = 0; i < LAYERS; ++i)
        if (vm.layer[i].data == address) return true;
    return false;
}

void vm_free(uint32_t addr) {
    if (!addr || surface(addr)) return;
    for (unsigned i = 0; i < vm.count; ++i) {
        Allocation *b = vm.blocks + i;
        if (b->address != addr) continue;
        memmove(b, b + 1, (--vm.count - i) * sizeof(*b));
        vm.blocks[vm.count] = (Allocation){0};
        return;
    }
}

uint32_t vm_resize(uint32_t addr, uint32_t bytes) {
    if (!addr) return vm_alloc(bytes);
    if (surface(addr)) return 0;
    if (!bytes) { vm_free(addr); return 0; }
    for (unsigned i = 0; i < vm.count; ++i) {
        Allocation b = vm.blocks[i];
        if (b.address != addr) continue;
        if (bytes <= b.size) return addr;
        uint32_t next = vm_alloc(bytes);
        if (next) {
            memcpy(mem(next), mem(addr), b.size);
            vm_free(addr);
        }
        return next;
    }
    return 0;
}

unsigned vm_length(uint32_t addr, unsigned unit) {
    if (!range(addr, unit)) return 0;
    unsigned available = (VM_TOP - addr) / unit, n = 0;
    while (n < available && n < 65536 && (unit == 1 ? mem(addr)[n] : read16(addr + n * 2))) ++n;
    return n;
}

static bool wide_length(uint32_t addr, unsigned *length) {
    *length = vm_length(addr, 2);
    return range(addr, 2 * (*length + 1)) && !read16(addr + 2 * *length);
}

static int wide_string(Service id, uint32_t dst, uint32_t src) {
    unsigned left = 0, right;
    if (!wide_length(src, &right) || (id != API_wstrcpy && !wide_length(dst, &left))) return -1;
    if (id == API_wstrcmp) {
        for (unsigned i = 0; i < left && i < right; ++i) {
            int delta = read16(dst + 2 * i) - read16(src + 2 * i);
            if (delta) return delta;
        }
        return (int)left - (int)right;
    }
    if (!range(dst, 2 * (left + right + 1))) return -1;
    memmove(mem(dst + 2 * left), mem(src), 2 * (right + 1));
    return left + right;
}

static unsigned convert(uint32_t dst, unsigned size, uint32_t src, bool wide) {
    unsigned step = wide ? 2 : 1, input = wide ? 1 : 2;
    if (!range(dst, size) || !range(src, input) || size < step) return 0;
    unsigned n = 0, length = vm_length(src, input);
    while (n < length && (n + 2) * step <= size) {
        if (wide) write16(dst + 2 * n, mem(src)[n]);
        else {
            uint16_t c = read16(src + 2 * n);
            mem(dst)[n] = c < 128 ? c : '?';
        }
        ++n;
    }
    memset(mem(dst) + n * step, 0, step);
    return n * step;
}

// Interpret only supported guest conversions. Never supply an untrusted
// format string, argument list or pointer to a host printf function.
static int format(const uint32_t *a, bool list) {
    char out[1024];
    unsigned n = 0, argument = 0;
    unsigned length = vm_length(a[1], 1);
    if (!length || length >= sizeof(out)) return -1;
    const char *fmt = (const char *)mem(a[1]);
    for (unsigned i = 0; i < length; ++i) {
        if (n >= sizeof(out) - 1) return -1;
        if (fmt[i] != '%') { out[n++] = fmt[i]; continue; }
        if (++i >= length) return -1;
        if (fmt[i] == '%') { out[n++] = '%'; continue; }
        bool plus = false, zero = false;
        while (i < length && (fmt[i] == '+' || fmt[i] == '0')) {
            if (fmt[i] == '+') plus = true;
            else zero = true;
            ++i;
        }
        unsigned width = 0;
        while (i < length && fmt[i] >= '0' && fmt[i] <= '9') {
            width = width * 10 + (fmt[i++] - '0');
            if (width > 256) return -1;
        }
        int precision = -1;
        if (i < length && fmt[i] == '.') {
            precision = 0;
            ++i;
            while (i < length && fmt[i] >= '0' && fmt[i] <= '9') {
                precision = precision * 10 + fmt[i++] - '0';
                if (precision > 20) return -1;
            }
        }
        unsigned longs = 0;
        while (i < length && fmt[i] == 'l' && longs < 2) { ++longs; ++i; }
        if (i >= length) return -1;
        if (plus && !strchr("difg", fmt[i])) return -1;
        bool wide = longs == 2 || fmt[i] == 'f' || fmt[i] == 'g';
        // EABI aligns 64-bit arguments to even word boundaries.
        if (wide && ((argument + (list ? a[2] / 4 : 0)) & 1)) ++argument;
        unsigned words = wide ? 2 : 1;
        if (argument + words > (list ? 32u : 6u)) return -1;
        uint64_t raw = 0;
        if (list) {
            if (!range(a[2], (argument + words) * 4)) return -1;
            memcpy(&raw, mem(a[2] + argument * 4), words * 4);
        } else memcpy(&raw, a + 2 + argument, words * 4);
        argument += words;
        uint32_t v = raw;
        char number[384];
        const char *value = number;
        // For signed numbers, put zero padding after the sign. Only the
        // bounded width and precision reach these fixed host conversions.
        int pad = zero ? (int)width : 0;
        int bytes;
        switch (fmt[i]) {
            case 'd': case 'i':
                bytes = snprintf(number, sizeof(number), plus ? "%+0*lld" : "%0*lld",
                                 pad, wide ? (long long)raw : (int32_t)v);
                break;
            case 'u': bytes = snprintf(number, sizeof(number), "%llu", (unsigned long long)raw); break;
            case 'f': case 'g': {
                double d;
                memcpy(&d, &raw, sizeof(d));
                bytes = fmt[i] == 'f' ? snprintf(number, sizeof(number), plus ? "%+0*.*f" : "%0*.*f", pad, precision, d)
                                      : snprintf(number, sizeof(number), plus ? "%+0*.*g" : "%0*.*g", pad, precision, d);
                break;
            }
            case 'x': bytes = snprintf(number, sizeof(number), "%x", v); break;
            case 'X': bytes = snprintf(number, sizeof(number), "%X", v); break;
            case 'c': number[0] = v; bytes = 1; break;
            case 's':
                if (!range(v, 1)) return -1;
                value = (const char *)mem(v);
                bytes = vm_length(v, 1);
                break;
            default: return -1;
        }
        if (bytes < 0 || (value == number && (unsigned)bytes >= sizeof(number)) ||
            n + bytes >= sizeof(out) || n + width >= sizeof(out)) return -1;
        while (width > (unsigned)bytes) {
            out[n++] = zero ? '0' : ' ';
            --width;
        }
        memcpy(out + n, value, bytes);
        n += bytes;
    }
    if (!range(a[0], n + 1)) return -1;
    out[n] = 0;
    memcpy(mem(a[0]), out, n + 1);
    return n;
}

static int scan_number(const uint32_t *a) {
    unsigned length = vm_length(a[0], 1);
    // The SDK wrapper passes a guest va_list, including its output pointer.
    uint32_t dst = read32(a[2]);
    if (!length || length > 127 || !range(a[1], 3)) return 0;
    char input[128];
    memcpy(input, mem(a[0]), length);
    input[length] = 0;
    char *end;
    if (range(a[1], 4) && !memcmp(mem(a[1]), "%lf", 4) && range(dst, 8)) {
        double number = strtod(input, &end);
        if (end == input) return 0;
        memcpy(mem(dst), &number, 8);
    } else if (!memcmp(mem(a[1]), "%d", 3) && range(dst, 4)) {
        long number = strtol(input, &end, 10);
        if (end == input) return 0;
        write32(dst, number);
    } else return 0;
    return 1;
}

uint32_t standard(Service id, const uint32_t *a) {
    switch (id) {
        case API_malloc: case API_calloc: return vm_alloc(a[0]);
        case API_free: vm_free(a[0]); return 0;
        case API_realloc: return vm_resize(a[0], a[1]);
        case API_memcpy: case API_memmove: case API_memset: case API_memcmp: {
            if (!range(a[0], a[2]) || (id != API_memset && !range(a[1], a[2]))) return 0;
            if (id == API_memcmp) return memcmp(mem(a[0]), mem(a[1]), a[2]);
            if (id == API_memset) memset(mem(a[0]), a[1], a[2]);
            else memmove(mem(a[0]), mem(a[1]), a[2]);
            return a[0];
        }
        case API_rand:
            vm.random = vm.random * 1103515245u + 12345;
            return (vm.random >> 16) & 32767;
        case API_srand: vm.random = a[0]; return 0;
        case API_wstrlen: return vm_length(a[0], 2);
        case API_wstrcpy: case API_wstrcat: case API_wstrcmp:
            return wide_string(id, a[0], a[1]);
        case API_strlen: return vm_length(a[0], 1);
        case API_ascii_to_ucs2: case API_gb2312_to_ucs2:
            return convert(a[0], a[1], a[2], true);
        case API_ucs2_to_ascii: return convert(a[0], a[1], a[2], false);
        case API_sprintf: case API_vsprintf: return format(a, id == API_vsprintf);
        case API_sscanf: return scan_number(a);
        default: return -1;
    }
}
