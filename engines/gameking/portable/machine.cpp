// SPDX-License-Identifier: GPL-3.0-only
#include "pocket.h"
#include "early_state.h"
#include "gamecom.h"
#include "leapster/leapster.h"
#include "vsmile/vsmile.h"
#include "core65.h"
#include <charconv>
#include <cstdio>
#include <memory>
#include <zlib.h>

namespace {
enum Model : uint32_t { GM218 = 1, GM220, Hartung, Epoch, Microvision, Brick,
                        Tiger, Toshinden, Forever, Indy, GameCom, VSmile = 12, Leapster = 13 };
pocket::Board board;
uint8_t bios[0x80000], image[0x100000];

// Little-endian host layout. Bump the version on any board state layout
// change, even if sizeof(State) happens to stay the same.
struct Header {
    uint32_t magic, version, model, biosCRC, cartBytes, cartCRC, checksum;
} session;
static_assert(sizeof(Header) == 28);

bool line(FILE *file, char *out, size_t limit) {
    for (size_t i = 0; i < limit; ++i) {
        int ch = std::fgetc(file);
        if (ch == EOF || ch == 0 || ch == '\r') return false;
        if (ch == '\n') {
            out[i] = 0;
            return true;
        }
        out[i] = char(ch);
    }
    return false;
}

// Leapster commands include a writable console directory. The launcher
// passes canonical paths. Reject empty, relative and traversal components.
bool absolutePath(const char *path) {
    if (!path || *path != '/') return false;
    do {
        ++path;
        size_t size = std::strcspn(path, "/");
        if (!size || (size == 1 && path[0] == '.') ||
            (size == 2 && path[0] == '.' && path[1] == '.')) return false;
        path += size;
    } while (*path);
    return true;
}

size_t readImage(const char *path, uint8_t *out, size_t limit) {
    if (*path != '/') return 0;
    FILE *file = std::fopen(path, "rb");
    if (!file) return 0;
    size_t size = std::fread(out, 1, limit, file);
    if (std::fgetc(file) != EOF || std::ferror(file)) size = 0;
    std::fclose(file);
    return size;
}

bool microvision(const char *wiring, const char *game) {
    uint32_t config[4];
    const char *end = wiring + std::strlen(wiring);
    for (int i = 0; i < 4; ++i) {
        auto field = std::from_chars(wiring, end, config[i]);
        if (field.ec != std::errc()) return false;
        wiring = field.ptr;
        if (i < 3 && (wiring == end || *wiring++ != ',')) return false;
    }
    auto [clock, pla, paddle, mask] = config;
    if (wiring != end || pla > 1 || paddle > 1 || mask > 0xfff) return false;
    unsigned size = readImage(game, image, 2048);
    if (size != 1024 && size != 2048) return false;
    if (clock && (size == 1024 ? clock != 3000000 :
                  clock != 350000 && clock != 500000 && clock != 550000)) return false;
    // A cartridge with different wiring cannot resume a previous session.
    auto pins = reinterpret_cast<const uint8_t *>(config);
    session = {0x544b4350, 1, Microvision, uint32_t(crc32(0, pins, sizeof(config))),
               size, uint32_t(crc32(0, image, size)), 0};
    board = pocket::microvision(image, size, clock, pla, paddle != 0, mask);
    return board.frame != nullptr;
}

bool lcd(Model model, const char *game) {
    using pocket::Sharp;
    const auto type = model == Tiger ? Sharp::Tiger : model == Toshinden ? Sharp::Toshinden :
                      model == Forever ? Sharp::Forever : Sharp::Indy;
    constexpr unsigned program = 4096;
    const unsigned regions = program + (model == Brick ? 640 : model == Tiger || model == Forever ? 256 : 0);
    const unsigned limit = regions + (2 << 20);
    // The launcher removes the packed cache file as soon as start returns.
    std::unique_ptr<uint8_t[]> data(new (std::nothrow) uint8_t[limit]);
    if (!data) return false;
    unsigned size = readImage(game, data.get(), limit);
    if (size <= regions) return false;
    try {
        auto svg = data.get() + regions;
        if (!(model == Brick ? pocket::brick_screen(svg, size - regions)
                             : pocket::sharp_screen(type, svg, size - regions))) return false;
    } catch (const std::exception &) {
        pocket::lcd_screen_close();
        return false;
    }
    std::memcpy(image, data.get(), regions);
    session = {0x544b4350, 1, model, 0, size, uint32_t(crc32(0, data.get(), size)), 0};
    board = model == Brick ? pocket::brick(image, image + program)
                           : pocket::sharp(type, image, regions > program ? image + program : nullptr);
    return board.frame != nullptr;
}

bool cartridge(const char *driver, const char *boot, const char *game) {
    if (!std::strcmp(driver, "microvsn")) return microvision(boot, game);
    if (!std::strcmp(driver, "brke23p2")) return !*boot && lcd(Brick, game);
    if (!std::strcmp(driver, "tbatmana")) return !*boot && lcd(Tiger, game);
    if (!std::strcmp(driver, "rztoshden")) return !*boot && lcd(Toshinden, game);
    if (!std::strcmp(driver, "rzbatfor")) return !*boot && lcd(Forever, game);
    if (!std::strcmp(driver, "rzindy500")) return !*boot && lcd(Indy, game);
    Model model;
    if (!std::strcmp(driver, "gameking")) model = GM218;
    else if (!std::strcmp(driver, "gamekin3")) model = GM220;
    else if (!std::strcmp(driver, "gmaster")) model = Hartung;
    else if (!std::strcmp(driver, "gamepock")) model = Epoch;
    else return false;
    bool timeTop = model == GM218 || model == GM220;
    unsigned biosSize = timeTop ? sizeof(bios) : 4096;
    unsigned limit = timeTop ? sizeof(image) : 32768;
    if (readImage(boot, bios, biosSize) != biosSize) return false;
    std::memset(image, 0xff, limit);
    unsigned size = readImage(game, image, limit);
    if (!size && (*game || model == Hartung)) return false;
    session = {0x544b4350, 1, model, uint32_t(crc32(0, bios, biosSize)), size,
               uint32_t(crc32(0, image, size)), 0};
    if (timeTop) board = pocket::gameking(bios, image, model == GM220);
    else if (model == Hartung) {
        // The linear slot repeats a short cartridge across the 32 KiB window.
        // Keep the original file length and CRC in the checkpoint header.
        for (unsigned i = size; i < limit; ++i) image[i] = image[i - size];
        board = pocket::hartung(bios, image);
    } else board = pocket::epoch(bios, image);
    return board.frame != nullptr;
}
}

