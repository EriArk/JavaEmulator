// SPDX-License-Identifier: GPL-3.0-only
// Draw a small outlined triangular pointer. The guest may still install its own masks.
#pragma once
static Bit16u defaultScreenMask[CURSORY], defaultCursorMask[CURSORY];

static void GeosPointer() {
    for (unsigned y = 0; y < CURSORY; ++y) {
        unsigned edge = y < 12 ? 1 + y * 3 / 4 : 0;
        unsigned body = edge ? (1u << edge) - 1 : 0;
        defaultScreenMask[y] = Bit16u(~(body << (CURSORX - edge)));
        defaultCursorMask[y] = y < 11 && edge > 2 ?
            Bit16u(((1u << (edge - 2)) - 1) << (CURSORX - edge + 1)) : 0;
    }
}
