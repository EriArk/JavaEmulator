// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>

namespace exn {
namespace {
using Coord = std::int64_t;
Coord signedWord(Word x) { return std::int32_t(x); }
constexpr Word playField = 8, sprite = 9, graphics = 1;

// Background cells are packed into a Java byte array, including 16-bit maps.
struct Map {
    Words &bytes;
    Word width, height, bits, animated;
    Map(VM &vm, Word field) :
        bytes(vm.arrayObject(vm.slot(field, playField, 6)).slots),
        width(vm.slot(field, playField, 7)), height(vm.slot(field, playField, 8)),
        bits(vm.slot(field, playField, 9)), animated(vm.slot(field, playField, 3)) {
        require((bits == 8 || bits == 16) && animated < (1u << bits) &&
                std::uint64_t(width) * height <= bytes.size() / (bits / 8),
                "Invalid ExEn background");
    }
    Word get(Word x, Word y) const {
        if (x >= width || y >= height) return 0;
        const size_t pos = (y * width + x) * (bits / 8);
        Word tile = Byte(bytes[pos]);
        if (bits == 16) tile |= Word(Byte(bytes[pos + 1])) << 8;
        return tile >= (1u << bits) - animated ? tile - (1u << bits) : tile;
    }
    void set(Word x, Word y, Word value) {
        if (x >= width || y >= height) return;
        const size_t pos = (y * width + x) * (bits / 8);
        bytes[pos] = Word(std::int8_t(value));
        if (bits == 16) bytes[pos + 1] = Word(std::int8_t(value >> 8));
    }
    void rectangle(Args a, bool move) {
        const Coord dx = signedWord(a[1]), dy = signedWord(a[2]);
        const Coord sx = move ? signedWord(a[3]) : dx, sy = move ? signedWord(a[4]) : dy;
        const Coord w = signedWord(a[move ? 5 : 3]), h = signedWord(a[move ? 6 : 4]);
        const Coord left = std::max<Coord>({0, -dx, -sx}), top = std::max<Coord>({0, -dy, -sy});
        const Coord right = std::min({w, width - dx, width - sx});
        const Coord bottom = std::min({h, height - dy, height - sy});
        if (right <= left || bottom <= top) return;
        for (Coord row = top; row < bottom; ++row) {
            const Coord y = dy > sy ? bottom - 1 - (row - top) : row;
            for (Coord col = left; col < right; ++col) {
                const Coord x = dx > sx ? right - 1 - (col - left) : col;
                set(dx + x, dy + y, move ? get(sx + x, sy + y) : a[5]);
            }
        }
    }
};

struct View {
    VM &vm;
    Word g;
    std::array<Word, 4> saved;
    Coord left, top, right, bottom;
    View(VM &vm, Word g, Coord x, Coord y, Coord w, Coord h) : vm(vm), g(g) {
        for (Word i = 0; i < 4; ++i) saved[i] = vm.slot(g, graphics, 3 + i);
        const auto &target = vm.object(vm.slot(g, graphics, 0)).image;
        const Coord l = signedWord(saved[0]), t = signedWord(saved[1]);
        left = std::max<Coord>({l, x, 0});
        top = std::max<Coord>({t, y, 0});
        right = std::min<Coord>({l + signedWord(saved[2]), x + w, target.width});
        bottom = std::min<Coord>({t + signedWord(saved[3]), y + h, target.height});
        if (empty()) return;
        vm.graphics(11, std::array{g, Word(left), Word(top), Word(right - left), Word(bottom - top)});
    }
    bool empty() const { return left >= right || top >= bottom; }
    ~View() {
        for (Word i = 0; i < 4; ++i) vm.slot(g, graphics, 3 + i) = saved[i];
    }
};

struct FieldView {
    VM &vm;
    Word handle;
    Word &field(Word i) { return vm.slot(handle, playField, i); }
    Word &attr(Word item, Word i) { return vm.slot(item, sprite, i); }

