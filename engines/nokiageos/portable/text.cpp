// SPDX-License-Identifier: GPL-3.0-only
// Original stick lettering for DOS startup messages. GEOS supplies its own UI fonts.
#include "dosbox.h"
#include "mem.h"
#include "ints/int10.h"
#include <algorithm>
#include <cstdlib>

Bit8u int10_font_08[256 * 8]{}, int10_font_14[256 * 14]{}, int10_font_16[256 * 16]{};
Bit8u int10_font_14_alternate[20 * 15 + 1]{}, int10_font_16_alternate[19 * 17 + 1]{};

namespace {
// A point is an x,y pair in an eight-row cell. Spaces lift the pen.
const char *strokes(unsigned c) {
    if (c >= 128 && c < 155)
        c = "CueaaaaceeeiiiAAEaAooouuyOU"[c - 128];
    if (c >= 160 && c <= 165)
        c = "aiounN"[c - 160];
    switch (c) {
    case 0: case 255: case ' ': return "";
    case '0': return "100105163645413010 0531";
    case '1': return "012026 0646";
    case '2': return "0110304142030646";
    case '3': return "003041423313 334445361605";
    case '4': return "36300444";
    case '5': return "400003334445361605";
    case '6': return "30100205163645443303";
    case '7': return "00404216";
    case '8': return "13334241301001021304051636454433";
    case '9': return "164441301001021343";
    case 'A': return "060110304146 0343";
    case 'B': return "06003041423303133344453606";
    case 'C': return "4130100105163645";
    case 'D': return "00062645311000";
    case 'E': return "40000646 0333";
    case 'F': return "400006 0333";
    case 'G': return "41301001051636454323";
    case 'H': return "0006 4046 0343";
    case 'I': return "0040 2026 0646";
    case 'J': return "10404536160504";
    case 'K': return "0006 400304 1346";
    case 'L': return "000646";
    case 'M': return "0600234046";
    case 'N': return "06004640";
    case 'O': return "100105163645413010";
    case 'P': return "06003041423303";
    case 'Q': return "100105163645413010 2446";
    case 'R': return "06003041423303 2346";
    case 'S': return "413010010213334445361605";
    case 'T': return "0040 2026";
    case 'U': return "000516364540";
    case 'V': return "0003264340";
    case 'W': return "0006234640";
    case 'X': return "0046 4006";
    case 'Y': return "002340 2326";
    case 'Z': return "00400646";
    case 'a': return "0232434616051444";
    case 'b': return "0006 0312324345361605";
    case 'c': return "42321203051646";
    case 'd': return "4046 4332120305163645";
    case 'e': return "46361605031232434404";
    case 'f': return "40302126 0333";
    case 'g': return "42463717 4332120304153544";
    case 'h': return "0006 0412324346";
    case 'i': return "20 122226 1646";
    case 'j': return "30 223236271706";
    case 'k': return "0006 4204 2446";
    case 'l': return "10202536";
    case 'm': return "0602122326 23324346";
    case 'n': return "0602 0312324346";
    case 'o': return "120305163645433212";
    case 'p': return "0207 0312324344351504";
    case 'q': return "4247 4332120304153544";
    case 'r': return "0206 042242";
    case 's': return "4212031434453606";
    case 't': return "20253645 0242";
    case 'u': return "0205163645 4246";
    case 'v': return "022642";
    case 'w': return "02051624364542";
    case 'x': return "0246 4206";
    case 'y': return "0204153544 42463707";
    case 'z': return "02420646";
    case '!': return "2024 26";
    case '"': return "1012 3032";
    case '#': return "1016 3036 0242 0444";
    case '$': return "4111021333443505 2026";
    case '%': return "0111100001 4006 4535364645";
    case '&': return "46241211213041130305162643";
    case '\'': return "2022";
    case '(': return "30111536";
    case ')': return "10313516";
    case '*': return "0145 4105 0343";
    case '+': return "2125 0343";
    case ',': return "252617";
    case '-': return "0343";
    case '.': return "26";
    case '/': return "4006";
    case ':': return "22 25";
    case ';': return "22 252617";
    case '<': return "400346";
    case '=': return "0242 0444";
    case '>': return "004306";
    case '@': return "463606010031442424222242";
    case '[': return "30101636";
    case '\\': return "0046";
    case ']': return "10303616";
    case '^': return "022042";
    case '_': return "0646";
    case 96: return "1021";
    case '{': return "30212203242536";
    case '|': return "2026";
    case '}': return "10212243242516";
    case '~': return "03123443";
    case 24: return "2620 022042";
    case 25: return "2026 042644";
    case 26: return "0343 214325";
    case 27: return "4303 210325";
    case 248: return "10203122120110";
    default: return "01103041422324 26";
    }
}

void paint(unsigned code, Bit8u *cell) {
    if (code >= 176 && code <= 178) {
        for (int row = 0; row < 8; ++row)
            for (int x = 0; x < 8; ++x)
                if (((x + (row % 2) * 2) % 4) < int(code - 175))
                    cell[row] |= 1u << x;
    } else if (code >= 179 && code <= 218) {
        // Single and double box borders share the same one-pixel stroke.
        constexpr int up = 1, right = 2, down = 4, left = 8;
        int edges = 0;
        switch (code) {
        case 179: case 186: edges = up | down; break;
        case 196: case 205: edges = left | right; break;
        case 191: case 183: case 184: case 187: edges = left | down; break;
        case 192: case 200: case 211: case 212: edges = right | up; break;
        case 217: case 188: case 189: case 190: edges = left | up; break;
        case 218: case 201: case 213: case 214: edges = right | down; break;
        case 180: case 181: case 182: case 185: edges = up | down | left; break;
        case 195: case 198: case 199: case 204: edges = up | down | right; break;
        case 193: case 202: case 207: case 208: edges = up | right | left; break;
        case 194: case 203: case 209: case 210: edges = down | right | left; break;
        default: edges = up | right | down | left; break;
        }
        if (edges & left) cell[3] |= 0xf0;
        if (edges & right) cell[3] |= 0x1f;
        for (int y = (edges & up) ? 0 : 3; y < ((edges & down) ? 8 : 4); ++y)
            cell[y] |= 0x10;
    } else if (code >= 219 && code <= 223) {
        for (int y = 0; y < 8; ++y) {
            if (code == 219 || (code == 220 && y >= 4) || (code == 223 && y < 4))
                cell[y] = 255;
            if (code == 221 || code == 222)
                cell[y] = code == 221 ? 0xf0 : 0x0f;
        }
    } else {
        int x = -1, y = -1;
        for (const char *s = strokes(code); *s;) {
            if (*s == ' ') {
                ++s;
                x = -1;
                continue;
            }
            const int a = *s++ - '0', b = *s++ - '0';
            if (x < 0) { x = a; y = b; }
            const int n = std::max(1, std::max(std::abs(a - x), std::abs(b - y)));
            for (int i = 0; i <= n; ++i) {
                const int col = (x * (n - i) + a * i + n / 2) / n;
                const int row = (y * (n - i) + b * i + n / 2) / n;
                cell[row] |= 0x40 >> col;
            }
            x = a;
            y = b;
        }
    }
}
}

void GeosBuildFonts() {
    for (unsigned c = 0; c < 256; ++c) {
        Bit8u *glyph = &int10_font_08[c * 8];
        paint(c, glyph);
        for (int row = 0; row < 16; ++row) {
            int10_font_16[c * 16 + row] = glyph[row / 2];
            if (row < 14)
                int10_font_14[c * 14 + row] = glyph[row * 8 / 14];
        }
    }
}
