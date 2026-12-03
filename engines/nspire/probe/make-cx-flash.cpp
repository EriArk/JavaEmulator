// SPDX-License-Identifier: GPL-3.0-only
#include "core/emu.h"
#include "core/os/os.h"
#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>

// Core callbacks for a standalone flash builder.
uint32_t product = 0x100;
extern "C" void gui_perror(const char *message) { std::perror(message); }
extern "C" FILE *fopen_utf8(const char *file, const char *mode) {
    return std::fopen(file, mode);
}

// flash_create_new can report success after a partial preload. Compare each
// source with the data area of its NAND pages before writing the result.
static bool containsFile(FILE *source, const uint8_t *nand, size_t offset, size_t limit) {
    if (std::fseek(source, 0, SEEK_SET)) return false;
    uint8_t buffer[2048];
    while (offset < limit) {
        size_t inPage = offset % 2048;
        size_t wanted = std::min(2048 - inPage, limit - offset);
        size_t count = std::fread(buffer, 1, wanted, source);
        if (std::memcmp(nand + offset / 2048 * 2112 + inPage, buffer, count)) return false;
        if (count < wanted) return std::feof(source) && !std::ferror(source);
        offset += count;
    }
    return std::fgetc(source) == EOF && !std::ferror(source);
}

int main(int argc, char **argv) {
    if (argc != 4) {
        std::fprintf(stderr, "Usage: make-cx-flash BOOT2 OS.tco NEW-FLASH.img\n");
        return 2;
    }
    std::string kind, bootVersion, osVersion;
    std::unique_ptr<FILE, decltype(&std::fclose)> boot(std::fopen(argv[1], "rb"), &std::fclose);
    std::unique_ptr<FILE, decltype(&std::fclose)> os(std::fopen(argv[2], "rb"), &std::fclose);
    char header[15]{};
    if (!boot || !os || !flash_component_info(boot.get(), kind, bootVersion) ||
            kind != "BOOT2     " || std::fread(header, 1, 14, os.get()) != 14 ||
            std::memcmp(header, "TI-Nspire.tco ", 14) || std::fseek(os.get(), 0, SEEK_SET) ||
            !flash_os_info(os.get(), osVersion)) {
        std::fprintf(stderr, "Expected first-generation CX Boot2 and a non-CAS OS update\n");
        return 1;
    }
    const char *parts[] = {nullptr, argv[1], nullptr, argv[2]};
    uint8_t *data = nullptr;
    size_t size = 0;
    bool built = flash_create_new(true, parts, 0x100, 0x005, true, &data, &size);
    std::unique_ptr<uint8_t, decltype(&std::free)> image(data, &std::free);
    if (!built || size != 132 * 1024 * 1024 ||
            !containsFile(boot.get(), data, 0x20000, 0x2c0000) ||
            !containsFile(os.get(), data, 0x400000 + 32, 128 * 1024 * 1024)) {
        std::fprintf(stderr, "CX flash image failed preload verification\n");
        return 1;
    }
    FILE *out = std::fopen(argv[3], "wbx");
    if (!out) { std::perror(argv[3]); return 1; }
    bool ok = std::fwrite(data, 1, size, out) == size;
    if (std::fclose(out)) ok = false;
    if (!ok) { std::remove(argv[3]); return 1; }
    std::printf("TI-Nspire CX: Boot2 %s, OS %s, %zu bytes\n",
                bootVersion.c_str(), osVersion.c_str(), size);
    return 0;
}
