// SPDX-License-Identifier: GPL-3.0-only
#include "card.h"
#include <algorithm>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fcntl.h>
#include <set>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

namespace samd {
namespace {
namespace fs = std::filesystem;
using Buffer = std::vector<uint8_t>;

bool writeAt(int fd, const void *src, size_t size, off_t pos) {
    auto *p = static_cast<const uint8_t *>(src);
    while (size) {
        ssize_t n = pwrite(fd, p, size, pos);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return false;
        p += n; size -= n; pos += n;
    }
    return true;
}

// Use a sibling temporary file. Never truncate the player's card or flash
// when importing, and do not expose a partial image on out-of-space failures.
struct Temporary {
    std::string name;
    int fd;
    explicit Temporary(const std::string &path) : name(path + ".XXXXXX"), fd(mkstemp(name.data())) {}
    ~Temporary() { if (fd >= 0) { ::close(fd); unlink(name.c_str()); } }
    bool save(const std::string &path) {
        if (fsync(fd) || rename(name.c_str(), path.c_str())) return false;
        ::close(fd); fd = -1;
        return true;
    }
};
void put(uint8_t *dst, uint32_t value, unsigned n = 2) {
    for (unsigned i = 0; i < n; ++i) dst[i] = value >> (i * 8);
}

// FAT16 superfloppy. The importer permits 64 MiB of files. Allocate only
// sectors containing data on the host, leaving free clusters sparse.
struct Volume {
    static constexpr unsigned sectors = 96*2048, fatSectors = 192, rootEntries = 512;
    static constexpr unsigned root = 1 + 2*fatSectors, data = root + rootEntries/16;
    static constexpr unsigned clusterSize = 2048, limit = 2 + (sectors-data)/4;
    int fd;
    unsigned next = 2, entries = 0;
    Buffer fat = Buffer(512*fatSectors);
    unsigned allocate(size_t length) {
        if (!length) return 0;
        unsigned first = next;
        size_t clusters = (length + clusterSize - 1) / clusterSize;
        if (clusters > limit - next) throw std::length_error("SD card full");
        next += clusters;
        for (unsigned i = first; i < next; ++i) put(&fat[2*i], i + 1 == next ? 65535 : i + 1);
        return first;
    }
    static off_t location(unsigned n) {
        return n ? data*512 + (n - 2)*clusterSize : root*512;
    }
    static uint8_t *append(Buffer &dir) {
        dir.resize(dir.size() + 32);
        return dir.data() + dir.size() - 32;
    }
    static void entry(Buffer &dir, const std::string &alias, bool folder, unsigned first, unsigned length) {
        uint8_t *e = append(dir);
        memcpy(e, alias.data(), 11);
        e[11] = folder ? 16 : 32;
        put(e + 24, 0x21); // 1980-01-01
        put(e + 26, first); put(e + 28, length, 4);
    }
    static void longName(Buffer &dir, const std::u16string &name, const std::string &alias) {
        constexpr int slots[] = {1,3,5,7,9,14,16,18,20,22,24,28,30};
        uint8_t checksum = 0;
        for (uint8_t c : alias) checksum = ((checksum >> 1) | (checksum << 7)) + c;
        unsigned n = (name.size() + 12)/13;
        for (unsigned i = n; i; --i) {
            uint8_t *e = append(dir);
            e[0] = i | (i == n ? 64 : 0); e[11] = 15; e[13] = checksum;
            size_t pos = (i - 1)*13;
            for (int slot : slots) {
                put(e + slot, pos < name.size() ? name[pos] : pos == name.size() ? 0 : 65535);
                ++pos;
            }
        }
    }
    static std::string shortPart(const std::string &name) {
        std::string result;
        for (unsigned char c : name) {
            if (c == ' ' || c == '.') continue;
            if (c >= 'a' && c <= 'z') c -= 32;
            result += c > 126 || c < 32 || strchr("\"*+,/:;<=>?[\\]|", c) ? '_' : c;
        }
        return result;
    }
    static std::string shortName(const std::string &name, std::set<std::string> &used, bool &lfn) {
        size_t dot = name.rfind('.');
        std::string base = shortPart(name.substr(0, dot));
        std::string ext = dot == std::string::npos ? "" : shortPart(name.substr(dot + 1));
        lfn = base.empty() || base.size() > 8 || ext.size() > 3 ||
              name.size() != base.size() + (ext.empty() ? 0 : 1 + ext.size()) ||
              base.find('_') != std::string::npos || ext.find('_') != std::string::npos;
        if (base.empty()) base = "_";
        ext.resize(3, ' ');
        for (unsigned i = 0;; ++i) {
            std::string text = base;
            if (i || base.size() > 8) {
                if (!i) continue;
                std::string tail = "~" + std::to_string(i);
                text = base.substr(0, 8 - tail.size()) + tail;
                lfn = true;
            }
            text.resize(8, ' ');
            if (used.insert(text + ext).second) return text + ext;
        }
    }
    bool copy(const fs::path &path, unsigned cluster, unsigned size) {
        FILE *file = fopen(path.c_str(), "rb");
        if (!file) return false;
        uint8_t buffer[16384];
        off_t at = location(cluster);
        while (size) {
            unsigned n = std::min<unsigned>(sizeof(buffer), size);
            if (fread(buffer, 1, n, file) != n || !writeAt(fd, buffer, n, at)) break;
            size -= n; at += n;
        }
        fclose(file);
        return !size;
    }
    bool directory(const fs::path &path, unsigned parent, unsigned depth, unsigned &first) {
        if (depth > 32) return false;
        std::vector<fs::path> files;
        for (const auto &item : fs::directory_iterator(path)) {
            if (++entries > 8192 || item.is_symlink() ||
                !(item.is_regular_file() || item.is_directory())) return false;
            files.push_back(item.path());
        }
        std::sort(files.begin(), files.end());
        Buffer dir;
        if (depth) {
            // Allocate enough contiguous clusters for the directory before
            // descending so that children's '..' can point back to it.
            size_t size = 64;
            for (const auto &f : files) {
                size_t length = f.filename().u16string().size();
                size += 32 * (1 + (length + 12)/13);
            }
            first = allocate(size);
            entry(dir, ".          ", true, first, 0);
            entry(dir, "..         ", true, parent, 0);
        }
        std::set<std::string> aliases;
        for (const auto &file : files) {
            auto name = file.filename().u16string();
            if (name.empty() || name.size() > 255) return false;
            bool lfn;
            auto alias = shortName(file.filename().string(), aliases, lfn);
            if (lfn) longName(dir, name, alias);
            unsigned start = 0, size = 0;
            bool folder = fs::is_directory(file);
            if (folder) {
                if (!directory(file, first, depth + 1, start)) return false;
            } else {
                auto length = fs::file_size(file);
                if (length > 64*1024*1024) return false;
                size = length;
                start = allocate(size);
                if (!copy(file, start, size)) return false;
            }
            entry(dir, alias, folder, start, size);
        }
        if (!depth && dir.size() > rootEntries*32) return false;
        return writeAt(fd, dir.data(), dir.size(), location(first));
    }
    bool create(const std::string &path) {
        uint8_t boot[512]{0xeb, 0x3c, 0x90};
        memcpy(boot + 3, "ABYSSME ", 8);
        put(boot + 11, 512); boot[13] = 4; boot[14] = 1; boot[16] = 2;
        put(boot + 17, rootEntries); boot[21] = 248; put(boot + 22, fatSectors);
        boot[24] = 32; boot[26] = 64; put(boot + 32, sectors, 4);
        boot[36] = 128; boot[38] = 41;
        memcpy(boot + 39, "SAMDNO NAME    FAT16   ", 23);
        boot[510] = 0x55; boot[511] = 0xaa;
        put(fat.data(), 0xfffffff8, 4);
        unsigned first = 0;
        return !ftruncate(fd, sectors*512) && writeAt(fd, boot, 512, 0) &&
               !fs::is_symlink(path) && directory(path, 0, 0, first) &&
               writeAt(fd, fat.data(), fat.size(), 512) &&
               writeAt(fd, fat.data(), fat.size(), 512 + fat.size());
    }
};
} // namespace

bool replaceFile(const std::string &path, const void *src, size_t size) {
    Temporary tmp(path);
    return tmp.fd >= 0 && writeAt(tmp.fd, src, size, 0) && tmp.save(path);
}
bool Card::open(const std::string &assets, const std::string &path) {
    close();
    fd = ::open(path.c_str(), O_RDWR | O_NOFOLLOW);
    if (fd < 0 && errno == ENOENT) {
        Temporary tmp(path);
        if (tmp.fd < 0 || !Volume{tmp.fd}.create(assets) || !tmp.save(path)) return false;
        fd = ::open(path.c_str(), O_RDWR | O_NOFOLLOW);
    }
    struct stat st{};
    if (fd < 0 || fstat(fd, &st) || !S_ISREG(st.st_mode) ||
        st.st_size < 512 || st.st_size % 512 || st.st_size > 128*1024*1024) {
        close(); return false;
    }
    blocks = st.st_size/512;
    idle = true;
    return true;
}
bool Card::flush() {
    if (failed || (dirty && fsync(fd))) return false;
    dirty = false;
    return true;
}
void Card::close() {
    if (fd >= 0) ::close(fd);
    *this = Card{};
}
void Card::deselect() {
    received = sent = count = offset = 0;
    multiRead = multiWrite = writing = false;
}
void Card::readBlock() {
    if (lba >= blocks || pread(fd, sector, 512, off_t(lba)*512) != 512) {
        respond(0x0d); multiRead = false; return;
    }
    ++lba;
    respond(0xfe);
    for (unsigned i = 0; i < 512; ++i) respond(sector[i]);
    respond(255); respond(255);
}
void Card::command() {
    uint32_t arg = uint32_t(cmd[1]) << 24 | cmd[2] << 16 | cmd[3] << 8 | cmd[4];
    unsigned code = cmd[0] & 63;
    switch (code) {
    case 0: idle = true; respond(1); break;
    case 1: case 41: idle = false; respond(0); break;
    case 8: respond(idle); respond(0); respond(0); respond(1); respond(0xaa); break;
    case 9: case 10: { // CSD v2 / CID
        respond(0); respond(0xfe);
        uint32_t size = blocks >= 1024 ? blocks/1024 - 1 : 0;
        byte csd[16] = {0x40, 0x0e, 0, 0x32, 0x5b, 0x59, 0, 0, byte(size >> 8), byte(size), 0x7f, 0x80, 10, 0x40, 0, 1};
        for (byte b : csd) respond(code == 9 ? b : 1);
        respond(255); respond(255);
        break;
    }
    case 12: multiRead = false; respond(255); respond(0); break;
    case 13: respond(0); respond(0); break;
    case 17: case 18:
        if (arg >= blocks) { respond(32); break; }
        lba = arg; multiRead = code == 18; respond(0); readBlock();
        break;
    case 24: case 25:
        if (arg >= blocks) { respond(32); break; }
        lba = arg; writing = true; multiWrite = code == 25; respond(0);
        break;
    case 58: respond(idle); respond(0xc0); respond(0xff); respond(0x80); respond(0); break;
    case 16: case 23: case 55: case 59: respond(idle); break;
    default: respond(idle | 4); break;
    }
}
uint8_t Card::transfer(byte data) {
    if (sent < count) return reply[sent++];
    count = sent = 0;
    if (writing) {
        if (!offset) {
            if (data == 0xfd) writing = multiWrite = false;
            else if (data == (multiWrite ? 0xfc : 0xfe)) offset = 1;
        } else {
            sector[offset++ - 1] = data;
            if (offset == 515) {
                offset = 0;
                bool ok = lba < blocks && writeAt(fd, sector, 512, off_t(lba)*512);
                if (ok) { ++lba; dirty = true; } else failed = true;
                respond(ok ? 5 : 13);
                writing = multiWrite;
            }
        }
    } else if (received || (data & 0xc0) == 0x40) {
        cmd[received++] = data;
        if (received == 6) { received = 0; command(); }
    } else if (multiRead) readBlock();
    return 255;
}
} // namespace samd
