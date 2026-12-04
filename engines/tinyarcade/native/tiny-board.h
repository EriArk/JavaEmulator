// SPDX-License-Identifier: GPL-3.0-only
// TinyScreen+ drives the SSD1331 over SERCOM4. SD uses SERCOM1.
static uint8_t tiny_mux, tiny_sd_reply, tiny_cmd, tiny_args[10], tiny_n, tiny_need;
static uint8_t tiny_remap, tiny_fill, tiny_first;
static bool tiny_half, tiny_four_contacts;
static unsigned tiny_x0, tiny_x1, tiny_y0, tiny_y1, tiny_x, tiny_y;

static void tiny_reset(void) {
    tiny_x = tiny_y = tiny_x0 = tiny_y0 = 0;
    tiny_x1 = 95; tiny_y1 = 63;
    tiny_remap = 0; tiny_need = tiny_n = tiny_fill = 0;
    tiny_half = tiny_four_contacts = false;
    tiny_mux = 0; tiny_sd_reply = 0xff;
}

static uint32_t tiny_inputs(int group) {
    // Digital joystick contacts and face buttons are active low.
    static const unsigned pa[] = {0,0,0,3,30,31}, pb[] = {2,3,8,0,0,0};
    // D4 (PA08) is grounded on the digital-joystick revision.
    uint32_t value = group ? UINT32_MAX : ~(1u << 8);
    for (int i = 0; i < 6; ++i) {
        unsigned pin = group ? pb[i] : pa[i];
        if (pin && !(buttonData & (1u << i))) value &= ~(1u << pin);
    }
    return value;
}
static unsigned tiny_adc(void) {
    static const unsigned muxes[] = {10,11,2,1};
    // Early games read two centered axes. Games sampling all four contacts
    // also select AIN10 and AIN11, which do not exist on the analog stick.
    if (tiny_mux == 10 || tiny_mux == 11) tiny_four_contacts = true;
    if (!tiny_four_contacts && tiny_mux == 1)
        return !(buttonData & 2) ? 1023 : !(buttonData & 4) ? 0 : 512;
    if (!tiny_four_contacts && tiny_mux == 2)
        return !(buttonData & 1) ? 1023 : !(buttonData & 8) ? 0 : 512;
    for (unsigned i = 0; i < 4; i++)
        if (tiny_mux == muxes[i]) return (buttonData & (1u << i)) ? 1023 : 0;
    return 512;
}
static void tiny_pixel(unsigned x, unsigned y, uint16_t color) {
    if (x >= 96 || y >= 64) return;
    // Segment and COM remapping implement the board library's flip settings.
    if (tiny_remap & 2) x = 95 - x;
    if (tiny_remap & 16) y = 63 - y;
    if (tiny_remap & 4) color = ((color & 31) << 11) | (color & 0x7e0) | (color >> 11);
    pix[y*96 + x] = color;
    ++meta_pixels;
}
static uint16_t tiny_color(const uint8_t *rgb) {
    return ((rgb[0] & 62) << 10) | ((rgb[1] & 63) << 5) | ((rgb[2] & 63) >> 1);
}
static void tiny_execute(void) {
    int x = tiny_args[0], y = tiny_args[1], ex = tiny_args[2], ey = tiny_args[3];
    switch (tiny_cmd) {
    case 0x15: tiny_x = tiny_x0 = x; tiny_x1 = y; break;
    case 0x75: tiny_y = tiny_y0 = x; tiny_y1 = y; break;
    case 0xa0: tiny_remap = x; break;
    case 0x26: tiny_fill = x & 1; break;
    case 0x21: {
        int dx = abs(ex-x), dy = -abs(ey-y), sx = x < ex ? 1 : -1, sy = y < ey ? 1 : -1;
        int error = dx + dy;
        for (;;) {
            tiny_pixel(x,y,tiny_color(tiny_args+4));
            if (x == ex && y == ey) break;
            int twice = 2*error;
            if (twice >= dy) { error += dy; x += sx; }
            if (twice <= dx) { error += dx; y += sy; }
        }
        break;
    }
    case 0x22: case 0x25:
        for (int iy = y; iy <= ey && iy < 64; iy++)
            for (int ix = x; ix <= ex && ix < 96; ix++) {
                bool edge = ix == x || ix == ex || iy == y || iy == ey;
                if (tiny_cmd == 0x25 || edge || tiny_fill)
                    tiny_pixel(ix,iy,tiny_cmd == 0x25 ? 0 : tiny_color(tiny_args+(edge?4:7)));
            }
        break;
    }
}
static void tiny_display(uint8_t v) {
    if (portA_out & (1u << 13)) return;
    if (!(portA_out & (1u << 12))) {
        tiny_half = false;
        if (tiny_need) {
            tiny_args[tiny_n++] = v;
            if (!--tiny_need) tiny_execute();
        } else {
            tiny_cmd = v; tiny_n = 0;
            switch (v) {
            case 0x15: case 0x75: tiny_need = 2; break;
            case 0x21: tiny_need = 7; break;
            case 0x22: tiny_need = 10; break;
            case 0x25: tiny_need = 4; break;
            case 0x26: case 0xa0: case 0xa1: case 0xa2: case 0xa8: case 0xad:
            case 0x81: case 0x82: case 0x83: case 0x87: case 0x8a: case 0x8b:
            case 0x8c: case 0xb0: case 0xb1: case 0xb3: case 0xbb: case 0xbe: tiny_need = 1; break;
            }
        }
        return;
    }
    uint16_t color;
    if (tiny_remap & 64) {
        if (!tiny_half) { tiny_half = true; tiny_first = v; return; }
        tiny_half = false;
        color = (tiny_first << 8) | v;
    } else {
        unsigned r = v >> 5, g = (v >> 2) & 7, b = v & 3;
        color = ((r * 31 / 7) << 11) | ((g * 9) << 5) | (b * 31 / 3);
    }
    tiny_pixel(tiny_x,tiny_y,color);
    if (tiny_remap & 1) {
        if (++tiny_y > tiny_y1) { tiny_y = tiny_y0; if (++tiny_x > tiny_x1) tiny_x = tiny_x0; }
    } else if (++tiny_x > tiny_x1) { tiny_x = tiny_x0; if (++tiny_y > tiny_y1) tiny_y = tiny_y0; }
}
