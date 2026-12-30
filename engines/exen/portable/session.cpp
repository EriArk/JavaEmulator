// SPDX-License-Identifier: GPL-3.0-only
#include "session.h"

#include <algorithm>
#include <cerrno>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

namespace exn {
namespace {
constexpr Word eepromVersion = 0x31504545; // EEP1
constexpr size_t eepromBytes = 2048 + 16;
constexpr size_t maxCheckpoint = 32u << 20;
constexpr int keys[] = {'5', '*', -7, -8, '2', '8', '4', '6', 0, '#', '1', '3', '7', '9', '0'};

struct File {
    int fd;
    ~File() { if (fd >= 0) close(fd); }
};

Buffer readFile(const Path &path, size_t limit, bool optional = false, bool managed = false) {
    File input{open(path.c_str(), O_RDONLY | O_CLOEXEC | O_NONBLOCK | (managed ? O_NOFOLLOW : 0))};
    if (input.fd < 0 && optional && errno == ENOENT) return {};
    struct stat info{};
    require(input.fd >= 0 && !fstat(input.fd, &info) && S_ISREG(info.st_mode) &&
            info.st_size > 0 && std::uint64_t(info.st_size) <= limit, "Invalid ExEn file");
    Buffer result(static_cast<size_t>(info.st_size));
    for (size_t pos = 0; pos < result.size();) {
        const auto count = read(input.fd, result.data() + pos, result.size() - pos);
        if (count < 0 && errno == EINTR) continue;
        require(count > 0, "Short ExEn file read");
        pos += count;
    }
    return result;
}

void replace(const Path &path, Bytes data) {
    // A unique sibling keeps the existing file readable until all bytes are
    // durable. A failed write must leave the previous slot untouched.
    auto tmp = path.string() + ".XXXXXX";
    File output{mkstemp(tmp.data())};
    require(output.fd >= 0, "Cannot create ExEn temporary save");
    try {
        while (!data.empty()) {
            const auto n = write(output.fd, data.data(), data.size());
            if (n < 0 && errno == EINTR) continue;
            require(n > 0, "Short ExEn file write");
            data = data.subspan(n);
        }
        require(!fsync(output.fd), "Cannot sync ExEn save");
        const int status = close(output.fd);
        output.fd = -1;
        require(!status && !rename(tmp.c_str(), path.c_str()), "Cannot replace ExEn save");
    } catch (...) {
        unlink(tmp.c_str());
        throw;
    }
    // Some Android storage providers do not support directory fsync.
    File dir{open(path.parent_path().c_str(), O_DIRECTORY | O_RDONLY | O_CLOEXEC)};
    if (dir.fd >= 0) fsync(dir.fd);
}

Word checksum(Bytes data) {
    return Word(crc32(0, data.data(), static_cast<uInt>(data.size())));
}

void display(State &state, Bytes ini) {
    if (ini.empty()) return;
    std::string_view text(reinterpret_cast<const char *>(ini.data()), ini.size());
    auto dimension = [&](std::string_view key) {
        const auto start = text.find(key);
        require(start != text.npos && (!start || text[start - 1] == '\n'), "Missing ExEn display setting");
        const auto tail = text.substr(start + key.size());
        const auto digits = tail.substr(0, tail.find_first_of("\r\n"));
        require(!digits.empty() && digits.size() <= 3, "Invalid ExEn display setting");
        Word n = 0;
        for (char c : digits) {
            require(c >= '0' && c <= '9', "Invalid ExEn display dimension");
            n = n * 10 + (c - '0');
        }
        return n;
    };
    state.width = dimension("EXEN_DISPLAY_WIDTH=");
    state.height = dimension("EXEN_DISPLAY_HEIGHT=");
    constexpr std::pair<Word, Word> sizes[] = {
        {132, 176}, {101, 80}, {112, 112}, {120, 143}, {128, 128}, {128, 141}, {128, 160}
    };
    require(std::find(std::begin(sizes), std::end(sizes), std::pair{state.width, state.height})
            != std::end(sizes), "Unsupported ExEn display size");
}
} // namespace

Buffer readGame(const Path &file) {
    return readFile(file, 16u << 20);
}

Session::Session(const Path &game, const Path &saves, const Path &system) : directory(saves) {
    vm.program.load(readGame(game), readFile(system / "gensimu.exe", 405504));
    display(vm.state, readFile(saves / "display.ini", 4096, true, true));
    const Path local = saves / "portable";
    if (mkdir(local.c_str(), 0700) != 0)
        require(errno == EEXIST && std::filesystem::is_directory(std::filesystem::symlink_status(local)),
                "Invalid ExEn save directory");
    const auto stored = readFile(local / "eeprom.bin", eepromBytes, true, true);
    if (!stored.empty()) {
        require(stored.size() == eepromBytes && u32(stored, 0) == eepromVersion &&
                u32(stored, 4) == checksum(vm.program.game) &&
                u32(stored, 8) == checksum(vm.program.system) &&
                u32(stored, eepromBytes - 4) == checksum(Bytes(stored).first(eepromBytes - 4)),
                "Damaged or mismatched ExEn EEPROM");
        std::copy_n(stored.begin() + 12, vm.state.eeprom.size(), vm.state.eeprom.begin());
        vm.eepromContext(vm.state.eeprom);
    } else {
        // Only a plain handset image on this card with an existing record for this
        // game can supply progress. Never write a Handyplay image or open its slot.
        try {
            const auto previous = readFile(saves / "eeprom.dat", vm.state.eeprom.size(), true, true);
            if (!previous.empty()) {
                vm.eepromContext(previous);
                std::copy(previous.begin(), previous.end(), vm.state.eeprom.begin());
                priorProgress = PriorProgress::Copied;
            }
        } catch (const Error &) {
            priorProgress = PriorProgress::Separate;
        }
        if (priorProgress != PriorProgress::Copied) {
            const auto seed = readFile(system / "eeprom.dat", vm.state.eeprom.size(), true);
            require(seed.empty() || seed.size() == vm.state.eeprom.size(), "Truncated ExEn EEPROM seed");
            std::copy(seed.begin(), seed.end(), vm.state.eeprom.begin());
        }
    }
    const auto initial = vm.state.eeprom;
    vm.start();
    vm.dirty = stored.empty() || initial != vm.state.eeprom;
    flush();
}

void Session::persist(const State &state) const {
    Buffer data;
    auto append = [&](Word value) {
        for (int shift = 0; shift < 32; shift += 8) data.push_back(Byte(value >> shift));
    };
    append(eepromVersion);
    append(checksum(vm.program.game));
    append(checksum(vm.program.system));
    data.insert(data.end(), state.eeprom.begin(), state.eeprom.end());
    append(checksum(data));
    replace(directory / "portable/eeprom.bin", data);
}

void Session::flush() {
    if (vm.dirty) {
        persist(vm.state);
        vm.dirty = false;
    }
}

void Session::checkpoint(bool save) {
    const Path slot = directory / "portable/slot.exnstate";
    if (save) {
        require(!held, "Release ExEn keys before saving");
        flush();
        replace(slot, vm.save());
    } else {
        // Validate the complete snapshot, then commit the restored EEPROM
        // before switching the active VM. I/O failure leaves play unchanged.
        vm.restore(readFile(slot, maxCheckpoint, false, true), [&](const State &next) {
            if (vm.dirty || next.eeprom != vm.state.eeprom) persist(next);
        });
        vm.dirty = false;
        held = 0;
    }
}

void Session::button(int id, bool down) {
    if (suspended || id < 0 || id >= int(std::size(keys)) || !keys[id] || vm.state.done) return;
    const Word bit = 1u << id;
    if (bool(held & bit) == down) return;
    held ^= bit;
    vm.key(keys[id], down);
    flush();
}

void Session::release() {
    for (int id = 0; id < int(std::size(keys)); ++id) button(id, false);
}

void Session::pause(bool value) {
    if (value) {
        release();
        flush();
    }
    suspended = value;
}

void Session::speed(int value) {
    percent = value <= 0 ? 100 : std::clamp(value, 50, 400);
}

void Session::advance(Word ms, Pcm stereo) {
    require(ms <= 250 && stereo.size() == ms * Melody::samplesPerMs, "Invalid ExEn host interval");
    if (suspended || vm.state.done) {
        std::fill(stereo.begin(), stereo.end(), 0);
        return;
    }
    Word &fraction = vm.state.speedRemainder;
    fraction += ms * percent;
    const Word guest = fraction / 100;
    fraction %= 100;
    if (guest == ms) {
        vm.tick(ms, stereo);
    } else {
        resample.resize(guest * Melody::samplesPerMs);
        vm.tick(guest, resample);
        for (Word i = 0; i < stereo.size() / 2; ++i) {
            const Word src = (i * guest / ms) * 2;
            stereo[2 * i] = guest ? resample[src] : 0;
            stereo[2 * i + 1] = guest ? resample[src + 1] : 0;
        }
    }
    flush();
}

bool Session::frame(std::span<Word> argb) {
    if (!vm.presented || argb.size() < vm.state.lcd.size()) return false;
    std::transform(vm.state.lcd.begin(), vm.state.lcd.end(), argb.begin(), [](Word p) {
        return 0xff000000u | ((p & 255) << 16) | (p & 0xff00) | ((p >> 16) & 255);
    });
    vm.presented = false;
    return true;
}

void Session::stop() {
    release();
    vm.stop();
    flush();
}
} // namespace exn
