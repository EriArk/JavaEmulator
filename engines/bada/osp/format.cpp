// SPDX-License-Identifier: GPL-3.0-only
#include "devices.h"
#include "cpu.h"
#include <algorithm>
#include <charconv>
#include <cctype>

namespace wave {
// Read argument words from the guest AAPCS call. The guest cannot supply
// a host format string, host va_list or pointers to native streams.
u32 Phone::formatted(std::string_view name, const Args& a) {
    if (name == "sscanf") {
        auto input = string(a[0]), fmt = string(a[1]);
        unsigned i = 2;
        while (!fmt.empty() && !input.empty() && i < a.size()) {
            char c = fmt.front();
            fmt.remove_prefix(1);
            if (c != '%') {
                if (isspace(static_cast<u8>(c))) {
                    while (!input.empty() && isspace(static_cast<u8>(input.front()))) input.remove_prefix(1);
                    continue;
                }
                if (c != input.front()) break;
                input.remove_prefix(1);
                continue;
            }
            if (fmt.empty()) break;
            c = fmt.front();
            fmt.remove_prefix(1);
            if (c != 'd' && c != 'i' && c != 'x' && c != 'o' && c != 'u') break;
            char* end = nullptr;
            long value = strtol(input.data(), &end, c == 'x' ? 16 : c == 'o' ? 8 : c == 'i' ? 0 : 10);
            if (end == input.data()) break;
            input.remove_prefix(end - input.data());
            write(a[i++], u32(value));
        }
        return i - 2;
    }
    bool buffer = name == "snprintf" || name == "vsnprintf";
    bool indirect = name == "vsnprintf" || name == "vfprintf";
    unsigned fmt_index = buffer ? 2 : name == "printf" ? 0 : 1;
    auto fmt = string(a[fmt_index], 16384);
    u32 slot = fmt_index + 1;
    u32 address = indirect ? a[slot] : 0;
    auto arg = [&]() {
        if (indirect) {
            u32 word = read(address);
            address += 4;
            return word;
        }
        require(slot < 256, "Too many OSP format arguments");
        u32 index = slot++;
        return index < a.size() ? a[index] : read(cpu->jit->Regs()[13] + (index - 4) * 4);
    };
    auto count = [&]() {
        unsigned n = 0;
        if (fmt.starts_with("*")) {
            fmt.remove_prefix(1);
            return std::min(arg(), 4096u);
        }
        while (!fmt.empty() && fmt.front() >= '0' && fmt.front() <= '9') {
            n = std::min(4096u, 10 * n + fmt.front() - '0');
            fmt.remove_prefix(1);
        }
        return n;
    };
    std::string out;
    while (!fmt.empty()) {
        require(out.size() <= 65536, "Large OSP formatted output");
        char c = fmt.front();
        fmt.remove_prefix(1);
        if (c != '%') { out += c; continue; }
        if (fmt.starts_with("%")) { out += '%'; fmt.remove_prefix(1); continue; }
        bool zero = false, left = false;
        while (!fmt.empty() && strchr("0- +#", fmt.front())) {
            zero |= fmt.front() == '0';
            left |= fmt.front() == '-';
            fmt.remove_prefix(1);
        }
        unsigned width = count(), precision = 0;
        bool decimal = fmt.starts_with(".");
        if (decimal) { fmt.remove_prefix(1); precision = count(); }
        bool wide = fmt.starts_with("ll");
        while (!fmt.empty() && strchr("hlzt", fmt.front())) fmt.remove_prefix(1);
        require(!fmt.empty(), "Incomplete OSP format specifier");
        c = fmt.front();
        fmt.remove_prefix(1);
        std::string piece;
        if (c == 's') {
            u32 ptr = arg();
            std::string_view s = "(null)";
            if (ptr) s = decimal ? bounded_string(ptr, precision) : string(ptr);
            else if (decimal) s = s.substr(0, precision);
            require(s.size() <= 65536, "Long OSP output string");
            piece = s;
        } else if (c == 'c') piece += char(arg());
        else {
            require(strchr("diouxXpfg", c), "Unsupported OSP number format");
            bool real = c == 'f' || c == 'g';
            if (wide || real) {
                if (indirect) address = (address + 7) & ~7u;
                else slot = (slot + 1) & ~1u;
            }
            u64 bits = arg();
            if (wide || real) bits |= u64(arg()) << 32;
            char text[512];
            if (real) {
                double d;
                memcpy(&d, &bits, 8);
                int n = snprintf(text, sizeof(text), c == 'f' ? "%.*f" : "%.*g",
                                 decimal ? int(std::min(precision, 60u)) : 6, d);
                require(n >= 0 && n < int(sizeof(text)), "OSP float format overflow");
                piece.assign(text, n);
            } else {
                int base = c == 'o' ? 8 : c == 'x' || c == 'X' || c == 'p' ? 16 : 10;
                bool negative = false;
                if (c == 'd' || c == 'i') {
                    int64_t number = wide ? int64_t(bits) : int32_t(bits);
                    negative = number < 0;
                    bits = negative ? 0 - u64(number) : u64(number);
                }
                auto end = std::to_chars(text, text + sizeof(text), bits, base).ptr;
                piece.assign(text, end);
                if (c == 'X') for (char& ch : piece) ch = std::toupper(ch);
                if (precision > piece.size()) piece.insert(0, precision - piece.size(), '0');
                if (negative) piece.insert(0, 1, '-');
                if (c == 'p') piece.insert(0, "0x");
            }
        }
        if (width > piece.size()) {
            auto start = left ? piece.size() : size_t(zero && piece.starts_with("-"));
            piece.insert(start, width - piece.size(), zero && !left ? '0' : ' ');
        }
        out += piece;
    }
    if (buffer) {
        if (a[1]) {
            size_t n = std::min(out.size(), size_t(a[1] - 1));
            auto dst = memory(a[0], n + 1);
            memcpy(dst, out.data(), n);
            dst[n] = 0;
        }
    } else if (auto f = name == "printf" ? nullptr : drive->get(a[0])) {
        if (fwrite(out.data(), 1, out.size(), f) != out.size()) return -1;
    }
#ifdef OSP_TRACE
    else fprintf(stderr, "guest: %.300s\n", out.c_str());
#endif
    return out.size();
}
} // namespace wave
