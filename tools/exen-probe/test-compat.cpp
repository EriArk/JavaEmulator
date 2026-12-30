// SPDX-License-Identifier: GPL-3.0-only
// A generated 4CVP gamelet linked against the owner's unmodified V2 framework.
#include "session.h"
#include "synthetic.h"

#include <cstdlib>
#include <fstream>
#include <iostream>

namespace {
using namespace exn;
using namespace exn::fixture;

// Build the class tables and the aligned operands used by ExEn bytecode.
Buffer diagnostic() {
    constexpr std::string_view entry = "sample.Compat";
    Buffer game(0x4c);
    put32(game, 0, 0x4558454e);
    put32(game, 4, 0x4321);
    std::copy(entry.begin(), entry.end(), game.begin() + 0x14);
    put32(game, 0x34, 2);
    put32(game, 0x38, game.size());
    game[0x44] = 1;
    game[0x45] = 0x81;
    // Two extra bytes in the short table keep the next resource aligned.
    game.resize(game.size() + 66 * 2);
    put16(game, 0x4c + 64 * 2, 0x0bfe);
    put32(game, 0x3c, game.size());
    // Generated codec 2 row from the resource tests. Sixteen copies of 0x80.
    game.insert(game.end(), {0x20, 0, 0, 8, 0, 0, 0, 0, 0x18, 0xc0, 0, 0});
    put32(game, 0x40, game.size());

    Buffer b(0x30);
    put32(b, 0, 0x50564334);
    put16(b, 6, 0x100);
    put32(b, 8, 0x27dd);
    put32(b, 0xc, classHash(entry));
    put16(b, 0x14, 1);
    auto table = [&](Word header, Word count, Word stride) {
        const Word offset = b.size();
        put16(b, header, offset);
        b.resize(offset + 4 + count * stride);
        put16(b, offset, count);
        return offset + 4;
    };
    const Word gamelet = table(0x22, 4, 4), sms = gamelet + 4, str = sms + 4, resource = str + 4;
    put32(b, gamelet, 14);
    put32(b, sms, 16);
    put32(b, str, 33);
    put32(b, resource, 6);
    put16(b, 0x28, gamelet);

    const Word fields = table(0x1e, 11, 12);
    Word slots = 0;
    auto field = [&](const char *name, const char *desc = "I") {
        const Word p = fields + slots * 12;
        put32(b, p, memberHash(name, desc));
        put16(b, p + 4, 8);
        put16(b, p + 6, desc[0] == 'L' ? 0x99 : 0x59);
        put16(b, p + 8, slots++);
        return p;
    };
    const Word request = field("request", "Lexen/Sms;"), price = field("price", "Ljava/lang/String;");
    const Word length = field("length"), last = field("last"), downs = field("downs"), ups = field("ups");
    const Word status = field("status"), bits = field("bits"), version = field("version", "Ljava/lang/String;");
    const Word scene = field("scene"), pixel = field("pixel");
    put16(b, 0x18, slots);

    Word ref = table(0x26, 17, 8);
    auto link = [&](Word type, const char *name, const char *desc, Word argc) {
        const Word p = ref;
        ref += 8;
        put32(b, p, memberHash(name, desc));
        put16(b, p + 4, argc);
        put16(b, p + 6, type);
        return p;
    };
    const Word parent = link(gamelet, "<init>", "()V", 0);
    const Word init = link(sms, "<init>", "()V", 0);
    const Word select = link(sms, "setPrice", "(I)V", 1);
    const Word tariff = link(sms, "getPrice", "()Ljava/lang/String;", 0);
    const Word measure = link(str, "length", "()I", 0);
    const Word load = link(gamelet, "loadCtx", "([B)V", 1);
    const Word save = link(gamelet, "saveCtx", "([B)V", 1);
    const Word play = link(gamelet, "playMelody", "([B)V", 1);
    const Word send = link(gamelet, "sendSms", "(Lexen/Sms;)V", 1);
    const Word block = link(sms, "createBlock", "(B)V", 1);
    const Word write = link(sms, "writeBits", "(BI)V", 2);
    const Word end = link(sms, "endBlock", "()I", 0);
    const Word property = link(gamelet, "getProperty", "(Ljava/lang/String;)Ljava/lang/String;", 1);
    const Word update = link(gamelet, "update", "()V", 0);
    const Word open = link(resource, "<init>", "(I)V", 1);
    const Word shorts = link(resource, "readShorts", "(I)[S", 1);
    const Word bytes = link(resource, "readBytes", "(I)[B", 1);
    Word method = table(0x20, 5, 12);
    put16(b, 0x2c, method);
    const Word key = b.size();
    constexpr std::string_view framework = "FrameWork";
    b.resize(key + 2);
    put16(b, key, framework.size());
    b.insert(b.end(), framework.begin(), framework.end());
    auto begin = [&](const char *name, bool arg = false) {
        if (b.size() & 1) b.push_back(0);
        const Word start = b.size();
        put32(b, method, memberHash(name, arg ? "(I)V" : "()V"));
        put16(b, method + 4, 1);
        put16(b, method + 6, arg);
        put16(b, method + 8, start);
        method += 12;
        b.resize(start + 6);
        put16(b, start, 6);
        put16(b, start + 2, 3);
    };
    auto op = [&](Byte opcode, Word operand = none) {
        b.push_back(opcode);
        if (operand == none) return;
        if (b.size() & 1) b.push_back(0);
        b.push_back(Byte(operand));
        b.push_back(Byte(operand >> 8));
    };
    auto get = [&](Word f) { op(0xf3, f); };
    auto put = [&](Word f) { op(0xf4, f); };
    auto call = [&](Word m) { op(0xee, m); };
    auto push = [&](Byte value) { op(0x10); op(value); };
    auto increment = [&](Word f) { get(f); op(0x04); op(0x60); put(f); };

    begin("<init>");
    op(0x2a); op(0xf0, parent); op(0xb1);

    begin("onInit");
    // new Sms().setPrice(1), then use the returned tariff as a real String.
    op(0xbb, sms); op(0x59); op(0xf0, init); put(request);
    get(request); op(0x04); call(select);
    get(request); call(tariff); op(0x59); put(price); call(measure); put(length);
    op(0xd0, key); op(0xf2, property); put(version);
    // Recover a menu destination from the high byte of short element 64.
    op(0xbb, resource); op(0x59); op(0x03); op(0xf0, open);
    push(65); call(shorts); push(64); op(0x35); push(8); op(0x7a); put(scene);
    op(0xbb, resource); op(0x59); op(0x04); op(0xf0, open);
    push(16); call(bytes); push(15); op(0x33); put(pixel);
    get(request); op(0x06); call(block);
    op(0x04); op(0xbc, 0x90); op(0x4d); // byte[1] in local 2
    op(0x2a); op(0x2c); call(load);
    op(0x2c); op(0x03); op(0x33); put(last);
    op(0x2a); call(update); op(0xb1);

    begin("onKeyPress", true);
    increment(downs);
    // The phone key is also a MIDI pitch. Persist it and play a quarter note.
    op(0x05); op(0xbc, 0x90); op(0x4d);
    op(0x2c); op(0x03); op(0x2b); op(0x54);
    op(0x2c); op(0x04); op(0x08); op(0x54);
    op(0x2a); op(0x2c); call(save);
    op(0x2a); op(0x2c); call(play);
    get(request); op(0x2b); push(8); call(write);
    get(request); call(end); put(bits);
    op(0x2a); get(request); call(send);
    op(0x02); put(status); // overwritten only by a deferred callback
    op(0xb1);

    begin("onKeyRelease", true);
    increment(ups); op(0xb1);
    begin("onSmsSent", true);
    op(0x2b); put(status); op(0xb1);

    put16(b, 4, b.size());
    game.insert(game.end(), b.begin(), b.end());
    return game;
}

void writeFile(const Path &file, Bytes bytes) {
    std::ofstream out(file, std::ios::binary);
    out.write(reinterpret_cast<const char *>(bytes.data()), bytes.size());
    out.close();
    require(bool(out), "Cannot write diagnostic file");
}

// Exercise the V2 method bindings and the actual Gamelet.update path after
// comparing the original diagnostic's checkpoint and replay.
void checkShifts(Session &s, bool horizontalFirst) {
    auto &vm = s.vm;
    const Word w = vm.state.width, h = vm.state.height;
    const Word screen = vm.slot(vm.state.gamelet, 14, 1);
    const Word g = vm.allocate(1), image = vm.allocate(2);
    vm.slot(g, 1, 0) = screen;
    vm.native(11, std::array{g, 0u, 0u, w, h});
    vm.native(24, std::array{image, w, h, 8u});
    auto &source = vm.object(image).image.pixels;
    auto red = [](int x, int y) { return ((x / 16) ^ (y / 16)) & 1; };
    auto wave = [](int i) { return 8 - std::abs(i % 32 - 16); };
    for (Word y = 0; y < h; ++y)
        for (Word x = 0; x < w; ++x)
            source[y * w + x] = red(x, y) ? 0xe0 : 0x03;
    const auto &update = vm.program.method(14, memberHash("update", "()V"));
    Words frame(w * h);
    // Reverse the order on replay so each method also runs on a fresh screen.
    for (bool horizontal : {horizontalFirst, !horizontalFirst}) {
        vm.native(0, std::array{g, 0u, 0u, w, h});
        const Word count = horizontal ? h : w, offsets = vm.array(0x90, count);
        for (Word i = 0; i < count; ++i) vm.arrayObject(offsets).slots[i] = Word(wave(i));
        const auto name = horizontal ? "doShiftHorizontal" : "doShiftVertical";
        const auto hash = memberHash(name, "(Lexen/Graphics;Lexen/Image;II[B)V");
        vm.invoke(vm.program.method(18, hash), std::array{g, image, 0u, 0u, offsets});
        require(!s.frame(frame), "FX submitted a frame before update");
        vm.invoke(update, std::array{vm.state.gamelet});
        require(s.frame(frame) && !s.frame(frame), "Missing or repeated FX frame");
        if (std::getenv("EXEN_CAPTURE")) {
            Buffer rgb;
            for (Word pixel : frame)
                for (int shift : {16, 8, 0}) rgb.push_back(Byte(pixel >> shift));
            writeFile(s.directory / (std::string(name) + ".rgb"), rgb);
        }
        for (int y = 0; y < int(h); ++y) {
            for (int x = 0; x < int(w); ++x) {
                const int sx = horizontal ? x - wave(y) : x;
                const int sy = horizontal ? y : y - wave(x);
                const bool outside = sx < 0 || sy < 0 || sx >= int(w) || sy >= int(h);
                const Word argb = outside ? 0xffffffff : red(sx, sy) ? 0xffff0000 : 0xff0000ff;
                require(frame[y * w + x] == argb, "Unexpected FX pixel");
            }
        }
    }
}

void run(const Path &root, const Path &system, bool record) {
    const auto file = root / "diagnostic.exn";
    const auto generated = diagnostic();
    if (record) {
        require(std::filesystem::create_directory(root), "Use a new diagnostic directory");
        writeFile(file, generated);
    }
    require(readGame(file) == generated, "Unexpected diagnostic EXN");
    Session s(file, root, system);
    auto &vm = s.vm;
    auto field = [&](Word i) { return vm.state.statics.at(54).at(i); };
    const auto &label = vm.object(field(1));
    require(label.type == 33 && label.text == "0.0 Euro(s)" && field(2) == label.text.size(),
            "Guest tariff string mismatch");
    require(vm.object(field(8)).text == "V2.00", "Wrong framework version");
    require(field(9) == 11 && field(10) == Word(-128), "Lost short or packed byte data");
    require(field(3) == (record ? 0u : '5'), "Cold guest context mismatch");
    Words pixels(vm.state.lcd.size());
    require(s.frame(pixels) && !s.frame(pixels), "Missing or repeated diagnostic update");
    std::vector<int16_t> pcm(37 * Melody::samplesPerMs);
    if (record) {
        s.button(7, true); // 6
        s.button(7, true);
        s.button(0, true); // 5
        require(field(4) == 2 && field(5) == 0 && field(6) == 0 && field(7) == 16,
                "Held chord, offline result or block length mismatch");
        s.advance(37, pcm);
        s.pause(true);
        require(field(5) == 2 && vm.state.music.note == '5', "Missing key releases or note");
        vm.collect();
        s.checkpoint(true);
        s.pause(false);
    } else {
        s.checkpoint(false);
        require(field(3) == 0 && field(5) == 2 && field(7) == 16 && vm.state.music.note == '5',
                "Wrong checkpoint fields");
        require(s.frame(pixels) && !s.frame(pixels), "Missing or repeated restored frame");
    }
    s.advance(37, pcm);
    require(std::any_of(pcm.begin(), pcm.end(), [](int16_t x) { return x != 0; }), "Silent replay");
    const Bytes samples(reinterpret_cast<const Byte *>(pcm.data()), pcm.size() * sizeof(pcm[0]));
    if (record) writeFile(root / "note.pcm", samples);
    const auto reference = readGame(root / "note.pcm");
    require(std::equal(samples.begin(), samples.end(), reference.begin(), reference.end()),
            "Restored audio differs");
    s.button(0, true);
    s.button(0, false);
    require(field(4) == 3 && field(5) == 3 && field(6) == 0 && field(7) == 24,
            "Lost request cursor or key after restore");
    auto state = vm.save();
    if (record) writeFile(root / "after.exnstate", state);
    require(readGame(root / "after.exnstate") == state, "Restored VM differs");
    checkShifts(s, record);
    std::cout << "Tariff length " << field(2) << ", bits " << field(7) << ", PCM peak "
              << *std::max_element(pcm.begin(), pcm.end()) << ", state " << std::hex
              << u32(state, state.size() - 4) << '\n';
    s.stop();
}
} // namespace

int main(int argc, char **argv) {
    try {
        require(argc == 4, "Usage: test-compat record|replay scratch system");
        const std::string_view mode(argv[1]);
        require(mode == "record" || mode == "replay", "Unknown diagnostic mode");
        run(argv[2], argv[3], mode == "record");
    } catch (const std::exception &e) {
        std::cerr << e.what() << '\n';
        return 1;
    } catch (const Thrown &e) {
        std::cerr << "Unhandled guest exception " << e.object << '\n';
        return 1;
    }
}
