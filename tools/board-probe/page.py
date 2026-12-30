#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Open a loopback-only board check using reviewed payloads and generated inputs."""
import argparse
from hashlib import sha256
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'engines/boards'))
import runtime


def input_image():
    """One M33 UF2 block at XIP base, no boot image."""
    with TemporaryDirectory() as scratch:
        obj = Path(scratch) / 'input.o'
        raw = obj.with_suffix('.bin')
        subprocess.run(['arm-none-eabi-as', '-mcpu=cortex-m33', '-mthumb', HERE / 'input.s', '-o', obj], check=True)
        subprocess.run(['arm-none-eabi-objcopy', '-O', 'binary', obj, raw], check=True)
        code = raw.read_bytes()
    if len(code) > 256 or struct.unpack_from('<II', code) != (0x20020000, 0x10000041):
        raise ValueError('Check the diagnostic image layout')
    result = bytearray(512)
    struct.pack_into('<8I', result, 0, 0x0a324655, 0x9e5d5157, 0x2000, 0x10000000, 256, 0, 1, 0xe48bff59)
    result[32:32+len(code)] = code
    struct.pack_into('<I', result, 508, 0x0ab16f30)
    return bytes(result)


def esp_images():
    """Use original diagnostic inputs only. The Android ROM manager stays separate."""
    script = """import {espDiagnostic} from './diagnostic.mjs';
const {game, rom} = espDiagnostic();
process.stdout.write(rom);
process.stdout.write(game);"""
    data = subprocess.check_output(['node', '--input-type=module', '-e', script], cwd=HERE.parent / 'espboy-probe')
    if len(data) <= 65536 or data[:4] != b'\x7fELF' or data[65536] != 0xe9:
        raise ValueError('Check the ESPboy diagnostic output')
    return data[65536:], data[:65536]


def files(stage, mode):
    board = 'esp' if mode == 'esp-display' else mode
    location = stage / runtime.MODULES[board] / 'assets/boards' / board
    payload = runtime.read_tree(location)
    runtime.validate_payload(board, payload)
    html = (runtime.COMMON / 'board.html').read_text(encoding='utf-8')
    scripts = (f'<script src="/probe.js" data-board="{mode}"></script>'
               '<script src="/.abyss/session.js"></script>')
    page = html.replace('<head>', '<head>' + scripts, 1).encode()
    if mode == 'esp-display':
        game, system = esp_images()
    elif mode == 'pico':
        game, system = input_image(), b''
    else:
        game, system = bytes(32), bytes(65536)
    print(board, 'payload', runtime.digest(payload), 'diagnostic', sha256(game).hexdigest(), flush=True)
    # Only these exact responses are visible on the loopback server.
    return {
        '/board.html': page,
        '/.abyss/session.js': runtime.SESSION.read_bytes(),
        '/probe.js': (HERE / 'probe.js').read_bytes(),
        '/screen.js': (runtime.COMMON / 'screen.js').read_bytes(),
        '/worker.js': (runtime.COMMON / 'worker.js').read_bytes(),
        '/core.js': payload['core.js'],
        '/core.wasm': payload['core.wasm'],
        '/game.bin': game,
        '/system.bin': system,
        '/sectors.json': b'[]',
    }


class Page(BaseHTTPRequestHandler):
    def do_GET(self):
        name = self.path.partition('?')[0]
        if self.headers.get('Host') != self.server.origin or name not in self.server.assets:
            self.send_error(404)
            return
        data = self.server.assets[name]
        mime = {'.js': 'application/javascript', '.wasm': 'application/wasm',
                '.html': 'text/html; charset=utf-8', '.json': 'application/json'}
        self.send_response(200)
        self.send_header('Content-Type', mime.get(Path(name).suffix, 'application/octet-stream'))
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Security-Policy', "default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' "
                         "'unsafe-eval' blob:; style-src 'self' 'unsafe-inline'; object-src 'none'; form-action 'self'")
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('stage', type=Path, help='Restored build directory')
    cli.add_argument('board', choices=['pico', 'esp', 'esp-display'])
    args = cli.parse_args()
    assets = files(args.stage, args.board)
    with ThreadingHTTPServer(('127.0.0.1', 0), Page) as server:
        server.assets = assets
        server.origin = '127.0.0.1:' + str(server.server_port)
        print('http://' + server.origin + '/board.html', flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
