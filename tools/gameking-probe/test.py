#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Drive the same machine API as the Android frontend, using private temporary images."""
import argparse
from ctypes import (CDLL, c_uint, c_bool, c_char_p, c_size_t, c_void_p, byref,
                    POINTER, create_string_buffer)
from hashlib import sha256
from pathlib import Path
import os
import subprocess
import sys
import tempfile
from zlib import crc32

import fixtures

ROOT = Path(__file__).resolve().parents[2]
CARTRIDGES = {'gameking': (48, 32), 'gamekin3': (160, 160), 'gmaster': (61, 64), 'gamepock': (75, 64)}
SHARP = {'tbatmana': (493, 360), 'rztoshden': (464, 360), 'rzbatfor': (456, 360), 'rzindy500': (475, 360)}
SIZES = {**CARTRIDGES, **SHARP, 'microvsn': (16, 16), 'brke23p2': (252, 360)}
SLOT = 'slot.pocketstate'
EXTERNAL = {
    'egpcboot.bin': '62566608603058862796511266d9b1e08a141eb7d8ac00a7b0f4c8597322158c',
    'demo.egpc': '7e533540212aa7d151985faab41492c73749613dfe41cd26c6de1bb5fa04bcfb',
    'aerial.gk': 'e3e75970c7cf407931d0e80b41edffa284d8f709a3367efaa4120f791378cda3',
    'antiair.gk': '8bf2dea03d5f851ff3ffc5de23d83421c4c8f4fec2bc505fca1f032199fb4ed9',
}
# Button IDs after the Activity's key mapping, with exclusive end frames.
DEMO = [(300, 317, 3), (400, 417, 5), (450, 467, 5), (510, 524, 3),
        (620, 635, 3), (890, 908, 2), (960, 977, 2), (1100, 1116, 5),
        (1150, 1167, 5), (1200, 1216, 3), (1390, 1406, 3), (1430, 1730, 7), (1490, 1505, 0)]
PUZZLE = [(125, 135, 2), (200, 210, 3)]


def mask(name, n):
    if name in SHARP:
        return (8 if name == 'tbatmana' else 4096) if n in (1, 2, 3, 7, 8, 9) else 0
    if name in ('demo', 'puzzle'):
        return sum(1 << key for a, b, key in (DEMO if name == 'demo' else PUZZLE) if a <= n < b)
    if 25 <= n <= 51 or 91 <= n < 110:
        return 8 | 128
    if 161 <= n < 416:
        return 256 | (128 if n < 270 else 64)
    return 0


class Core:
    def __init__(self, path):
        dll = CDLL(str(path))
        def bind(name, result, *inputs):
            f = getattr(dll, name)
            f.argtypes, f.restype = inputs, result
            return f
        self.open_ = bind('pocket_open', c_bool, c_char_p, POINTER(c_uint), POINTER(c_uint))
        self.close = bind('pocket_close', None)
        self.step = bind('pocket_frame', None, c_uint, c_void_p, c_void_p)
        self.paddle = bind('pocket_paddle', None, c_uint)
        self.size = bind('retro_serialize_size', c_size_t)
        self.save_ = bind('retro_serialize', c_bool, c_void_p, c_size_t)
        self.load_ = bind('retro_unserialize', c_bool, c_void_p, c_size_t)

    def open(self, command):
        w, h = c_uint(), c_uint()
        if not self.open_(os.fsencode(command), byref(w), byref(h)):
            return False
        assert (w.value, h.value) == SIZES[command.read_text().splitlines()[0]]
        self.frame = create_string_buffer(w.value * h.value * 4)
        self.pcm = create_string_buffer(800 * 4)
        return True

    def save(self):
        buf = create_string_buffer(self.size())
        assert self.save_(buf, len(buf))
        assert not self.save_(buf, len(buf) - 1)
        return buf.raw

    def load(self, state):
        return self.load_(state, len(state))

    def play(self, name, start, end, output=None):
        digest = sha256()
        changed = 0
        frames = set()
        last = 0
        for n in range(start, end):
            self.step(mask(name, n), self.frame, self.pcm)
            frame, pcm = self.frame.raw, self.pcm.raw
            if output and (n in (0, 8, 25, 50, 63, 450) or n % 30 == 29):
                (output / f'{n}.xrgb').write_bytes(frame)
            frames.add(crc32(frame))
            digest.update(frame)
            digest.update(pcm)
            for sample in memoryview(pcm).cast('h')[::2]:
                changed += last != sample
                last = sample
        digest.update(self.save())
        return digest.hexdigest(), len(frames), changed


