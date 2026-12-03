// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <optional>
#include <string>
#include <vector>
#include <zlib.h>

namespace abyss::zda {
// Retroguru's SIS packages can put data/<group>.zda beside a game that opens
// <group>/<member>. Only look inside the same application's resource folder.
struct request {
    std::u16string archive;
    std::string member;
};

inline char16_t lower(char16_t c) { return c >= u'A' && c <= u'Z' ? c + 32 : c; }

inline std::optional<request> resource_path(std::u16string path) {
    if (path.size() < 20 || path[1] != u':') return {};
    std::replace(path.begin(), path.end(), u'/', u'\\');
    constexpr char16_t prefix[] = u"\\resource\\apps\\";
    if (!std::equal(prefix, prefix + 15, path.begin() + 2,
            [](char16_t a, char16_t b) { return a == lower(b); })) return {};
    if (path.back() == u'\\') path.pop_back();
    const auto app_end = path.find(u'\\', 17);
    if (app_end == path.npos || app_end == 17) return {};
    const auto group_end = path.find(u'\\', app_end + 1);
    const auto app = path.substr(17, app_end - 17);
    const auto group = path.substr(app_end + 1, group_end - app_end - 1);
    if (app == u"." || app == u".." || group.empty() || group == u"." || group == u".."
            || group.find_first_of(u":*?") != group.npos) return {};
    request result{path.substr(0, app_end) + u"\\data\\" + group + u".zda", {}};
    if (group_end != path.npos) {
        for (char16_t c : path.substr(group_end + 1)) {
            if (c < 32 || c >= 127 || c == u'\\' || c == u':' || c == u'*' || c == u'?') return {};
            result.member.push_back(static_cast<char>(lower(c)));
        }
        if (result.member.empty() || result.member == "." || result.member == "..") return {};
    }
    return result;
}

inline std::uint32_t word(const unsigned char *b) {
    return b[0] | std::uint32_t(b[1]) << 8 | std::uint32_t(b[2]) << 16 | std::uint32_t(b[3]) << 24;
}

struct entry {
    std::string archive;
    std::uint64_t offset;
    std::uint32_t packed, size;
    bool directory;
};

inline std::optional<entry> lookup(const std::string &archive, const std::string &member) {
    std::ifstream in(archive, std::ios::binary | std::ios::ate);
    const auto end = in.tellg();
    if (end < 12) return {};
    in.seekg(0);
    std::array<unsigned char, 12> h;
    if (!in.read(reinterpret_cast<char *>(h.data()), h.size()) || std::memcmp(h.data(), "ZDA\0", 4)) return {};
    const auto count = word(h.data()+4), start = word(h.data()+8);
    if (count > 65536 || start != 12ull + 52ull * count || start > static_cast<std::uint64_t>(end)) return {};
    if (member.empty()) return entry{archive, 0, 0, 0, true};
    for (std::uint32_t i = 0; i < count; ++i) {
        std::array<unsigned char, 52> row;
        if (!in.read(reinterpret_cast<char *>(row.data()), row.size())) return {};
        const auto name_end = std::find(row.begin(), row.begin()+40, 0);
        if (!std::equal(row.begin(), name_end, member.begin(), member.end(),
                [](unsigned char a, char b) { return lower(a) == b; })) continue;
        entry e{archive, std::uint64_t(start) + word(row.data()+48), word(row.data()+44), word(row.data()+40), false};
        // Limit only optional in-memory expansion. The original archive stays readable.
        constexpr unsigned max_member = 32 * 1024 * 1024;
        if (!e.packed || e.packed > max_member || e.size > max_member
                || e.offset + e.packed > static_cast<std::uint64_t>(end)) return {};
        return e;
    }
    return {};
}

inline std::optional<std::vector<unsigned char>> contents(const entry &e) {
    std::ifstream in(e.archive, std::ios::binary);
    std::vector<unsigned char> compressed(e.packed), decoded(std::max(1u, e.size));
    if (!in.seekg(e.offset).read(reinterpret_cast<char *>(compressed.data()), compressed.size())) return {};
    z_stream stream{};
    stream.next_in = compressed.data();
    stream.avail_in = compressed.size();
    stream.next_out = decoded.data();
    stream.avail_out = decoded.size();
    if (inflateInit(&stream) != Z_OK) return {};
    const int status = inflate(&stream, Z_FINISH);
    const bool complete = status == Z_STREAM_END && stream.avail_in == 0 && stream.total_out == e.size;
    inflateEnd(&stream);
    if (!complete) return {};
    decoded.resize(e.size);
    unsigned char previous = 0xbb;
    for (auto &byte : decoded) {
        byte ^= previous;
        previous = byte;
    }
    return decoded;
}
}
