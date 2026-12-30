#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Small host probes for the standalone Zodiac executable. No network access."""
import argparse
import gzip
import hashlib
import os
from pathlib import Path
import select
import struct
import subprocess
import tempfile
import time
from zipfile import ZipFile, ZIP_DEFLATED

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUNDLE = '87225663ba3c4dc715c338f3e40ac0dbd451e991b99b661fe52df6c02d74ce78'
DETAILED = {
    'agi': ('02fa438ef23ea5b84939c4fb74a53891471d07a60702a46e276916a07c4d8339', b'Sierra AGI game'),
    'scumm': ('9ed9dad7fcafbc19a8c77321018eb38e74b04fec9013f3c17a38d2c5f2e2c51d', b'Maniac Mansion'),
}
GAME_ROWS = {
    'agi': 1, 'agos': 10, 'cine': 1, 'cruise': 1, 'drascula': 1, 'gob': 1, 'igor': 1,
    'lure': 1, 'parallaction': 1, 'queen': 1, 'saga': 1, 'scumm': 66, 'sky': 1,
    'sword1': 4, 'sword2': 3, 'touche': 1,
}


def database(resources, kind=b'appl', title=b'Probe', creator=b'AYZD'):
    result = bytearray(78)
    assert len(title) <= 31 and len(creator) == 4
    result[:len(title)] = title
    result[33] = 1
    result[60:68] = kind + creator
    result[76:] = struct.pack('>H', len(resources))
    offset = 80 + 10 * len(resources)
    for tag, number, data in resources:
        result.extend(struct.pack('>4sHI', tag, number, offset))
        offset += len(data)
    return bytes(result) + bytes(2) + b''.join(data for _, _, data in resources)


def assemble(work, source, name, *options):
    subprocess.run(['arm-none-eabi-as', '-march=armv4t', *options, HERE / source, '-o', name + '.o'],
                   check=True, cwd=work)
    subprocess.run(['arm-none-eabi-objcopy', '-O', 'binary', '--only-section=.text',
                    name + '.o', name + '.arm'], cwd=work, check=True)
    return (work / (name + '.arm')).read_bytes()


def generate(work):
    code = assemble(work, 'diagnostic.s', 'probe')
    test = (b'TEST', 7, b'\x00\xf8')
    (work / 'plain.prc').write_bytes(database([(b'ARMC', 1, code), test]))
    compressed = database([(b'ARMZ', 1, gzip.compress(code, mtime=0)), test])
    with ZipFile(work / 'game.zip', 'w', ZIP_DEFLATED) as archive:
        archive.writestr('data/Probe.prc', compressed)
        archive.writestr('data/Palm.prc', database([(b'code', 1, bytes(16))]))
        archive.writestr('data/Probe.pdb', database([(b'TEST', 8, b'\xe0\x07')], b'data'))
        archive.writestr('data/PALM/Programs/Probe/record', bytes([3]))
        archive.writestr('data/pixel.bin', b'\xff\xff')
        archive.writestr('data/setup.ini', '[PalmFile1]\nTarget=CARD\nSource=pixel.bin\n'
                         'Folder=\\PALM\\Programs\\Probe\n[PalmFile2]\nTarget=CARD\n'
                         'Source=escaped.bin\nFolder=../\n')
        archive.writestr('data/escaped.bin', b'x')


def prepare(work, executable, *options):
    host = ROOT / 'engines/zodiac/host/io/github/eriark/abyssme/palm'
    media = ROOT / 'app/src/main/java/ru/playsoftware/j2meloader/catalog/ZodiacMedia.java'
    classes = work / 'classes'
    classes.mkdir()
    env = dict(os.environ, JAVA_TOOL_OPTIONS='-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData '
               '-XX:TieredStopAtLevel=1 -Djava.io.tmpdir=' + str(work))
    subprocess.run(['javac', '-encoding', 'UTF-8', '-d', classes, media, host / 'ZodiacLaunch.java',
                    host / 'ZodiacCard.java', HERE / 'ZodiacImportCheck.java'], check=True, env=env)
    subprocess.run(['java', '-cp', classes, 'io.github.eriark.abyssme.palm.ZodiacImportCheck',
                    work, executable.parent, *options], check=True, env=env)