def write_command(path, model, boot, game):
    path.write_text(f'{model}\n{boot}\n{game or ""}\n')


def bad_inputs(core, temp):
    boot, cart = temp / 'gmaster.bios', temp / 'gmaster.cart'
    tiny, huge = temp / 'empty', temp / 'too_big'
    tiny.write_bytes(b'')
    huge.write_bytes(bytes(32769))
    cmd = temp / 'check.portable'
    for model, system, game in [('gmaster', boot, None), ('gmaster', boot, huge),
                                ('gamepock', boot, tiny), ('gameking', boot, cart),
                                ('gamepock', cart, boot), ('gamepock', boot, 'relative'),
                                ('gameking', temp / 'gameking.bios', temp / 'missing'),
                                ('gamepock', temp / 'missing', None), ('tbatmana', boot, cart)]:
        write_command(cmd, model, system, game)
        assert not core.open(cmd)
    write_command(cmd, 'gamepock', boot, cart)
    good = cmd.read_bytes()
    for invalid in (good[:-1], good + b'\n', good + b'x', good.replace(b'gamepock', b'gamepock\0'),
                    good.replace(b'gmaster', b'\r'), b'gamepock\n' + b'/' * 1000 + b'\n\n'):
        cmd.write_bytes(invalid)
        assert not core.open(cmd)
    assert not core.size()
    print('Invalid commands and system/cartridge sizes rejected')


def check_lcd(core, temp):
    cmd, cart = temp / 'lcd.portable', temp / 'test µ.mv'
    for length in (0, 1023, 1025, 2047, 2049):
        cart.write_bytes(bytes(length))
        write_command(cmd, 'microvsn', '0,0,0,0', cart)
        assert not core.open(cmd)
    for size, wiring in [(1024, '3000000,0,1,2730'), (2048, '500000,1,1,2730')]:
        cart.write_bytes(bytes(size))
        wrong_clock = '350000' if size == 1024 else '3000000'
        for bad in ('', '0,0,0', '0,0,0,0,', '-1,0,0,0', '0,0,0,4294967296',
                    '0,2,1,0', '0,0,2,0', '0,0,0,4096', '0,0,0,0x555', wrong_clock + ',0,0,0'):
            write_command(cmd, 'microvsn', bad, cart)
            assert not core.open(cmd), bad
        write_command(cmd, 'microvsn', wiring, cart)
        assert core.open(cmd)
        initial = core.save()
        core.paddle(255)
        state = core.save()
        assert state != initial and core.load(initial)
        core.paddle(1000)
        assert core.save() == state
        digest = core.play('lcd', 0, 16)
        core.close()
        assert core.open(cmd) and core.load(state) and core.play('lcd', 0, 16) == digest
        core.close()
        write_command(cmd, 'microvsn', '0,0,0,0', cart)
        assert core.open(cmd) and not core.load(state)
        core.close()

    image = temp / 'test.packed'
    write_command(cmd, 'brke23p2', '', image)
    for data in (bytes(4736), bytes(4736) + b'<svg/>', bytes(4736 + 2097153)):
        image.write_bytes(data)
        assert not core.open(cmd)
    # The counter in the first LCD column drives the COM0 SEG39 pin.
    packed = bytes.fromhex('50 0b 0c e0 02').ljust(4736, b'\0') + (
        b"<svg width='252' height='360'><rect width='1' height='1'>"
        b"<title>0.39</title></rect></svg>")
    image.write_bytes(packed)
    write_command(cmd, 'brke23p2', 'unexpected', image)
    assert not core.open(cmd)
    write_command(cmd, 'brke23p2', '', image)
    assert core.open(cmd)
    image.unlink()
    state = core.save()
    core.paddle(5)
    assert state == core.save()
    digest = core.play('lcd', 0, 24)
    assert digest[1] == 2
    core.close()
    for offset in (0, 4096, packed.index(b"height='1'") + 8):
        changed = bytearray(packed)
        changed[offset] += 1
        image.write_bytes(changed)
        assert core.open(cmd) and not core.load(state)
        core.close()
    image.write_bytes(packed)
    assert core.open(cmd) and core.load(state) and core.play('lcd', 0, 24) == digest
    core.close()
    print('Both Microvision CPUs, wiring, paddle, Brick LCD, package lifetime and state isolation passed')


