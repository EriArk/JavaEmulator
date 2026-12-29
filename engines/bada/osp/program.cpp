// SPDX-License-Identifier: GPL-3.0-only
#include "program.h"
#include "symbols.inc"
#include <algorithm>
#include <optional>
#include <string_view>

namespace wave {
namespace {
bool span(size_t at, size_t count, size_t end) {
    return at <= end && count <= end - at;
}
template<class T> T field(const std::vector<u8>& data, size_t at) {
    require(span(at, sizeof(T), data.size()), "Truncated ELF field");
    T result;
    memcpy(&result, data.data() + at, sizeof(T));
    return result;
}

struct Attributes {
    const u8* data;
    size_t at, end;
    u32 leb() {
        u32 result = 0;
        for (unsigned shift = 0; shift <= 28; shift += 7) {
            require(at < end, "Truncated ARM attribute");
            u8 b = data[at++];
            require(shift != 28 || b < 16, "Large ARM attribute");
            result |= (b & 127u) << shift;
            if (!(b & 128)) return result;
        }
        throw std::runtime_error("Invalid ARM attribute");
    }
    std::string_view text() {
        size_t start = at;
        while (at < end && data[at]) ++at;
        require(at < end, "Unterminated ARM attribute");
        return {reinterpret_cast<const char*>(data + start), at++ - start};
    }
    Attributes record(size_t start) {
        require(span(at, 4, end), "Short ARM record");
        u32 size;
        memcpy(&size, data + at, 4);
        require(size >= at - start + 4 && span(start, size, end), "ARM record bounds");
        Attributes child{data, at + 4, start + size};
        at = child.end;
        return child;
    }
    // AAELF32 Addenda, Tag_File and Tag_ABI_VFP_args. Tag_ABI_HardFP_use
    // describes instructions and does not determine the call convention.
    void read(std::optional<bool>& vfp) {
        require(at < end && data[at++] == 'A', "Unsupported ARM attributes");
        while (at < end) {
            auto vendor = record(at);
            if (vendor.text() != "aeabi") continue;
            while (vendor.at < vendor.end) {
                size_t start = vendor.at;
                u32 scope = vendor.leb();
                auto file = vendor.record(start);
                if (scope != 1) continue;
                while (file.at < file.end) {
                    u32 tag = file.leb();
                    if (tag == 4 || tag == 5 || (tag > 32 && (tag & 1))) {
                        file.text();
                    } else {
                        u32 value = file.leb();
                        if (tag == 32) file.text();
                        if (tag == 28 && value != 3) {
                            require(value <= 1 && (!vfp || *vfp == (value == 1)),
                                    "Unsupported or conflicting ARM argument conventions");
                            vfp = value == 1;
                        }
                    }
                }
            }
        }
    }
};
} // namespace

bool Program::mapped(u32 addr, u32 n) const {
    for (const auto& seg : segments)
        if (addr >= seg.vaddr && span(addr - seg.vaddr, n, seg.memsz)) return true;
    return false;
}

bool Program::executable(u32 addr) const {
    u32 pc = addr & ~1u;
    if (!(addr & 1) && (addr & 3)) return false;
    for (const auto& seg : segments)
        if ((seg.flags & PF_X) && pc >= seg.vaddr &&
            span(pc - seg.vaddr, addr & 1 ? 2 : 4, seg.filesz)) return true;
    return false;
}

Program::Program(const std::string& path) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    auto size = input.tellg();
    require(size > 0 && size <= 64 * 1024 * 1024, "Invalid OSP executable size");
    file.resize(size_t(size));
    input.seekg(0);
    require(bool(input.read(reinterpret_cast<char*>(file.data()), size)), "Incomplete OSP executable");
    Elf32_Ehdr eh = field<Elf32_Ehdr>(file, 0);
    require(!memcmp(eh.e_ident, "\177ELF\1\1\1", 7) && eh.e_type == ET_DYN &&
            eh.e_machine == EM_ARM && eh.e_version == EV_CURRENT && eh.e_ehsize == sizeof(eh) &&
            eh.e_phentsize == sizeof(Elf32_Phdr) && eh.e_phnum && eh.e_phnum <= 128 &&
            eh.e_shentsize == sizeof(Elf32_Shdr) && eh.e_shnum && eh.e_shnum <= 2048,
            "Expected an ARM32 OSP shared object with section headers");
    std::optional<bool> vfp;
    if (eh.e_flags & 0x600) {
        require((eh.e_flags & 0x600) != 0x600, "Conflicting ARM float flags");
        vfp = (eh.e_flags & 0x400) != 0;
    }
    u32 lowest = UINT32_MAX;
    for (size_t i = 0; i < eh.e_phnum; ++i) {
        auto p = field<Elf32_Phdr>(file, eh.e_phoff + i * sizeof(Elf32_Phdr));
        if (p.p_type != PT_LOAD || !p.p_memsz) continue;
        require(p.p_filesz <= p.p_memsz && span(p.p_offset, p.p_filesz, file.size()),
                "Truncated OSP segment");
        lowest = std::min(lowest, p.p_vaddr);
        segments.push_back({p.p_vaddr, p.p_filesz, p.p_memsz, p.p_flags, file.data() + p.p_offset});
    }
    bias = lowest == 0 ? base : 0;
    for (auto& s : segments) {
        require(span(s.vaddr, s.memsz, limit - bias) && s.vaddr + bias >= base, "OSP image too large");
        s.vaddr += bias;
    }
    std::sort(segments.begin(), segments.end(), [](auto& a, auto& b){ return a.vaddr < b.vaddr; });
    for (size_t i = 1; i < segments.size(); ++i)
        require(segments[i - 1].vaddr + segments[i - 1].memsz <= segments[i].vaddr, "OSP segments overlap");

