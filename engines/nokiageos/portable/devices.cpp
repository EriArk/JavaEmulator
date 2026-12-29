// SPDX-License-Identifier: GPL-3.0-only
// This target has the AT keyboard, a PC speaker and one hard disk.
// Do not link the alternate keyboard packs, CD codecs or add-in sound cards.
#include "dosbox.h"
#include "dos_inc.h"
#include "hardware.h"
#include "dos/cdrom.h"

void DOS_KeyboardLayout_Init(Section *) { dos.loaded_codepage = 437; }
bool DOS_LayoutKey(Bitu, Bit8u, Bit8u, Bit8u) { return false; }
const char *DOS_GetLoadedLayout() { return nullptr; }
Bitu DOS_LoadKeyboardLayout(const char *, Bit32s, const char *) { return KEYB_LAYOUTNOTFOUND; }
Bitu DOS_SwitchKeyboardLayout(const char *, Bit32s &cp) {
    cp = 437;
    return KEYB_LAYOUTNOTFOUND;
}

CDROM_Interface_Image *CDROM_Interface_Image::images[26]{};
// DOSBOX_Init registers this section even without a CD drive or media decoder.
void CDROM_Image_Init(Section *) {}

void SBLASTER_Init(Section *) {}
void GUS_Init(Section *) {}
void TANDYSOUND_Init(Section *) {}
void DISNEY_Init(Section *) {}
bool SB_Get_Address(Bitu &, Bitu &, Bitu &) { return false; }
bool TS_Get_Address(Bitu &, Bitu &, Bitu &) { return false; }