bool pocket_open(const char *command, unsigned *width, unsigned *height) {
    return pocket_open_with_saves(command, nullptr, width, height);
}

bool pocket_open_with_saves(const char *command, const char *saves, unsigned *width, unsigned *height) {
    if (board.frame || !command || !width || !height) return false;
    char driver[16], boot[1000], game[1000], second[1000];
    FILE *file = std::fopen(command, "rb");
    if (!file) return false;
    bool ok = line(file, driver, sizeof(driver)) && line(file, boot, sizeof(boot)) &&
              line(file, game, sizeof(game));
    const bool dual = ok && !std::strcmp(driver, "gamecom");
    const bool leap = ok && (!std::strcmp(driver, "leapster") || !std::strcmp(driver, "leapster2"));
    if (dual || leap) ok = line(file, second, sizeof(second));
    ok = ok && std::fgetc(file) == EOF && !std::ferror(file);
    std::fclose(file);
    if (!ok) return false;
    if (dual) {
        pocket::GameComMedia id{};
        board = pocket::gamecom(boot, game, second, saves, id);
        if (!board.frame) return false;
        session = {0x544b4350, 1, GameCom, id.firmware, id.firstSize, id.carts, 0};
    } else if (!std::strcmp(driver, "vsmile")) {
        pocket::VSmileMedia id{};
        board = pocket::vsmile(boot, game, id);
        if (!board.frame) return false;
        session = {0x544b4350, 1, VSmile, id.firmware, id.cartBytes, id.cartCRC, 0};
    } else if (leap) {
        if (!absolutePath(boot) || (*game && !absolutePath(game)) || !absolutePath(second) ||
            (saves && !absolutePath(saves))) return false;
        pocket::LeapsterMedia id{};
        const auto model = !std::strcmp(driver, "leapster2") ? pocket::LeapsterModel::Second
                                                             : pocket::LeapsterModel::Original;
        // pocket_open without a save directory must not update console settings.
        board = pocket::leapster(boot, game, model, saves, saves ? second : nullptr, id);
        if (!board.frame) return false;
        session = {0x544b4350, 1, Leapster, id.firmware, id.cartBytes, id.cartCRC, 0};
    } else if (!cartridge(driver, boot, game)) return false;
    *width = board.width;
    *height = board.height;
    return true;
}

