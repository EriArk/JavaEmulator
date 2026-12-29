# SPDX-License-Identifier: GPL-3.0-only
"""Tide Lights, an original XNA touch puzzle written in CIL for the portable WP7 probe."""

from math import pi, sin
from pathlib import Path
from struct import pack
import sys
import zipfile
import zlib

from cli import Assembly, u16, u32


XNA = 'Microsoft.Xna.Framework'
VOID, BOOL, INT, FLOAT, STRING, OBJECT = (bytes([n]) for n in (1, 2, 8, 12, 14, 28))
THIS, POP, RET, FIELD, STORE = 0x02, 0x26, 0x2a, 0x7b, 0x7d
ADD, SUB, MUL, DIV, REM, AND, XOR, SHL = 0x58, 0x59, 0x5a, 0x5b, 0x5d, 0x5f, 0x61, 0x62
BR, FALSE, TRUE, EQ, GE, LT, NE = 0x38, 0x39, 0x3a, 0x3b, 0x3c, 0x3f, 0x40


def cross(cell):
    return sum(1 << i for i in range(15) if abs(i % 5 - cell % 5) + abs(i // 5 - cell // 5) <= 1)


START = cross(0) ^ cross(7) ^ cross(14)


def program(mode='play'):
    a = Assembly('TideLights', 'Bay', 'Lanterns')

    def framework(name, library='', value=False):
        return a.reference(XNA + library, XNA + '.' + name, value)

    game = framework('Game', '.Game')
    manager = framework('GraphicsDeviceManager', '.Game')
    time = framework('GameTime')
    span = a.reference('mscorlib', 'System.TimeSpan', True)
    integer = a.reference('mscorlib', 'System.Int32', True)
    color = framework('Color', value=True)
    rect = framework('Rectangle', value=True)
    vector = framework('Vector2', value=True)
    device = framework('Graphics.GraphicsDevice', '.Graphics')
    texture = framework('Graphics.Texture2D', '.Graphics')
    sprites = framework('Graphics.SpriteBatch', '.Graphics')
    sound = framework('Audio.SoundEffect', '.Audio')
    content = framework('Content.ContentManager')
    panel = framework('Input.Touch.TouchPanel', '.Input.Touch')
    touches = framework('Input.Touch.TouchCollection', '.Input.Touch', True)
    finger = framework('Input.Touch.TouchLocation', '.Input.Touch', True)
    state = framework('Input.Touch.TouchLocationState', '.Input.Touch', True)
    store = a.reference('System.Windows', 'System.IO.IsolatedStorage.IsolatedStorageSettings')
    board = a.field('lights', INT)
    batch = a.field('batch', sprites)
    assets = {name: a.field(name, texture) for name in ('Bay', 'Lit', 'Dark', 'Clear')}
    chime = a.field('chime', sound)
    get_content = a.call(game, 'get_Content', content)
    get_device = a.call(game, 'get_GraphicsDevice', device)
    settings = a.call(store, 'get_ApplicationSettings', store, static=True)
    key = a.literal('lights')
    int_type = u32(0x01000000 + a.types[integer])
    ctor = a.method('.ctor', VOID, flags=0x1886)
    ctor.emit(THIS, a.call(game, '.ctor', VOID), THIS, a.call(manager, '.ctor', VOID, game, new=True))
    ctor.emit(0x25).number(800).emit(a.call(manager, 'set_PreferredBackBufferWidth', VOID, INT))
    ctor.number(480).emit(a.call(manager, 'set_PreferredBackBufferHeight', VOID, INT))
    ctor.emit(THIS, get_content, a.literal('Content'), a.call(content, 'set_RootDirectory', VOID, STRING))
    ctor.emit(THIS, 0x21, pack('<q', 333333), a.call(span, 'FromTicks', span, b'\x0a', static=True),
              a.call(game, 'set_TargetElapsedTime', VOID, span), RET)

    init = a.method('Initialize', VOID)
    init.emit(THIS).number(START).emit(STORE, board)
    init.emit(settings, key, a.call(store, 'Contains', BOOL, STRING)).branch(FALSE, 'done')
    init.emit(THIS, settings, key, a.call(store, 'get_Item', OBJECT, STRING), 0xa5, int_type, STORE, board)
    init.label('done').emit(THIS, a.call(game, 'Initialize', VOID), RET)

    load = a.method('LoadContent', VOID)
    load.emit(THIS, THIS, get_device, a.call(sprites, '.ctor', VOID, device, new=True), STORE, batch)
    for name, field in assets.items():
        load.emit(THIS, THIS, get_content, a.literal(name), a.load(content, texture), STORE, field)
    load.emit(THIS, THIS, get_content, a.literal('Chime'), a.load(content, sound), STORE, chime, RET)

    # Tap toggles a cross at (column, row). Only the guest knows the puzzle rules.
    tap = a.method('Tap', VOID, (INT, INT), (INT,), flags=0x81)
    tap.emit(THIS, FIELD, board).branch(FALSE, 'reset')
    tap.emit(0x04).number(420).branch(LT, 'bounds')
    tap.emit(0x03).number(600).branch(GE, 'reset').branch(BR, 'done')
    tap.label('bounds')
    tap.emit(0x03).number(100).branch(LT, 'done')
    tap.emit(0x03).number(700).branch(GE, 'done')
    tap.emit(0x04).number(60).branch(LT, 'done')
    tap.emit(0x04).number(60).emit(SUB).number(120).emit(DIV).number(5).emit(MUL)
    tap.emit(0x03).number(100).emit(SUB).number(120).emit(DIV, ADD, 0x0a)
    for cell in range(15):
        tap.emit(0x06).number(cell).branch(NE, str(cell))
        tap.emit(THIS, THIS, FIELD, board).number(cross(cell)).emit(XOR, STORE, board).branch(BR, 'save')
        tap.label(str(cell))
    tap.label('reset').emit(THIS).number(START).emit(STORE, board)
    tap.label('save').emit(settings, key, THIS, FIELD, board, 0x8c, int_type,
                           a.call(store, 'set_Item', VOID, STRING, OBJECT))
    if mode != 'pause-save':
        tap.emit(settings, a.call(store, 'Save', VOID))
    if mode == 'unsupported':
        tap.emit(THIS, a.call(game, 'SuppressDraw', VOID))
    tap.emit(THIS, FIELD, chime, a.call(sound, 'Play', BOOL, virtual=True), POP)
    tap.label('done').emit(RET)
    tap_call = b'\x28' + u32(0x06000000 | len(a.methods))

    update = a.method('Update', VOID, (time,), (touches, INT, finger, vector))
    if mode == 'loop':
        update.label('spin').branch(BR, 'spin')
    update.emit(a.call(panel, 'GetState', touches, static=True), 0x0a).number(0).emit(0x0b)
    update.label('next').emit(0x07, 0x12, 0, a.call(touches, 'get_Count', INT)).branch(GE, 'done')
    update.emit(0x12, 0, 0x07, a.call(touches, 'get_Item', finger, INT), 0x0c)
    update.emit(0x12, 2, a.call(finger, 'get_State', state)).number(2).branch(NE, 'skip')
    update.emit(0x12, 2, a.call(finger, 'get_Position', vector), 0x0d, THIS)
    for axis in ('X', 'Y'):
        update.emit(0x12, 3, FIELD, a.member(vector, axis, b'\x06' + FLOAT), 0x69)
    update.emit(tap_call)
    update.label('skip').emit(0x07).number(1).emit(ADD, 0x0b).branch(BR, 'next')
    update.label('done').emit(THIS, 0x03, a.call(game, 'Update', VOID, time), RET)

    draw = a.method('Draw', VOID, (time,), (INT,))
    rectangle = a.call(rect, '.ctor', VOID, INT, INT, INT, INT, new=True)
    white = a.call(color, 'get_White', color, static=True)
    sprite = a.call(sprites, 'Draw', VOID, texture, rect, color, virtual=True)
    draw.emit(THIS, get_device, a.call(color, 'get_Black', color, static=True),
              a.call(device, 'Clear', VOID, color, virtual=True))
    draw.emit(THIS, FIELD, batch, a.call(sprites, 'Begin', VOID, virtual=True))

    def image(name, x, y, width, height):
        draw.emit(THIS, FIELD, batch, THIS, FIELD, assets[name])
        draw.number(x).number(y).number(width).number(height).emit(rectangle, white, sprite)

    image('Bay', 0, 0, 800, 480)
    draw.number(0).emit(0x0a)
    draw.label('tile').emit(THIS, FIELD, batch, THIS, FIELD, board).number(1).emit(0x06, SHL, AND)
    draw.branch(FALSE, 'off').emit(THIS, FIELD, assets['Lit']).branch(BR, 'position')
    draw.label('off').emit(THIS, FIELD, assets['Dark'])
    draw.label('position').emit(0x06).number(5).emit(REM).number(120).emit(MUL).number(106).emit(ADD)
    draw.emit(0x06).number(5).emit(DIV).number(120).emit(MUL).number(66).emit(ADD)
    draw.number(108).number(108).emit(rectangle, white, sprite)
    draw.emit(0x06).number(1).emit(ADD, 0x0a, 0x06).number(15).branch(LT, 'tile')
    draw.emit(THIS, FIELD, board).branch(TRUE, 'done')
    image('Clear', 100, 170, 600, 140)
    draw.label('done').emit(THIS, FIELD, batch, a.call(sprites, 'End', VOID, virtual=True),
                            THIS, 0x03, a.call(game, 'Draw', VOID, time), RET)
    return a.build(game)


# Original 5 by 7 letterforms, drawn into the generated homebrew textures.
GLYPHS = {
    'A': (14, 17, 17, 31, 17, 17, 17), 'B': (30, 17, 17, 30, 17, 17, 30),
    'C': (15, 16, 16, 16, 16, 16, 15), 'D': (30, 17, 17, 17, 17, 17, 30),
    'E': (31, 16, 16, 30, 16, 16, 31), 'F': (31, 16, 16, 30, 16, 16, 16),
    'G': (15, 16, 16, 23, 17, 17, 14), 'H': (17, 17, 17, 31, 17, 17, 17),
    'I': (31, 4, 4, 4, 4, 4, 31), 'K': (17, 18, 20, 24, 20, 18, 17),
    'L': (16, 16, 16, 16, 16, 16, 31), 'M': (17, 27, 21, 21, 17, 17, 17),
    'N': (17, 25, 21, 21, 19, 17, 17), 'O': (14, 17, 17, 17, 17, 17, 14),
    'P': (30, 17, 17, 30, 16, 16, 16), 'R': (30, 17, 17, 30, 20, 18, 17),
    'S': (15, 16, 16, 14, 1, 1, 30), 'T': (31, 4, 4, 4, 4, 4, 4),
    'U': (17, 17, 17, 17, 17, 17, 14), 'Y': (17, 17, 17, 10, 4, 4, 4),
    'V': (17, 17, 17, 17, 17, 10, 4), ' ': (0,) * 7,
}


def xnb(reader, payload):
    name = (XNA + '.Content.' + reader + ', ' + XNA).encode()
    body = bytes([1, len(name)]) + name + u32(0) + bytes([0, 1]) + payload
    return b'XNBm\x05\x00' + u32(10 + len(body)) + body


class Art:
    def __init__(self, w, h, color):
        self.w, self.h = w, h
        self.rgba = bytearray(w * h * 4)
        self.box(0, 0, w, h, color)

    def box(self, x, y, w, h, color):
        assert x >= 0 and y >= 0 and x + w <= self.w and y + h <= self.h
        row = bytes.fromhex(color + 'ff') * w
        for j in range(y, y + h):
            pos = (j * self.w + x) * 4
            self.rgba[pos:pos + len(row)] = row

    def panel(self, x, y, w, h, r, color):
        self.box(x + r, y, w - 2 * r, h, color)
        self.box(x, y + r, w, h - 2 * r, color)

    def text(self, x, y, scale, text, color):
        for letter in text:
            for j, row in enumerate(GLYPHS[letter]):
                for i in range(5):
                    if row & (16 >> i):
                        self.box(x + i * scale, y + j * scale, scale, scale, color)
            x += 6 * scale

    def texture(self):
        return xnb('Texture2DReader', u32(0, self.w, self.h, 1, len(self.rgba)) + self.rgba)

    def png(self):
        def chunk(tag, data):
            return pack('>I', len(data)) + tag + data + pack('>I', zlib.crc32(tag + data))

        step = self.w * 4
        rows = b''.join(b'\0' + self.rgba[i:i + step] for i in range(0, len(self.rgba), step))
        return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', pack('>IIBBBBB', self.w, self.h, 8, 6, 0, 0, 0)) +
                chunk(b'IDAT', zlib.compress(rows)) + chunk(b'IEND', b''))


def lantern(lit):
    art = Art(54, 54, '071b30')
    art.panel(0, 0, 54, 54, 4, 'd47742' if lit else '18364d')
    art.panel(0, 0, 54, 51, 4, 'ffca66' if lit else '315d73')
    art.panel(2, 2, 50, 47, 3, 'f69c47' if lit else '15334e')
    art.panel(7, 6, 40, 38, 6, 'ffb752' if lit else '193c59')
    art.panel(14, 14, 26, 23, 3, 'fff9cc' if lit else '0b233b')
    ink = '874439' if lit else '72a5b7'
    art.box(23, 7, 8, 2, ink)
    for x in (21, 31):
        art.box(x, 8, 2, 6, ink)
    for y in (13, 35):
        art.panel(13, y, 28, 5, 1, ink)
    for x in (15, 36):
        art.box(x, 18, 3, 17, ink)
    art.box(21, 41, 12, 2, ink)
    if lit:
        art.box(22, 21, 2, 9, 'ffdf87')
        for x in (7, 42):
            art.box(x, 24, 5, 2, 'fff8cb')
    else:
        art.box(23, 26, 8, 2, ink)
    return art


def assets():
    bay = Art(400, 240, '071b30')
    bay.text(12, 8, 2, 'TIDE LIGHTS', 'ffdb89')
    bay.text(232, 8, 2, 'ALL OFF', '9fe8dd')
    for x in (8, 360):
        for i in range(9):
            y = 42 + i * 20
            dx = (3 * i) % 8
            bay.box(x + dx, y, 22, 1, '1d485f')
            bay.box(x + 9, y + 3, 12, 1, '113951')
    bay.text(13, 218, 2, 'TAPS FLIP NEIGHBORS', '9fe8dd')
    bay.panel(302, 214, 86, 22, 3, '1e5265')
    bay.text(316, 218, 2, 'RESET', 'd7f9ea')
    win = Art(300, 70, '071b30')
    win.panel(3, 3, 294, 64, 4, '9fe8dd')
    win.text(44, 13, 3, 'HARBOR CLEAR', '071b30')
    win.text(73, 44, 2, 'TAP TO REPLAY', '143f52')
    lit = lantern(True)
    samples = [round(14000 * sin(2 * pi * 660 * i / 16000) * (1 - i / 1920)) for i in range(1920)]
    wave = u16(1, 1) + u32(16000, 32000) + u16(2, 16, 0)
    sound = xnb('SoundEffectReader', u32(len(wave)) + wave + u32(3840) +
                pack('<1920h', *samples) + u32(0, 0, 120))
    return {'ApplicationIcon.png': lit.png(), 'Content\\Bay.xnb': bay.texture(),
            'Content/Lit.xnb': lit.texture(), 'Content\\Dark.xnb': lantern(False).texture(),
            'Content/Clear.xnb': win.texture(), 'Content/Chime.xnb': sound}


def clock_program():
    """A second entry class with no assets. The guest clock drives the color and exit."""
    a = Assembly('Clock', 'Probe', 'Portrait')
    game = a.reference(XNA + '.Game', XNA + '.Game')
    manager = a.reference(XNA + '.Game', XNA + '.GraphicsDeviceManager')
    time = a.reference(XNA, XNA + '.GameTime')
    span = a.reference('mscorlib', 'System.TimeSpan', True)
    color = a.reference(XNA, XNA + '.Color', True)
    device = a.reference(XNA + '.Graphics', XNA + '.Graphics.GraphicsDevice')
    ticks = a.field('ticks', INT)
    ctor = a.method('.ctor', VOID, flags=0x1886)
    ctor.emit(THIS, a.call(game, '.ctor', VOID), THIS, a.call(manager, '.ctor', VOID, game, new=True))
    ctor.emit(0x25).number(480).emit(a.call(manager, 'set_PreferredBackBufferWidth', VOID, INT))
    ctor.number(800).emit(a.call(manager, 'set_PreferredBackBufferHeight', VOID, INT), RET)
    update = a.method('Update', VOID, (time,), (span,))
    update.emit(0x03, a.call(time, 'get_TotalGameTime', span), 0x0a)
    update.emit(THIS, 0x12, 0, a.call(span, 'get_Ticks', b'\x0a'), 0x69).number(333333)
    update.emit(DIV, STORE, ticks, THIS, FIELD, ticks).number(3).branch(LT, 'done')
    update.emit(THIS, a.call(game, 'Exit', VOID)).label('done').emit(RET)
    draw = a.method('Draw', VOID, (time,))
    draw.emit(THIS, a.call(game, 'get_GraphicsDevice', device), THIS, FIELD, ticks)
    draw.number(80).emit(MUL).number(30).number(70)
    draw.emit(a.call(color, '.ctor', VOID, INT, INT, INT, new=True),
              a.call(device, 'Clear', VOID, color, virtual=True), RET)
    return a.build(game)


def build(destination):
    files = assets()
    files['WMAppManifest.xml'] = b'''<?xml version="1.0" encoding="utf-8"?>
<Deployment xmlns="http://schemas.microsoft.com/windowsphone/2009/deployment" AppPlatformVersion="7.1">
  <App xmlns="" ProductID="{f77a8732-cd09-4377-b477-d7a450a64986}" Title="Tide Lights"
       RuntimeType="XNA" Version="1.0.0.0" Author="AbyssME" Publisher="AbyssME">
    <IconPath>ApplicationIcon.png</IconPath>
    <Tasks><DefaultTask Name="_default"/></Tasks>
  </App>
</Deployment>'''
    files['AppManifest.xaml'] = b'''<Deployment xmlns="http://schemas.microsoft.com/client/2007/deployment"
 EntryPointAssembly="TideLights" EntryPointType="Bay.Lanterns" RuntimeVersion="4.0.50826.0">
  <Deployment.Parts><AssemblyPart Source="TideLights.dll"/></Deployment.Parts>
</Deployment>'''
    for mode in ('play', 'pause-save', 'loop', 'unsupported', 'silverlight', 'wrong-entry',
                 'compressed', 'wrong-type', 'separators', 'clock'):
        card = destination / mode
        card.mkdir(parents=True, exist_ok=True)
        package = dict(files, **{'TideLights.dll': program(mode)})
        if mode == 'silverlight':
            package['WMAppManifest.xml'] = files['WMAppManifest.xml'].replace(b'XNA', b'Silverlight')
        if mode == 'wrong-entry':
            package['AppManifest.xaml'] = files['AppManifest.xaml'].replace(b'Bay.Lanterns', b'Bay.Other')
        if mode == 'wrong-type':
            package['Content/Chime.xnb'] = files['Content/Lit.xnb']
        if mode == 'compressed':
            key = 'Content\\Bay.xnb'
            package[key] = files[key][:5] + b'\x80' + files[key][6:]
        if mode == 'clock':
            package = {'Clock.dll': clock_program(), 'ApplicationIcon.png': files['ApplicationIcon.png'],
                       'WMAppManifest.xml': files['WMAppManifest.xml'].replace(b'Tide Lights', b'Clock'),
                       'AppManifest.xaml': files['AppManifest.xaml'].replace(b'TideLights', b'Clock')
                       .replace(b'Bay.Lanterns', b'Probe.Portrait')}
        path = card / 'game.xap'
        with zipfile.ZipFile(path, 'x') as z:
            for name, data in package.items():
                info = zipfile.ZipInfo(name, (2026, 12, 29, 12, 0, 0))
                info.create_system = 3
                z.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED)
        if mode == 'separators':
            # Reproduce a WP7 packager using slashes locally and backslashes in its directory.
            data = path.read_bytes()
            path.write_bytes(data.replace(b'Content\\Bay.xnb', b'Content/Bay.xnb', 1))


if __name__ == '__main__':
    build(Path(sys.argv[1]))