    // Check the whole chain before editing any links. A sole sprite also has
    // null neighbours, so a link check alone cannot detect a duplicate.
    Words sprites() {
        Words items;
        Word prior = 0;
        for (Word it = field(14); it; it = attr(it, 7)) {
            require(items.size() < vm.state.heap.size() && attr(it, 8) == prior,
                    "Broken ExEn sprite chain");
            items.push_back(it);
            prior = it;
        }
        require(prior == field(15), "Wrong last ExEn sprite");
        return items;
    }
    void link(Args items) {
        field(14) = items.empty() ? 0 : items.front();
        field(15) = items.empty() ? 0 : items.back();
        for (size_t i = 0; i < items.size(); ++i) {
            attr(items[i], 7) = i + 1 < items.size() ? items[i + 1] : 0;
            attr(items[i], 8) = i ? items[i - 1] : 0;
        }
    }
    void edit(Word index, Word item) {
        auto items = sprites();
        if (index == 53) {
            for (Word it : items) attr(it, 7) = attr(it, 8) = 0;
            items.clear();
        } else {
            const auto match = std::find(items.begin(), items.end(), item);
            if (index == 51) {
                if (match != items.end() || attr(item, 7) || attr(item, 8)) return;
                items.push_back(item);
            } else if (match != items.end()) {
                attr(item, 7) = attr(item, 8) = 0;
                items.erase(match);
            }
        }
        link(items);
    }
    void tiles(const View &view, Coord dx, Coord dy) {
        const Word flags = field(0), image = field(1), w = field(4), h = field(5);
        if (!field(6) || !w || !h || (flags & 6) != 6) return;
        const Map map(vm, handle);
        const auto &sheet = vm.object(image).image;
        require(w <= sheet.width && h <= sheet.height, "Invalid ExEn tile dimensions");
        const Word columns = sheet.width / w;
        const bool masked = (flags & 24) == 24;
        const Coord x0 = std::max<Coord>(0, (view.left - dx) / w);
        const Coord y0 = std::max<Coord>(0, (view.top - dy) / h);
        for (Coord x = x0; x < map.width && dx + x * w < view.right; ++x) {
            for (Coord y = y0; y < map.height && dy + y * h < view.bottom; ++y) {
                Word tile = map.get(x, y);
                if (signedWord(tile) < 0) {
                    const auto &table = vm.arrayObject(field(2)).slots;
                    require(0u - tile < table.size(), "Invalid ExEn animated tile");
                    tile = table[0u - tile];
                }
                if (!tile) continue;
                const auto paint = [&](Word cell) {
                    require(cell / columns < sheet.height / h, "ExEn tile outside sheet");
                    const Word args[] = {view.g, image, Word(dx + x * w), Word(dy + y * h), w, h,
                                         0, cell % columns * w, cell / columns * h, w, h, 0};
                    vm.graphics(1, args);
                };
                require(tile <= sheet.width * sheet.height, "Invalid ExEn tile index");
                if (masked) paint((tile - 1) * 2 + 1);
                paint((tile - 1) * (masked ? 2 : 1));
            }
        }
    }
    void draw(Args a) {
        const Coord x = signedWord(field(10)), y = signedWord(field(11));
        const Coord dx = x - signedWord(a[2]), dy = y - signedWord(a[3]);
        const View view(vm, a[1], x, y, signedWord(field(12)), signedWord(field(13)));
        if (view.empty()) return;
        tiles(view, dx, dy);
        auto items = sprites();
        std::stable_sort(items.begin(), items.end(), [&](Word l, Word r) {
            return signedWord(attr(l, 4)) < signedWord(attr(r, 4));
        });
        link(items);
        for (Word it : items) {
            const Word animation = attr(it, 0);
            if (!attr(it, 5) || !animation || vm.object(animation).type != 7) continue;
            const Word frame[] = {animation, a[1], Word(dx) + attr(it, 2), Word(dy) + attr(it, 3),
                                  attr(it, 1), attr(it, 6)};
            vm.resource(43, frame);
        }
    }
};
} // namespace

Result VM::playfield(Word index, Args a) {
    constexpr Byte arity[] = {6, 7, 4, 4, 3, 2, 2, 1};
    require(index >= 46 && index <= 53 && a.size() == arity[index - 46],
            "Invalid ExEn playfield arguments");
    FieldView field{*this, a[0]};
    if (index >= 51) field.edit(index, index == 53 ? 0 : a[1]);
    else if (index == 48) field.draw(a);
    else if (field.field(6)) {
        Map map(*this, a[0]);
        if (index == 50) return map.get(a[1], a[2]);
        if (index == 49) map.set(a[1], a[2], a[3]);
        else map.rectangle(a, index == 47);
    } else if (index == 50) return 0;
    return {};
}
} // namespace exn
