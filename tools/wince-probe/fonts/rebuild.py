#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the pinned Reborn font match expression before and after one local replacement."""
import argparse
from pathlib import Path
import os
import subprocess
from tempfile import TemporaryDirectory

import verify


def matcher(text):
    start = 'let bytes: &[u8] = match (family, bold, italic) {'
    if text.count(start) != 1:
        raise ValueError('Review the embedded font selector')
    begin = text.index(start)
    end = text.index('};\n        log::debug!', begin) + 2
    return text[begin:end]


def program(text):
    # Input checked against the reviewed source SHA-256 before extracting this Rust expression.
    return '''use std::io::Write;
fn main() {
    let mut out = std::io::stdout().lock();
    for family in ["Sans", "Serif", "Mono", "Tahoma"] {
        for bold in [false, true] {
            for italic in [false, true] {
                ''' + matcher(text) + '''
                out.write_all(bytes).unwrap();
            }
        }
    }
}
'''


def expected(fonts):
    for family in ('Sans', 'Serif', 'Mono'):
        for style in ('Regular', 'Italic', 'Bold', 'BoldItalic'):
            yield fonts[f'Liberation{family}-{style}.ttf']
    for style in ('WineTahoma.ttf', 'WineTahoma-Bold.ttf'):
        yield fonts[style]
        yield fonts[style]


def rebuild(kit, workspace):
    fonts = verify.kit_fonts(kit)
    renderer = verify.KERNEL + 'src/text.rs'
    template = verify.read(kit / renderer, verify.pins(verify.ENGINE / 'sources.sha256')[renderer])
    if workspace:
        kernel = workspace / 'crates/pocket-kernel'
        verify.compare('restored renderer', verify.read(kernel / 'src/text.rs'), template)
        for name, data in fonts.items():
            verify.compare(name, verify.read(kernel / 'assets/fonts' / name), data)
    before = fonts['WineTahoma.ttf']
    scratch = Path(__file__).resolve().parents[3] / 'build'
    scratch.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=scratch, prefix='font-rebuild-') as tmp:
        root = Path(tmp)
        (root / 'src').mkdir()
        folder = root / 'assets/fonts'
        folder.mkdir(parents=True)
        for name, data in fonts.items():
            if name.endswith('.ttf'):
                (folder / name).write_bytes(data)
        src = root / 'src/selector.rs'
        src.write_text(program(template.decode('utf-8')), encoding='utf-8')
        for replacement in (False, True):
            if replacement:
                # Use an unmodified OFL font as the alternative. No modified face is redistributed.
                fonts['WineTahoma.ttf'] = fonts['LiberationSans-Regular.ttf']
                (folder / 'WineTahoma.ttf').write_bytes(fonts['WineTahoma.ttf'])
            binary = root / ('second' if replacement else 'first')
            subprocess.run([os.environ.get('RUSTC', 'rustc'), '--edition=2021', '-C', 'codegen-units=1',
                            '-Clinker-features=-lld',
                            '-C', 'debuginfo=0', '-D', 'warnings', src, '-o', binary], check=True)
            data = binary.read_bytes()
            if (before in data) == replacement:
                raise ValueError('Unexpected original Wine Tahoma bytes in host executable')
            verify.compare(binary.name, subprocess.check_output([binary]), b''.join(expected(fonts)))
            print(binary.name, 'host binary checked against all 16 style choices')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('kit', type=Path)
    cli.add_argument('--workspace', type=Path, help='hle/ directory from the offline Gizmondo restore')
    args = cli.parse_args()
    rebuild(args.kit, args.workspace)