def check_timers(core, temp):
    cmd, boot = temp / 'timer.portable', temp / 'timer.bin'
    # Report IREQ on the DAC. A short frame must replace a long outstanding
    # period, and polling software rewriting the same LCTR must not defer it.
    cases = [
        ('LCD resize', 'a9 ff 85 43 64 47 64 43 a5 3c 29 40 85 14 80 f8', 0x40),
        ('LCD control', '64 47 a5 3c 29 40 85 14 80 f6', 0x40),
        # Enable PA interrupts and wait twice, acknowledging the first wake.
        ('port C', 'a9 10 85 3e a9 08 85 02 cb 64 3c cb a5 3c 85 14 db', 0x10),
    ]
    for name, program, expected in cases:
        rom = bytearray(524288)
        code = bytes.fromhex('78 d8 ' + program)
        rom[0x4000:0x4000+len(code)] = code
        rom[0x7ffd] = 0x40
        boot.write_bytes(rom)
        for model in ('gameking', 'gamekin3'):
            write_command(cmd, model, boot, None)
            assert core.open(cmd)
            core.step(0, core.frame, core.pcm)
            assert memoryview(core.pcm.raw).cast('h')[-1] == expected * 128, (model, name)
            core.close()
    # Timer 1 at 32768 / 256 Hz. Each interrupt increments the DAC once.
    # Write the mode repeatedly, with and without toggling auto-reload.
    for mode in (0x18, 0x08):
        rom = bytearray(524288)
        code = bytes.fromhex(f'78 d8 a9 08 85 3e 58 a9 18 85 26 a9 {mode:02x} 85 26 80 f6')
        rom[0x4000:0x4000+len(code)] = code
        rom[0x4100:0x4103] = bytes.fromhex('e6 14 40')
        rom[0x7ff2:0x7ff4] = bytes.fromhex('00 41')
        rom[0x7ffd] = 0x40
        boot.write_bytes(rom)
        for model in ('gameking', 'gamekin3'):
            write_command(cmd, model, boot, None)
            assert core.open(cmd)
            core.step(0, core.frame, core.pcm)
            pcm = memoryview(core.pcm.raw).cast('h')
            assert list(pcm) == [128 * (i // 375) for i in range(800) for _ in range(2)], (model, mode)
            state = core.save()
            expected = core.play('timer', 0, 3)
            assert core.load(state) and core.play('timer', 0, 3) == expected
            core.close()
    print('GameKing LCD timing, timer 1 phase and repeated port C wake passed on both models')


def lcd_column(core, width, x, y):
    pixels = memoryview(core.frame.raw).cast('I')
    return sum((pixels[(y + bit) * width + x] == 0x1b2022) << bit for bit in range(8))


def check_controls(core, temp):
    cmd, boot, cart = temp / 'keys.portable', temp / 'keys.bin', temp / 'keys.cart'
    # Read both ST2204 ports onto the DAC. Start and Select swap on GM-220.
    rom = bytearray(524288)
    rom[0x4000:0x400a] = bytes.fromhex('78 d8 a5 00 25 01 85 14 80 f8')
    rom[0x7ffd] = 0x40
    cases = [
        ('gameking', (rom, None), [2, 3, 8, 0, 4, 5, 6, 7]),
        ('gamekin3', (rom, None), [3, 2, 8, 0, 4, 5, 6, 7]),
        ('gmaster', fixtures.hartung(), [7, 6, 5, 4, 8, 0, 2, 3]),
        ('gamepock', fixtures.epoch(first_row=True), [4, 6, 2, 0, 1]),
        ('gamepock', fixtures.epoch(), [5, 7, 3, 8, 9]),
    ]
    for model, (system, game), keys in cases:
        boot.write_bytes(system)
        if game:
            cart.write_bytes(game)
        write_command(cmd, model, boot, cart if game else None)
        assert core.open(cmd)
        for held in [0, *(1 << key for key in keys), 0x180, 0x180, 0x80, 0, 0x11, 0]:
            core.step(held, core.frame, core.pcm)
            if model == 'gmaster':
                actual = lcd_column(core, 61, 0, 0)
            elif model == 'gamepock':
                actual = lcd_column(core, 75, 49, 0)
            else:
                actual = (memoryview(core.pcm.raw).cast('h')[-1] // 128) & 255
            expected = 255 ^ sum(1 << bit for bit, key in enumerate(keys) if held & (1 << key))
            assert actual == expected, (model, keys, held, actual, expected)
        core.close()
    print('All four button maps, held input and release passed')


def check_effects(core, temp, name, cart):
    boot, cmd = temp / 'count.bin', temp / 'effects.portable'
    boot.write_bytes(fixtures.jump_bank(count_effects=True))
    write_command(cmd, 'gameking', boot, cart)
    assert core.open(cmd)
    core.play(name, 0, 161)
    state = core.save()
    # v1 header and CPU precede the ST2204 register and RAM address space.
    counter = 28 + 16 + 0xffb
    images, effects = set(), []
    for held in (0, 128, 256, 384):  # idle, right, A, right + A
        assert core.load(state)
        digest = sha256()
        for _ in range(108):
            core.step(held, core.frame, core.pcm)
            digest.update(core.frame.raw)
        images.add(digest.digest())
        effects.append((core.save()[counter] - state[counter]) & 255)
    core.close()
    assert len(images) == 4 and effects[2] > effects[0] and effects[3] > effects[1], (name, effects)
    print(f'{name} independent movement and fire passed, $4b command counts {effects}')


def check_hartung_windows(core, temp):
    cmd, boot, cart = temp / 'windows.portable', temp / 'windows.bin', temp / 'windows.gm'
    boot.write_bytes(fixtures.hartung_windows())
    write_command(cmd, 'gmaster', boot, cart)
    states = []
    for blocks in (1, 2, 4):
        image = bytearray(blocks * 8192)
        for i in range(blocks):
            image[i * 8192 + 16] = 11 + i
        cart.write_bytes(image)
        assert core.open(cmd)
        core.step(0, core.frame, core.pcm)
        for y in (0, 32):
            actual = [lcd_column(core, 61, x, y) for x in range(4)]
            assert actual == [11 + (x % blocks) for x in range(4)], (blocks, actual)
        state = core.save()
        assert int.from_bytes(state[16:20], 'little') == len(image)
        assert int.from_bytes(state[20:24], 'little') == crc32(image)
        assert all(not core.load(old) for old in states) and core.save() == state
        states.append(state)
        core.close()
    # Identical mapped bytes still belong to different cartridge files.
    cart.write_bytes(cart.read_bytes()[:8192] * 4)
    assert core.open(cmd) and not core.load(states[0])
    core.close()
    print('Hartung 8, 16 and 32 KiB cartridge reads and checkpoint identity passed')


def check_epoch_pages(core, temp):
    cmd, boot = temp / 'pages.portable', temp / 'pages.bin'
    write_command(cmd, 'gamepock', boot, None)
    for first in range(4):
        starts = [(first + i) % 4 for i in range(3)]
        boot.write_bytes(fixtures.epoch_pages(starts))
        assert core.open(cmd)
        core.step(0, core.frame, core.pcm)
        for chip, (x, y, step) in enumerate(((49, 0, -1), (0, 32, 1), (50, 0, 1))):
            for row in range(4):
                page = (row + starts[chip]) % 4
                assert lcd_column(core, 75, x, y + row * 8) == 1 << page, (chip, starts, row)
                marker = 0x7e if page == 3 else 0
                assert lcd_column(core, 75, x + step, y + row * 8) == marker
                if chip == 2:
                    assert lcd_column(core, 75, x, 32 + row * 8) == (0x81 if page == 3 else 0)
        state = core.save()
        assert len(state) == 3024
        bad = bytearray(state)
        bad[-5] |= 0x40  # No fourth controller.
        bad[24:28] = crc32(bad[28:]).to_bytes(4, 'little')
        assert not core.load(bytes(bad)) and core.save() == state
        expected = core.play('pages', 0, 3)
        core.close()
        assert core.open(cmd) and core.load(state) and core.save() == state
        assert core.play('pages', 0, 3) == expected
        core.close()
    print('Epoch independent start pages, write cursors, page wrap and restore passed')


def check_epoch_pins(core, temp):
    cmd, boot = temp / 'pins.portable', temp / 'pins.bin'
    # Turn all LCDs on, set PB pins selected by $A5 to input, then strobe zero.
    boot.write_bytes(bytes.fromhex('69 00 4d c4 69 39 4d c1 69 7a 4d c0 69 78 4d c0 '
                                   '69 a5 4d c4 69 00 4d c1 69 7e 4d c0 69 7c 4d c0 '
                                   '54 20 00').ljust(4096, b'\0'))
    write_command(cmd, 'gamepock', boot, None)
    assert core.open(cmd)
    core.step(0, core.frame, core.pcm)
    pixels = memoryview(core.frame.raw).cast('I')
    for x, y in ((49, 0), (0, 32), (50, 0)):
        for bit in range(8):
            assert pixels[(y + bit) * 75 + x] == (0x1b2022 if 0xa5 & (1 << bit) else 0x85968e)
    core.close()
    print('Epoch port B pull-ups passed on all three LCDs')


def check_state(core, path, state, boot, game):
    assert state[:4] == b'PCKT'
    invalid = [state[:-1], state + b'\0', b'other' + state[5:]]
    for offset in (4, 8, 12, 16, 20, 24, len(state)-1):
        buf = bytearray(state)
        buf[offset] ^= 1
        invalid.append(bytes(buf))
    buf = bytes([255]) * (len(state) - 28)
    invalid.append(state[:24] + crc32(buf).to_bytes(4, 'little') + buf)
    for bad in invalid:
        assert not core.load(bad) and core.save() == state
    core.close()
    assert not core.size()
    for image in (boot, game):
        if not image:
            continue
        # Only modify a private temporary copy.
        copy = path.parent / 'changed.bin'
        data = image.read_bytes()
        copy.write_bytes(bytes([data[0] ^ 1]) + data[1:])
        other = path.parent / 'other.portable'
        other.write_text(path.read_text().replace(str(image), str(copy)))
        assert core.open(other) and not core.load(state)
        core.close()


def run(core, temp, args, name, model, boot, game, split, end, expected=None):
    cmd, slot = temp / 'driver.portable', temp / SLOT
    captures = args.captures / name if args.captures else None
    if captures:
        captures.mkdir(parents=True, exist_ok=True)
    write_command(cmd, model, boot, game)
    assert core.open(cmd) and not core.open(cmd)
    initial = core.save()
    _, first, a = core.play(name, 0, split, captures)
    state = core.save()
    assert core.load(state)
    slot.write_bytes(state)
    digest, second, b = core.play(name, split, end, captures)
    if expected:
        assert sha256(core.frame.raw).hexdigest() == expected, name
    assert max(first, second) >= 2, (name, first, second)
    if name not in ('aerial', 'antiair', 'puzzle'):
        assert a + b > 100, name
    assert core.load(state)
    assert core.play(name, split, end)[0] == digest
    assert core.load(state)
    check_state(core, cmd, state, boot, game)
    assert core.open(cmd) and core.save() == initial, (name, 'restart')
    core.close()
    replay = [sys.executable, '-B', __file__, '--lib', str(args.lib), '--replay',
              str(temp), name, str(split), str(end)]
    assert subprocess.check_output(replay, text=True).strip() == digest
    print(f'{name}: {end} frames, unique before/after save {first}/{second}, '
          f'PCM changes {a+b}, state {len(state)}, fresh replay {digest[:16]}', flush=True)


def check_sharp(core, temp, args):
    image, cmd = temp / 'lcd.packed', temp / 'lcd.portable'
    for model, (width, _) in SHARP.items():
        data = fixtures.sharp(model, width)
        write_command(cmd, model, '', image)
        for bad in (data[:4095], data[:data.index(b'<svg')], data.replace(b'0.0.', b'0.16.'),
                    data.replace(b'0.0.', b'0.'), data.replace(b'<g>', b"<g href='external'>")):
            image.write_bytes(bad)
            assert not core.open(cmd), model
        image.write_bytes(data)
        assert core.open(cmd)
        image.unlink()
        state = core.save()
        for n in range(6):
            core.step(mask(model, n), core.frame, core.pcm)
            pixels = memoryview(core.frame.raw).cast('I')
            blank, on = ((0xffd5d9c7, 0xff000000) if model == 'tbatmana' else (0xff000000, 0xffff333a))
            assert pixels[0] == (on if 1 <= n <= 4 else blank), (model, n, hex(pixels[0]))
            assert pixels[width * 8] == blank
        core.close()
        if model in ('tbatmana', 'rzbatfor'):
            image.write_bytes(data[:4096] + bytes(256) + data[4352:])
            assert core.open(cmd) and not core.load(state)
            core.close()
        if model == 'rztoshden':
            image.write_bytes(data)
            write_command(cmd, 'rzindy500', '', image)
            assert core.open(cmd) and not core.load(state)
            core.close()
        image.write_bytes(data)
        run(core, temp, args, model, model, '', image, 6, 13)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--lib', type=Path, default=ROOT / 'build/gameking-portable/libabyssgameking_portable.so')
    subset = cli.add_mutually_exclusive_group()
    subset.add_argument('--sharp-only', action='store_true', help='Only exercise the four Tiger machines')
    subset.add_argument('--early-only', action='store_true', help='Only run GameKing, Hartung and Epoch')
    cli.add_argument('--external', type=Path, help='Directory containing the matching four external demo files')
    cli.add_argument('--captures', type=Path, help='Write selected raw XRGB frames outside the source tree')
    cli.add_argument('--replay', nargs=4, help=argparse.SUPPRESS)
    args = cli.parse_args()
    if not __debug__:
        cli.error('Run with Python assertions enabled')
    core = Core(args.lib.resolve())
    if args.replay:
        root, name, start, end = args.replay
        assert core.open(Path(root) / 'driver.portable')
        assert core.load((Path(root) / SLOT).read_bytes())
        print(core.play(name, int(start), int(end))[0])
        core.close()
        return
    with tempfile.TemporaryDirectory(prefix='pocket test ') as directory:
        temp = Path(directory).resolve()
        if not args.early_only:
            check_sharp(core, temp, args)
        if args.sharp_only:
            return
        fixtures.write(temp)
        bad_inputs(core, temp)
        if not args.early_only:
            check_lcd(core, temp)
        check_timers(core, temp)
        check_hartung_windows(core, temp)
        check_epoch_pins(core, temp)
        check_epoch_pages(core, temp)
        check_controls(core, temp)
        for model in CARTRIDGES:
            run(core, temp, args, model, model, temp / f'{model}.bios', temp / f'{model}.cart', 32, 64)
        if args.external:
            external = args.external.resolve()
            for file, digest in EXTERNAL.items():
                assert sha256((external / file).read_bytes()).hexdigest() == digest, file
            bios = external / 'egpcboot.bin'
            run(core, temp, args, 'puzzle', 'gamepock', bios, None, 197, 240,
                '07b963d78fdb59cc04efc4a24f9364e281741a375088db074727ae2ebf5f4b96')
            run(core, temp, args, 'demo', 'gamepock', bios, external / 'demo.egpc', 823, 1830,
                'f152f86cbe5dac494ddfab53f77938d297d88f41646b1a9be8ccf14607fef3f8')
            for name, digest in [('aerial', '69ab4f7b1714318dfb8cd8f5cc73f4ee97a15f0ad17d91986103b799a3134e51'),
                                 ('antiair', 'c51d413088e2ea8a50dcd008b88ae54c69367a46e1c0efe95dfb89aee8605f06')]:
                run(core, temp, args, name, 'gameking', temp / 'jump.bin',
                    external / f'{name}.gk', 208, 451, digest)
                check_effects(core, temp, name, external / f'{name}.gk')


if __name__ == '__main__':
    main()
