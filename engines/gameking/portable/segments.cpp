// SPDX-License-Identifier: GPL-3.0-only
// E-23 Plus Mark II and Sharp LCDs. See SEGMENTS.txt and SHARP.txt.
#include "board.h"
#include <lunasvg.h>
#include <plutovg.h>
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <string_view>
#include <utility>
#include <vector>

namespace pocket {
namespace {
using View = std::string_view;
constexpr unsigned brickWidth = 252, height = 360;
enum class Glass { Brick, Tiger, RZone };
Glass glass = Glass::Brick;
unsigned screenWidth = brickWidth;
constexpr int fixed = -1;
constexpr View space = " \t\r\n";

struct Pixel { unsigned offset; uint32_t argb; };
struct Layer { int pin; std::vector<Pixel> mask; };
std::vector<Layer> screen;

View trim(View s) {
    auto start = s.find_first_not_of(space);
    if (start == View::npos) return {};
    return s.substr(start, s.find_last_not_of(space) - start + 1);
}

bool digit(char c) { return c >= '0' && c <= '9'; }

bool label(View s, int &pin, Glass kind) {
    if (kind != Glass::Brick) {
        // GROUP.SEGMENT.COMMON, with 16 x 4 pins per bank.
        if (pin != fixed || (s.size() != 5 && s.size() != 6) || s[1] != '.' ||
            s[0] < '0' || s[0] > '3' || s[s.size()-2] != '.' ||
            s.back() < '0' || s.back() > '3' || !digit(s[2])) return false;
        int y = s[2] - '0';
        if (s.size() == 6) {
            if (y != 1 || s[3] < '0' || s[3] > '5') return false;
            y = 10 + s[3] - '0';
        }
        pin = (s[0] - '0') * 64 + y * 4 + (s.back() - '0');
        return true;
    }
    if (pin != fixed || (s.size() != 3 && s.size() != 4) ||
        s[0] < '0' || s[0] > '7' || s[1] != '.' || !digit(s[2])) return false;
    int seg = s[2] - '0';
    if (s.size() == 4) {
        if (!seg || seg > 3 || !digit(s[3])) return false;
        seg = seg * 10 + s[3] - '0';
    }
    pin = (s[0] - '0') * 40 + seg;
    return true;
}

// LunaSVG ignores <title>. Keep a parallel index of groups and shapes in
// document order. Admit only flat paints and direct geometry before loading,
// since the library can open files for images and expand references in build().
struct Part { View tag; int parent, pin = fixed; };

bool indexTitles(View svg, std::vector<Part> &parts, Glass kind) {
    if (svg.find('\0') != View::npos || svg.find('&') != View::npos ||
        svg.find("/*") != View::npos || svg.find("href") != View::npos) return false;
    for (auto pos = svg.find("url"); pos != View::npos; pos = svg.find("url", pos + 3)) {
        auto next = svg.find_first_not_of(space, pos + 3);
        if (next != View::npos && svg[next] == '(') return false;
    }
    // Limit exponents before LunaSVG accumulates them in a signed int.
    for (size_t i = 1; i + 1 < svg.size(); ++i) {
        if ((svg[i] != 'e' && svg[i] != 'E') || !digit(svg[i - 1])) continue;
        size_t j = i + 1 + (svg[i + 1] == '-' || svg[i + 1] == '+');
        for (size_t k = j; k < svg.size() && digit(svg[k]); ++k)
            if (k - j >= 9) return false;
    }

    struct Open { View tag; int part; };
    std::vector<Open> stack;
    unsigned tags = 0;
    while (!(svg = trim(svg)).empty()) {
        if (!stack.empty() && stack.back().part < 0 && svg.front() != '<') {
            auto next = svg.find('<');
            if (next == View::npos) return false;
            svg.remove_prefix(next); // editor metadata
        }
        if (svg.substr(0, 4) == "<!--") {
            auto end = svg.find("-->");
            if (end == View::npos || end < 4) return false;
            svg.remove_prefix(end + 3);
            continue;
        }
        auto end = svg.find('>');
        if (svg.front() != '<' || end == View::npos || end < 2 || ++tags > 8192) return false;
        View body = svg.substr(1, end - 1);
        svg.remove_prefix(end + 1);
        if (body.find('<') != View::npos || body.size() > 65536) return false;
        if (body.substr(0, 5) == "?xml " && body.back() == '?' && parts.empty()) continue;
        if (body.front() == '/') {
            if (stack.empty() || trim(body.substr(1)) != stack.back().tag) return false;
            stack.pop_back();
            continue;
        }
        View tag = body.substr(0, body.find_first_of("/ \t\r\n"));
        if (tag.empty() || (tag == "title" && body.back() == '/') || stack.size() >= 32) return false;
        int parent = stack.empty() ? -1 : stack.back().part;
        int part = -1;
        if (stack.empty()) {
            if (tag != "svg" || !parts.empty()) return false;
            parts.push_back({tag, -1});
            part = 0;
        } else if (tag == "title") {
            auto stop = svg.find('<');
            if (stop == View::npos || svg.substr(stop, 8) != "</title>") return false;
            if (parent > 0 && !label(trim(svg.substr(0, stop)), parts[parent].pin, kind)) return false;
            svg.remove_prefix(stop + 8);
            continue;
        } else if (tag == "g" || tag == "rect" || tag == "path" || tag == "circle" ||
                   tag == "ellipse" || tag == "polygon" || tag == "polyline" || tag == "line") {
            if (parent < 0 || (parent && parts[parent].tag != "g") || parts.size() >= 1024)
                return false;
            part = int(parts.size());
            parts.push_back({tag, parent});
        } else if (tag != "defs" && tag != "metadata" && tag != "desc" &&
                   tag.find(':') == View::npos) {
            return false;
        }
        if (body.back() != '/') stack.push_back({tag, part});
    }
    return stack.empty() && parts.size() > 1;
}

// Reject missing or invalid viewport information rather than letting LunaSVG
// infer screen size from the bounding box of whichever segments are present.
bool viewport(const lunasvg::Element &root) {
    bool viewBox = root.hasAttribute("viewBox");
    if (viewBox) {
        const char *s = root.getAttribute("viewBox").c_str();
        for (int i = 0; i < 4; ++i) {
            char *end;
            float n = std::strtof(s, &end);
            if (end == s || !(std::abs(n) <= 65536) || (i >= 2 && n <= 0)) return false;
            s = end + std::strspn(end, " \t\r\n");
            if (i < 3 && *s == ',') ++s;
        }
        if (*s) return false;
    }
    for (auto name : {"width", "height"}) {
        if (viewBox && !root.hasAttribute(name)) continue;
        char *end;
        float n = std::strtof(root.getAttribute(name).c_str(), &end);
        auto units = trim(end);
        if (!(n > 0 && n <= 65536) || (!units.empty() && units != "px" && units != "mm" &&
            units != "cm" && units != "in" && units != "pt" && !(viewBox && units == "%")))
            return false;
    }
    return true;
}

bool validGeometry(const lunasvg::Element &element, View tag) {
    auto dash = trim(element.getAttribute("stroke-dasharray"));
    if (!dash.empty() && dash != "none") return false;
    const auto &transform = element.getAttribute("transform");
    plutovg_matrix_t matrix;
    if (!transform.empty() && !plutovg_matrix_parse(&matrix, transform.data(), transform.size()))
        return false;
    if (tag != "path") return true;
    // LunaSVG also accepts partial paths. Require complete data.
    const auto &d = element.getAttribute("d");
    auto *path = plutovg_path_create();
    bool ok = path && !d.empty() && plutovg_path_parse(path, d.data(), d.size()) &&
              plutovg_path_get_elements(path, nullptr) <= 8192;
    plutovg_path_destroy(path);
    return ok;
}

// The HeadGear backlight multiplies the whole display by (1, 0.2, 0.23).
// Switched shapes supply coverage only. Fixed artwork retains its ink.
uint32_t headgearColor(uint32_t paint, int pin) {
    if (pin != fixed) paint = (paint >> 24) * 0x01010101u;
    unsigned green = ((paint >> 8) & 255) / 5;
    unsigned blue = (paint & 255) * 23 / 100;
    return (paint & 0xffff0000u) | (green << 8) | blue;
}

bool rasterize(View svg, std::vector<Layer> &layers, unsigned width, Glass kind) {
    const unsigned area = width * height;
    std::vector<Part> parts;
    if (!indexTitles(svg, parts, kind)) return false;
    auto doc = lunasvg::Document::loadFromData(svg.data(), svg.size());
    if (!doc || !viewport(doc->documentElement())) return false;
    auto elements = doc->querySelectorAll("svg,g,rect,path,circle,ellipse,polygon,polyline,line");
    if (elements.size() != parts.size()) return false;
    for (size_t i = 0; i < parts.size(); ++i)
        if (!validGeometry(elements[i], parts[i].tag)) return false;

    float w = doc->width(), h = doc->height();
    if (!(w >= 1 && w <= 16384 && h >= 1 && h <= 16384)) return false;
    auto scale = lunasvg::Matrix::scaled(width / w, height / h);
    lunasvg::Bitmap bitmap(width, height);
    if (bitmap.isNull() || bitmap.stride() != int(width * 4)) return false;

    // Validate descendants as well as their groups before issuing any draw.
    for (size_t i = 1; i < parts.size(); ++i) {
        auto &part = parts[i];
        auto &element = elements[i];
        auto bounds = element.getGlobalBoundingBox().transformed(scale);
        for (float v : {bounds.x, bounds.y, bounds.w, bounds.h})
            if (!(std::abs(v) <= 4096)) return false;
        if (parts[part.parent].pin != fixed) {
            if (part.pin != fixed) return false;
            part.pin = parts[part.parent].pin;
        } else if (part.tag == "g" && part.pin == fixed) {
            auto opacity = trim(element.getAttribute("opacity"));
            if ((!opacity.empty() && opacity != "1" && opacity != "1.0") ||
                trim(element.getAttribute("display")) == "none") return false;
        }
    }

    unsigned remaining = area * 4;
    bool switched = false;
    for (size_t i = 1; i < parts.size(); ++i) {
        const auto &part = parts[i];
        // Render a titled group as one unit, including its own opacity.
        if (parts[part.parent].pin != fixed || (part.tag == "g" && part.pin == fixed)) continue;
        bitmap.clear(0);
        elements[i].render(bitmap, scale * elements[part.parent].getGlobalMatrix());
        auto data = reinterpret_cast<const uint32_t *>(bitmap.data());
        Layer layer{part.pin, {}};
        for (unsigned j = 0; j < area; ++j) {
            if (!(data[j] >> 24)) continue;
            if (!remaining) return false;
            --remaining;
            uint32_t paint = kind == Glass::RZone ? headgearColor(data[j], part.pin) : data[j];
            layer.mask.push_back({j, paint});
        }
        if (layer.mask.empty()) return false;
        switched |= part.pin != fixed;
        layers.push_back(std::move(layer));
    }
    return switched;
}

// PlutoVG supplies premultiplied ARGB. Keep overlaps in SVG paint order.
uint32_t over(uint32_t src, uint32_t dst) {
    unsigned inverse = 255 - (src >> 24);
    if (!inverse) return src;
    auto channel = [&](unsigned shift) {
        return ((((dst >> shift) & 255) * inverse + 127) / 255) << shift;
    };
    return 0xff000000 | (src + channel(16) + channel(8) + channel(0));
}
} // namespace

void lcd_screen_close() {
    std::vector<Layer>().swap(screen);
    glass = Glass::Brick;
    screenWidth = brickWidth;
}

static bool openScreen(const uint8_t *svg, size_t bytes, unsigned width, Glass kind) {
    lcd_screen_close();
    if (!svg || !bytes || bytes > 2 * 1024 * 1024) return false;
    std::vector<Layer> layers;
    if (!rasterize({reinterpret_cast<const char *>(svg), bytes}, layers, width, kind)) return false;
    glass = kind;
    screenWidth = width;
    screen.swap(layers);
    return true;
}

bool brick_screen(const uint8_t *svg, size_t bytes) {
    return openScreen(svg, bytes, brickWidth, Glass::Brick);
}

bool sharp_screen(Sharp type, const uint8_t *svg, size_t bytes) {
    return openScreen(svg, bytes, sharp_width(type),
                      type == Sharp::Tiger ? Glass::Tiger : Glass::RZone);
}

void brick_pixels(const uint64_t *segments, uint32_t *pixels) {
    if (!pixels || glass != Glass::Brick) return;
    std::fill_n(pixels, brickWidth * height, 0xffb3b5b8u);
    for (const auto &layer : screen) {
        int pin = layer.pin;
        if (pin != fixed && (!segments || !(segments[pin / 40] & (uint64_t(1) << (pin % 40)))))
            continue;
        for (auto pixel : layer.mask)
            pixels[pixel.offset] = over(pixel.argb, pixels[pixel.offset]);
    }
}

void sharp_pixels(const uint64_t *groups, bool light, uint32_t *pixels) {
    if (!pixels || glass == Glass::Brick) return;
    bool red = glass == Glass::RZone;
    std::fill_n(pixels, screenWidth * height, red ? 0xff000000u : 0xffd5d9c7u);
    if (red && !light) return;
    for (const auto &layer : screen) {
        int pin = layer.pin;
        if (pin != fixed && !(groups[pin / 64] & (uint64_t(1) << (pin % 64)))) continue;
        for (auto pixel : layer.mask)
            pixels[pixel.offset] = over(pixel.argb, pixels[pixel.offset]);
    }
}
} // namespace pocket