void pocket_close() {
    pocket::leapster_close();
    pocket::vsmile_close();
    pocket::gamecom_close();
    core65_close();
    pocket::lcd_screen_close();
    board = {};
}

bool pocket_is_leapster() { return board.frame && session.model == Leapster; }
bool pocket_flush() { return pocket_is_leapster() ? pocket::leapster_flush() : pocket::gamecom_flush(); }
bool pocket_uses_pen() { return board.frame && (session.model == GameCom || session.model == Leapster); }
void pocket_pen(int cell) {
    if (pocket_is_leapster()) pocket::leapster_pen(cell);
    else pocket::gamecom_pen(cell);
}
unsigned pocket_slot() { return pocket::gamecom_slot(); }

void pocket_paddle(unsigned position) {
    if (board.frame && session.model == Microvision) pocket::microvision_paddle(position);
}

void pocket_frame(unsigned buttons, uint32_t *pixels, int16_t *stereo) {
    if (board.frame) board.frame(buttons, pixels, stereo);
}

const char *pocket_fault_detail(unsigned *address, unsigned *opcode) {
    if (pocket_is_leapster()) {
        const auto status = pocket::leapster_status();
        if (status.fault == pocket::LeapsterFault::None) return nullptr;
        if (address) *address = status.pc;
        if (opcode) *opcode = status.opcode;
        switch (status.fault) {
            case pocket::LeapsterFault::Instruction: return "unsupported opcode";
            case pocket::LeapsterFault::Fetch: return "instruction fetch failed";
            case pocket::LeapsterFault::Transfer: return "invalid transfer";
            default: return "transfer limit reached";
        }
    }
    if (!board.frame || session.model != VSmile) return nullptr;
    const auto status = pocket::vsmile_status();
    if (!status.halted) return nullptr;
    if (address) *address = status.pc;
    if (opcode) *opcode = status.opcode;
    return "unsupported opcode";
}

bool pocket_fault(unsigned *address, unsigned *opcode) {
    return pocket_fault_detail(address, opcode) != nullptr;
}

size_t retro_serialize_size() {
    return board.frame ? sizeof(Header) + board.bytes : 0;
}

bool retro_serialize(void *out, size_t bytes) {
    if (!board.frame || !out || bytes != retro_serialize_size() || pocket_fault(nullptr, nullptr))
        return false;
    auto data = static_cast<uint8_t *>(out) + sizeof(Header);
    board.save(data);
    Header header = session;
    header.checksum = crc32(0, data, board.bytes);
    std::memcpy(out, &header, sizeof(header));
    return true;
}

static const uint8_t *statePayload(const void *in, size_t bytes) {
    if (!board.frame || !in || bytes != retro_serialize_size()) return nullptr;
    Header header;
    std::memcpy(&header, in, sizeof(header));
    auto data = static_cast<const uint8_t *>(in) + sizeof(Header);
    if (std::memcmp(&header, &session, offsetof(Header, checksum)) ||
        header.checksum != crc32(0, data, board.bytes)) return nullptr;
    return data;
}

bool retro_unserialize(const void *in, size_t bytes) {
    const auto data = statePayload(in, bytes);
    return data && board.load(data);
}

bool pocket_is_early_handheld() {
    return board.frame && (session.model == GM218 || session.model == GM220 ||
                           session.model == Hartung || session.model == Epoch);
}

bool pocket_can_replace_state(const void *in, size_t bytes) {
    const auto data = statePayload(in, bytes);
    if (!data) return false;
    switch (session.model) {
        case GM218: case GM220: return pocket::validGameKingState(data);
        case Hartung: return pocket::validHartungState(data);
        case Epoch: return pocket::validEpochState(data);
        default: return false;
    }
}
