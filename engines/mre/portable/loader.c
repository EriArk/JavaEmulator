/* SPDX-License-Identifier: GPL-3.0-only */
// ARM ELF32 loader for MRE VXP files. No guest code is executed
// on the host CPU. All addresses are offsets into the emulated phone.
#include "vm.h"
#include <stdio.h>
#include <stdlib.h>
#include <zlib.h>

enum { ELF32_HEADER = 52, ELF32_PROGRAM = 32, ELF32_SECTION = 40 };

static bool extent(uint32_t start, uint32_t length, uint32_t size) {
    return start <= size && length <= size - start;
}

static bool tag_table(const uint8_t *data, unsigned bytes, unsigned *offset, unsigned *toolchain) {
    if (bytes < 20) return false;
    unsigned end = bytes - 12, p = u32(data + end);
    *offset = p;
    bool found = false;
    for (unsigned i = 0; i < 512 && extent(p, 8, end); ++i) {
        uint32_t tag = u32(data + p), size = u32(data + p + 4);
        p += 8;
        if (!tag) return found && !size;
        if (!extent(p, size, end)) return false;
        if (tag == 0x21) {
            if (size != 4) return false;
            *toolchain = u32(data + p);
            if (*toolchain != 0 && *toolchain != 6) return false;
        }
        if (tag == 0x04 || tag == 0x21) found = true;
        p += size;
    }
    return found && p == end;
}

static bool relocate(const uint8_t *raw, unsigned bytes, unsigned base, unsigned end,
                     const uint8_t *section, unsigned section_count) {
    for (unsigned i = 0; i < section_count; ++i) {
        const uint8_t *h = section + i * ELF32_SECTION;
        if (!(u32(h + 8) & 2)) continue; // only SHF_ALLOC sections affect memory
        if (u32(h + 4) == 4) return false; // SHT_RELA uses explicit addends
        if (u32(h + 4) != 9) continue;
        unsigned off = u32(h + 16), size = u32(h + 20), link = u32(h + 24);
        if (size % 8 || size > 1024 * 1024 || u32(h + 36) != 8 ||
            !extent(off, size, bytes) || link >= section_count) return false;
        const uint8_t *table = section + link * ELF32_SECTION;
        uint32_t symbols = u32(table + 16), length = u32(table + 20);
        if (!extent(symbols, length, bytes)) return false;
        for (unsigned pos = off; pos < off + size; pos += 8) {
            uint32_t target = u32(raw + pos), info = u32(raw + pos + 4);
            unsigned type = info & 255, index = info >> 8;
            if (!type) continue;
            if (target > end - base - 4 || !range(target + base, 4)) return false;
            target += base;
            uint32_t value = read32(target);
            if (type == 23 && !index) { // R_ARM_RELATIVE
                write32(target, value + base);
                continue;
            }
            if (u32(table + 36) != 16 || index >= length / 16) return false;
            const uint8_t *sym = raw + symbols + 16 * index;
            unsigned shndx = u16(sym + 14);
            uint32_t resolved = u32(sym + 4);
            if (!shndx) {
                if ((sym[12] >> 4) != 2) return false; // only undefined WEAK symbols
                resolved = 0;
            } else if (shndx != 0xfff1) resolved += base;
            if (type == 2) write32(target, resolved + value); // ABS32
            else if (type == 21 || type == 22) write32(target, resolved); // GLOB_DAT / JUMP_SLOT
            else return false;
        }
    }
    return true;
}