    std::vector<Elf32_Shdr> sections;
    unsigned table = 0;
    for (size_t i = 0; i < eh.e_shnum; ++i) {
        auto s = field<Elf32_Shdr>(file, eh.e_shoff + i * sizeof(Elf32_Shdr));
        if (s.sh_type != SHT_NOBITS) require(span(s.sh_offset, s.sh_size, file.size()), "Short OSP section");
        if (s.sh_type == SHT_DYNSYM) {
            require(!table, "Multiple OSP symbol tables");
            table = i;
        }
        if (s.sh_type == 0x70000003) // SHT_ARM_ATTRIBUTES
            Attributes{file.data() + s.sh_offset, 0, s.sh_size}.read(vfp);
        sections.push_back(s);
    }
    hard_float = vfp.value_or(false);
    const auto& sym = sections[table];
    require(table && sym.sh_link < sections.size() && sym.sh_entsize == sizeof(Elf32_Sym) &&
            sym.sh_size % sizeof(Elf32_Sym) == 0 && sym.sh_size <= 65536 * sizeof(Elf32_Sym),
            "Invalid OSP dynamic symbols");
    const auto& strings = sections[sym.sh_link];
    require(strings.sh_type == SHT_STRTAB, "Missing OSP symbol names");
    for (size_t i = 0; i < sym.sh_size; i += sizeof(Elf32_Sym)) {
        auto item = field<Elf32_Sym>(file, sym.sh_offset + i);
        require(item.st_name < strings.sh_size, "Invalid dynamic symbol name");
        const char* text = reinterpret_cast<const char*>(file.data() + strings.sh_offset + item.st_name);
        require(memchr(text, 0, std::min(1024u, strings.sh_size - item.st_name)), "Long OSP symbol name");
        u32 value = item.st_value;
        if (item.st_shndx != SHN_UNDEF && item.st_shndx != SHN_ABS) {
            require(item.st_shndx < sections.size(), "Invalid OSP symbol section");
            require(value <= limit - bias, "Invalid dynamic symbol value");
            value += bias;
        }
        u8 type = ELF32_ST_TYPE(item.st_info);
        if (item.st_shndx == SHN_UNDEF && *text) {
            require(imports.size() < 16384, "Too many OSP imports");
            sym_to_import[dynsyms.size()] = imports.size();
            imports.push_back(canonical_import_name(text));
            import_is_data.push_back(type == STT_OBJECT);
        }
        dynsyms.push_back({text, value, item.st_shndx, type});
    }
    entry = resolve("OspMain");
    require(executable(entry), "Missing OspMain entry point");

    // Only the relocation types used by ARM32 dynamically linked OSP images.
    for (const auto& s : sections) {
        if (!(s.sh_flags & SHF_ALLOC)) continue;
        require(s.sh_type != SHT_RELA, "Unsupported explicit relocation addends");
        if (s.sh_type == SHT_REL) {
            require(s.sh_entsize == sizeof(Elf32_Rel) && !(s.sh_size % sizeof(Elf32_Rel)) &&
                    s.sh_link == table && relocs.size() + s.sh_size / sizeof(Elf32_Rel) <= 262144,
                    "Bad OSP relocation table");
            for (size_t i = 0; i < s.sh_size; i += sizeof(Elf32_Rel)) {
                auto rel = field<Elf32_Rel>(file, s.sh_offset + i);
                u32 type = ELF32_R_TYPE(rel.r_info), index = ELF32_R_SYM(rel.r_info);
                if (!type) continue;
                require(index < dynsyms.size() && rel.r_offset <= limit - bias &&
                        mapped(rel.r_offset + bias, 4) &&
                        (type == R_ARM_ABS32 || type == R_ARM_GLOB_DAT || type == R_ARM_JUMP_SLOT ||
                         (type == R_ARM_RELATIVE && !index)), "Invalid OSP relocation");
                relocs.push_back({rel.r_offset + bias, type, index});
            }
        } else if (s.sh_type == SHT_DYNAMIC) {
            require(s.sh_size <= 65536 && !(s.sh_size % sizeof(Elf32_Dyn)), "Bad OSP dynamic section");
            for (size_t i = 0; i < s.sh_size; i += sizeof(Elf32_Dyn)) {
                auto d = field<Elf32_Dyn>(file, s.sh_offset + i);
                if (!d.d_tag) break;
                if (d.d_tag == DT_INIT && d.d_un.d_ptr) {
                    require(d.d_un.d_ptr <= limit - bias && executable(d.d_un.d_ptr + bias), "Bad OSP initializer");
                    init = d.d_un.d_ptr + bias;
                }
            }
        } else if (s.sh_type == SHT_INIT_ARRAY) {
            require(s.sh_size % 4 == 0 && init_array.size() + s.sh_size / 4 <= 512 &&
                    s.sh_addr <= limit - bias && mapped(s.sh_addr + bias, s.sh_size), "Bad OSP constructors");
            for (u32 i = 0; i < s.sh_size; i += 4) init_array.push_back(s.sh_addr + bias + i);
        }
    }
}
} // namespace wave
