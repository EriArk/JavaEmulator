# SPDX-License-Identifier: GPL-3.0-only
from displayio import _Layer, rgb565

class Label(_Layer):
    def __init__(self, font, *, text="", color=0xffffff, x=0, y=0, line_spacing=1.25):
        self.font, self.text, self.color = font, text, color
        self.x, self.y, self.line_spacing = x, y, line_spacing
        self.hidden = False

    def draw(self, fb, x, y, scale):
        w, h = self.font.get_bounding_box()
        color = rgb565(self.color)
        for row, line in enumerate(self.text.split("\n")):
            top = y + (int(row * h * self.line_spacing) - h // 2) * scale
            for col, char in enumerate(line):
                glyph = self.font.get_glyph(ord(char))
                if glyph is None:
                    continue
                sheet = glyph.bitmap
                cols = sheet.width // w
                gx, gy = (glyph.tile_index % cols) * w, (glyph.tile_index // cols) * h
                for yy in range(h):
                    for xx in range(w):
                        if sheet[gx + xx, gy + yy]:
                            fb.fill_rect(x + (col*w + xx)*scale, top + yy*scale, scale, scale, color)
