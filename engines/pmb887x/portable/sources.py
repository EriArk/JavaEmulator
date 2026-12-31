#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Materialize only pinned build inputs. Never fetch the upstream archives."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import shutil
import tempfile
import tomllib
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
PMB = 'hw/arm/pmb887x/'
PINS = {
    'q': ('Azq2/qemu-pmb887x', '96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9'),
    'b': ('Azq2/pmb887x-dev', 'e0a593722cf0a4e7a6e138fba308e26de0742f2a'),
    'k': ('qemu/keycodemapdb', 'f5772a62ec52591ff6870b7e8ef32482371f22c6'),
    't': ('cktan/tomlc17', 'aa4ca1bc5fe6382ac631a8d1428077a9a084a64d'),
}
# SHA-256 of the canonical TSV for each selection, including Git blob IDs and modes.
LOCK = {
    'q': 'a85356e1b3a32c73a592932cbd0db273af1f2a23bd6e8fd46d8b034f7bb5d3d0',
    'b': 'f81c082d94f50df75daebc60a74153f17166d413fce9894fc273129f935d4e64',
    'k': '6fac320821dbc6e06948906447912ead9f24c4cd5b87d71c3d87b0d6486d13b6',
    't': 'a91e375ed2771274bb7df3f552ff320e1711aefa2ca659cf18f14b4cf8845065',
}
QEMU_NOTICES = {'LICENSE', 'COPYING', 'COPYING.LIB'}
KEYS = {'LICENSE.BSD', 'LICENSE.GPL2', 'README', 'meson.build', 'tools/keymap-gen', 'data/keymaps.csv'}
TOML = {'LICENSE', 'src/tomlc17.c', 'src/tomlc17.h'}
WRAPS = {'subprojects/keycodemapdb.wrap', 'subprojects/tomlc17.wrap',
         'subprojects/packagefiles/tomlc17/meson.build'}
INTERFACES = QEMU_NOTICES | WRAPS | {
    'pc-bios/keymaps/en-us', 'VERSION', 'configure', 'meson.build', 'ui/meson.build',
    'target/xtensa/meson.build', 'target/xtensa/cores.list', 'linux-user/include/host/aarch64/host-signal.h',
    PMB + 'board.c', PMB + 'meson.build', PMB + 'dsp.c', PMB + 'gen/brom.h',
    PMB + 'gen/dsp_rom.h', PMB + 'gen/cpu_regs.h', PMB + 'gen/dsp.h', PMB + 'gen/cpu_modules.c',
}
EXCLUDED = {PMB + 'gen/' + name for name in ('brom.c', 'brom_data.h', 'dsp_rom.c')}
# python/setup.cfg reads its own version. The top-level Kconfig always loads
# the Rust device declarations, even with Rust compilation disabled.
CONFIGURE_INPUTS = {
    'python/VERSION', 'rust/Kconfig', 'rust/hw/Kconfig',
    'rust/hw/char/Kconfig', 'rust/hw/timer/Kconfig',
}


