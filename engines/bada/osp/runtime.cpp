// SPDX-License-Identifier: GPL-3.0-only
#include "cpu.h"
#include "devices.h"
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <strings.h>

namespace wave {
// Fixed-width fields may use every byte without a terminating NUL.
std::string_view Phone::bounded_string(u32 addr, u32 count) {
    if (!count) return {};
    auto text = reinterpret_cast<const char*>(memory(addr, 1));
    u32 available = std::min(count, ram_end - addr);
    size_t length = strnlen(text, available);
    require(length < available || available == count, "Truncated guest string field");
    return {text, length};
}

u32 Phone::runtime(std::string_view name, const Args& a) {
    if (name == "_Z11Osp_allocExjPKci" || name == "_Znwj" || name == "malloc") return allocate(a[0]);
    if (name == "_Z12Osp_callocExjjPKci" || name == "calloc") return allocate(u64(a[0]) * a[1]);
    if (name == "_Z13Osp_reallocExPvjPKci" || name == "realloc") {
        if (!a[0]) return allocate(a[1]);
        auto len = heap.at(a[0]);
        u32 dest = a[1] ? allocate(a[1]) : 0;
        if (dest) memcpy(memory(dest, a[1]), memory(a[0], len), std::min(len, a[1]));
        if (dest || !a[1]) release(a[0]);
        return dest;
    }
    if (name == "_Z10Osp_freeExPvPKci" || name == "_ZdlPv" || name == "free") {
        release(a[0]);
        return 0;
    }
    if (name == "__errno") return newlib;
    if (name == "__aeabi_atexit" || name == "__cxa_finalize") return 0;
    if (name == "exit") { exited = true; return 0; }
    if (name == "system") return a[0] ? -1 : 0;
    if (name == "sinf" || name == "cosf") {
        float f = floating(a, 0);
        return result(name == "sinf" ? std::sin(f) : std::cos(f));
    }
    if (name == "__aeabi_uidiv" || name == "__aeabi_uidivmod") {
        cpu->jit->Regs()[1] = a[1] ? a[0] % a[1] : 0;
        return a[1] ? a[0] / a[1] : 0;
    }
    if (name == "__aeabi_idiv" || name == "__aeabi_idivmod") {
        int64_t x = int32_t(a[0]), y = int32_t(a[1]);
        cpu->jit->Regs()[1] = y ? x % y : 0;
        return y ? x / y : 0;
    }
    if (name == "__aeabi_ldivmod") {
        int64_t x = u64(a[0]) | (u64(a[1]) << 32), y = u64(a[2]) | (u64(a[3]) << 32);
        bool ok = y && !(x == INT64_MIN && y == -1);
        u64 q = ok ? x / y : 0, rem = ok ? x % y : 0;
        auto& r = cpu->jit->Regs();
        r[1] = q >> 32; r[2] = rem; r[3] = rem >> 32;
        return q;
    }
    if (name == "memcpy" || name == "memmove" || name == "memset" || name == "strncpy") {
        if (!a[2]) return a[0];
        auto dst = memory(a[0], a[2]);
        if (name == "memset") memset(dst, a[1], a[2]);
        else if (name == "strncpy") {
            auto s = bounded_string(a[1], a[2]);
            memmove(dst, s.data(), s.size());
            memset(dst + s.size(), 0, a[2] - s.size());
        } else memmove(dst, memory(a[1], a[2]), a[2]);
        return a[0];
    }
    if (name == "strlen") return string(a[0]).size();
    if (name == "strdup") {
        auto s = string(a[0]);
        u32 dest = allocate(s.size() + 1);
        if (dest) memcpy(memory(dest, s.size()), s.data(), s.size());
        return dest;
    }
    if (name == "strchr" || name == "strrchr" || name == "strstr") {
        auto s = string(a[0]);
        if (name != "strstr" && !a[1]) return a[0] + s.size();
        auto at = name == "strstr" ? s.find(string(a[1])) :
                  name == "strchr" ? s.find(char(a[1])) : s.rfind(char(a[1]));
        return at == s.npos ? 0 : a[0] + at;
    }
    if (name == "strncmp" || name == "strncasecmp") {
        if (!a[2]) return 0;
        auto s = bounded_string(a[0], a[2]), t = bounded_string(a[1], a[2]);
        if (name == "strncmp") return s.compare(t);
        return strncasecmp(s.data(), t.data(), a[2]);
    }
    if (name == "strcmp" || name == "strcasecmp") {
        auto s = string(a[0]), t = string(a[1]);
        if (name == "strcmp") return s.compare(t);
        return strcasecmp(s.data(), t.data());
    }
    if (name == "atoi") return std::strtol(string(a[0]).data(), nullptr, 10);
    if (name == "atof") return result(std::strtod(string(a[0]).data(), nullptr));
    if (name == "putchar") return a[0] & 255;
    if (name == "puts") return 0;
    if (name == "__swbuf_r") {
        auto f = drive->get(a[2]);
        return f ? fputc(a[1], f) : int(a[1] & 255);
    }
    if (name.ends_with("printf") || name == "sscanf") return formatted(name, a);
    return stream(name, a);
}
} // namespace wave
