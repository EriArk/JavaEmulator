// SPDX-License-Identifier: GPL-3.0-only
// Link only the pinned DOSBox disk code. No virtual PC or BIOS interrupt handler.
#include <cassert>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include "dosbox.h"
#include "bios_disk.h"

// Floppy initialization and its diagnostics must be unreachable for both hard disks.
void BIOS_SetEquipment(Bit16u) { std::abort(); }
Bit16u mem_readw(PhysPt) { std::abort(); }
void GFX_ShowMsg(const char *, ...) { std::abort(); }

int main(int argc, char **argv) {
    assert(argc == 4);
    unsigned char buf[512];
    for (int i = 1; i <= 2; i++) {
        FILE *f = std::fopen(argv[i], "r+b");
        assert(f);
        imageDisk img(f, argv[i], 32760, true);
        img.Set_Geometry(16, 65, 63, 512);
        assert(img.Read_Sector(0, 0, 1, buf) == 0);
        assert(std::memcmp(buf + 428, "GEOS", 4) == 0);
        assert(img.Write_AbsoluteSector(65520, buf) != 0);
        if (i == 1) {
            auto offset = std::strtoul(argv[3], nullptr, 10);
            assert(offset && offset % 512 == 0);
            auto lba = offset / 512;
            assert(img.Read_AbsoluteSector(lba, buf) == 0 && buf[0] == '0');
            buf[0] = '9';
            assert(img.Write_Sector((lba / 63) % 16, lba / (16 * 63), lba % 63 + 1, buf) == 0);
            FILE *reader = std::fopen(argv[i], "rb");
            assert(reader && std::fseek(reader, offset, SEEK_SET) == 0 && std::fgetc(reader) == '9');
            std::fclose(reader);
        } else {
            const int start = buf[432] + 256 * buf[433];
            const int count = buf[434] + 256 * buf[435];
            assert(count == 157);
            for (int sector = 0; sector < count; sector++) {
                int lba = start + sector;
                assert(img.Read_Sector((lba / 63) % 16, lba / (16 * 63), lba % 63 + 1, buf) == 0);
                for (int j = 0; j < 512; j++) {
                    int pos = sector * 512 + j;
                    assert(buf[j] == (pos < 80001 ? ((pos * 31 + 7) & 255) : 0));
                }
            }
        }
    }
    std::puts("DOSBox CHS read, bounded write and independent readback passed");
}