def receive(child, timeout=3):
    deadline = time.monotonic() + timeout

    def exact(size):
        data = bytearray()
        while len(data) < size:
            if not select.select([child.stdout], [], [], max(0, deadline - time.monotonic()))[0]:
                raise TimeoutError('Timed out waiting for the Zodiac pipe')
            part = os.read(child.stdout.fileno(), size - len(data))
            if not part:
                raise EOFError('Short Zodiac packet')
            data.extend(part)
        return bytes(data)
    kind, size = struct.unpack('<cI', exact(5))
    assert size <= 480 * 320 * 4
    return kind, exact(size)


def check_game(work, command, resume):
    directory = work / 'data/portable'
    if not resume:
        (work / 'other').mkdir()
        (directory / 'card/link').symlink_to(work / 'other', target_is_directory=True)
    with (work / ('cold.log' if resume else 'launch.log')).open('wb') as log:
        child = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log,
                                 cwd=directory, bufsize=0)
        audio = 0

        def send(*items):
            child.stdin.write(b''.join(struct.pack('<Iii', ord(code), a, b) for code, a, b in items))

        def expect(want):
            nonlocal audio
            for _ in range(100):
                kind, body = receive(child)
                if kind == b'A':
                    assert body == struct.pack('<hh', 8192, -16384) * 441
                    audio += 1
                    if want != b'A':
                        continue
                assert kind == want, (kind, body[:128])
                return body
            raise TimeoutError(want)

        try:
            assert expect(b'R') == struct.pack('<II', 480, 320)
            first = expect(b'F')
            black, red, green, blue, white = 0xff000000, 0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff
            expected = bytearray(struct.pack('<I', black) * (480 * 320))
            struct.pack_into('<5I', expected, 0, red, green, blue if resume else black, white, blue)
            if resume:
                struct.pack_into('<I', expected, 24, red)
            for y in range(312, 320):
                struct.pack_into('<16I', expected, (y * 480 + 464) * 4, *([green] * 16))
            assert first == expected
            expect(b'A')
            if not resume:
                hold = [('K', 0x40000, 1), ('K', 0x10000000, 1),
                        ('J', -8192, 4096), ('T', 77, 113)]
                send(*hold)
                struct.pack_into('<I', expected, 20, white)
                assert expect(b'F') == expected
                send(('T', -1, 0), ('J', 0, 0), ('K', 0x10000000, 0), ('K', 0x40000, 0))
                assert expect(b'F') == first
                send(*hold)
                assert expect(b'F') == expected
                send(('P', 1, 0))
                assert not expect(b'P')
                assert not select.select([child.stdout], [], [], 0.035)[0]
                send(('S', 0, 0))
                assert not expect(b's')
                send(('P', 0, 0))
                assert expect(b'F') == first
            send(('K', 0x20000000, 1))
            assert not expect(b'X')
            assert child.wait(timeout=2) == 0 and audio
            assert not (directory / 'outside.bin').exists()
            assert not (work / 'other/outside.bin').exists()
            assert (directory / 'card/PALM/Programs/Probe/record').read_bytes() == bytes([5])
            assert (directory / 'ram/41595a44-0007-1.pref').read_bytes() == struct.pack('<HH', 3, 31)
            assert (work / 'data/card/score').read_bytes() == bytes([7])
        finally:
            if child.poll() is None:
                child.kill()
            child.wait()
            child.stdin.close()
            child.stdout.close()
    print('PASS', 'ARMC cold preferences' if resume else 'ARMZ controls, release, pause, save, resume',
          '480x320 full-frame comparison, PCM callbacks')


