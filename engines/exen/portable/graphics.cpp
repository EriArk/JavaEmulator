// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <cstdlib>
#include <utility>

namespace exn {
namespace {
// Framework class numbers and instance slots from the 4CVP field tables.
constexpr Word graphicsClass = 1, imageClass = 2, textureClass = 3, paletteClass = 5, resourceClass = 6;
constexpr Word maxPixels = 1024 * 1024;
constexpr size_t fontOffset = 0x54dd0;
using Coord = std::int64_t;
constexpr Coord glyphHeight = 8;

Coord coord(Word w) { return static_cast<std::int32_t>(w); }

Word area(Word width, Word height) {
    require(width && height && width <= 4096 && height <= 4096 && width * height <= maxPixels,
            "Invalid ExEn image size");
    return width * height;
}

void validate(const Image &image) {
    require((image.depth == 4 || image.depth == 8) &&
            image.pixels.size() == area(image.width, image.height) && image.palette.size() <= 256,
            "Invalid ExEn bitmap");
}

Words &elements(VM &vm, Word handle, Word type) {
    auto &array = vm.arrayObject(handle);
    require(array.element == type, "Unexpected ExEn graphics array type");
    return array.slots;
}

// Java int colours use AARRGGBB. Native images and LCD pixels use AABBGGRR.
Word swapRB(Word c) {
    return (c & 0xff00ff00) | ((c & 255) << 16) | ((c >> 16) & 255);
}

Byte rgb332(Word c) {
    return Byte((c & 0xe0) | ((c >> 11) & 0x1c) | ((c >> 22) & 3));
}

Word expand(Byte p) {
    const Word r = (p >> 5) * 255 / 7, g = ((p >> 2) & 7) * 255 / 7, b = (p & 3) * 85;
    return 0xff000000 | (b << 16) | (g << 8) | r;
}

Word colour(const Image &image, Byte p) {
    if (!image.palette.empty()) {
        require(p < image.palette.size(), "ExEn palette index out of range");
        return image.palette[p];
    }
    if (image.depth == 4) return 0xff000000 | (p & 15) * 0x111111;
    return expand(p);
}

Byte nearest(const Image &image, Word c) {
    if (image.palette.empty()) return image.depth == 8 ? rgb332(c) : 255;
    Word best = none;
    Byte index = 0;
    for (size_t i = 0; i < image.palette.size(); ++i) {
        Word distance = 0;
        for (int shift : {0, 8, 16}) {
            const int delta = int((c >> shift) & 255) - int((image.palette[i] >> shift) & 255);
            distance += delta * delta;
        }
        if (distance < best) {
            best = distance;
            index = Byte(i);
        }
    }
    return index;
}

Words *javaPalette(VM &vm, Word handle) {
    const Word palette = vm.slot(handle, imageClass, 5);
    if (!palette) return nullptr;
    const Word table = vm.slot(palette, paletteClass, 1);
    if (!table) return nullptr;
    auto &entries = elements(vm, table, 0x59);
    require(entries.size() <= 256, "Oversized ExEn palette");
    return &entries;
}

void importPalette(Image &image, const Words &entries) {
    image.palette.resize(entries.size());
    std::transform(entries.begin(), entries.end(), image.palette.begin(), swapRB);
}

Image &bitmap(VM &vm, Word handle) {
    Image &image = vm.object(handle).image;
    validate(image);
    // The VM stores palettes by value. Observe changes to the aliased Java array
    // at sampling time, retaining decoder colours until the array exists.
    if (!image.palette.empty()) {
        if (auto *entries = javaPalette(vm, handle)) importPalette(image, *entries);
    }
    return image;
}

void composite(Byte &dst, const Image &src, Byte p) {
    if (p == src.transparent) return;
    if (src.palette.empty() && src.depth == 8) {
        dst = p;
        return;
    }
    const Word c = colour(src, p);
    const Byte ink = rgb332(c);
    const Word alpha = src.alpha ? c >> 24 : 255;
    if (alpha == 255) {
        dst = ink;
    } else if (alpha) {
        auto mix = [&](Word mask, int shift) {
            const Word a = (ink >> shift) & mask, b = (dst >> shift) & mask;
            return ((a * alpha + b * (255 - alpha) + 127) / 255) << shift;
        };
        dst = Byte(mix(7, 5) | mix(7, 2) | mix(3, 0));
    }
}

struct Box {
    Coord left, top, right, bottom;

