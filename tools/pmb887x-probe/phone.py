#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Short-lived local RFB and QMP fixture. Executes the loader probe, never a guest."""
import json
import os
from pathlib import Path
import signal
import socket
import struct
import subprocess
import sys
import traceback


def command(expected):
    assert json.loads(sys.stdin.readline()) == {'execute': expected}


def receive(sock, length):
    result = sock.recv(length, socket.MSG_WAITALL)
    assert len(result) == length
    return result


def phone():
    args = sys.argv[1:]
    env = os.environ
    assert args[:2] == ['--library-path', str(Path.cwd())]
    assert args[args.index('-display') + 1] == 'vnc=unix:lcd'
    assert args[args.index('-qmp') + 1] == 'stdio'
    assert env['PMB887X_STARTUP'] == 'ONLINE'
    assert 'PMB887X_FLASH0_OTP0' not in env
    board = Path(env['PMB887X_BOARD'])
    assert board.is_file() and Path('keymaps/en-us').is_file()
    flash = Path(args[args.index('-drive') + 1].split('file=')[1].replace(',,', ','))
    assert Path(env['PMB887X_FLASH0_OTP0_FILE']) == Path(str(flash) + '.cfi-otp0')
    assert flash.is_file() and Path(env['PMB887X_FLASH0_OTP0_FILE']).is_file()
    if 'ABYSSME_PMB_ROM_DIR' in env:
        assert flash.parent.name == 'portable' and 'PMB887X_WAIT_FOR_SERIAL' not in env
        assert 'PMB887X_FLASH0_OTP1' not in env
        assert Path(args[2]).name == 'libpmb_portable_run.so'
        profile = {'siemens-cx70': ('8875', '5', '0602'), 'siemens-el71': ('8876', '16', '0801')}
        subprocess.run([args[2], *profile[board.stem]], check=True, timeout=2)
    else:
        assert flash.parent.name != 'portable' and env['PMB887X_FLASH0_OTP1'] == 'fixture'
    command('qmp_capabilities')
    with socket.socket(socket.AF_UNIX) as server:
        server.bind('lcd')
        server.listen(1)
        client, _ = server.accept()
        with client:
            version = b'RFB 003.008\n'
            client.sendall(version)
            assert receive(client, 12) == version
            client.sendall(b'\x01\x01')
            assert receive(client, 1) == b'\x01'
            client.sendall(bytes(4))
            assert receive(client, 1) == b'\x01'
            client.sendall(struct.pack('>HH', 16, 1) + bytes(20))
            assert receive(client, 46)[-10:] == struct.pack('>BBIHH', 3, 0, 0, 16, 1)
            # Send a size change and audio negotiation before delivering any pixels.
            rect = lambda encoding: struct.pack('>HHHHi', 0, 0, 2, 1, encoding)
            client.sendall(b'\0\0\0\2' + rect(-223) + rect(-259))
            assert receive(client, 24) == (bytes([255, 1, 0, 2, 3, 1]) + struct.pack('>I', 44100) +
                                            bytes([255, 1, 0, 0]) + struct.pack('>BBIHH', 3, 0, 0, 2, 1))
            client.sendall(bytes([255, 1, 0, 2]) + struct.pack('>I', 4) + bytes([2, 0, 3, 0]))
            client.sendall(b'\0\0\0\1' + rect(0) + struct.pack('<HH', 0xf800, 0x07e0))
            receive(client, 10)
            command('stop')
            command('cont')
            pressed = set()
            for _ in range(4):
                kind, down, pad, sym = struct.unpack('>BBHI', receive(client, 8))
                assert kind == 4 and pad == 0 and sym in (0xff51, 0xff8d)
                if down:
                    pressed.add(sym)
                else:
                    pressed.remove(sym)
            assert not pressed
            client.sendall(b'\0\0\0\1' + rect(0) + struct.pack('<HH', 0x001f, 0xffff))
            receive(client, 10)
            command('quit')


if __name__ == '__main__':
    signal.alarm(8)
    log = Path(__file__).with_name('result')
    try:
        phone()
        log.write_text('OK')
    except Exception:
        log.write_text(traceback.format_exc())
        raise
