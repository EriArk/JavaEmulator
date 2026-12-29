// SPDX-License-Identifier: GPL-3.0-only
// DOS command-line helpers for writable NUL-terminated guest strings.
#include "dosbox.h"
#include "support.h"
#include <algorithm>
#include <cstdlib>
#include <cstring>
#include <strings.h>

namespace {
constexpr char spaces[] = " \t\v\n\r\f";
char asciiUpper(unsigned char c) { return c >= 'a' && c <= 'z' ? c - 'a' + 'A' : c; }
char asciiLower(unsigned char c) { return c >= 'A' && c <= 'Z' ? c - 'A' + 'a' : c; }
}

void upcase(std::string &s) { std::transform(s.begin(), s.end(), s.begin(), asciiUpper); }
void lowcase(std::string &s) { std::transform(s.begin(), s.end(), s.begin(), asciiLower); }

void trim(std::string &s) {
    s.erase(0, s.find_first_not_of(spaces));
    if (!s.empty()) s.resize(s.find_last_not_of(spaces) + 1);
}

void strreplace(char *s, char from, char to) { std::replace(s, s + std::strlen(s), from, to); }
char *ltrim(char *s) { return s + std::strspn(s, spaces); }

char *rtrim(char *s) {
    size_t n = std::strlen(s);
    while (n && std::strchr(spaces, s[n - 1])) --n;
    s[n] = 0;
    return s;
}

char *trim(char *s) { return rtrim(ltrim(s)); }
char *upcase(char *s) { std::transform(s, s + std::strlen(s), s, asciiUpper); return s; }
char *lowcase(char *s) { std::transform(s, s + std::strlen(s), s, asciiLower); return s; }

bool ScanCMDBool(char *line, const char *option) {
    size_t length = std::strlen(option);
    for (char *p = line; *p; ++p) {
        if (*p != '/' || strncasecmp(p + 1, option, length)) continue;
        char *after = p + 1 + length;
        if (*after && *after != '/' && !std::strchr(spaces, *after)) continue;
        std::memmove(p, after, std::strlen(after) + 1);
        rtrim(line);
        return true;
    }
    return false;
}

char *ScanCMDRemain(char *line) {
    char *option = std::strchr(line, '/');
    if (option) option[std::strcspn(option, spaces)] = 0;
    return option;
}

char *StripWord(char *&line) {
    char *first = ltrim(line);
    char *end = *first == '"' ? std::strchr(first + 1, '"') : nullptr;
    if (end) ++first;
    else end = first + std::strcspn(first, spaces);
    line = *end ? ltrim(end + 1) : end;
    if (*end) *end = 0;
    return first;
}

Bits ConvDecWord(char *s) { return std::strtol(s, nullptr, 10); }
Bits ConvHexWord(char *s) { return std::strtoul(s, nullptr, 16); }
double ConvDblWord(char *s) { return std::strtod(s, nullptr); }

char DOS_ToUpper(char c) {
    // CP437 pairs that have upper-case forms in the same code page.
    switch (static_cast<unsigned char>(c)) {
    case 129: return char(154); // u with diaeresis
    case 132: return char(142); // a with diaeresis
    case 134: return char(143); // a with ring
    case 135: return char(128); // c with cedilla
    case 145: return char(146); // ae
    case 148: return char(153); // o with diaeresis
    case 164: return char(165); // n with tilde
    case 130: return char(144); // e with acute
    default: return asciiUpper(c);
    }
}