    bool contains(Coord x, Coord y) const {
        return left <= x && x < right && top <= y && y < bottom;
    }

    Box crop(Coord x, Coord y, Coord w, Coord h) const {
        const Coord l = std::clamp(x, left, right), t = std::clamp(y, top, bottom);
        return {l, t, std::clamp(x + w, l, right), std::clamp(y + h, t, bottom)};
    }
};

struct Canvas {
    Image &image;
    Box clip;
    Byte ink;

    Byte &at(Coord x, Coord y) const { return image.pixels[y * image.width + x]; }
    Byte store(Byte p) const { return image.depth == 4 ? p & 15 : p; }
    void fill(Box box, Byte p) const {
        if (box.left == box.right) return;
        for (Coord y = box.top; y < box.bottom; ++y)
            std::fill_n(&at(box.left, y), box.right - box.left, store(p));
    }
};

void blit(const Canvas &out, const Image &source, Args a) {
    const Coord dx = coord(a[2]), dy = coord(a[3]), dw = coord(a[4]), dh = coord(a[5]);
    const Coord sx = coord(a[7]), sy = coord(a[8]), sw = coord(a[9]), sh = coord(a[10]);
    if (dw <= 0 || dh <= 0 || sw <= 0 || sh <= 0 || source.depth > out.image.depth ||
        out.image.depth == 4) return;
    const Word transform = (sw == dw && sh == dh) ? a[11] : 0;
    require(transform <= 5, "Invalid ExEn image transform");
    const bool rotate = transform >= 4;
    const Box box = out.clip.crop(dx, dy, rotate ? dh : dw, rotate ? dw : dh);
    if (box.left == box.right || box.top == box.bottom) return;
    // Preserve the source even for overlapping regions of the same image.
    const Buffer snapshot = &out.image == &source ? source.pixels : Buffer{};
    const Buffer &pixels = snapshot.empty() ? source.pixels : snapshot;
    for (Coord y = box.top; y < box.bottom; ++y) {
        for (Coord x = box.left; x < box.right; ++x) {
            const Coord i = x - dx, j = y - dy;
            Coord u = rotate ? j : (i * sw) / dw, v = rotate ? i : (j * sh) / dh;
            if (transform == 2 || transform == 3 || transform == 4) u = sw - 1 - u;
            if (transform == 1 || transform == 3 || transform == 5) v = sh - 1 - v;
            u += sx;
            v += sy;
            if (u >= 0 && v >= 0 && u < source.width && v < source.height)
                composite(out.at(x, y), source, pixels[v * source.width + u]);
        }
    }
}

// V2 FX shifts one source row or column per signed byte. Index the offsets
// before clipping so a partially visible effect keeps the same phase.
void shift(const Canvas &out, const Image &source, Coord x, Coord y, Args offsets, bool horizontal) {
    if (out.image.depth != 8) return;
    // Vertical FX advances the source by an extra -x when starting off the
    // left edge. Bound the read even if the entire image is off screen.
    const Coord skip = !horizontal && x < 0 ? -x : 0;
    const Coord count = std::min<Coord>(offsets.size(), horizontal ? source.height : source.width - skip);
    if (count <= 0) return;
    const Buffer snapshot = &out.image == &source ? source.pixels : Buffer{};
    const Buffer &pixels = snapshot.empty() ? source.pixels : snapshot;
    for (Coord i = 0; i < count; ++i) {
        const Coord delta = std::int8_t(offsets[i]);
        const Coord dx = x + (horizontal ? delta : i), dy = y + (horizontal ? i : delta);
        const Coord sx = horizontal ? 0 : i + skip, sy = horizontal ? i : 0;
        const Box box = out.clip.crop(dx, dy, horizontal ? source.width : 1, horizontal ? 1 : source.height);
        for (Coord py = box.top; py < box.bottom; ++py) {
            for (Coord px = box.left; px < box.right; ++px)
                composite(out.at(px, py), source, pixels[(sy + py - dy) * source.width + sx + px - dx]);
        }
    }
}

struct Point { Coord x, y; };

void line(const Canvas &out, Point a, Point b) {
    const Box &c = out.clip;
    if (c.left == c.right || c.top == c.bottom) return;
    // The framework clips signed 16-bit endpoints, including rectangle edges.
    a = {std::int16_t(a.x), std::int16_t(a.y)};
    b = {std::int16_t(b.x), std::int16_t(b.y)};
    auto region = [&](Point p) {
        return (p.x < c.left ? 1 : p.x >= c.right ? 2 : 0) |
               (p.y < c.top ? 4 : p.y >= c.bottom ? 8 : 0);
    };
    while (region(a) || region(b)) {
        if (region(a) & region(b)) return;
        Point &p = region(a) ? a : b;
        const int outside = region(p);
        if (outside & 12) {
            const Coord y = outside & 4 ? c.top : c.bottom - 1;
            p.x += (y - p.y) * (b.x - a.x) / (b.y - a.y);
            p.y = y;
        } else {
            const Coord x = outside & 1 ? c.left : c.right - 1;
            p.y += (x - p.x) * (b.y - a.y) / (b.x - a.x);
            p.x = x;
        }
    }
    const Coord dx = std::abs(b.x - a.x), dy = std::abs(b.y - a.y);
    Coord error = dx - dy;
    for (;;) {
        out.at(a.x, a.y) = out.store(out.ink);
        if (a.x == b.x && a.y == b.y) break;
        const Coord twice = error * 2;
        if (twice >= -dy) { error -= dy; a.x += a.x < b.x ? 1 : -1; }
        if (twice <= dx) { error += dx; a.y += a.y < b.y ? 1 : -1; }
    }
}

struct Vertex {
    Coord x, y, u, v;
};

void triangle(VM &vm, const Canvas &out, Args a, bool textured) {
    std::array<Vertex, 3> points{};
    const Image *texture = nullptr;
    if (textured) {
        texture = &bitmap(vm, vm.slot(a[7], textureClass, 2));
        require(out.image.depth == 8 && out.image.palette.empty() && !texture->palette.empty(),
                "Unsupported ExEn texture format");
        const auto &u = elements(vm, vm.slot(a[7], textureClass, 0), 0x59);
        const auto &v = elements(vm, vm.slot(a[7], textureClass, 1), 0x59);
        require(u.size() >= 3 && v.size() >= 3, "Truncated ExEn texture map");
        for (size_t i = 0; i < 3; ++i) {
            points[i].u = coord(u[i]);
            points[i].v = coord(v[i]);
        }
    }
    for (size_t i = 0; i < 3; ++i) {
        points[i].x = coord(a[1 + 2 * i]);
        points[i].y = coord(a[2 + 2 * i]);
    }
    std::sort(points.begin(), points.end(), [](Vertex p, Vertex q) { return p.y < q.y; });
    const auto &[top, mid, bottom] = points;
    // Edges use a 16.16 step. Evaluate from the original vertex after clipping.
    auto edge = [](Vertex p, Vertex q, Coord y) {
        auto interpolate = [&](Coord start, Coord end) {
            const Coord step = (end - start) * 65536 / (q.y - p.y);
            return start * 65536 + (y - p.y) * step;
        };
        return Vertex{interpolate(p.x, q.x) >> 16, y, interpolate(p.u, q.u), interpolate(p.v, q.v)};
    };
    const Coord end = std::min(bottom.y, out.clip.bottom);
    for (Coord y = std::max(top.y, out.clip.top); y < end; ++y) {
        Vertex l = edge(top, bottom, y);
        Vertex r = y < mid.y ? edge(top, mid, y) : edge(mid, bottom, y);
        if (l.x > r.x) std::swap(l, r);
        const Box span = out.clip.crop(l.x, y, r.x - l.x + 1, 1);
        if (!texture) {
            out.fill(span, out.ink);
            continue;
        }
        const Coord width = std::max<Coord>(1, r.x - l.x);
        const Coord du = (r.u - l.u) / width, dv = (r.v - l.v) / width;
        for (Coord x = span.left; x < span.right; ++x) {
            const Coord u = (l.u + du * (x - l.x) + 32768) >> 16;
            const Coord v = (l.v + dv * (x - l.x) + 32768) >> 16;
            if (u >= 0 && v >= 0 && u < texture->width && v < texture->height)
                composite(out.at(x, y), *texture, texture->pixels[v * texture->width + u]);
        }
    }
}

template<class Text>
void drawText(const VM &vm, const Canvas &out, Text text, Coord x, Coord y) {
    const Bytes font = part(vm.program.system, fontOffset, glyphHeight * 160);
    for (size_t i = 0; i < text.size() && x < out.clip.right; ++i, x += 6) {
        const Byte ch = Byte(text[i]);
        if (ch == 255) break;
        const Box box = out.clip.crop(x, y, 5, glyphHeight);
        for (Coord py = box.top; py < box.bottom; ++py) {
            for (Coord px = box.left; px < box.right; ++px) {
                const Coord bit = ch * 5 + px - x;
                if (!(font[(py - y) * 160 + bit / 8] & (128 >> (bit % 8))))
                    out.at(px, py) = out.store(out.ink);
            }
        }
    }
}

void drawCommand(VM &vm, Args a) {
    require(a.size() == 4, "Invalid ExEn drawCommand arguments");
    const auto &label = vm.object(a[2]);
    require(label.type == 33, "Expected ExEn command string");
    Image &target = bitmap(vm, vm.slot(a[1], graphicsClass, 0));
    const auto text = std::string_view(label.text).substr(0, target.width / 6);
    if (text.empty() || target.height < 9 || a[3] > 1) return;
    const Coord x = a[3] == 0 ? target.width - 6 * text.size() : 1;
    const Canvas full{target, {0, 0, target.width, target.height}, 0};
    drawText(vm, full, text, x, target.height - 9);
}

std::string_view label(VM &vm, Word handle) {
    const auto &value = vm.object(handle);
    require(value.type == 33, "Expected ExEn label");
    return value.text;
}

// The built-in font advances six pixels per character. Keep slices into the
// guest string so measurement, scrolling and painting share the same breaks.
std::vector<std::string_view> wrap(std::string_view text, Coord width) {
    const size_t columns = std::max<Coord>(1, width / 6);
    std::vector<std::string_view> lines;
    while (!text.empty()) {
        auto line = text.substr(0, columns);
        const auto newline = line.find('\n');
        if (newline != line.npos) {
            lines.push_back(line.substr(0, newline));
            text.remove_prefix(newline + 1);
        } else {
            if (line.size() == columns) {
                const auto space = line.rfind(' ');
                if (space != line.npos && space) line = line.substr(0, space);
            }
            lines.push_back(line);
            text.remove_prefix(line.size());
        }
        if (!text.empty() && text.front() == ' ') text.remove_prefix(1);
    }
    return lines;
}

Result display(VM &vm, Word index, Args a) {
    constexpr Word dialog = 17, list = 20;
    require(a.size() == (index == 101 ? 3u : index == 102 ? 6u : 4u),
            "Invalid ExEn display arguments");
    const Coord width = coord(a[2]);
    const Word extraLine = vm.state.height % 10 == 0;
    if (index == 101)
        return Word(wrap(label(vm, a[1]), width).size()) + extraLine;
    const Coord height = coord(a[3]);
    auto field = [&](Word i) { return coord(vm.slot(a[1], graphicsClass, i)); };
    Image &image = bitmap(vm, field(0));
    const Box bounds{0, 0, image.width, image.height};
    const Box clip = bounds.crop(field(3), field(4), field(5), field(6));
    Canvas out{image, clip, 0};
    out.fill(clip.crop(0, 0, field(5), field(6)), 255);
    if (width <= 0 || height <= 0) return {};
    auto bold = [&](std::string_view s, Coord x, Coord y) {
        drawText(vm, out, s, x, y);
        drawText(vm, out, s, x + 1, y);
    };
    if (index == 109) {
        const auto &captions = elements(vm, vm.slot(a[0], list, 0), 0x99);
        const auto &properties = elements(vm, vm.slot(a[0], list, 1), 0x59);
        require(captions.size() == properties.size(), "Inconsistent ExEn list");
        const Coord selected = coord(vm.slot(a[0], list, 2));
        const Coord first = std::max<Coord>(0, selected - 3);
        for (Coord i = first, y = 0; i < Coord(captions.size()) &&
                y + 11 <= height && y < clip.bottom; ++i, y += 11) {
            const bool leaf = properties[i] == 1;
            if (i == selected) out.fill(clip.crop(0, y, width, 12), 0x10);
            out.ink = i == selected ? 255 : leaf ? 0 : 2;
            bold(label(vm, captions[i]), leaf ? 5 : 0, y + 1);
            if (leaf) continue;
            out.fill(clip.crop(0, y + 10, width - 24, 1), 0);
            Coord x = width - 22;
            for (Coord length = 4; length > 0; --length) {
                out.fill(clip.crop(x, y + 10, length, 1), 0);
                x += length + 2;
            }
        }
        return {};
    }
    auto box = [&](Word i) { return vm.slot(a[0], dialog, i); };
    Coord top = 0;
    if (box(0)) {
        const auto title = label(vm, box(0));
        out.fill(clip.crop(0, 0, image.width, 9), 3);
        out.ink = 255;
        bold(title, (width - Coord(title.size()) * 6) / 2, 0);
        out.ink = 0;
        top = 10;
    }
    const Coord start = coord(box(5)), scroll = coord(a[4]);
    const auto lines = wrap(box(1) ? label(vm, box(1)) : std::string_view{}, width);
    const Coord skip = std::max<Coord>(0, scroll - start / 10);
    const Coord last = std::max<Coord>(0, Coord(lines.size()) + extraLine + start / 10 - height / 10 + 1);
    // V2 reserves a second title-height margin while the arrow can blink.
    // On the last page this hides a complete row on the 128 x 141 LCD.
    const Coord maxY = top && scroll == last ? height - glyphHeight : height - top - 2;
    Coord y = std::max(top, top + start - 10 * scroll);
    for (Coord i = skip; i < Coord(lines.size()) && y <= maxY && y < clip.bottom;
         ++i, y += 10) {
        const Coord spare = width - Coord(lines[i].size()) * 6;
        const Coord x = box(13) == 1 ? spare / 2 : box(13) == 2 ? spare : 0;
        drawText(vm, out, lines[i], x, y);
    }
    if (scroll != last && a[5]) {
        const Coord x = (width - 6) / 2;
        out.fill(clip.crop(x, height - 5, 8, 4), 255);
        for (Coord row = 0; row < 4; ++row)
            out.fill(clip.crop(x + row, height - 5 + row, 8 - 2 * row, 1), 0);
    }
    return {};
}

Result draw(VM &vm, Word index, Args a) {
    auto field = [&](Word i) -> Word & { return vm.slot(a[0], graphicsClass, i); };
    // Normal and inverse video select paint modes which both perform a copy.
    if (index == 12 || index == 13) return {};
    Image &target = bitmap(vm, field(0));
    const Box bounds{0, 0, target.width, target.height};
    const Coord x = coord(a[1]), y = coord(a[2]);
    if (index == 11) {
        const Box box = bounds.crop(x, y, coord(a[3]), coord(a[4]));
        field(3) = Word(box.left);
        field(4) = Word(box.top);
        field(5) = Word(box.right - box.left);
        field(6) = Word(box.bottom - box.top);
        return {};
    }
    const Box clip = bounds.crop(coord(field(3)), coord(field(4)), coord(field(5)), coord(field(6)));
    const Canvas out{target, clip, Byte(field(1))};
    switch (index) {
    case 0:
    case 7:
        out.fill(clip.crop(x, y, coord(a[3]), coord(a[4])), index == 0 ? 255 : out.ink);
        break;
    case 1:
        blit(out, bitmap(vm, a[1]), a);
        break;
    case 105: case 106:
        shift(out, bitmap(vm, a[1]), coord(a[2]), coord(a[3]), elements(vm, a[4], 0x90), index == 105);
        break;
    case 2:
        line(out, {x, y}, {coord(a[3]), coord(a[4])});
        break;
    case 3: {
        const Point p{x, y}, q{coord(a[3]), coord(a[4])}, r{coord(a[5]), coord(a[6])};
        line(out, p, q);
        line(out, q, r);
        line(out, r, p);
        break;
    }
    case 4: {
        const Coord right = x + coord(a[3]), bottom = y + coord(a[4]);
        line(out, {x, y}, {right, y});
        line(out, {right, y}, {right, bottom});
        line(out, {right, bottom}, {x, bottom});
        line(out, {x, bottom}, {x, y});
        break;
    }
    case 5: {
        const Args text = elements(vm, a[1], 0x55);
        const size_t start = a[2], count = a[3];
        require(start <= text.size() && count <= text.size() - start, "Invalid ExEn character range");
        drawText(vm, out, text.subspan(start, count), coord(a[4]), coord(a[5]));
        break;
    }
    case 6:
    case 8:
        triangle(vm, out, a, index == 8);
        break;
    case 9:
        if (clip.contains(x, y)) out.at(x, y) = out.store(Byte(a[3]));
        break;
    case 10:
        return clip.contains(x, y) ? Word(out.at(x, y)) : Word(-5);
    case 14:
        field(1) = nearest(target, swapRB((a[1] << 16) | (a[2] << 8) | a[3]));
        break;
    default:
        throw Error("Unsupported ExEn drawing native");
    }
    return {};
}

Bytes resourceBitmap(VM &vm, Word handle, Buffer &storage) {
    auto field = [&](Word i) { return vm.slot(handle, resourceClass, i); };
    const Word start = field(0), length = field(1), cursor = field(2), id = field(3);
    const Bytes bytes = part(vm.program.game, start, length);
    // Resource.init sets the extent independently of the Java resource ID.
    const auto &directory = vm.program.resources;
    auto matches = [&](const Resource &r) {
        return start == r.start && start <= r.end && length == r.end - start;
    };
    const auto entry = id < directory.size() && matches(directory[id])
        ? directory.begin() + id : std::find_if(directory.begin(), directory.end(), matches);
    require(entry != directory.end(), "Invalid ExEn resource bounds");
    // readImage normally leaves the cursor just after the dimensions and
    // length. Depth probes must leave it there for the following decode.
    if ((entry->tag & 0x7f) == 1) {
        const Word width = u16(bytes, 0), height = u16(bytes, 2);
        area(width, height);
        const size_t size = ((width + 7) / 8) * height;
        const size_t pos = cursor ? cursor : 4;
        if (entry->tag == 0x81) {
            require(pos <= bytes.size(), "Invalid ExEn packed bitmap cursor");
            storage = unpack(bytes.subspan(pos), size);
            require(storage.size() == size, "Invalid ExEn packed bitmap size");
            return storage;
        }
        return part(bytes, pos, size);
    }
    if (entry->tag == 0x0d || !cursor) {
        const size_t pos = cursor ? cursor : 6;
        require(pos >= 6, "Invalid ExEn bitmap cursor");
        area(u16(bytes, pos - 6), u16(bytes, pos - 4));
        return part(bytes, pos, u16(bytes, pos - 2));
    }
    require(cursor <= bytes.size(), "Invalid ExEn bitmap cursor");
    return bytes.subspan(cursor);
}

Result loadBitmap(VM &vm, Word index, Args a) {
    const bool probe = index == 27 || index == 29;
    const Word source = a[probe ? 0 : 1];
    const bool keep = a.back() != 0;
    Buffer storage;
    Bytes data;
    if (index <= 27) {
        data = resourceBitmap(vm, source, storage);
    } else {
        const auto &bytes = elements(vm, source, 0x90);
        require(bytes.size() <= maxPixels, "Oversized ExEn bitmap array");
        storage.assign(bytes.begin(), bytes.end());
        data = storage;
    }
    if (probe) return bitmapDepth(data, keep);
    Object &obj = vm.object(a[0]);
    auto &image = obj.image;
    validate(image);
    Image decoded = decode(data, image.width, image.height, keep);
    validate(decoded);
    require(decoded.width == image.width && decoded.height == image.height &&
            decoded.depth == image.depth, "Inconsistent ExEn bitmap header");
    obj.auxiliary = decoded.transparent == none ? 0 : decoded.transparent;
    image = std::move(decoded);
    return {};
}

void init(VM &vm, Args a) {
    const Word w = a[1], h = a[2], depth = a[3];
    const Word count = area(w, h);
    require(depth == 4 || depth == 8, "Unsupported ExEn image depth");
    Object &obj = vm.object(a[0]);
    // Native pixels live outside the VM's word arrays. Cap their aggregate too.
    size_t available = 16 * maxPixels;
    for (const auto &other : vm.state.heap) {
        if (&other == &obj) continue;
        require(other.image.pixels.size() <= available, "ExEn pixel budget exceeded");
        available -= other.image.pixels.size();
    }
    require(count <= available, "ExEn pixel budget exceeded");
    vm.slot(a[0], imageClass, 0) = w;
    vm.slot(a[0], imageClass, 1) = h;
    vm.slot(a[0], imageClass, 2) = depth;
    obj.image = Image{w, h, depth, Buffer(count, depth == 8 ? 255 : 0), {}};
    obj.auxiliary = 0;
}
} // namespace

Result VM::graphics(Word index, Args a) {
    if (index == 101 || index == 102 || index == 109) return display(*this, index, a);
    if (index == 105 || index == 106) {
        require(a.size() == 5, "Invalid ExEn shift arguments");
        return draw(*this, index, a);
    }
    if (index == 66) {
        drawCommand(*this, a);
        return {};
    }
    static constexpr std::array<Byte, 30> arity = {
        5, 12, 5, 7, 5, 7, 7, 5, 8, 4, 3, 5, 1, 1, 4,
        1, 1, 1, 2, 2, 1, 1, 0, 0, 4, 1, 3, 2, 3, 2
    };
    require(index < arity.size(), "Unsupported ExEn graphics native");
    require(a.size() == arity[index], "Invalid ExEn graphics arguments");
    if (index < 15) return draw(*this, index, a);
    if (index >= 26) return loadBitmap(*this, index, a);
    if (index == 22) return 0x58;
    if (index == 23) return 0;
    if (index == 24) {
        init(*this, a);
        return {};
    }

    Object &obj = object(a[0]);
    Image &image = obj.image;
    // Keep the last colour key readable even when the current mode disables it.
    if (index == 20) return image.transparent == none ? obj.auxiliary : image.transparent;
    validate(image);
    switch (index) {
    case 15:
        if (auto *entries = javaPalette(*this, a[0])) {
            importPalette(image, *entries);
            image.transparent = none;
        } else {
            if (!image.palette.empty()) image.transparent = none;
            image.palette.clear();
        }
        image.alpha = false;
        break;
    case 16:
        return Word(image.palette.size());
    case 17: {
        auto *entries = javaPalette(*this, a[0]);
        require(entries && entries->size() <= image.palette.size(), "Invalid ExEn palette destination");
        std::transform(image.palette.begin(), image.palette.begin() + entries->size(),
                       entries->begin(), swapRB);
        break;
    }
    case 18:
        image.alpha = a[1] != 0;
        image.transparent = none;
        break;
    case 19:
        obj.auxiliary = image.transparent = Byte(a[1]);
        image.alpha = false;
        break;
    case 21:
        image.transparent = none;
        image.alpha = false;
        break;
    case 25:
        bitmap(*this, a[0]);
        require(!image.palette.empty(), "Missing ExEn conversion palette");
        for (auto &p : image.pixels) p = Byte(colour(image, p) >> 16);
        if (image.transparent != none)
            obj.auxiliary = image.transparent = Byte(colour(image, Byte(image.transparent)) >> 16);
        break;
    default:
        throw Error("Unsupported ExEn image native");
    }
    return {};
}

void VM::present(Word handle) {
    const Image &image = bitmap(*this, handle);
    const Word count = area(state.width, state.height);
    if (image.width > state.width || image.height > state.height) return;
    const Word left = (state.width - image.width) / 2, top = (state.height - image.height) / 2;
    state.lcd.resize(count, 0xff000000);
    for (Word y = 0; y < image.height; ++y) {
        for (Word x = 0; x < image.width; ++x) {
            const Byte p = image.pixels[y * image.width + x];
            state.lcd[(y + top) * state.width + left + x] = colour(image, p);
        }
    }
    presented = true;
}
} // namespace exn