def select(key, path):
    if key == 'b':
        return path == 'LICENSE' or bool(re.fullmatch(
            r'lib/data/board/(?:include/)?siemens-(?!pmb887)[a-z0-9-]+\.toml', path))
    if key == 'k':
        return path in KEYS
    if key == 't':
        return path in TOML
    if path in INTERFACES or path in CONFIGURE_INPUTS:
        return True
    if path in EXCLUDED or path.startswith(('pc-bios/', 'roms/', 'subprojects/', 'rust/',
                                             'ui/icons/', '.', 'gitdm.config/', 'po/')):
        return False
    if path.startswith(('linux-user/', 'bsd-user/')):
        return path in ('linux-user/meson.build', 'bsd-user/meson.build')
    if path.startswith('tests/'):
        # These sources are referenced by Meson even with --disable-tests.
        return (path.startswith(('tests/unit/', 'tests/qtest/libqos/')) and
                path.endswith(('.c', '.h', '.build'))) or path in {
            'tests/qtest/libqtest.c', 'tests/qtest/libqmp.c', 'tests/qtest/fuzz/meson.build',
            'tests/docker/docker.py'}
    if path.startswith('contrib/') and not path.startswith('contrib/plugins/'):
        return False
    if path.startswith('python/wheels/'):
        # Configure uses these two pure Python tools offline. Neither goes on the phone.
        return path in {'python/wheels/pycotap-1.3.1-py3-none-any.whl',
                        'python/wheels/qemu_qmp-0.0.6-py3-none-any.whl'}
    item = PurePosixPath(path)
    return item.name in {
        'Makefile', 'Kconfig', 'Kconfig.host', 'trace-events', 'hxtool', 'configure',
        'README', 'README.rst', 'COPYING', 'Linux-syscall-note', 'GPL-2.0', 'BSD-2-Clause',
        'BSD-3-Clause', 'instrumentation-filter-template', 'MAINTAINERS',
    } or item.suffix in {
        '.c', '.h', '.S', '.m', '.cpp', '.inc', '.py', '.pl', '.sh', '.mak', '.build',
        '.in', '.def', '.idef', '.decode', '.json', '.toml', '.txt', '.xml', '.hx',
        '.cfg', '.csv', '.template', '.lex', '.y', '.typed', '.rst', '.md', '.yaml',
        '.xpm', '.vert', '.frag', '.desktop', '.orderfile', '.plist', '.ebpf',
    }


def download(url, limit):
    with urlopen(url, timeout=45) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise ValueError(f'Oversized response from {url}')
    return data


def entries(key, tree):
    if tree['sha'] != PINS[key][1] or tree['truncated']:
        raise ValueError(f'Wrong or incomplete upstream tree for {key}')
    rows = []
    for item in tree['tree']:
        path = item['path']
        if item['type'] != 'blob' or item['mode'] not in ('100644', '100755') or not select(key, path):
            continue
        if (path.startswith('/') or '..' in path.split('/') or '\\' in path or
                any(c in path for c in '\t\r\n')):
            raise ValueError(f'Invalid source name {path!r}')
        rows.append((path, item['mode'], item['size'], item['sha']))
    return sorted(rows)


def manifest(rows):
    return ''.join(f'{path}\t{mode}\t{size}\t{blob}\n' for path, mode, size, blob in rows).encode()


def inventory(cache, fetch):
    result = {}
    for key, (repo, revision) in PINS.items():
        index = cache / (key + 'tree.json')
        if cache.is_symlink() or index.is_symlink():
            raise ValueError(f'Linked upstream index {index}')
        if fetch and not index.exists():
            url = f'https://api.github.com/repos/{repo}/git/trees/{revision}?recursive=1'
            index.write_bytes(download(url, 8 << 20))
        rows = entries(key, json.loads(index.read_bytes()))
        if hashlib.sha256(manifest(rows)).hexdigest() != LOCK[key]:
            raise ValueError(f'Changed source selection for {repo}')
        result[key] = rows
    return result


def read_source(cache, key, row, fetch):
    path, _, size, blob = row
    source = cache / key / path
    if source.resolve() != cache.resolve() / key / path or source.is_symlink():
        raise ValueError(f'Unexpected source link at {path}')
    missing = not source.exists()
    if missing and fetch:
        repo, revision = PINS[key]
        data = download(f'https://raw.githubusercontent.com/{repo}/{revision}/{path}', size)
    else:
        if not source.is_file() or source.stat().st_size != size:
            raise ValueError(f'Missing or wrong-sized source file {key}/{path}')
        data = source.read_bytes()
    if len(data) != size or hashlib.sha1(f'blob {size}\0'.encode() + data).hexdigest() != blob:
        raise ValueError(f'Changed upstream file {key}/{path}')
    if missing:
        source.parent.mkdir(parents=True, exist_ok=True)
        source.write_bytes(data)
    return data


