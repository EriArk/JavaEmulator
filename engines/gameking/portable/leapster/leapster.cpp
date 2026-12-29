// SPDX-License-Identifier: GPL-3.0-only
#include "hardware.h"
#include <cerrno>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

namespace pocket {
namespace {
using namespace leap;
std::unique_ptr<Machine> active;

bool image(const char *path, bool system, std::vector<Byte> &bytes, Word &crc) {
    if (!path || !*path) return !system;
    int file = open(path, O_RDONLY | O_CLOEXEC | O_NONBLOCK | O_NOFOLLOW);
    if (file < 0) return false;
    struct stat info{};
    bool valid = !fstat(file, &info) && S_ISREG(info.st_mode);
    auto size = info.st_size;
    valid &= system ? (size == 2 * MiB || size == 8 * MiB) :
                      (size >= 2 && size <= 16 * MiB && !(size & 1));
    if (valid) {
        bytes.resize(size);
        size_t pos = 0;
        while (pos < bytes.size()) {
            ssize_t n = read(file, bytes.data() + pos, bytes.size() - pos);
            if (n < 0 && errno == EINTR) continue;
            if (n <= 0) break;
            pos += size_t(n);
        }
        Byte extra;
        valid = pos == bytes.size() && read(file, &extra, 1) == 0;
        if (valid) crc = Word(crc32(0, bytes.data(), bytes.size()));
    }
    close(file);
    return valid;
}

enum class Revision { Original, Second, Connected, Cip3, Foreign, Other };
Revision revision(Word crc) {
    // Keep this list in sync with LeapsterMedia and LeapsterLibrary.
    switch (crc) {
    case 0xaf05e5a0: case 0x9639b3ae: case 0xb466e14d: case 0xa69ed8ca:
    case 0xb43345e7: return Revision::Original;
    case 0xfa94d9a7: return Revision::Second;
    case 0x4d223022: return Revision::Connected;
    case 0x57bde604: return Revision::Cip3;
    case 0x194cc724: case 0xe1140475: case 0x80bb4e58: return Revision::Foreign;
    default: return Revision::Other;
    }
}

bool select(Machine &m, LeapsterModel model) {
    if (model > LeapsterModel::Connected) return false;
    if (model != LeapsterModel::Original && m.bios.size() != 8 * MiB) return false;
    Revision rev = revision(m.id.firmware);
    if (rev == Revision::Foreign || revision(m.id.cartCRC) != Revision::Other) return false;
    if (rev != Revision::Other) {
        if ((m.id.firmware == 0xaf05e5a0) != (m.bios.size() == 2 * MiB)) return false;
        LeapsterModel match = rev == Revision::Original ? LeapsterModel::Original :
                              rev == Revision::Cip3 ? LeapsterModel::Cip3 :
                              rev == Revision::Connected ? LeapsterModel::Connected : LeapsterModel::Second;
        if (model != match && !(model == LeapsterModel::Second && match != LeapsterModel::Original))
            return false;
        model = match;
    }
    m.id.model = model;
    m.id.cartBytes = Word(m.cart.size());
    m.ram.resize((m.second() ? 16 : 2) * MiB);
    if (model == LeapsterModel::Cip3) m.flash = std::make_unique<NandStore>();
    return true;
}

void frame(unsigned buttons, Word *pixels, int16_t *stereo) {
    Machine &m = *active;
    State &s = m.s;
    // B, volume down, Home, Pause, directions, A, Hint, volume up,
    // brightness down/up and contrast. The existing app maps nine actions.
    constexpr Byte pins[]{13, 15, 29, 26, 31, 8, 9, 7, 14, 28, 16, 17, 24, 25};
    s.buttons = ~0u;
    for (unsigned i = 0; i < sizeof(pins); ++i)
        if (buttons & (1u << i)) s.buttons &= ~(1u << pins[i]);
    m.transfers = 0;
    for (unsigned i = 0; i < samples; ++i) {
        m.run(s.cycles + frameCycles / samples);
        stereo[2 * i] = stereo[2 * i + 1] = s.fault == LeapsterFault::None ? s.audio.output : 0;
    }
    m.draw(pixels);
    if (s.fault == LeapsterFault::None) ++s.frames;
}
} // namespace

Board leapster(const char *firmware, const char *cartridge, LeapsterModel model,
               const char *saves, const char *consoleSaves, LeapsterMedia &identity) {
    if (active) return {};
    auto m = std::make_unique<Machine>();
    if (!image(firmware, true, m->bios, m->id.firmware) ||
        !image(cartridge, false, m->cart, m->id.cartCRC) || !select(*m, model) ||
        !m->openStorage(saves, consoleSaves)) return {};
    m->s.boot = m->second() && !m->cart.empty() ? 3 : 1;
    m->s.pen = -1;
    m->reset();
    identity = m->id;
    active = std::move(m);
    return {panel, panel, frame, active->stateSize(),
            [](Byte *p) { active->save(p); },
            [](const Byte *p) { return active->load(p); }};
}

void leapster_pen(int cell) {
    if (active) active->s.pen = cell >= 0 && cell <= 0x9f9f && (cell & 255) < 160 ? cell : -1;
}
bool leapster_flush() { return !active || active->flush(); }
void leapster_close() { active.reset(); }
LeapsterStatus leapster_status() {
    if (!active) return {};
    auto &s = active->s;
    return {s.frames, s.cpu.instructions, s.cpu.pc, s.cpu.opcode,
            s.cpu.interrupts, s.fault, bool(s.cpu.asleep)};
}
} // namespace pocket
