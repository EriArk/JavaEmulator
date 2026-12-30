// SPDX-License-Identifier: GPL-3.0-only
// Host check. Link with segments.cpp and the locked LunaSVG and PlutoVG units.
#undef NDEBUG
#include "board.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstdio>
#include <string>
#include <vector>

namespace {
using namespace pocket;
constexpr unsigned width = 252, area = width * 360;
constexpr uint32_t blank = 0xffb3b5b8, guard = 0x12345678;
std::vector<uint32_t> frame(area + 2, guard);
auto pixels = frame.data() + 1;
std::array<uint64_t, 8> lines{};

bool load(const std::string &s) {
    return brick_screen(reinterpret_cast<const uint8_t *>(s.data()), s.size());
}

void draw() {
    brick_pixels(lines.data(), pixels);
    assert(frame.front() == guard && frame.back() == guard);
    assert(std::all_of(pixels, pixels + area, [](uint32_t c) { return c >> 24 == 255; }));
}

void emptyScreen() {
    draw();
    assert(std::count(pixels, pixels + area, blank) == area);
}

std::string document(const std::string &shapes) {
    return "<svg width='252' height='360'>" + shapes + "</svg>";
}

void allPins() {
    std::string grid;
    for (unsigned i = 0; i < 320; ++i)
        grid += "<rect x='" + std::to_string(i % 40) + "' y='" + std::to_string(i / 40) +
                "' width='1' height='1'><title>" + std::to_string(i / 40) + "." +
                std::to_string(i % 40) + "</title></rect>";
    assert(load(document(grid)));
    for (unsigned i = 0; i < 320; ++i) {
        lines.fill(~uint64_t(0) << 40);
        lines[i / 40] |= uint64_t(1) << (i % 40);
        draw();
        assert(pixels[i / 40 * width + i % 40] == 0xff000000);
        assert(std::count(pixels, pixels + area, blank) == area - 1);
    }
    lines.fill(0);
    emptyScreen();
}

void sharpPins() {
    // Exercise every group.segment.common index, including bit 63 of each bank.
    std::string grid;
    for (unsigned i = 0; i < 256; ++i)
        grid += "<rect x='" + std::to_string(i) + "' width='1' height='1'><title>" +
                std::to_string(i / 64) + "." + std::to_string((i / 4) % 16) + "." +
                std::to_string(i % 4) + "</title></rect>";
    for (auto type : {Sharp::Tiger, Sharp::Forever}) {
        unsigned w = sharp_width(type);
        auto svg = "<svg width='" + std::to_string(w) + "' height='360'>" + grid + "</svg>";
        assert(sharp_screen(type, reinterpret_cast<const uint8_t *>(svg.data()), svg.size()));
        std::vector<uint32_t> target(w * 360 + 2, guard);
        uint64_t groups[4]{};
        for (unsigned bit = 0; bit < 8; ++bit) {
            std::fill_n(groups, 4, 0);
            for (unsigned i = 0; i < 256; ++i)
                if ((i >> bit) & 1) groups[i / 64] |= uint64_t(1) << (i % 64);
            sharp_pixels(groups, true, target.data() + 1);
            for (unsigned i = 0; i < 256; ++i) {
                bool set = (i >> bit) & 1;
                uint32_t expected = type == Sharp::Tiger ? (set ? 0xff000000 : 0xffd5d9c7)
                                                        : (set ? 0xffff333a : 0xff000000);
                assert(target[i + 1] == expected);
            }
            assert(target.front() == guard && target.back() == guard);
        }
        if (type == Sharp::Forever) {
            sharp_pixels(groups, false, target.data() + 1);
            assert(std::count(target.begin(), target.end(), 0xff000000u) == w * 360);
        }
        lcd_screen_close();
    }
}

void backlight() {
    // A fixed white mark, a colored strip crossed by a switched segment,
    // and a black mark over its right edge. Only the segment follows A0.
    for (auto type : {Sharp::Toshinden, Sharp::Forever, Sharp::Indy, Sharp::Tiger}) {
        unsigned w = sharp_width(type);
        auto svg = "<svg width='" + std::to_string(w) + "' height='360'>"
                   "<rect width='1' height='1' fill='white'/>"
                   "<rect x='1' width='2' height='1' fill='#6496c8'/>"
                   "<rect x='2' width='2' height='1'><title>0.0.0</title></rect>"
                   "<rect x='3' width='1' height='1'/></svg>";
        assert(sharp_screen(type, reinterpret_cast<const uint8_t *>(svg.data()), svg.size()));
        std::vector<uint32_t> target(w * 360);
        bool red = type != Sharp::Tiger;
        uint32_t white = red ? 0xffff333a : 0xffffffff;
        uint32_t strip = red ? 0xff641e2e : 0xff6496c8;
        uint32_t active = red ? 0xffff333a : 0xff000000;
        for (unsigned pressed : {0, 1, 0}) {
            uint64_t groups[4]{pressed};
            sharp_pixels(groups, true, target.data());
            assert(target[0] == white && target[1] == strip);
            assert(target[2] == (pressed ? active : strip) && target[3] == 0xff000000);
            sharp_pixels(groups, false, target.data());
            if (red) assert(std::count(target.begin(), target.end(), 0xff000000u) == w * 360);
            else assert(target[0] == white && target[2] == (pressed ? active : strip));
        }
        lcd_screen_close();
    }
}

void layers() {
    assert(load("<svg viewBox='10 20 252 360'><g transform='translate(10 20)'>"
                "<rect width='1' height='1' fill='#1e2020'><title>7.39</title></rect>"
                "</g></svg>"));
    lines[7] = uint64_t(1) << 39;
    draw();
    assert(pixels[0] == 0xff1e2020 && pixels[1] == blank);
    const std::string svg = R"svg(<?xml version="1.0"?>
        <!-- synthetic geometry -->
        <svg xmlns="http://www.w3.org/2000/svg" width="504" height="720" viewBox="0 0 126 180">
          <defs/>
          <rect width="2" height="2" fill="#ffffff"/>
          <g transform="translate(2,3)" style="fill:#102030">
            <title id="group-title"> 2.13 </title>
            <rect width="4" height="4"/>
            <path d="M 6 0 h 2 v 2 h -2 z"/>
          </g>
          <rect x="3" y="4" width="1" height="1" fill="#0080fe"><title>7.39</title></rect>
          <path fill="#aa8800" d="M125 179h1v1h-1z"><title>7.39</title></path>
          <g opacity="0.5"><title>0.0</title>
            <rect width="1" height="1"/><rect width="1" height="1"/>
          </g>
        </svg>)svg";
    assert(load(svg));
    lines.fill(0);
    draw();
    assert(pixels[0] == 0xffffffff && pixels[4] == blank);
    assert(pixels[6 * width + 4] == blank && pixels[area-1] == blank);
    lines[2] = 1u << 13;
    draw();
    assert(pixels[6 * width + 4] == 0xff102030 && pixels[6 * width + 3] == blank);
    assert(pixels[6 * width + 16] == 0xff102030 && pixels[8 * width + 6] == 0xff102030);
    lines[0] = 1;
    lines[7] = uint64_t(1) << 39;
    draw();
    assert(pixels[0] == 0xff7f7f7f || pixels[0] == 0xff808080);
    assert(pixels[8 * width + 6] == 0xff0080fe && pixels[area-1] == 0xffaa8800);
    auto expected = frame;
    std::fill_n(pixels, area, 0);
    draw();
    assert(frame == expected);
    lcd_screen_close();
    lcd_screen_close();
    emptyScreen();
    assert(load(svg));
    draw();
    assert(frame == expected);
    brick_pixels(nullptr, pixels);
    assert(pixels[0] == 0xffffffff && pixels[area-1] == blank);
    brick_pixels(lines.data(), nullptr);
}

