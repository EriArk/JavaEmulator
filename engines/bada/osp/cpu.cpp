// SPDX-License-Identifier: GPL-3.0-only
#include "cpu.h"
#include <elf.h>
#include <algorithm>
#include <sstream>

namespace wave {
Cpu::Cpu(Phone& phone) : p(phone) {
    Dynarmic::A32::UserConfig cfg{};
    cfg.callbacks = this;
    cfg.global_monitor = &monitor;
    cfg.arch_version = Dynarmic::A32::ArchVersion::v7;
    cfg.code_cache_size = 32 * 1024 * 1024;
    for (u32 a = Phone::base; a < Phone::ram_end; a += 4096) pages[a >> 12] = p.memory(a, 4096);
    cfg.page_table = &pages;
    cfg.detect_misaligned_access_via_page_table = 16 | 32 | 64;
    cfg.only_detect_misalignment_via_page_table_on_page_boundary = true;
    cfg.check_halt_on_memory_access = true;
    jit = std::make_unique<Dynarmic::A32::Jit>(cfg);
}

std::string_view Phone::string(u32 addr, u32 limit) {
    auto text = reinterpret_cast<const char*>(memory(addr, 1));
    auto end = static_cast<const char*>(memchr(text, 0, std::min(limit, ram_end - addr)));
    require(end, "Unterminated guest string");
    return {text, size_t(end - text)};
}

u32 Phone::allocate(u64 bytes) {
    if (!bytes) bytes = 1;
    if (bytes > ram_end - gate || heap.size() >= 65536) return 0;
    u32 size = u32(bytes + 15) & ~15u;
    u32 at = gate + 0x40000;
    for (auto [start, length] : heap) {
        if (start - at >= size) break;
        at = start + length;
    }
    if (at + size > ram_end - 0x400000) return 0;
    heap[at] = size;
    memset(memory(at, size), 0, size);
    return at;
}

void Phone::release(u32 addr) {
    if (addr) require(heap.erase(addr) == 1, "Invalid OSP heap block");
}

void Phone::link() {
    for (const auto& s : image.segments)
        memcpy(memory(s.vaddr, s.filesz), s.data, s.filesz);
    std::vector<u32> imports;
    for (u32 i = 0; i <= image.imports.size(); ++i) {
        u32 addr = gate + i * 8;
        write(addr, 0xef000000u | i);   // SVC #i
        write(addr + 4, 0xe12fff1eu);   // BX LR
        if (!i) continue;
        const auto& name = image.imports[i - 1];
        if (image.import_is_data[i - 1]) addr = data_symbol(name);
        if (name == "_Jv_RegisterClasses") addr = 0; // absent weak symbol
        imports.push_back(addr);
    }
    for (const auto& rel : image.relocs) {
        auto it = image.sym_to_import.find(rel.symidx);
        u32 v = it == image.sym_to_import.end() ? image.dynsyms[rel.symidx].value : imports.at(it->second);
        if (rel.type == R_ARM_RELATIVE) v = image.bias + read(rel.offset);
        else if (rel.type == R_ARM_ABS32) v += read(rel.offset);
        write(rel.offset, v);
    }
}

void Phone::jump(u32 pc, u32 stack, u32 a, u32 b, u32 c, u32 d) {
    require(image.executable(pc), "Invalid OSP entry address");
    auto& j = *cpu->jit;
    j.ClearExclusiveState();
    j.SetCpsr((pc & 1) ? 0x30 : 0x10);
    j.Regs() = {a,b,c,d,0,0,0,0,0,0,0,0,0,stack,gate,pc & ~1u};
}

bool Phone::execute(bool until_swap) {
    auto& j = *cpu->jit;
    cpu->remaining = until_swap ? 80000000 : 4000000;
    for (unsigned n = 0; n < 200000 && !exited; ++n) {
        cpu->service = UINT32_MAX;
        j.Run();
        auto& r = j.Regs();
        if (cpu->failure) {
            std::ostringstream error;
            error << cpu->failure << " at 0x" << std::hex << cpu->fault << ", PC 0x" << r[15]
                  << " (" << image.nearest_symbol(r[15]) << "), LR 0x" << r[14];
            throw std::runtime_error(error.str());
        }
        if (!cpu->remaining || cpu->service == UINT32_MAX) break;
        u32 id = cpu->service;
        require(id <= image.imports.size() && r[15] == gate + 8 * id + 4, "Unexpected ARM service");
        if (id == 0) return true;
        const auto& name = image.imports[id - 1];
        Args a{r[0],r[1],r[2],r[3]};
        memcpy(a.data() + 4, memory(r[13], 32), 32);
#ifdef OSP_TRACE
        static unsigned calls = 0;
        if (calls++ < 2000) fprintf(stderr, "%08x %.140s %08x %08x %08x %08x\n", r[14], name.c_str(), a[0], a[1], a[2], a[3]);
#endif
        r[0] = dispatch(name, a);
        if (swapped && until_swap) return false;
    }
    require(exited, "OSP callback exceeded its execution budget");
    return true;
}

// OSP callbacks run on a separate guest stack while the worker is suspended.
u32 Phone::invoke(u32 pc, u32 a, u32 b, u32 c, u32 d) {
    auto& j = *cpu->jit;
    auto regs = j.Regs();
    auto ext = j.ExtRegs();
    u32 cpsr = j.Cpsr(), fpscr = j.Fpscr();
    jump(pc, ram_end - 0x200000 - 256, a, b, c, d);
    execute(false);
    u32 value = j.Regs()[0];
    j.SetCpsr(cpsr);
    j.SetFpscr(fpscr);
    j.Regs() = regs;
    j.ExtRegs() = ext;
    return value;
}

float Phone::floating(const Args& args, unsigned n) {
    u32 bits = hard_float() ? cpu->jit->ExtRegs().at(n) : args.at(n);
    float value;
    memcpy(&value, &bits, 4);
    return value;
}
u32 Phone::result(float value) {
    u32 bits;
    memcpy(&bits, &value, 4);
    if (hard_float()) cpu->jit->ExtRegs()[0] = bits;
    return bits;
}
u32 Phone::result(double value) {
    u32 bits[2];
    memcpy(bits, &value, 8);
    if (hard_float()) memcpy(cpu->jit->ExtRegs().data(), bits, 8);
    else cpu->jit->Regs()[1] = bits[1];
    return bits[0];
}
} // namespace wave
