#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Local-only OpenQuest exercise for ScummVM 0.11.1 on Zodiac. No downloads."""
import argparse
import gzip
import hashlib
from pathlib import Path
import struct
import subprocess
import sys
import tarfile
import tempfile
import time
from zipfile import ZipFile, ZipInfo
import zlib

sys.dont_write_bytecode = True
from check import BUNDLE, DETAILED, database, prepare, receive, error

DEMO = '7085417706af4463a10b07238e80d56a64b90d1300a4ecd68bd35554261695c3'
BASE = 'PALM/Programs/ScummVM'
CONFIG = (f'[scummvm]\ngui_theme=classic\noutput_rate=11025\nsavepath=/{BASE}/Saved\n'
          f'\n[openquest]\ngameid=tentacle\ndescription=OpenQuest\nplatform=pc\npath=/{BASE}/OpenQuest/\n')
SLOT = 'Saved/openquest.s01'


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def application(module):
    # Only the native program and its small status bitmaps. No 68k launch
    # code, frontend, SDK, device images, proprietary games or system data.
    assert hashlib.sha256(module).hexdigest() == DETAILED['scumm'][0]
    count = struct.unpack_from('>H', module, 76)[0]
    entries = [struct.unpack_from('>4sHI', module, 78 + i * 10) for i in range(count)]
    parts = []
    for i, (kind, num, start) in enumerate(entries):
        stop = entries[i + 1][2] if i + 1 < count else len(module)
        if kind == b'Tbmp' or (kind == b'ARMZ' and num == 1):
            parts.append((kind, num, module[start:stop]))
    assert sum(t == b'ARMZ' for t, _, _ in parts) == 1
    return parts


def build(lab, engine, demo, exe):
    assert digest(engine) == BUNDLE, 'Wrong ScummVM Zodiac ZIP'
    assert digest(demo) == DEMO, 'Wrong OpenQuest ScummC tar.gz'
    lab.mkdir()
    with ZipFile(engine) as archive:
        parts = application(archive.read('Mods/scumm.engine'))
    parts.append((b'Zarg', 1, b'openquest\0'))
    app = database(parts, title=b'OpenQuest', creator=b'ScVM')
    with tarfile.open(demo, 'r:gz') as source, ZipFile(lab / 'game.zip', 'x') as bundle:
        # Stable timestamps and stored entries keep the library identity fixed.
        bundle.writestr(ZipInfo('OpenQuest.prc'), app)
        bundle.writestr(ZipInfo(BASE + '/scummvm.ini'), CONFIG)
        for name in ('tentacle.000', 'tentacle.001', 'monster.sou'):
            data = source.extractfile('openquest-scummc-0.1.0/bin/' + name).read()
            bundle.writestr(ZipInfo(BASE + '/OpenQuest/' + name), data)
        bundle.writestr(ZipInfo(BASE + '/Saved/README.txt'), 'ScummVM game saves.\n')
    prepare(lab, exe, 'OpenQuest')
    command = (lab / 'command.txt').read_text().splitlines()
    assert Path(command[-1]).read_bytes() == app
    assert (lab / 'data/portable/card' / BASE / 'scummvm.ini').read_text() == CONFIG
    bad = lab / 'bad-target.prc'
    for target in (b'--version\0', b'../file\0', b'unterminated'):
        parts[-1] = (b'Zarg', 1, target)
        bad.write_bytes(database(parts, creator=b'ScVM'))
        result = subprocess.run([exe, bad], cwd=lab, stdin=subprocess.DEVNULL,
                                capture_output=True, timeout=3)
        error(result, b'Invalid ScummVM target')
    print('PASS target validation and native resource identity, local ZIP', digest(lab / 'game.zip'))


def pixels(frame, x, y, w, h):
    rgba = bytearray().join(frame[(480 * j + x) * 4:(480 * j + x + w) * 4] for j in range(y, y + h))
    rgba[0::4], rgba[2::4] = rgba[2::4], rgba[0::4]
    return rgba


