#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Synthetic ABI tests. External OSP releases must be supplied separately."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
PROBE = ROOT / 'build/bada-osp/probe'
os.environ.setdefault('EGL_PLATFORM', 'surfaceless')
os.environ.setdefault('LIBGL_ALWAYS_SOFTWARE', '1')


def require(ok, message):
    if not ok:
        raise AssertionError(message)


def invoke(*args, events='', ok=True):
    result = subprocess.run([PROBE, *args], text=True, input=events, capture_output=True, timeout=120)
    require(result.returncode == (0 if ok else 1), f'{args}\n{result.stdout[-300:]}\n{result.stderr[-800:]}')
    return result.stdout


def play(exe, res, home, count, inputs, capture_dir=None, frames=()):
    events = []
    for at, duration, x, y in inputs:
        # Negative y selects the optional keyboard queue. Other events are
        # positions in the same 800x480 screen delivered to Android.
        events.append((at, 3 if y < 0 else 0, x, y))
        events.append((at + duration, 4 if y < 0 else 2, x, y))
    args = [exe, res, home, str(count)]
    if capture_dir:
        capture_dir.mkdir(exist_ok=True, parents=True)
        args.append(capture_dir)
        events.extend((i, 5, 0, 0) for i in frames)
    seq = ''.join('%d %d %d %d\n' % event for event in sorted(events))
    out = invoke(*args, events=seq)
    return frame_log(out), out


def frame_log(out):
    video = []
    for line in out.splitlines():
        if line.startswith('frame '):
            _, i, pixel, crc = line.split()
            require(int(i) == len(video), 'Missing frame')
            video.append((int(pixel, 16), int(crc, 16)))
    return video


class OspTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.res = self.root / 'Res'
        self.res.mkdir()

    def test_hard_and_soft(self):
        for name, abi in [('softfp', 'soft'), ('hard', 'hard')]:
            exe = fixtures / (name + '.exe')
            self.assertTrue(invoke('inspect', exe).startswith(abi + ' '))
            home = self.root / abi
            home.mkdir()
            first, log = play(exe, self.res, home, 3, [(2, 1, 321, 219)])
            self.assertIn('keyboard 0', log)
            self.assertEqual([0xffff0000, 0xffff0000, 0xff00ff00], [c for c, _ in first])
            self.assertEqual((home / 'test.bin').read_bytes(), struct.pack('<I', 1))
            self.assertFalse((self.res / 'forbidden').exists())
            self.assertFalse((self.root / 'outside').exists())
            second, log = play(exe, self.res, home, 9, [(2, 1, 321, 219)])
            self.assertEqual([0xff00ff00, 0xff00ff00, 0xff0000ff], [c for c, _ in second])
            self.assertEqual(second[0], first[-1])
            self.assertIn('exit 3', log)
            self.assertEqual((home / 'test.bin').read_bytes(), struct.pack('<I', 2))

    def test_worker_save_on_return(self):
        exe = fixtures / 'storage.exe'
        home = self.root / 'home'
        home.mkdir()
        slot = home / 'progress.bin'
        red, green, blue = 0xffff0000, 0xff00ff00, 0xff0000ff
        # The two bytes are the level and the number of termination callbacks.
        frames, _ = play(exe, self.res, home, 3, [(1, 1, 120, 100)])
        self.assertEqual([red, green, green], [c for c, _ in frames])
        self.assertEqual(slot.read_bytes(), bytes([1, 1]))

        # Finish in the worker. The probe also calls stop after the last frame.
        frames, log = play(exe, self.res, home, 5, [(1, 1, 120, 100), (3, 1, 120, 100)])
        self.assertEqual([green, blue, blue], [c for c, _ in frames])
        self.assertIn('exit 3', log)
        self.assertEqual(slot.read_bytes(), bytes([3, 2]))

        # Opening a completed slot returns from Run before the first swap.
        frames, log = play(exe, self.res, home, 1, [])
        self.assertEqual(frames, [])
        self.assertIn('exit 0', log)
        self.assertEqual(slot.read_bytes(), bytes([3, 3]))
        self.assertEqual(list(home.iterdir()), [slot])

    def test_explicit_exit_preserves_slot(self):
        home = self.root / 'home'
        home.mkdir()
        slot = home / 'progress.bin'
        slot.write_bytes(bytes([1, 7]))
        # The right half calls C exit(0). Do not re-enter that guest.
        frames, log = play(fixtures / 'storage.exe', self.res, home, 4,
                           [(1, 1, 120, 100), (2, 1, 600, 100)])
        self.assertEqual([0xff00ff00, 0xff0000ff], [c for c, _ in frames])
        self.assertIn('exit 2', log)
        self.assertEqual(slot.read_bytes(), bytes([1, 7]))

    def test_fixed_width_entry(self):
        (self.res / 'entry.bin').write_bytes(b'SLOTNAME')
        home = self.root / 'home'
        home.mkdir()
        (home / 'SLOTNAME.bin').write_bytes(struct.pack('<I', 1))
        frames, _ = play(fixtures / 'hard.exe', self.res, home, 1, [])
        self.assertEqual([0xff00ff00], [c for c, _ in frames])

    def test_draw_state(self):
        home = self.root / 'home'
        home.mkdir()
        captures = self.root / 'draw'
        frames, log = play(fixtures / 'draw.exe', self.res, home, 6, [], captures, range(5))
        self.assertEqual(len(frames), 5)
        self.assertIn('exit 5', log)
        white, red, green, black, blue = 0xffffffff, 0xffff0000, 0xff00ff00, 0xff000000, 0xff0000ff
        for i, (left, right) in enumerate([(white, white), (red, green), (red, black),
                                           (blue, blue), (white, white)]):
            line = struct.pack('<I', left) * 400 + struct.pack('<I', right) * 400
            self.assertTrue((captures / f'{i}.xrgb').read_bytes() == line * 480, f'Wrong draw state at {i}')

    def test_indexed_sprite(self):
        home = self.root / 'home'
        home.mkdir()
        captures = self.root / 'sprite'
        taps = [(1, 1, 600, 240), (3, 1, 600, 240)]
        frames, log = play(fixtures / 'indexed.exe', self.res, home, 5, taps, captures, range(4))
        self.assertEqual(len(frames), 4)
        self.assertIn('exit 4', log)
        black = struct.pack('<I', 0xff000000)
        border = black * (800 * 120)
        for side, x in enumerate((100, 500)):
            def band(left, right):
                sprite = struct.pack('<I', left) * 100 + struct.pack('<I', right) * 100
                return (black * x + sprite + black * (600 - x)) * 120

            expected = border + band(0xffff0000, 0xff00ff00) + band(0xff0000ff, 0xffffff00) + border
            strip = (captures / f'{side}.xrgb').read_bytes()
            indexed = (captures / f'{side + 2}.xrgb').read_bytes()
            self.assertTrue(strip == expected, f'Wrong reference sprite at x={x}')
            self.assertTrue(indexed == strip, f'Indexed sprite differs at x={x}')

    def test_keyboard_keycodes(self):
        home = self.root / 'home'
        home.mkdir()
        keys = b'YnaAZ09@[ \r\x1b\x7f'
        events = [(1 + 2 * i, 1, key, -1) for i, key in enumerate(keys)]
        frames, log = play(fixtures / 'keyboard.exe', self.res, home, 1 + 2 * len(keys), events)
        self.assertIn('keyboard 1', log)
        self.assertEqual(len(frames), 1 + 2 * len(keys))
        expected = b''.join(bytes((1, key, 0, key)) for key in b'ynaaz09@[ \r')
        self.assertEqual((home / 'keys.bin').read_bytes(), expected)

    def test_resource_case(self):
        home = self.root / 'home'
        home.mkdir()
        (home / 'SLOTNAME.bin').write_bytes(struct.pack('<I', 1))
        directory = self.res / 'Slots'
        directory.mkdir()
        resource = directory / 'ENTRY.BIN'
        resource.write_bytes(b'SLOTNAME')

        def check(expected):
            frames, _ = play(fixtures / 'hard.exe', self.res, home, 1, [])
            self.assertEqual([expected], [c for c, _ in frames])
            self.assertEqual(resource.read_bytes(), b'SLOTNAME')
            self.assertFalse((directory / 'entry.bin').exists())

        green, red = 0xff00ff00, 0xffff0000
        check(green)
        # Keep the original case-sensitive lookup for writable home paths.
        (home / 'SLOTNAME.bin').rename(home / 'slotname.bin')
        check(red)
        (home / 'slotname.bin').rename(home / 'SLOTNAME.bin')
        (directory / 'Entry.Bin').write_bytes(b'SLOTNAME')
        check(red)
        (self.res / 'ENTRY.BIN').write_bytes(b'BAD NAME')
        (self.res / 'entry.bin').write_bytes(b'SLOTNAME')
        check(green)

    def test_resource_links(self):
        home = self.root / 'home'
        home.mkdir()
        outside = self.root / 'outside.bin'
        outside.write_bytes(b'SLOTNAME')
        (home / 'SLOTNAME.bin').write_bytes(struct.pack('<I', 1))
        (self.res / 'ENTRY.BIN').symlink_to(outside)
        directory = self.root / 'outside-dir'
        directory.mkdir()
        (directory / 'entry.bin').write_bytes(b'SLOTNAME')
        (self.res / 'SLOTS').symlink_to(directory)
        frames, _ = play(fixtures / 'softfp.exe', self.res, home, 1, [])
        self.assertEqual([0xffff0000], [c for c, _ in frames])
        self.assertEqual(outside.read_bytes(), b'SLOTNAME')
        self.assertEqual((directory / 'entry.bin').read_bytes(), b'SLOTNAME')

    def test_invalid_program(self):
        raw = (fixtures / 'hard.exe').read_bytes()
        exe = self.root / 'bad.exe'
        for n in [0, 20, 52, len(raw) - 5]:
            exe.write_bytes(raw[:n])
            invoke('inspect', exe, ok=False)
        phoff = struct.unpack_from('<I', raw, 28)[0]
        shoff = struct.unpack_from('<I', raw, 32)[0]
        ph = next(i for i in range(phoff, phoff + 32 * struct.unpack_from('<H', raw, 44)[0], 32)
                  if struct.unpack_from('<I', raw, i)[0] == 1)
        rel = next(i for i in range(shoff, len(raw) - 39, 40) if struct.unpack_from('<I', raw, i+4)[0] == 9)
        sym = next(i for i in range(shoff, len(raw) - 39, 40) if struct.unpack_from('<I', raw, i+4)[0] == 11)
        first_symbol = struct.unpack_from('<I', raw, sym + 16)[0] + 16
        buf = bytearray(raw)
        struct.pack_into('<H', buf, first_symbol + 14, 0x7fff)
        exe.write_bytes(buf)
        invoke('inspect', exe, ok=False)
        for offset, value in [(16, 2), (20, 0), (28, 0xfffffff0), (32, 0xffffffff), (36, 0x5000600),
                              (ph + 4, 0xffffffff), (ph + 20, 0x40000000),
                              (rel + 20, 7), (rel + 36, 16),
                              (struct.unpack_from('<I', raw, rel + 16)[0], 0xffffffff)]:
            buf = bytearray(raw)
            struct.pack_into('<I', buf, offset, value)
            exe.write_bytes(buf)
            invoke('inspect', exe, ok=False)
        exe.write_bytes(raw.replace(b'OspMain', b'BadMain'))
        invoke('inspect', exe, ok=False)

    def test_refuse_symlink(self):
        outside = self.root / 'old.bin'
        outside.write_bytes(b'old')
        home = self.root / 'home'
        home.mkdir()
        (home / 'test.bin').symlink_to(outside)
        frames, out = play(fixtures / 'hard.exe', self.res, home, 5, [(2, 1, 321, 219)])
        self.assertIn('exit 2', out)
        self.assertEqual(len(frames), 2)
        self.assertEqual(outside.read_bytes(), b'old')