void invalid() {
    std::string rect = "<rect width='4' height='5'><title>0.0</title></rect>";
    const auto good = document(rect);
    std::string limit = good;
    limit.resize(2 * 1024 * 1024, ' ');
    assert(load(limit));
    assert(!load(limit + " "));
    emptyScreen();
    assert(!brick_screen(nullptr, 1) && !load(""));
    assert(!load(good.substr(0, good.size() - 6)));
    assert(!load(good + good) && !load(good + '\0'));
    assert(!load("<!DOCTYPE svg>" + good));
    for (auto attr : {"width='0' height='360'", "width='50000' height='1'",
                      "viewBox='0 0 0 360'", "viewBox='0 0 252 junk'", ""})
        assert(!load("<svg " + std::string(attr) + ">" + rect + "</svg>"));
    assert(!load(document("<rect width='4' height='5' id='0.0'/>")));
    for (auto bad : {"8.0", "0.40", "-1.2", "2.-1", "3.2x", "1.00", "0", "0.0.1", ""})
        assert(!load(document("<rect width='1' height='1'><title>" + std::string(bad) +
                              "</title></rect>")));
    for (auto bad : {"<g></path>", "<script/>", "<image href='file:///unused'/>",
                     "<use xlink:href='#id'/>", "<image/>", "<style/>", "<foreignObject/>",
                     "<rect fill='url(http://unused)' width='1' height='1'/>",
                     "<rect fill='url (#id)' width='1' height='1'/>",
                     "<rect width='1' height='1' style='stroke-dasharray:0.000001'/>",
                     "<path d='M1 1 h4 v4z invalid'/>", "<path d='M1 1 h1e9999999999'/>",
                     "<g transform='scale(999999)'><rect width='1' height='1'/></g>",
                     "<g><title>1.1</title><title>1.2</title></g>"})
        assert(!load(document(rect + bad)));
    std::string deep = rect;
    for (unsigned i = 0; i < 40; ++i) deep = "<g>" + deep + "</g>";
    assert(!load(document(deep)));
    std::string many;
    for (unsigned i = 0; i < 1025; ++i) many += rect;
    assert(!load(document(many)));
    std::string full;
    for (unsigned i = 0; i < 5; ++i)
        full += "<rect width='252' height='360'><title>1.2</title></rect>";
    assert(!load(document(full)));
    emptyScreen();
    assert(load(good));
    draw();
    assert(pixels[0] == 0xff000000 && pixels[area-1] == blank);
    assert(!load("invalid"));
    emptyScreen();
}
} // namespace

int main() {
    backlight();
    emptyScreen();
    allPins();
    sharpPins();
    layers();
    invalid();
    pocket::lcd_screen_close();
    std::puts("LCD segment checks passed");
}