def replace(path, old, new):
    data = path.read_text()
    if data.count(old) != 1:
        raise ValueError(f'Unexpected contents of {path.name}')
    if path.name != 'meson.build':
        raise ValueError(f'Expected a Meson input: {path}')
    marker = '# AbyssME 2026-12-30: changed for the offline Siemens build with external ROMs.\n'
    if not data.startswith(marker):
        data = marker + data
    path.write_text(data.replace(old, new))


def patch(qemu, interfaces=False):
    # No ROM arrays or third-party BIOS build rules enter this source directory.
    mod = qemu / PMB
    replace(qemu / 'meson.build', "subdir('pc-bios')", '# AbyssME omits firmware targets')
    # This optional test target forces --online even with --disable-download.
    # Keep configure's offline bootstrap of Meson and the Python tools.
    replace(qemu / 'meson.build', "subdir('pyvenv')", '# AbyssME omits online functional tests')
    replace(qemu / 'ui/meson.build',
            "if have_system\n  subdir('icons')\n\n"
            "  install_data('qemu.desktop', install_dir: qemu_desktopdir)\nendif",
            '# AbyssME omits desktop installation')
    if not interfaces:
        # The pinned fork lists the GICv5 CPU interface twice, once
        # unconditionally. Keep its CONFIG_ARM_GICV5 rule. The PMB boards
        # use their own VIC and have no GICv5 interrupt controller.
        replace(qemu / 'target/arm/tcg/meson.build',
                "  'cpregs-at.c',\n  'gicv5-cpuif.c',\n  'psci.c',",
                "  'cpregs-at.c',\n  # AbyssME 2026-12-31: use the guarded GICv5 rule below.\n  'psci.c',")
        # The Linux block path adds this file unconditionally. Its header
        # imports libvhost-user even when the subproject is disabled.
        replace(qemu / 'util/meson.build',
                "    util_ss.add(files('vhost-user-server.c'), vhost_user)",
                "    if have_vhost_user\n"
                "      util_ss.add(files('vhost-user-server.c'), vhost_user)\n"
                "    endif")
    replace(mod / 'meson.build', "'gen/brom.c',", "'abyssme_rom.c',")
    replace(mod / 'meson.build', "\t'gen/dsp_rom.c',\n", '')
    shutil.copyfile(HERE / 'rom.c', mod / 'abyssme_rom.c')
    # The optional serial diagnostic has its own inline guest routine. The
    # phone always starts at its normal ROM reset vector, including on reset.
    board = mod / 'board.c'
    text = board.read_text()
    start = text.index('\tconst char *wait_for_serial =')
    end = text.index('#endif', start)
    text = text[:start] + '\treturn 0;\n' + text[end:]
    start = text.index('#else\n\tconst char *wait_for_serial_flag =')
    end = text.index('#endif', start)
    text = text[:start] + text[end:]
    if 'wait_for_serial' in text or 'PMB887X_WAIT_FOR_SERIAL' in text:
        raise ValueError('Serial diagnostic still present')
    board.write_text('/* AbyssME 2026-12-29 removes the optional serial diagnostic. */\n' + text)
    for wrap, key in [('tomlc17', 't'), ('keycodemapdb', 'k')]:
        if 'revision = ' + PINS[key][1] not in (qemu / 'subprojects' / (wrap + '.wrap')).read_text():
            raise ValueError(f'Unexpected {wrap} pin')
    shutil.copyfile(qemu / 'subprojects/packagefiles/tomlc17/meson.build',
                    qemu / 'subprojects/tomlc17/meson.build')
    config = qemu / 'configs/devices/arm-softmmu/abyssme.mak'
    config.parent.mkdir(parents=True, exist_ok=True)
    # PMB instantiates TYPE_CFI_FLASH_STORAGE and TYPE_CFI_FLASH. In this
    # revision only STRONGARM selects their implementation implicitly.
    config.write_text('CONFIG_PMB887X=y\nCONFIG_CFI_FLASH=y\n')


