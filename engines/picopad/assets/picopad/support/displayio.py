# SPDX-License-Identifier: GPL-3.0-only
import board
import bridge
import framebuf
import uctypes
import _host

_dirty = True

def invalidate():
    global _dirty
    _dirty = True

def rgb565(rgb):
    return ((rgb >> 8) & 0xf800) | ((rgb >> 5) & 0x07e0) | ((rgb >> 3) & 31)

class Bitmap:
    def __init__(self, width, height, value_count):
        self.width, self.height = width, height
        if not 0 < value_count <= 256:
            raise ValueError("Expected an indexed bitmap with 1 to 256 colors")
        self._pixels = bytearray(width * height)

    def _index(self, pos):
        if isinstance(pos, tuple):
            x, y = pos
            if not (0 <= x < self.width and 0 <= y < self.height):
                raise IndexError(pos)
            return y * self.width + x
        return pos

    def __getitem__(self, pos):
        return self._pixels[self._index(pos)]

    def __setitem__(self, pos, value):
        self._pixels[self._index(pos)] = value
        invalidate()

    def fill(self, value):
        self._pixels[:] = bytes((value,)) * len(self._pixels)
        invalidate()

class Palette:
    def __init__(self, count):
        self._rgb = [0] * count
        self._transparent = set()

    def __getitem__(self, index):
        return self._rgb[index]

    def __setitem__(self, index, value):
        self._rgb[index] = value
        invalidate()

    def make_transparent(self, index):
        self._transparent.add(index)
        invalidate()

    def make_opaque(self, index):
        self._transparent.discard(index)
        invalidate()

class _Layer:
    def __setattr__(self, key, value):
        object.__setattr__(self, key, value)
        invalidate()

class TileGrid(_Layer):
    def __init__(self, bitmap, *, pixel_shader, x=0, y=0):
        self.bitmap, self.pixel_shader = bitmap, pixel_shader
        self.x, self.y, self.hidden = x, y, False

    def draw(self, fb, x, y, scale):
        bmp, pal = self.bitmap, self.pixel_shader
        colors = [rgb565(c) for c in pal._rgb]
        for row in range(bmp.height):
            start = row * bmp.width
            col = 0
            while col < bmp.width:
                index = bmp._pixels[start + col]
                end = col + 1
                while end < bmp.width and bmp._pixels[start + end] == index:
                    end += 1
                if index not in pal._transparent:
                    fb.fill_rect(x + col * scale, y + row * scale,
                                 (end - col) * scale, scale, colors[index])
                col = end

class Group(_Layer):
    def __init__(self, *, x=0, y=0, scale=1):
        self.x, self.y, self.scale, self.hidden = x, y, scale, False
        self._layers = []

    def append(self, layer):
        self._layers.append(layer)
        invalidate()

    def remove(self, layer):
        self._layers.remove(layer)
        invalidate()

    def draw(self, fb, x, y, scale):
        scale *= self.scale
        for layer in self._layers:
            if not layer.hidden:
                layer.draw(fb, x + layer.x * scale, y + layer.y * scale, scale)

class _Display(_Layer):
    def __init__(self):
        self.width, self.height = _host.W, _host.H
        self.root_group, self.auto_refresh = None, True
        data = uctypes.bytearray_at(_host.ptr, self.width * self.height * 2)
        self._fb = framebuf.FrameBuffer(data, self.width, self.height, framebuf.RGB565)

    def refresh(self):
        global _dirty
        self._fb.fill(0)
        group = self.root_group
        if group is not None and not group.hidden:
            group.draw(self._fb, group.x, group.y, 1)
        _dirty = False
        bridge.present()
        return True

def service():
    if _dirty and board.DISPLAY.auto_refresh:
        board.DISPLAY.refresh()

board.DISPLAY = _Display()
