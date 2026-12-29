// SPDX-License-Identifier: GPL-3.0-only
#include "hardware.h"
#include <cerrno>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

namespace pocket::leap {
namespace {
enum Kind : Word { System, Cartridge, NandPages, Checkpoint };
struct Header {
    Word magic, version, kind, firmware, model, cartCRC, cartBytes, length, checksum;
};
Header header(const LeapsterMedia &id, Kind kind, size_t length) {
    bool shared = kind == System || kind == NandPages;
    return {0x5041454c, 1, kind, id.firmware, Word(id.model), shared ? 0 : id.cartCRC,
            shared ? 0 : id.cartBytes, Word(length), 0};
}
Word checksum(const void *data, size_t bytes) {
    return Word(crc32(0, static_cast<const Byte *>(data), bytes));
}
bool matches(Header expected, const Header &actual, const void *data) {
    expected.checksum = checksum(data, expected.length);
    return !std::memcmp(&expected, &actual, sizeof(Header));
}
bool validPages(const NandStore &f) {
    if (f.count > pageLimit) return false;
    Byte used[8192]{};
    for (unsigned i = 0; i < f.count; ++i) {
        Word n = f.pages[i].number;
        if (n >= 65536 || (used[n / 8] & (1u << (n & 7)))) return false;
        used[n / 8] |= Byte(1u << (n & 7));
    }
    return true;
}
bool valid(const State &s) {
    const Cpu &c = s.cpu;
    const Adc &a = s.adc;
    const Speech &f = s.audio.speech;
    if (s.fault > LeapsterFault::Budget || s.reset > 1 || s.base > 65535 ||
        (c.pc & 1) || (c.target & 1) || (c.start & 1) || (c.end & 1) ||
        c.delay > 2 || c.asleep > 1 || c.active > 3 || (c.vector & 1023) ||
        s.pen < -1 || s.pen > 0x9f9f || (s.pen >= 0 && (s.pen & 255) >= 160) ||
        s.cycles > (uint64_t(1) << 60) || s.frames != s.cycles / frameCycles) return false;
    if (a.count > fifoSize || a.head >= fifoSize || a.slot > 3 || a.started > 1 ||
        (a.next != UINT64_MAX && a.next > s.cycles + frameCycles)) return false;
    for (const Timer &t : s.timer) if (t.since > s.cycles / 3) return false;
    if (s.spi.addr >= sizeof(s.system) || s.spi.bits > 7 || s.spi.enabled > 1 ||
        s.nand.row > 65535 || s.nand.column > 65535 || s.nand.addressBytes > 4 ||
        s.nand.failed > 1) return false;
    if (s.audio.phase >= 4 || s.audio.next > s.cycles + 1500 ||
        f.phase > 192 || f.skip > 256 || f.mode > 2 || f.mask > 4095 || f.tail > 2) return false;
    for (double k : f.coefficients) if (!std::isfinite(k) || std::abs(k) > 1) return false;
    for (double x : f.history) if (!std::isfinite(x) || std::abs(x) > 1048576) return false;
    for (auto &v : s.audio.voice) if (v.playing > 1) return false;
    for (auto &p : s.audio.pcm)
        if ((p.offset & 1) || p.offset >= 4 * (1 + ((p.control >> 8) & 127))) return false;
    return true;
}

bool directory(const char *path) {
    struct stat info{};
    return !path || !*path || (!stat(path, &info) && S_ISDIR(info.st_mode));
}

// Treat a missing file as new storage. A malformed or changed file stops
// the operation. Never silently replace it with a blank save.
bool restore(const std::string &path, Header h, void *dst, uint64_t &version) {
    version = 0;
    int fd = open(path.c_str(), O_RDONLY | O_NOFOLLOW | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) return errno == ENOENT;
    struct stat info{};
    if (fstat(fd, &info) || !S_ISREG(info.st_mode) || size_t(info.st_size) != sizeof(Header) + h.length) {
        close(fd);
        return false;
    }
    FILE *file = fdopen(fd, "rb");
    if (!file) { close(fd); return false; }
    Header actual{};
    bool ok = std::fread(&actual, sizeof(actual), 1, file) == 1 &&
              std::fread(dst, 1, h.length, file) == h.length &&
              std::fgetc(file) == EOF && !std::ferror(file) && matches(h, actual, dst);
    std::fclose(file);
    if (ok) version = uint64_t(actual.checksum) + 1;
    return ok;
}

bool persist(const std::string &path, Header h, const void *src, uint64_t &version, bool &dirty) {
    if (!dirty || path.empty()) return true;
    uint64_t current = 0;
    std::vector<Byte> old(h.length);
    if (!restore(path, h, old.data(), current) || current != version) return false;
    h.checksum = checksum(src, h.length);
    std::string tmp = path + ".tmp.XXXXXX";
    int fd = mkstemp(tmp.data());
    if (fd < 0) return false;
    FILE *file = fdopen(fd, "wb");
    bool ok = file && std::fwrite(&h, sizeof(h), 1, file) == 1 &&
              std::fwrite(src, 1, h.length, file) == h.length &&
              !std::fflush(file) && !fsync(fd);
    if (file) ok = !std::fclose(file) && ok;
    else close(fd);
    if (!ok || std::rename(tmp.c_str(), path.c_str())) {
        unlink(tmp.c_str());
        return false;
    }
    version = uint64_t(h.checksum) + 1;
    dirty = false;
    return true;
}
} // namespace

bool Machine::openStorage(const char *saves, const char *consoleSaves) {
    if (!directory(saves) || !directory(consoleSaves)) return false;
    if (second()) {
        // Calibration measured on the app's virtual panel, from
        // LeapsterActivity.freshFlash. Existing portable saves win.
        constexpr Word panelCalibration[]{
            0x100, 0x06400640, 0x000c0f31, 0, 0x0012fdb8, 0x00097edc,
            0x0012fdb8, 0, 0x00097edc, 1, 0xd1, 0
        };
        std::memset(s.system, 255, sizeof(s.system));
        unsigned pos = id.model == LeapsterModel::Connected ? 0 : 4096;
        for (int copy = 0; copy < 2; ++copy)
            for (Word word : panelCalibration)
                for (unsigned byte = 0; byte < 4; ++byte) s.system[pos++] = Byte(word >> (8 * byte));
    }
    char stem[80];
    std::snprintf(stem, sizeof(stem), "/leapster-v1-%u-%08x", Word(id.model), id.firmware);
    if (consoleSaves && *consoleSaves) {
        consolePath = std::string(consoleSaves) + stem + ".console";
        if (!restore(consolePath, header(id, System, second() ? sizeof(s.system) : 512),
                     s.system, diskVersion[System])) return false;
        if (flash) {
            nandPath = std::string(consoleSaves) + stem + ".nand";
            if (!restore(nandPath, header(id, NandPages, sizeof(NandStore)), flash.get(),
                         diskVersion[NandPages]) || !validPages(*flash)) return false;
        }
    }
    if (saves && *saves && !cart.empty()) {
        char suffix[48];
        std::snprintf(suffix, sizeof(suffix), "-%08x-%08x.cart", id.cartCRC, id.cartBytes);
        cartPath = std::string(saves) + stem + suffix;
        if (!restore(cartPath, header(id, Cartridge, sizeof(s.cartSave)), s.cartSave,
                     diskVersion[Cartridge])) return false;
    }
    return true;
}

bool Machine::flush() {
    bool ok = persist(consolePath, header(id, System, second() ? sizeof(s.system) : 512),
                      s.system, diskVersion[System], systemDirty);
    ok = persist(cartPath, header(id, Cartridge, sizeof(s.cartSave)), s.cartSave,
                 diskVersion[Cartridge], cartDirty) && ok;
    if (flash) ok = persist(nandPath, header(id, NandPages, sizeof(NandStore)), flash.get(),
                            diskVersion[NandPages], nandDirty) && ok;
    return ok;
}

size_t Machine::stateSize() const {
    return sizeof(Header) + sizeof(State) + ram.size() + (flash ? sizeof(NandStore) : 0);
}

void Machine::save(Byte *out) const {
    auto h = header(id, Checkpoint, stateSize() - sizeof(Header));
    Byte *body = out + sizeof(Header);
    std::memcpy(body, &s, sizeof(s));
    std::memcpy(body + sizeof(s), ram.data(), ram.size());
    if (flash) std::memcpy(body + sizeof(s) + ram.size(), flash.get(), sizeof(NandStore));
    h.checksum = checksum(body, h.length);
    std::memcpy(out, &h, sizeof(h));
}

bool Machine::load(const Byte *in) {
    if (!in) return false;
    Header actual;
    std::memcpy(&actual, in, sizeof(actual));
    const Byte *body = in + sizeof(Header);
    if (!matches(header(id, Checkpoint, stateSize() - sizeof(Header)), actual, body)) return false;
    auto copy = std::make_unique<State>();
    std::memcpy(copy.get(), body, sizeof(s));
    if (!valid(*copy)) return false;
    if (flash) {
        auto pages = std::make_unique<NandStore>();
        std::memcpy(pages.get(), body + sizeof(s) + ram.size(), sizeof(NandStore));
        if (!validPages(*pages)) return false;
        nandDirty |= std::memcmp(flash.get(), pages.get(), sizeof(NandStore)) != 0;
        flash.swap(pages);
    }
    systemDirty |= std::memcmp(s.system, copy->system, second() ? sizeof(s.system) : 512) != 0;
    cartDirty |= std::memcmp(s.cartSave, copy->cartSave, sizeof(s.cartSave)) != 0;
    std::memcpy(&s, copy.get(), sizeof(s));
    std::memcpy(ram.data(), body + sizeof(s), ram.size());
    transfers = 0;
    reschedule = false;
    return true;
}
} // namespace pocket::leap
