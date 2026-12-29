#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Load pre-V.Smile host snapshots with the candidate using generated media."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

import fixtures
import test_gamecom as gamecom
from test_gamecom_restore import cpu_state
from test import CARTRIDGES, SHARP, Core, write_command


def examples(folder):
    fixtures.write(folder)
    for model in CARTRIDGES:
        yield model, folder / (model + '.bios'), folder / (model + '.cart')
    image = folder / 'display'
    for model, (width, _) in SHARP.items():
        image.write_bytes(fixtures.sharp(model, width))
        yield model, '', image
    for size, wiring in [(1024, '3000000,0,1,2730'), (2048, '500000,1,1,2730')]:
        image.write_bytes(bytes(size))
        yield 'microvsn', wiring, image
    image.write_bytes(bytes.fromhex('50 0b 0c e0 02').ljust(4736, b'\0') +
                      b"<svg width='252' height='360'><rect width='1' height='1'>"
                      b"<title>0.39</title></rect></svg>")
    yield 'brke23p2', '', image


def compare(previous, candidate, folder):
    old, new = Core(previous), Core(candidate)
    path = folder / 'machine.portable'
    for model, boot, cart in examples(folder):
        write_command(path, model, boot, cart)
        assert old.open(path)
        old.play(model, 0, 3)
        state = old.save()
        expected = old.play(model, 3, 7)
        old.close()
        assert new.open(path) and new.load(state) and new.save() == state, model
        assert new.play(model, 3, 7) == expected, model
        new.close()
        print('PASS', model, len(state), 'bytes', expected[0][:16])

    old, new = gamecom.Host(previous), gamecom.Host(candidate)
    path = gamecom.command(folder, *gamecom.files(folder))
    assert old.start(path, folder)
    old.run()
    state = old.save()
    old.close()
    # Game.com reconstructs its audio pipeline on load. Compare the two
    # restored sessions, including their PCM on the third frame.
    assert old.start(path, folder) and old.load(state) and old.save() == state
    old.run(1 << 8)
    expected = bytes(old.frame), bytes(old.pcm), old.save()
    old.close()
    battery = folder / 'gamecom.sram'
    saved = battery.read_bytes()
    assert new.start(path, folder) and new.load(state) and new.save() == state
    new.run(1 << 8)
    assert (bytes(new.frame), bytes(new.pcm), cpu_state(new.save())) == expected
    new.close()
    assert battery.read_bytes() == saved and len(saved) == 8192
    print('PASS gamecom', len(state), 'bytes and 8 KiB SRAM')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('previous', type=Path)
    parser.add_argument('candidate', type=Path)
    args = parser.parse_args()
    if not __debug__ or args.previous.samefile(args.candidate):
        parser.error('Use two separate host libraries and enable assertions')
    with TemporaryDirectory() as temp:
        compare(args.previous.resolve(), args.candidate.resolve(), Path(temp).resolve())