static bool elf(const uint8_t *data, uint32_t length, unsigned toolchain, uint32_t *entry) {
    if (length < ELF32_HEADER || memcmp(data, "\177ELF\1\1\1", 7) ||
        u32(data + 20) != 1 || u16(data + 40) != ELF32_HEADER || u16(data + 42) != ELF32_PROGRAM)
        return false;
    unsigned type = u16(data + 16), machine = u16(data + 18);
    // Some GCC VXP packagers store EM_NONE and keep the ARM EABI flags.
    if ((type != 2 && type != 3) || (machine != 40 && (machine || !(u32(data + 36) >> 24))))
        return false;
    unsigned offset = u32(data + 28), count = u16(data + 44);
    unsigned sections = u32(data + 32), total = u16(data + 48);
    if (!count || count > 128 || !extent(offset, count * ELF32_PROGRAM, length) ||
        (total && (total > 1024 || u16(data + 46) != ELF32_SECTION ||
                  !extent(sections, total * ELF32_SECTION, length)))) return false;
    uint32_t base = type == 3 ? VM_BASE : 0, start = u32(data + 24);
    // Bit zero selects Thumb. ARM instructions must start on a word boundary.
    unsigned instruction = start & 1 ? 2 : 4;
    if (instruction == 4 && (start & 3)) return false;
    // ARMCC applications use a position-independent code segment linked
    // at 0x8000 and access the read/write region relative to R9.
    bool split = !toolchain && type == 2 && start == 0x8000;
    if (split) base = VM_BASE - 0x8000;
    bool executable = false;
    unsigned end = VM_BASE;
    for (unsigned i = 0; i < count; ++i) {
        const uint8_t *ph = data + offset + i * ELF32_PROGRAM;
        if (u32(ph) != 1) continue; // PT_LOAD
        uint32_t from = u32(ph + 4), address = u32(ph + 8);
        uint32_t file = u32(ph + 16), memory = u32(ph + 20);
        if (file > memory) return false;
        if (!memory) continue;
        if (!extent(from, file, length) ||
            !extent(address, memory, VM_LIMIT - base) || address + base < VM_BASE) return false;
        memcpy(mem(address + base), data + from, file);
        memset(mem(address + base) + file, 0, memory - file);
        if ((u32(ph + 24) & 1) && extent((start & ~1u) - address, instruction, file)) executable = true;
        if (base + address + memory > end) end = base + address + memory;
    }
    if (!executable || end < VM_BASE + 4 || (type == 3 && !total) ||
        (total && !relocate(data, length, base, end, data + sections, total))) return false;
    *entry = base + start;
    vm.image_end = end;
    vm.heap = (end + 15) & ~15u;
    if (split) {
        unsigned rw = 0;
        for (unsigned i = 0; i < total; ++i) {
            const uint8_t *h = data + sections + i * ELF32_SECTION;
            if ((u32(h + 8) & 3) != 3) continue;
            unsigned addr = u32(h + 12), size = u32(h + 20);
            if (!extent(addr, size, VM_SIZE)) return false;
            if (rw < addr + size) rw = addr + size;
        }
        vm.rw_base = vm.heap + 128;
        if (!rw || vm.rw_base + rw > VM_LIMIT) return false;
        vm.heap = (vm.rw_base + rw + 15) & ~15u;
    }
    // Keep the optional resource directory private to this emulated phone.
    // Its record offsets refer to the original VXP file, not virtual addresses.
    unsigned strings = u16(data + 50);
    if (strings && strings < total) {
        const uint8_t *sh = data + sections + strings * ELF32_SECTION;
        unsigned table = u32(sh + 16), bytes = u32(sh + 20);
        if (!extent(table, bytes, length)) return false;
        for (unsigned i = 0; i < total; ++i) {
            const uint8_t *h = data + sections + i * ELF32_SECTION;
            unsigned name = u32(h);
            if (!extent(name, 8, bytes) || memcmp(data + table + name, ".vm_res", 8)) continue;
            unsigned from = u32(h + 16), n = u32(h + 20);
            if (!extent(from, n, length) || !extent(vm.heap, n, VM_LIMIT)) return false;
            vm.resources = vm.heap;
            vm.resource_offset = from;
            vm.resource_size = n;
            memcpy(mem(vm.resources), data + from, n);
            vm.heap = (vm.heap + n + 15) & ~15u;
            break;
        }
    }
    return true;
}

bool vm_load(const char *file, uint32_t *entry, uint32_t *identity) {
    FILE *in = fopen(file, "rb");
    if (!in) return false;
    long size = fseek(in, 0, SEEK_END) ? -1 : ftell(in);
    uint8_t *package = size > 0 && size <= VXP_LIMIT ? malloc(size) : NULL;
    bool ok = package && !fseek(in, 0, SEEK_SET) &&
              fread(package, 1, size, in) == (size_t)size && fgetc(in) == EOF && !ferror(in);
    fclose(in);
    unsigned prefix, toolchain = 6;
    if (ok) ok = tag_table(package, size, &prefix, &toolchain);
    if (ok) {
        *identity = crc32(0, package, size);
        if (package[0] == 0x78) {
            unsigned long bytes = VXP_LIMIT;
            uint8_t *plain = malloc(bytes);
            ok = plain && uncompress(plain, &bytes, package, prefix) == Z_OK && elf(plain, bytes, toolchain, entry);
            free(plain);
        } else ok = elf(package, prefix, toolchain, entry);
    }
    free(package);
    return ok;
}