def capture(path, frame):
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data))
    data = pixels(frame, 0, 0, 480, 320)
    raw = b''.join(b'\0' + data[i:i+1920] for i in range(0, len(data), 1920))
    header = struct.pack('>IIBBBBB', 480, 320, 8, 6, 0, 0, 0)
    path.write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header) +
                     chunk(b'IDAT', zlib.compress(raw, 1)) + chunk(b'IEND', b''))


# CRCs of small, visually reviewed static regions, excluding the pointer and
# roaming characters. The pixel format is native RGB565 converted to RGBA.
REGIONS = {
    'title': (103, 65, 100, 37, 0xc2bcd97b),
    'skyline': (103, 65, 100, 37, 0xcb1ec940),
    'windows': (235, 93, 82, 40, 0xd431bbf8),
    'office': (160, 220, 39, 20, 0x94186e0f),
    'open': (206, 206, 66, 11, 0x9281acc3),
    'cabinet': (206, 206, 66, 11, 0x1d0da180),
    'drawer': (212, 145, 15, 5, 0x37f1e123),
    'pickup': (206, 206, 66, 11, 0x2a95bfb4),
    'pick-cabinet': (206, 206, 66, 11, 0x3d933c78),
    # Both inventory rows, including the scanner the player starts with.
    'scanner-only': (296, 222, 88, 34, 0xf0e12564),
    'sidearm': (296, 222, 88, 34, 0x0ad02a67),
    'with-card': (296, 222, 88, 34, 0xc2725a09),
    'use-card': (166, 206, 148, 11, 0x683c8bdd),
    'scanner-reply': (100, 77, 280, 29, 0x694a264b),
}

# The classic dialogs are translucent. Check the complete green lettering
# of Resume, Save game and the enabled Save button over any scene.
LABELS = {
    'menu': (215, 92, 53, 14, 0xffb2d2cc),
    'slots': (205, 69, 65, 13, 0xb37535dd),
    'selected': (323, 231, 43, 12, 0x3ed0cc64),
}


def matches(frame, name):
    x, y, w, h, checksum = (LABELS if name in LABELS else REGIONS)[name]
    data = pixels(frame, x, y, w, h)
    if name in LABELS:
        data = bytes(data[i:i+4] == b'\x20\xa1\x20\xff' for i in range(0, len(data), 4))
    return zlib.crc32(data) == checksum


class Game:
    def __init__(self, command, root, evidence, wall_seconds=15):
        self.evidence = evidence
        self.frames = self.audio = self.audible = 0
        self.frame = None
        self.deadline = time.monotonic() + wall_seconds
        with (evidence / 'stderr.log').open('wb') as log:
            self.child = subprocess.Popen(command, cwd=root, bufsize=0, stdin=subprocess.PIPE,
                                          stdout=subprocess.PIPE, stderr=log)

    def packet(self):
        remaining = self.deadline - time.monotonic()
        if remaining <= 0:
            raise TimeoutError('Zodiac play budget exceeded')
        kind, body = receive(self.child, remaining)
        if kind == b'F':
            assert len(body) == 480 * 320 * 4
            self.frames += 1
            self.frame = body
        elif kind == b'A':
            assert len(body) == 441 * 4
            self.audio += 1
            self.audible += bool(body.count(b'\0') < len(body))
        elif kind in (b'E', b'X'):
            raise AssertionError((kind, body[:200]))
        return kind, body

    def wait(self, kind):
        while True:
            found, body = self.packet()
            if found == kind:
                return body

    def blocks(self, count):
        # The engine polls both button transitions and the held mouse state.
        # A down/up pair in one host read can leave no down state at a tick.
        for _ in range(count):
            self.wait(b'A')

    def send(self, key, a=0, b=0):
        self.child.stdin.write(struct.pack('<IIi', ord(key), a & 0xffffffff, b))

    def expect(self, name):
        while True:
            if self.frame is not None and matches(self.frame, name):
                capture(self.evidence / (name + '.png'), self.frame)
                print('PASS', name, 'frame', self.frames, flush=True)
                return
            self.wait(b'F')

    def tap(self, x, y, hold=10):
        self.send('T', x, y)
        self.blocks(hold)
        self.send('T', -1, 0)

    def press(self, mask):
        self.send('K', mask, 1)
        self.blocks(6)
        self.send('K', mask, 0)

    def close(self):
        p = self.child
        p.stdin.close()
        try:
            p.wait(timeout=2)
        except subprocess.TimeoutExpired:
            p.kill()
            p.wait()
            raise
        finally:
            p.stdout.close()
            if self.frame is not None:
                capture(self.evidence / 'last.png', self.frame)
        print('Frames', self.frames, 'PCM blocks', self.audio, 'nonzero', self.audible)
        if sys.exc_info()[0] is None:
            assert p.returncode == 0 and self.audio and self.frames