def check_contacts(out, reference):
    # Hold Down, tap Up with another finger, then move one pixel within Down.
    # The cursor blinks at frame 13, so compare the move within that blink.
    video = frame_log(out)
    require(len(video) == 22, 'Stopped during overlapping touches')
    require(video[3] != video[6] and video[9] == video[3], 'Down and Up did not cancel')
    require(video[17] == video[13], 'Moving within held Down repeated the menu action')
    require(video[21] != video[17], 'Enter did not open a submenu')
    if reference:
        require(video[21][1] == 0xb3677614, 'Expected the episode menu after Enter')


def external(root, captures, reference, quick=False):
    exe = root / 'Bin/BadaDoomApp.exe'
    res = root / 'Res'
    require(sha256(exe.read_bytes()).hexdigest() ==
            '0cda964f6fdb9aaf2e3a28f7f1a95cc48fe6c45eccde6e7dda92ba17e19ccf75', 'Wrong BadaDoom executable')
    wad = (res / 'doom1.wad').read_bytes()
    require(sha256(wad).hexdigest() ==
            '1d7d43be501e67d927e415e0b8f3e29c3bf33075e859721816f652a526cac771', 'Wrong WAD')
    require(invoke('inspect', exe).strip() == 'hard imports 168 relocations 2860', 'Unexpected ARM image')
    enter, down, escape = (740, 42), (200, 420), (55, 42)
    sequence = [(5,4,*escape), (20,4,*enter), (35,4,*enter), (50,4,*enter),
                (115,23,200,175), (142,12,680,200), (190,4,60,40),
                (205,4,*down), (220,4,*down), (235,4,*down),
                (250,4,*enter), (265,4,*enter), (280,4,97,-1), (295,4,*enter)]
    restore = [(5,4,*escape), (20,4,*down), (35,4,*down), (50,4,*enter), (65,4,*enter)]
    quit_game = [(4,2,*escape), *((at,2,*down) for at in range(10, 35, 6)),
                 (40,2,*enter), (46,1,ord('Y'),-1)]
    with tempfile.TemporaryDirectory() as directory:
        home = Path(directory)
        selected = [0, 9, 29, 39, 99, 139, 149, 189, 259, 289, 309, 329]
        video, log = play(exe, res, home, 1 if quick else 330, sequence,
                          captures and captures / 'save', selected)
        require(video and 'keyboard 1' in log, 'Missing original BadaDoom title or keyboard')
        if reference:
            require(video[0][1] == 0xd4fa6cb6, 'Changed title')
        with tempfile.TemporaryDirectory() as alternate:
            # Keep both input packs and the original save directory separate.
            folder = Path(alternate)
            (folder / 'Res').mkdir()
            (folder / 'Res/DOOM1.WAD').write_bytes(wad)
            (folder / 'home').mkdir()
            alternate_video, quit_log = play(exe, folder / 'Res', folder / 'home', 58, quit_game,
                                             captures and captures / 'uppercase', [0, 39, 45])
            require(alternate_video[:1] == video[:1], 'Uppercase resource did not reach the same title')
            require(len(alternate_video) == 46 and 'exit 46' in quit_log, 'Uppercase Y did not confirm quit')
            if reference:
                require(alternate_video[45][1] == 0x911bdc41, 'Changed quit prompt')
            print(f'Matching doom1.wad and DOOM1.WAD titles {video[0][1]:08x}, uppercase Y exit 46')
        if quick:
            return
        require(len(video) == 330, 'Stopped before saving')
        require(len(set(video[109:160])) > 15, 'Expected motion and firing')
        slot = home / '.savegame/doomsav0.dsg'
        data = slot.read_bytes()
        require(len(data) == 25350 and data.startswith(b'A\0'), 'Missing native save')
        loaded, _ = play(exe, res, home, 165, restore, captures and captures / 'load', [0, 59, 129, 159])
        require(len(loaded) == 165 and loaded[0] == video[0] and loaded[-1] != video[0], 'Cold load failed')
        require(data == slot.read_bytes(), 'Slot changed during load')
        if reference:  # Pinned Linux/Mesa test environment only. GPU rounding may differ.
            for i, expected in [(9,0x2927d3a0), (29,0x05ef94bb),
                                (39,0x02621ca6), (99,0xe6b47771), (139,0x42d1dec1),
                                (149,0x3ee2c64a), (309,0x7e85dcef)]:
                require(video[i][1] == expected, f'Changed frame {i}')
            require(loaded[159][1] == 0x646b3ea6, 'Changed loaded view')
        print('Native save', len(data), sha256(data).hexdigest())
        print(f'First frame {video[0][1]:08x}, level {video[99][1]:08x}, '
              f'shot {video[149][1]:08x}, loaded {loaded[159][1]:08x}')
    with tempfile.TemporaryDirectory() as fresh:
        contacts = Path(__file__).with_name('contacts.seq').read_text(encoding='ascii')
        check_contacts(invoke(exe, res, fresh, '22', events=contacts), reference)
        print('Overlapping Down and Up preserved the New Game selection')


if __name__ == '__main__':
    args = argparse.ArgumentParser()
    args.add_argument('fixtures', type=Path)
    args.add_argument('--probe', type=Path, default=PROBE)
    args.add_argument('--badadoom', type=Path)
    args.add_argument('--quick', action='store_true',
                      help='Limit BadaDoom to resource spelling and keyboard confirmation')
    args.add_argument('--captures', type=Path)
    args.add_argument('--reference', action='store_true')
    options = args.parse_args()
    if options.quick and not options.badadoom:
        args.error('--quick requires --badadoom')
    PROBE = options.probe.resolve()
    fixtures = options.fixtures
    if not unittest.main(argv=[__file__], exit=False, verbosity=2).result.wasSuccessful():
        raise SystemExit(1)
    if options.badadoom:
        external(options.badadoom, options.captures, options.reference, options.quick)