def board_profiles(boards):
    def profile(path, depth=0):
        if depth > 4 or boards not in path.parents:
            raise ValueError('Unexpected board inheritance')
        # The accessory sections use multiline inline tables from TOML 1.1.
        # Python 3.11 can read the board and DSP sections independently.
        sections = re.findall(r'(?ms)^\[(?:board|dsp)\].*?(?=^\[|\Z)', path.read_text())
        cfg = tomllib.loads('\n'.join(sections))
        board = cfg['board']
        if 'extends' in board:
            if 'cpu' in board or 'dsp' in cfg:
                raise ValueError(f'Unexpected board override in {path.name}')
            return profile(path.parent / board['extends'], depth + 1)
        cpu = board['cpu']
        key = (cpu['type'], cpu['rev'], cfg['dsp']['rom_version'])
        return {('pmb8875', 5, 0x0602): '8875-5-0602',
                ('pmb8876', 16, 0x0801): '8876-16-0801'}[key]
    return ''.join(f'{path.stem}={profile(path)}\n' for path in sorted(boards.glob('*.toml')))


def prepare(cache, out, plan, interfaces=False, fetch=False):
    if out.exists() or out.is_symlink():
        raise ValueError(f'Use a fresh directory for {out}')
    qemu = out / 'qemu'
    assets = out / 'stage/assets'
    boards = assets / 'pmb887x/board'
    notices = assets / 'licenses/pmb887x'
    notices.mkdir(parents=True)
    roots = {'q': qemu, 'b': boards, 't': qemu / 'subprojects/tomlc17', 'k': qemu / 'subprojects/keycodemapdb'}
    count = 0
    for key, rows in plan.items():
        selected = []
        for row in rows:
            path, mode, _, _ = row
            if interfaces and key == 'q' and path not in INTERFACES:
                continue
            data = read_source(cache, key, row, fetch)
            dest = roots[key] / path.removeprefix('lib/data/board/')
            if key == 'b' and path == 'LICENSE':
                dest = notices / 'board-MIT'
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)
            dest.chmod(int(mode[-3:], 8))
            selected.append(row)
            count += 1
        (out / (key + '.tsv')).write_bytes(manifest(selected))
    patch(qemu, interfaces)
    for name in QEMU_NOTICES:
        shutil.copyfile(qemu / name, notices / name)
    for name in ('LICENSE.BSD', 'LICENSE.GPL2', 'README'):
        shutil.copyfile(roots['k'] / name, notices / ('keycodemapdb-' + name))
    shutil.copyfile(roots['t'] / 'LICENSE', notices / 'tomlc17-MIT')
    shutil.copyfile(HERE / 'NOTICE.txt', notices / 'NOTICE.txt')
    shutil.copyfile(qemu / 'pc-bios/keymaps/en-us', assets / 'pmb887x/en-us')
    (assets / 'pmb887x/roms.properties').write_text(board_profiles(boards))
    print(f'Verified and prepared {count} upstream files in {out}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=['inventory', 'interfaces', 'prepare'])
    parser.add_argument('cache', type=Path)
    parser.add_argument('output', type=Path, nargs='?')
    parser.add_argument('--fetch', action='store_true', help='request missing reviewed inputs from the pinned upstreams')
    args = parser.parse_args()
    if (args.mode != 'inventory') != bool(args.output):
        parser.error('Supply a fresh output directory for interfaces and prepare only')
    if args.fetch:
        args.cache.mkdir(parents=True, exist_ok=True)
    plan = inventory(args.cache, args.fetch)
    for key, rows in plan.items():
        print(PINS[key][0], len(rows), LOCK[key])
    if args.output:
        with tempfile.TemporaryDirectory(dir=args.output.parent) as tmp:
            dest = Path(tmp) / 'clean'
            prepare(args.cache, dest, plan, args.mode == 'interfaces', args.fetch)
            if args.output.exists() or args.output.is_symlink():
                raise ValueError(f'Use a fresh directory for {args.output}')
            dest.rename(args.output)


if __name__ == '__main__':
    main()