def negatives(work, executable):
    code = (work / 'probe.arm').read_bytes()
    zipped = gzip.compress(code, mtime=0)
    corrupt = bytearray((work / 'plain.prc').read_bytes())
    corrupt[84:88] = b'\xff' * 4
    cases = [(b'short', b'size'), (corrupt, b'offset'),
             (database([(b'ARMZ', 1, zipped[:-2])]), b'ARMZ'),
             (database([(b'ARMZ', 1, zipped + b'junk')]), b'ARMZ'),
             (database([(b'ARMC', 1, bytes(72))]), b'version'),
             (database([(b'ARMC', 1, code), (b'ARMZ', 1, zipped)]), b'Ambiguous'),
             (database([(b'ARMC', 1, code)], b'ScMD', creator=b'ScVM'), b'ScummVM 0.11.1'),
             (database([(b'ARMX', 1, code)]), b'Missing'),
             (database([(b'ARMC', 2, code)]), b'Missing')]
    # Generated TNA entry points. Fail closed for unsupported code paths.
    for instructions, message in [
            ([0xe591f850], b'security services'),  # indirect call to unsupported slot 532
            ([0xe3a0f202], b'Direct Zodiac ROM access'),  # unmapped ROM
            ([0xe3a00000, 0xe5800000], b'Invalid Zodiac address'),  # write to null
            ([0xe3500000, 0x012fff1e, 0xe12fff12], b'68k callbacks'),
            ([0xef000001], b'supervisor call'),
            ([0xe3a00001, 0xe12fff1e], b'initialization failed'),
            ([0xe3500000, 0x012fff1e, 0xe3a00001, 0xe12fff1e], b'application returned')]:
        guest = bytearray(code[:72])
        struct.pack_into('<I', guest, 0, 0xea000010)
        guest.extend(struct.pack('<%dI' % len(instructions), *instructions))
        cases.append((database([(b'ARMC', 1, guest)]), message))
    for data, reason in cases:
        (work / 'invalid.prc').write_bytes(data)
        result = subprocess.run([executable, 'invalid.prc'], cwd=work, stdin=subprocess.DEVNULL, capture_output=True, timeout=3)
        error(result, reason)
    print('PASS', len(cases), 'invalid or unsupported databases')


def error(result, reason):
    packet = result.stdout
    assert result.returncode == 1 and packet[:1] == b'E' and reason in packet[5:], packet[:120]
    assert int.from_bytes(packet[1:5], 'little') == len(packet) - 5 <= 255


def power(work, executable):
    for name, options in [('read-power', ()), ('set-power', ('--defsym', 'SET_POWER=1'))]:
        code = assemble(work, 'power.s', name, *options)
        app = work / (name + '.prc')
        app.write_bytes(database([(b'ARMC', 1, code)]))
        result = subprocess.run([executable, app], cwd=work, stdin=subprocess.DEVNULL,
                                capture_output=True, timeout=3)
        if options:
            error(result, b'Unsupported Zodiac battery request')
        else:
            assert result.returncode == 0 and result.stdout == b'X' + bytes(4), result.stderr
    print('PASS battery read, output widths and rejected write')


def pcm(work, executable):
    errors = []
    cases = [(48000, False, None), (48000, True, None), (22050, False, None),
             (48000, True, 0), (48000, True, 1)]
    for rate, extended, gap_status in cases:
        name = f'pcm-{rate}' + ('-extended' if extended else '')
        options = ['--defsym', f'RATE={rate}']
        if extended:
            options.extend(['--defsym', 'EXTENDED=1'])
        if gap_status is not None:
            name += f'-gap-{gap_status}'
            options.extend(['--defsym', f'GAP_STATUS={gap_status}'])
        code = assemble(work, 'pcm.s', name, *options)
        app = work / (name + '.prc')
        app.write_bytes(database([(b'ARMC', 1, code)]))
        result = subprocess.run([executable, app], cwd=work, stdin=subprocess.DEVNULL,
                                capture_output=True, timeout=30)
        assert result.returncode == 0, result.stderr
        # The guest delay pumps two 10 ms stereo packets before closing the stream.
        data = result.stdout
        consumed = 0
        for block in range(2):
            assert data[:5] == struct.pack('<cI', b'A', 441 * 4), data[:64]
            # An empty or failed second refill leaves the first packet silent
            # after 23 output frames. Resume at the same position next time.
            active = 23 if gap_status is not None and block == 0 else 441
            for i, pair in enumerate(struct.iter_unpack('<hh', data[5:5 + 441 * 4])):
                sample = 1 + (consumed + i) * rate // 44100 if i < active else 0
                if pair != (sample, -sample):
                    errors.append((name, block * 441 + i, pair, (sample, -sample)))
                    break
            consumed += active
            data = data[5 + 441 * 4:]
        assert data == b'X' + bytes(4), data[:64]
    assert not errors, errors
    print('PASS 48 kHz fixed, short, empty and failed refills, 22.05 kHz, 882 stereo pairs each')