def verify_slot(slot, number=1):
    raw = gzip.decompress(slot.read_bytes())
    assert len(raw) > 50000 and raw[:4] == b'SCVM' and raw[8:12] == struct.pack('<I', 73)
    assert raw.startswith(f'Save {number}\0'.encode(), 12)
    print('PASS slot', number, 'SCVM v73, bytes on card', slot.stat().st_size, 'expanded', len(raw))


def choose_save(game, number):
    game.press(0x8000)  # Fn opens the guest menu
    game.expect('menu')
    hold = 10 if number == 1 else 6
    game.tap(240, 139, hold)
    game.expect('slots')
    game.tap(151, {1: 95, 2: 108, 3: 122}[number], hold)
    game.expect('selected')


def save_progress(game, path, number):
    choose_save(game, number)
    game.blocks(2)
    game.tap(343, 236, 6)
    while not path.exists():
        game.packet()
    verify_slot(path, number)


def play(lab, exe, action, wall_seconds):
    root = lab / 'data/portable'
    folder = root / 'card' / BASE
    config = folder / 'scummvm.ini'
    slot = folder / SLOT
    marker = lab / 'command.txt'
    command = marker.read_text().splitlines()
    assert command[:4] == [str(exe), '--headless', '--ram', str(root / 'ram')] and len(command) == 5
    assert Path(command[4]).resolve().parent == lab / 'cache'
    with ZipFile(lab / 'game.zip') as bundle:
        assert Path(command[4]).read_bytes() == bundle.read('OpenQuest.prc')
    start = {'load': 1, 'cabinet': 1, 'save-drawer': 1, 'collect': 2, 'scanner': 3}.get(action, 0)
    target = {'save': 1, 'save-drawer': 2, 'collect': 3}.get(action)
    slots = {i: slot.with_suffix(f'.s{i:02d}') for i in (1, 2, 3)}
    before = {}
    required = 1 if action == 'interrupt' else start
    for number in range(1, required + 1):
        path = slots[number]
        verify_slot(path, number)
        before[path] = path.read_bytes()
    if target:
        # The portable card resolves names case-insensitively, even on Linux.
        wanted = slots[target].name.casefold()
        assert all(p.name.casefold() != wanted for p in slot.parent.iterdir()), (
            f'Use a fresh probe directory for slot {target}')
    extra = f'save_slot={start}\n' if start else ''
    if action in ('save', 'interrupt'):
        extra = 'boot_param=1\n'
    # Only the isolated test card is configured. The install ZIP starts at
    # the title screen. Parameter 1 is OpenQuest's own OfficeRoom entry.
    config.write_text(CONFIG + extra)
    evidence = Path(tempfile.mkdtemp(prefix=action + '-', dir=lab))
    print('Evidence', evidence, flush=True)
    game = Game(command, root, evidence, wall_seconds)
    try:
        assert game.wait(b'R') == struct.pack('<II', 480, 320)
        if action in ('title', 'intro'):
            game.expect('title')
            game.blocks(24)
            game.tap(315, 144)
            game.expect('skyline')
            if action == 'intro':
                # Home is Escape in the Palm backend. Skip each cutscene
                # separately, waiting for the office animation in between.
                game.blocks(15)
                game.press(0x800000)
                game.expect('windows')
                game.wait(b'F')
                game.blocks(20)
                game.press(0x800000)
                game.expect('office')
        else:
            game.expect('office')
        if action in ('cabinet', 'save-drawer'):
            # Continue from the guest save. Check the command, the actual
            # drawer below the pointer and the sound of opening it.
            hold = 6 if action == 'save-drawer' else 10
            game.blocks(11 if action == 'save-drawer' else 24)
            game.tap(268, 225, hold)
            game.expect('open')
            nonzero_before = game.audible
            game.tap(220, 138, hold)
            game.expect('cabinet')
            game.expect('drawer')
            if action == 'save-drawer':
                game.blocks(6)
                save_progress(game, slots[target], target)
            else:
                for _ in range(60):
                    if game.audible > nonzero_before:
                        break
                    game.wait(b'A')
            assert game.audible > nonzero_before, 'No nonzero PCM after opening the cabinet'
        elif action == 'collect':
            # Slot 2 must supply an already open drawer. Each object appears
            # separately during the cabinetDrawer script in officeroom.scc.
            game.expect('drawer')
            game.blocks(8)
            game.expect('scanner-only')
            game.tap(182, 225, 6)
            game.expect('pickup')
            game.tap(220, 138, 6)
            game.expect('pick-cabinet')
            game.expect('sidearm')
            game.expect('with-card')
            game.blocks(12)
            save_progress(game, slots[target], target)
        elif action == 'scanner':
            # Use both objects after a cold load. The card's Use handler
            # in inventoryitems.scc rejects this specific scanner model.
            game.expect('with-card')
            game.blocks(10)
            game.tap(315, 247, 6)
            game.blocks(6)
            game.expect('use-card')
            game.tap(315, 230, 6)
            game.blocks(18)
            game.expect('scanner-reply')
        elif action in ('save', 'interrupt'):
            game.blocks(20)
            choose_save(game, 1)
            # Watch for the temporary slot even while the pen is down.
            game.send('T', 343, 236)
            release = game.audio + 10
            while not list((root / 'ram').glob('.scummvm-*.tmp')):
                if game.packet()[0] == b'A' and game.audio == release:
                    game.send('T', -1, 0)
            game.send('P', 1)
            assert not game.wait(b'P')
            game.send('S')
            assert b'ScummVM is saving' in game.wait(b's')
            if action == 'save':
                assert not slot.exists()
                game.send('P', 0)
                while not slot.exists():
                    game.packet()
                verify_slot(slot)
            else:
                assert slot.read_bytes() == before[slot]
        if action != 'interrupt':
            game.send('P', 1)
            assert not game.wait(b'P')
            game.send('S')
            assert not game.wait(b's')
    finally:
        game.close()
    for path, data in before.items():
        assert path.read_bytes() == data, f'Changed earlier slot {path.name}'
    assert not list((root / 'ram').glob('.scummvm-*.tmp'))
    print('PASS OpenQuest', action)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', type=Path)
    parser.add_argument('lab', type=Path, help='New ignored directory, reused for each subsequent case')
    parser.add_argument('action', choices=['prepare', 'title', 'intro', 'save', 'interrupt', 'load',
                                           'cabinet', 'save-drawer', 'collect', 'scanner'])
    parser.add_argument('--scummvm', type=Path)
    parser.add_argument('--demo', type=Path)
    parser.add_argument('--wall-seconds', type=int, default=15,
                        help='Wall time per play phase, including time suspended by the host')
    args = parser.parse_args()
    if not __debug__:
        parser.error('Run checks with Python assertions enabled')
    exe = args.stage.resolve() / 'host/libzodiac_portable.so'
    lab = args.lab.resolve()
    if args.action == 'prepare':
        if not args.scummvm or not args.demo:
            parser.error('prepare requires --scummvm and --demo')
        build(lab, args.scummvm, args.demo, exe)
    else:
        play(lab, exe, args.action, args.wall_seconds)


if __name__ == '__main__':
    main()
