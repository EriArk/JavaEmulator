// SPDX-License-Identifier: GPL-3.0-only
// Included from cdrom.h. Keep the MSCDEX and ISO drive types, reject media.
class CDROM_Interface_Image final : public CDROM_Interface_Fake {
public:
    static CDROM_Interface_Image *images[26];
    explicit CDROM_Interface_Image(Bit8u) {}
    bool SetDevice(char *, int) override { return false; }
    bool HasDataTrack() { return false; }
    bool ReadSector(Bit8u *, bool, unsigned long) { return false; }
    bool ReadSectors(PhysPt, bool, unsigned long, unsigned long) override { return false; }
};
