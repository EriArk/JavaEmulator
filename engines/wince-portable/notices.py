# SPDX-License-Identifier: GPL-3.0-only
"""Build deterministic notices from the confirmed Android graph and fresh sources."""
from collections import defaultdict
from hashlib import sha256
import re
import tomllib

if __package__:
    from .prepare import HERE, SOURCES
    from .workspace import SHELF
else:
    from prepare import HERE, SOURCES
    from workspace import SHELF


def notice_bytes(profile, sources, dest):
    shelf = SHELF[profile]
    inventory = (dest / 'resolved.txt').read_text()
    parts = [f'AbyssME {shelf} portable ARM backend\nGPL-3.0-only',
             'Android target and build dependencies\n' + inventory.rstrip()]
    # Deduplicate identical license texts while preserving every attribution.
    texts = defaultdict(list)

    def add(name, path):
        texts[path.read_text(encoding='utf-8').strip()].append(name)

    add('AbyssME', HERE.parents[1] / 'LICENSE')
    add('AbyssME device artwork', HERE.parent / shelf / 'bridge/src/main/assets/licenses' / (shelf + '-art.txt'))
    add('SkyEmu ARM interpreter', sources / 'sky/LICENSE')
    for kind in ([profile, 'xmp', 'newtua'] if profile == 'pc' else [profile]):
        repo, revision = SOURCES[kind]
        parts.append(f'https://github.com/{repo}/tree/{revision}')
    root = sources / profile
    add('PocketHLE', root / 'LICENSE-MIT')
    add('PocketHLE and rars 0.4.9', root / 'LICENSE-APACHE')
    add('newtua-common and newtua-nsis, copyright 2026 Aleksei Trankov and contributors',
        sources / 'newtua/LICENSE' if profile == 'pc' else root / 'vendor/newtua-nsis/COPYING.LESSER')
    if profile == 'pc':
        add('libxmp-lite', sources / 'xmp/lite/README')
    else:
        add('Reborn newtua-nsis', root / 'vendor/newtua-nsis/POCKETHLE-CHANGES.txt')
        add('unshield', root / 'docs/third-party/unshield-LICENSE.txt')
        repo, revision = SOURCES['wine']
        parts.append(
            'Embedded fonts for Gizmondo\n'
            'Wine Tahoma Regular and Bold, Wine 11.0, LGPL-2.1-or-later\n'
            'Copyright (c) 2004 Larry Snyder. Based on Bitstream Vera Sans, '
            'Copyright (c) 2003 Bitstream, Inc. See the Bitstream Vera terms below.\n'
            f'https://github.com/{repo}/tree/{revision}/fonts\n'
            'tahoma.ttf and tahomabd.ttf are unmodified. Corresponding sources are '
            'WineTahoma-Regular.sfd and WineTahoma-Bold.sfd in the Reborn font directory '
            'and wine/fonts/genttf.ff in the Gizmondo source kit.\n'
            'Liberation Mono, Sans and Serif 2.1.5, SIL Open Font License 1.1. '
            'Unmodified Debian fonts-liberation 1:2.1.5-3. See the attributions and full terms below.')
        add('Wine font generation script and Wine Tahoma', sources / 'wine/LICENSE')
        fonts = root / 'crates/pocket-kernel/assets/fonts'
        for path in sorted(fonts.glob('*.txt')):
            add('Reborn font data ' + path.name, path)

    # Cargo has verified and unpacked these crates into an isolated CARGO_HOME.
    dirs = list((dest / 'cargo-home/registry/src').iterdir())
    if len(dirs) != 1:
        raise ValueError('Expected one local Cargo registry')
    special = {'jni-sys-macros', 'newtua-common', 'newtua-nsis', 'rars'}
    for line in inventory.splitlines():
        name, version, license_id = line.split(maxsplit=2)
        package = dirs[0] / (name + '-' + version)
        if not package.is_dir():
            if name.startswith('pocket-') or (profile == 'giz' and name == 'newtua-nsis'):
                continue
            raise ValueError(f'Missing verified Cargo source {package.name}')
        metadata = tomllib.loads((package / 'Cargo.toml').read_text())['package']
        if (metadata['name'], metadata['version'], metadata['license']) != (name, version, license_id):
            raise ValueError(f'Cargo license or version mismatch for {name}')
        terms = sorted(f for f in package.iterdir() if f.is_file() and
                       re.match(r'^(LICEN[CS]E|COPYING|COPYRIGHT|UNLICENSE|NOTICE)', f.name, re.I))
        terms.extend(sorted((package / "LICENSES").glob("*.txt")))
        if not terms and name not in special:
            raise ValueError(f'Missing license text for {package.name}')
        for path in terms:
            add(package.name + '/' + path.name, path)
    add('jni-sys-macros 0.4.1', dirs[0] / 'jni-sys-0.4.1/LICENSE-MIT')
    for body, labels in texts.items():
        parts.append('\n'.join(labels) + '\n\n' + body)
    return ('\n\n'.join(parts) + '\n').encode()


def notices(profile, sources, dest):
    data = notice_bytes(profile, sources, dest)
    out = dest / (SHELF[profile] + '-portable.txt')
    pins = {name: digest for digest, name in
            (line.split() for line in (HERE / 'notices.sha256').read_text().splitlines())}
    if pins[out.name] != sha256(data).hexdigest():
        raise ValueError(f'Unexpected notice content {out.name}')
    out.write_bytes(data)
    print(sha256(data).hexdigest(), out.name, flush=True)
    return out
