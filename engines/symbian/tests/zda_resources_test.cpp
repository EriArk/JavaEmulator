// SPDX-License-Identifier: GPL-3.0-only
#include "../core/zda_resources.h"
#include <cassert>
#include <filesystem>

int main(int argc, char **argv) {
    assert(argc == 2); // caller supplies a temporary file
    const std::string file = argv[1];
    using namespace abyss::zda;
    const auto request = resource_path(u"E:/Resource/Apps/Puzzle/Gfx/TILE.BMP");
    assert(request && request->archive == u"E:\\Resource\\Apps\\Puzzle\\data\\Gfx.zda");
    assert(request->member == "tile.bmp");
    assert(resource_path(u"C:\\resource\\apps\\Puzzle\\gfx\\")->member.empty());
    assert(!resource_path(u"C:\\data\\Puzzle\\gfx\\tile.bmp"));
    assert(!resource_path(u"C:\\resource\\apps\\Puzzle\\..\\tile.bmp"));
    assert(!resource_path(u"C:\\resource\\apps\\Puzzle\\gfx\\nested\\tile.bmp"));

    const std::vector<unsigned char> pixels{'B', 'M', 0, 42};
    unsigned char encoded[] = {0xbb ^ 'B', 'B' ^ 'M', 'M', 42};
    unsigned char compressed[64];
    uLongf size = sizeof(compressed);
    assert(compress(compressed, &size, encoded, sizeof(encoded)) == Z_OK);
    std::vector<unsigned char> archive(64);
    std::memcpy(archive.data(), "ZDA", 3);
    archive[4] = 1;
    archive[8] = 64;
    std::memcpy(archive.data()+12, "Tile.bmp", 8);
    archive[52] = pixels.size();
    archive[56] = size;
    archive.insert(archive.end(), compressed, compressed+size);
    auto save = [&] { std::ofstream(file, std::ios::binary).write(
            reinterpret_cast<const char *>(archive.data()), archive.size()); };
    save();
    assert(lookup(file, "")->directory);
    auto found = lookup(file, request->member);
    assert(found && contents(*found) == pixels);
    assert(!lookup(file, "other.bmp"));
    archive[52]++;
    save();
    assert(!contents(*lookup(file, "tile.bmp")));
    archive.pop_back();
    save();
    assert(!lookup(file, "tile.bmp"));
    archive[8] = 12;
    save();
    assert(!lookup(file, ""));
    std::filesystem::remove(file);
}