def bad_saves(work, command):
    ram = work / 'data/portable/ram'
    pref = ram / '41595a44-0007-1.pref'
    previous = pref.read_bytes()
    root = work / 'unreadable'
    root.mkdir()
    (root / pref.name).write_bytes(b'x')
    broken = list(command)
    broken[broken.index('--ram') + 1] = root
    for args, reason in [(broken, b'Invalid Zodiac preferences'),
                         (command + ['--rom'], b'Unexpected Zodiac argument')]:
        result = subprocess.run(args, cwd=ram.parent, stdin=subprocess.DEVNULL, capture_output=True, timeout=3)
        error(result, reason)
    assert pref.read_bytes() == previous and (root / pref.name).read_bytes() == b'x'
    print('PASS corrupt preference and rejected firmware argument, good preference intact')


def scummvm(work, executable, path, timeout=4):
    assert hashlib.sha256(path.read_bytes()).hexdigest() == BUNDLE, 'Wrong ScummVM archive'
    with ZipFile(path) as archive:
        modules = {Path(n).stem for n in archive.namelist() if n.endswith('.engine')}
        assert modules == set(GAME_ROWS) | {'kyra'}
        for name, reason in [('Mods/kyra.engine', b'version 1'), ('ScummVM-Frontend.prc', b'Missing')]:
            path = work / Path(name).name
            path.write_bytes(archive.read(name))
            result = subprocess.run([executable, path], cwd=work, timeout=timeout, stdin=subprocess.DEVNULL,
                                    capture_output=True)
            assert result.returncode == 1 and result.stdout[:1] == b'E' and reason in result.stdout
        print('PASS rejected segmented Kyra and 68k frontend')
        for module, count in GAME_ROWS.items():
            data = archive.read('Mods/' + module + '.engine')
            directory = work / module
            card = directory / 'card/PALM/Programs/ScummVM'
            (card / 'Themes').mkdir(parents=True)
            (directory / 'module.engine').write_bytes(data)
            options = ['--list-games']
            if module in DETAILED:
                digest, title = DETAILED[module]
                assert hashlib.sha256(data).hexdigest() == digest
                options.extend(['--version', '--list-targets'])
            for arg in options:
                if arg == '--list-targets':
                    (card / 'scummvm.ini').write_bytes(b'[probe]\ngameid=' + module.encode() +
                        b'\ndescription=Zodiac config probe\npath=/PALM/Programs/ScummVM/none\n')
                result = subprocess.run([executable, '--trace', '--scummvm-arg', arg, 'module.engine'],
                                        cwd=directory, timeout=timeout, stdin=subprocess.DEVNULL, capture_output=True)
                assert result.returncode == 0 and result.stdout == b'X' + bytes(4), result.stderr[-512:]
                assert b'TNA init 0' in result.stderr and b'PilotMain returned 0' in result.stderr
                output = (card / 'scumm.log').read_bytes()
                (directory / (arg[2:] + '.txt')).write_bytes(output)
                lines = output.splitlines()
                assert lines[-1] == b'Exit code 0'
                if arg == '--list-games':
                    assert lines[2].startswith(b'Game ID') and len(lines[4:-1]) == count, module
                    if module in DETAILED:
                        assert title in output
                elif arg == '--version':
                    assert b'ScummVM 0.11.1' in output
                else:
                    assert lines[-2].split() == [b'probe', b'Zodiac', b'config', b'probe']
            if module not in DETAILED:
                continue
            print('PASS', module, 'version and configured target')
        print('PASS', len(GAME_ROWS), 'ScummVM 0.11.1 Zodiac modules listed the expected numbers of games')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', type=Path)
    parser.add_argument('--scummvm', type=Path, help='Optional upstream 0.11.1 Zodiac ZIP')
    parser.add_argument('--module-seconds', type=int, default=4,
                        help='Wall time per ScummVM command, including host suspension')
    args = parser.parse_args()
    if not __debug__:
        parser.error('Run checks with Python assertions enabled')
    stage = args.stage.resolve()
    executable = stage / 'host/libzodiac_portable.so'
    work = Path(tempfile.mkdtemp(prefix='probe-', dir=stage))
    print('Evidence', work, flush=True)
    generate(work)
    prepare(work, executable)
    command = (work / 'command.txt').read_text().splitlines()
    assert Path(command[0]) == executable
    check_game(work, command, False)
    check_game(work, command[:-1] + [work / 'plain.prc'], True)
    negatives(work, executable)
    bad_saves(work, command)
    power(work, executable)
    pcm(work, executable)
    if args.scummvm:
        scummvm(work, executable, args.scummvm, args.module_seconds)


if __name__ == '__main__':
    main()
