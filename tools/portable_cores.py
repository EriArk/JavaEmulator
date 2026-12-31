#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check isolated ARM64 candidates and their reviewed third-party source inputs."""
import argparse
from copy import copy
from hashlib import sha256
from importlib import import_module
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

import portable_dex

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / 'build'
sys.path[:0] = [str(ROOT / 'engines/boards'), str(ROOT / 'engines')]
from arm.sky import prepare as sky
from bada.osp import prepare as hle, sources as dynarmic
from gameking.portable import prepare as pocket
from gp2x.portable import prepare as gamepark
from mre.portable import prepare as mre
from nokiageos.portable import prepare as geos_inputs
from kit import GPL, PICOSYSTEM, check_module, check_paths, gpl_text, write_zip
from runtime import validate_sources

linux_sources = import_module('linux-guest-probe.prepare')
linux_stage = import_module('linux-guest-probe.check')
RUNNERS = tuple(linux_stage.NOTICE)
geos_stage = import_module('nokiageos-probe.check')
ISOLATED = {'nokiageos': geos_stage}
# A separate Linux sysroot, source kit and build. Never add it to the NDK kit.
PMB = 'pmb887x'
pmb_stage = import_module('pmb887x-probe.check')
PIE = {'zodiac': 'libzodiac_portable.so',
       **{key: Path(module.RUNNER).name for key, module in ISOLATED.items()}}
ZODIAC_ART = '0b61eaa477bd63847d449131516738ce86009277e4745353963dd69f6da98e8a'
wince = import_module('wince-portable.build')
wince_inputs = import_module('wince-portable.wince_sources')
WINCE = {shelf: profile for profile, shelf in wince.SHELF.items()}
WINCE_ART = {
    'pocketpc': '232f59572c4b26e6c88fff0d2565e580d9fda8aca75e7823e975711b9bca70a4',
    'gizmondo': 'c361bd8a85286a81e9e36cb0da48b27b01f9e154625cedcf751e45ab096e3210',
}
COMMON = 'start stop frame button speed pause exited'
# The SAMD21 interpreters build entirely from repository sources.
SAMD = {
    'gamebuinometa': 'cc0d683033d00a6ab3aef8c9f1a949d82c784b557c2f6255d5e9fa72a5ac8da9',
    'tinyarcade': '0abfdef06acc24b9c862a3286974d97b05d6bedb4f04b4d5c217851e64cb3d59',
}
JAVA_ONLY = {'wp7'}
WP7_NOTICE = 'assets/licenses/wp7-portable.txt'
WP7_CREDIT = '0896dc7a8cf1fb690564f25fc332a836d6ba213b84e17caaef250be906585257'
WP7_ART = '8e6a33f6e27e8fdbfc842fd6088869d10bbaa54c143ff90a3a3c4eb784552e44'
REPO_ONLY = {*SAMD, *JAVA_ONLY, 'exen'}
EXEN_ART = '59d314e4ccffe07eecfbade63652199feb99c047f997ed70c636ddc1fd84940c'
GAMEPARK_ART = {
    'gp2x': '00473e983dc4038f674022823a36613229e7b571a6921c0ba33bbbca67b570b1',
    'wiz': '0f3988d2bbb0a743e8caf06a9742ca34d188c5535ed216fb34e6036b90bcef25',
    'caanoo': 'cd2cca6776bf352ddb022542afd20f3cb434e305b1e3a9c022ed46f914886187',
}
# These optional Android hosts share the GamePark source kit and process.
# Nokia uses only the pinned stb subset. Motorola also uses the SkyEmu files.
PHONES = {
    'nokia': {
        'maemo': '5077e36f6b34b14a4a13c528d604b43982cb0fe84d1d8a7f4a52beb000a62502',
        'meego': '8faa3bc91e548b6474f3f44b79ba4f758ff96e6cc30306d8c60c2685997fb4c8',
    },
    'moto': {
        'motoezx': '3df2fe8661e6a6d0bc007bc58b1b36f09d1f14fa4e5a4c3c071de42202f5de8e',
        'motomagx': '052ee31ea1fadaa3dc1fe4d836841e935b4a09a75731030324d957c484cff390',
    },
}
JNI_PACKAGE = {'nokia': 'gp2x'}
JNI = {
    'nokia': ('NokiaCore', COMMON + ' input setPaused checkpoint error'),
    'moto': ('MotoCore', COMMON + ' key pen cancel checkpoint error'),
    'gp2x': ('Gp2xCore', COMMON + ' axes pen checkpoint error'),
    'exen': ('ExenCore', COMMON + ' checkpoint geometry icon priorProgress'),
    'gamebuinometa': ('MetaCore', COMMON),
    'tinyarcade': ('TinyCore', COMMON),
    'picosystem': ('PicoCore', COMMON),
    'gameking': ('PocketCore', COMMON + ' checkpoint paddle pen displaySlot error'),
    'gp32': ('Gp32Core', COMMON + ' checkpoint'),
    'mre': ('MreCore', COMMON + ' checkpoint key pen'),
    'bada': ('OspCore', 'inspect start stop frame finger key'),
}
NOTICES = {
    'nokia': {'nokia-portable.txt': '9840fa512a83ef3b2e055965967e1babf04431e3e8b4b1c15d20bc7fb2c841d5'},
    'moto': {'moto-portable.txt': '77a6cb227aada092b3a2cfbe72adc050f07d67a28aae117ce52b5eea50bc78f4'},
    'gp2x': {'gp2x-portable.txt': '2926d64751d09e2aa5a163ef8c6fdc37e234907ab63320ba89fb46d346306668'},
    'exen': {'exen-portable.txt': 'c8510dad1c469cb1840886fc99ab2ffc8e6d63b10d00453744f6f3b3d19c4d26'},
    'gamebuinometa': {'gamebuinometa-portable.txt': '441904b0772e2fb0767c0e5c37d070e0085426bf7a0638f8603b80405101e0c7'},
    'tinyarcade': {'tinyarcade-portable.txt': 'e218f54736a1d66714bf98219e33eb1c25db628d1070055cccc22c62d8bd0ded'},
    'picosystem': {
        'picosystem-pico-emulator.txt': '84a438709d54092b97528e5ec7062a7d8a2cfca84e5a165a6821df8301c0a7a3',
        'picosystem.txt': 'e7f734804e080e771dceb715266e7a15658ae37511f31c24cd3acc60634e75ea'},
    'zodiac': {'zodiac-portable.txt': '9edfb6212aabfc5bb8a75c32ceb53e4ff388c210cae640d0f729a820be17dc72'},
    'gameking': {'gameking-portable.txt': 'a4bfca42f1775b45975824c955f782c1c0fd05c083bd88d1f04c5263011c6ba3'},
    'gp32': {'gp32-portable.txt': '50ef078d23360c04ce73b758537a8dcc85db7ad54ab3745482de9d9a11203cde'},
    'mre': {'mre-portable.txt': 'dd59bf99b10684fbc258c88afce03eeaa7acc694768f9490be9d3171cbceec34'},
    'bada': {'bada-osp.txt': '18430180e1c1f7fd7976ab3f0cb897bf931aa9fbaa4a52c41336b6cbefda6487'},
}
for pin in (wince.HERE / 'notices.sha256').read_text().splitlines():
    digest, filename = pin.split()
    shelf = filename.removesuffix('-portable.txt')
    if shelf not in WINCE or shelf in NOTICES or filename != shelf + '-portable.txt':
        raise ValueError(f'Unexpected WinCE notice entry {filename}')
    NOTICES[shelf] = {filename: digest}
if WINCE.keys() - NOTICES.keys():
    raise ValueError('Missing WinCE notice entry')

LEGACY_LIBS = {'libzodiac_runner.so', 'libpockethle_jni.so', 'libgizmondo_jni.so', 'libdidj_unicorn.so', 'libabyssexen.so', 'libabysspicosystem.so', 'libabyssgp32.so', 'libabyssmre.so', 'libunicorn.so',
               'libabyssgameking.so', 'libgkmame.so', 'libabysstama.so', 'libbadapython.so',
               'libabyssbadarar.so', 'libabyssgamebuinometa.so', 'libabysstinyarcade.so'}
LEGACY_ASSETS = ('assets/licenses/zodiac/', 'assets/licenses/pocketpc/', 'assets/licenses/gizmondo/',
                 'assets/licenses/pocketpc-art.txt', 'assets/licenses/gizmondo-art.txt',
                 'assets/licenses/zaurus/', 'assets/licenses/didj/', 'assets/licenses/exen/', 'assets/bada/', 'assets/licenses/bada/', 'assets/licenses/mre/',
                 'assets/licenses/gameking/', 'assets/licenses/gp32-', 'assets/microvision/',
                 'assets/licenses/tinyarcade.txt', 'assets/licenses/gamebuinometa.txt',
                 'assets/licenses/mre-art.txt', 'assets/licenses/mre-unifont.txt',
                 'assets/leapster-cart-crcs.txt', 'assets/vsmile-cart-crcs.txt')
ABI = 'arm64-v8a'
# All variants compile the same offline exhibit. Keep photographs, loose
# payloads and unreviewed files with the same stem out of the handheld kit.
TIGER_HISTORY = '43878323f7980782e0853d295395ba9a550a7f120df3ec85f352f9022fd71e8f'
RZONE_STICKER = 'eab017d8feeb92a822dd845ee12a18bb3a45f9b06c121bf61459b9a39c9a9ebf'
GAMECOM_STICKER = 'd88df63e655e69523ccbc298daf58cb864bd782bdada82ac8a1074e346a9ad65'
GAMEKING_ART = '17aa399cc773d9462be54527a52596267deee3a2222530647dff323644489366'
LEAPSTER_ART = '0affe9be610de0601e0328ed3fb503d184fede635120ffcdc96da6fa2feea61e'
LEAPSTER_LIST = 'f0820d1e94704eadf264e03bf81a74e4b77a5bd64314a132ffc9fb17af05bc63'
VSMILE_ART = 'fcb307ca384eb4479f2819932b6de52dfc0de0296ee118258bb943b40c3681b3'
VSMILE_LIST = '9da6a6500d2dcc27f799628d67b71c43b4c8b90531fff5ca5e3c9b8e48a33afe'
MICROVISION_LIST = '003d2704746690d89d75ac3351c827e51b7894958fd465b7b6809c71211ff2c5'
UNIFONT_TERMS = 'e04c2b7fcb5df795898f64de13396ad69718d9052985171c5be8d41503d8e054'
MAME_ART = '6d8aea3f7f9f7edd7fc228aa4314400a21611d59d1c2b06e145b2b35e6570c81'


def read_tree(root):
    """Copy only regular files. A matching digest cannot authorize a linked source."""
    if root.is_symlink() or not root.is_dir():
        raise ValueError(f'Missing or linked input folder {root}')
    files = {}
    for path in root.rglob('*'):
        if path.is_symlink() or not (path.is_dir() or path.is_file()):
            raise ValueError(f'Linked or special input {path}')
        if path.is_file():
            files[path.relative_to(root).as_posix()] = path.read_bytes()
    return files


def selections():
    # Native child processes have no JNI symbols. Validate their ELF
    # interpreter, marker, dependencies and notice with the runner gate.
    return [*JNI, *WINCE, *RUNNERS, *PIE, *sorted(JAVA_ONLY)]


def stage_name(core):
    return core + ('-osp' if core == 'bada' else '-portable')


def library(core):
    if core == PMB:
        return pmb_stage.library(pmb_stage.RUNNER)
    if core in JAVA_ONLY:
        raise ValueError(f'{core} has no native stage')
    if core in PIE:
        return PIE[core]
    if core in RUNNERS:
        return 'lib' + core + '_run.so'
    return 'libabyss' + stage_name(core).replace('-', '_') + '.so'


def symbian_pins():
    lock = {r['path']: r for r in json.loads(dynarmic.LOCK.read_text())['components']}
    for name, revision in dynarmic.INPUTS.items():
        pin = lock['src/external/' + name]
        if pin['revision'] != revision:
            raise ValueError(f'Unexpected Symbian dependency revision for {name}')
        digest = dynarmic.STANDALONE_DYNARMIC_SHA256 if name == 'dynarmic' else pin['sha256']
        yield pin['archive'], digest


def check_source(core, files):
    if core == 'picosystem':
        validate_sources('pico', files)
        return
    if core in WINCE:
        expected = wince_inputs.source_hashes(WINCE[core])
    elif core == 'nokiageos':
        expected = geos_inputs.manifest()
    elif core in RUNNERS:
        expected = linux_sources.manifest(ROOT / 'engines' / core)[1]
    elif core in REPO_ONLY:
        expected = {}
    elif core == 'bada':
        expected = {**{'hle/' + k: v for k, v in hle.FILES.items()},
                    **{'symbian/' + k: v for k, v in symbian_pins()}}
    else:
        expected = {
            'gameking': pocket.HASHES,
            'gp32': sky.FILES,
            'zodiac': sky.FILES,
            'gp2x': gamepark.FILES,
            'mre': {**mre.FILES, 'mre-unifont.txt': UNIFONT_TERMS,
                    **{'sky/' + k: v for k, v in sky.FILES.items()}},
        }[core]
    if files.keys() != expected.keys():
        raise ValueError(f'{core}: missing or extra source paths {sorted(files.keys() ^ expected.keys())}')
    for name, data in files.items():
        if sha256(data).hexdigest() != expected[name]:
            raise ValueError(f'{core}: unexpected source {name}')


def sources(cores, archive=None, symbian=None):
    files = {}
    for core in dict.fromkeys('gp2x' if c in PHONES else c for c in cores):
        prefix = 'portable/' + core + '/'
        if core == 'picosystem':
            prefix += 'pico/'
        if archive is not None:
            items = {k[len(prefix):]: v for k, v in archive.items() if k.startswith(prefix)}
        elif core in REPO_ONLY:
            items = {}
        elif core in RUNNERS or core in ISOLATED:
            items = read_tree(BUILD / 'portable-upstreams' / core)
        elif core == 'picosystem':
            items = read_tree(BUILD / 'boards/sources/pico')
        else:
            items = read_tree(BUILD / stage_name(core) / 'sources')
            if core == 'mre':
                notice = ROOT / 'engines/mre/bridge/src/main/assets/licenses/mre-unifont.txt'
                items[notice.name] = notice.read_bytes()
            if core == 'bada':
                if not symbian:
                    raise ValueError('Supply --symbian with the two locked source ZIPs for OSP')
                for name, digest in symbian_pins():
                    data = (symbian / name).read_bytes()
                    if digest == dynarmic.STANDALONE_DYNARMIC_SHA256 and sha256(data).hexdigest() != digest:
                        data = dynarmic.standalone_zip(data)
                    items['symbian/' + name] = data
        check_source(core, items)
        files.update({prefix + k: v for k, v in items.items()})
    if archive is not None and archive.keys() != files.keys():
        raise ValueError('Unselected or unexpected content in standalone source archive')
    return files


def verify_zip(cores, path):
    check_paths(path, ('',))
    with ZipFile(path) as z:
        archive = {name: z.read(name) for name in z.namelist() if not name.endswith('/')}
    return sources(cores, archive=archive)


def export(cores, path, symbian):
    files = sources(cores, symbian=symbian)
    path.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=path.parent) as folder:
        dest = Path(folder) / path.name
        write_zip(dest, files)
        if verify_zip(cores, dest) != files:
            raise ValueError('Source ZIP verification failed')
        with dest.open('rb') as src, path.open('xb') as out:
            shutil.copyfileobj(src, out)
    print(f'{sha256(path.read_bytes()).hexdigest()}  {path.name} ({len(files)} files)')


def readelf(tool):
    if tool:
        return tool
    ndks = []
    if 'ANDROID_NDK_HOME' in os.environ:
        ndks.append(Path(os.environ['ANDROID_NDK_HOME']))
    for sdk in ('ANDROID_HOME', 'ANDROID_SDK_ROOT'):
        if sdk in os.environ:
            ndks.extend(sorted((Path(os.environ[sdk]) / 'ndk').glob('*'), reverse=True))
    for ndk in ndks:
        for path in (ndk / 'toolchains/llvm/prebuilt').glob('*/bin/llvm-readelf*'):
            if path.is_file() and os.access(path, os.X_OK):
                return path
    for name in ('llvm-readelf', 'readelf'):
        if shutil.which(name):
            return name
    raise ValueError('Set ANDROID_NDK_HOME or supply --readelf')


def check_elf(core, path, tool):
    data = path.read_bytes()
    if len(data) < 64 or data[:6] != b'\x7fELF\x02\x01' or struct.unpack_from('<HH', data, 16) != (3, 183):
        raise ValueError(f'{path}: expected an AArch64 shared object')
    report = subprocess.check_output([readelf(tool), '-W', '-h', '-l', '-d', '--dyn-syms', path],
                                     env={**os.environ, 'LC_ALL': 'C'}, text=True)
    if core in PIE:
        linux_stage.check_elf(core, report)
        print(f'{core}: verified PIE identity, linker, alignment and dependencies')
        return data
    if core in WINCE:
        profile = WINCE[core]
        wince.check_report(profile, report)
        print(f'{core}: {len(wince.exports(profile))} WinCE JNI methods, checked ELF and linked libraries')
        return data
    loads = [int(line.split()[-1], 0) for line in report.splitlines() if line.lstrip().startswith('LOAD ')]
    if not loads or min(loads) < 16384 or any(value & (value - 1) for value in loads):
        raise ValueError(f'{path}: expected at least 16 KiB LOAD alignment')
    if re.findall(r'\(SONAME\)[^\n]*\[([^\]]+)\]', report) != [library(core)]:
        raise ValueError(f'{path}: wrong or missing library SONAME')
    needed = set(re.findall(r'\(NEEDED\)[^\n]*\[([^\]]+)\]', report))
    allowed = {'libc.so', 'libdl.so', 'libm.so', 'liblog.so'}
    allowed.update({'libEGL.so', 'libGLESv2.so'} if core == 'bada' else {'libaaudio.so', 'libz.so'})
    if needed - allowed:
        raise ValueError(f'{path}: unexpected linked libraries {sorted(needed - allowed)}')
    cls, methods = JNI[core]
    exports = {line.split()[-1].split('@')[0] for line in report.splitlines()
               if 'Java_' in line and 'UND' not in line and 'GLOBAL' in line and 'DEFAULT' in line and 'FUNC' in line}
    expected = {f'Java_io_github_eriark_abyssme_{JNI_PACKAGE.get(core, core)}_{cls}_{m}' for m in methods.split()}
    if exports != expected:
        raise ValueError(f'{path}: JNI export mismatch {sorted(exports ^ expected)}')
    print(f'{core}: {len(exports)} JNI methods, LOAD >= {min(loads)}, needed {sorted(needed)}')
    return data


def guest_files(files=None):
    if files is None:
        files = read_tree(BUILD / 'rp2040-boot/assets')
    if sha256(files.get('rp2040/guest.rom', b'')).hexdigest() != PICOSYSTEM:
        raise ValueError('PicoSystem requires the reviewed 16 KiB guest ROM')
    check_module('rp2040-boot', files)
    return files


def ndk_notices(cores):
    if 'nokiageos' in cores or not set(cores) - JAVA_ONLY - {PMB}:
        return {}
    pins = geos_inputs.manifest()
    expected = {f'licenses/ndk-r28c-{name}.txt': pins[f'llvm/{name}/LICENSE.TXT']
                for name in ('compiler-rt', 'libcxx', 'libcxxabi', 'libunwind')}
    assets = read_tree(ROOT / 'engines/handheld/ndk-r28c/assets')
    if {k: sha256(v).hexdigest() for k, v in assets.items()} != expected:
        raise ValueError('Missing, changed or extra NDK r28c notice')
    return {'assets/' + k: v for k, v in assets.items()}


def staged(cores, tool):
    cores = tuple(cores)
    files = {GPL: gpl_text(), **ndk_notices(cores)}
    for core in cores:
        if core == PMB:
            files.update(pmb_stage.apk_files(BUILD / stage_name(core), tool or 'readelf'))
            continue
        if core == 'wp7':
            source = ROOT / 'engines/winphone/bridge/src/portable'
            assets = read_tree(source / 'assets')
            if {'assets/' + k: sha256(v).hexdigest() for k, v in assets.items()} != {WP7_NOTICE: WP7_CREDIT}:
                raise ValueError('WP7 standalone assets or notice mismatch')
            files[WP7_NOTICE] = assets['licenses/wp7-portable.txt']
            continue
        root = BUILD / stage_name(core)
        binary = f'{ABI}/{library(core)}'
        folder = root / 'jniLibs'
        if {p.relative_to(folder).as_posix() for p in folder.rglob('*') if p.is_file()} != {binary}:
            raise ValueError(f'Expected only {binary} in {folder}')
        if core in ISOLATED:
            verifier = ISOLATED[core]
            verifier.check(root, readelf(tool))
            files['lib/' + binary] = (folder / binary).read_bytes()
            files.update({name: (root / name).read_bytes() for name in verifier.FILES})
            continue
        if core in RUNNERS:
            linux_stage.check(core, root, readelf(tool))
            files['lib/' + binary] = (folder / binary).read_bytes()
            notice = f'assets/licenses/{core}-portable.txt'
            files[notice] = (root / notice).read_bytes()
            continue
        files['lib/' + binary] = check_elf(core, folder / binary, tool)
        assets = read_tree(root / 'assets')
        expected = {'licenses/' + name: value for name, value in NOTICES[core].items()}
        if {k: sha256(v).hexdigest() for k, v in assets.items()} != expected:
            raise ValueError(f'{core}: notice or staged asset mismatch')
        files.update({'assets/' + k: v for k, v in assets.items()})
        if core == 'gameking':
            for name, digest in [('assets/microvision/catalog.xml', MICROVISION_LIST),
                                 ('assets/vsmile-cart-crcs.txt', VSMILE_LIST),
                                 ('assets/leapster-cart-crcs.txt', LEAPSTER_LIST)]:
                data = (ROOT / 'engines/gameking/bridge/src/main' / name).read_bytes()
                if sha256(data).hexdigest() != digest:
                    raise ValueError(f'Unexpected software list {name}')
                files[name] = data
        if core == 'picosystem':
            files.update({'assets/' + k: v for k, v in guest_files().items()})
    return files


def check_tiger_resources(archive):
    """Check the three standalone Tiger shelves without bundling player inputs."""
    vector, headset, gamecom = [], [], []
    external = {'tbatmana', 'rzbatfor', 'rztoshden', 'rzindy500'}
    regions = {'n81.program', 'n81.melody', 'ml4', '12_02.program', '12_02.melody', '10_22'}
    for item in archive.infolist():
        name = item.filename.rsplit('/', 1)[-1].casefold()
        stem = name.split('.', 1)[0]
        if (item.filename == 'assets/platform-history/tigerlcd.json'
                and sha256(archive.read(item)).hexdigest() == TIGER_HISTORY):
            continue
        if stem in external or name in regions or stem == 'tigerlcd':
            raise ValueError(f'Unexpected Tiger player input or cabinet art: {item.filename}')
        if (name in {'internal.bin', 'external.bin', 'gamecom.zip', 'gamecom.sram'}
                or name.endswith('.tgc')):
            raise ValueError(f'Unexpected Tiger Game.com firmware, cartridge or save: {item.filename}')
        if stem == 'sticker_tigerlcd':
            vector.append(item)
        if stem == 'sticker_rzone':
            headset.append(item)
        if stem == 'sticker_gamecom':
            gamecom.append(item)
    # aapt2 compiles the XML. The source hash is pinned in the Gradle preflight.
    if len(vector) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_tigerlcd\.xml', vector[0].filename):
        raise ValueError('Expected only the Tiger LCD vector')
    with archive.open(vector[0]) as data:
        if data.read(4) != b'\x03\x00\x08\x00':
            raise ValueError('Expected compiled Tiger LCD XML')
    if (len(headset) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_rzone\.webp', headset[0].filename)
            or sha256(archive.read(headset[0])).hexdigest() != RZONE_STICKER):
        raise ValueError('Missing or changed R-Zone sticker')
    if (len(gamecom) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_gamecom\.webp', gamecom[0].filename)
            or sha256(archive.read(gamecom[0])).hexdigest() != GAMECOM_STICKER):
        raise ValueError('Missing or changed Tiger Game.com sticker')


def check_educational_resources(archive):
    expected = {'sticker_vsmile': VSMILE_ART, 'sticker_leapster': LEAPSTER_ART}
    stickers = {name: [] for name in expected}
    for item in archive.infolist():
        leaf = item.filename.rsplit('/', 1)[-1].casefold()
        base = leaf.split('.', 1)[0]
        if base in stickers:
            stickers[base].append(item)
        if (leaf.endswith('.leapster') or leaf == 'leapster.system' or leaf.startswith('leapster-v1-') or
                leaf.startswith(('leapster', '152-', '155-')) and leaf.endswith(('.bin', '.zip', '.nv')) or
                item.filename.casefold().startswith(('assets/leapster/', 'assets/leapster2/'))):
            raise ValueError(f'Unexpected Leapster player data {item.filename}')
        if (leaf.endswith(('.vsmile', '.u3')) or leaf.startswith('vsmile_v') or
                leaf in ('vsmile.zip', 'vsmile.bin', 'vsmile.nv', 'vsmile.sram') or
                item.filename.casefold().startswith('assets/vsmile/')):
            raise ValueError(f'Unexpected V.Smile player data {item.filename}')
    for name, digest in expected.items():
        images = stickers[name]
        if (len(images) != 1 or not re.fullmatch(r'res/drawable[^/]*/' + name + r'\.webp', images[0].filename)
                or sha256(archive.read(images[0])).hexdigest() != digest):
            raise ValueError(f'Missing or changed {name}')


def check_samd_resources(archive, boards):
    for core in boards:
        sticker = f'sticker_{core}.webp'
        matches = [i for i in archive.infolist()
                   if i.filename.rsplit('/', 1)[-1].casefold().split('.')[0] == sticker[:-5]]
        if (len(matches) != 1 or not matches[0].filename.startswith('res/drawable') or
                not matches[0].filename.endswith('/' + sticker) or
                sha256(archive.read(matches[0])).hexdigest() != SAMD[core]):
            raise ValueError(f'{core}: missing or changed device artwork')
    for name in archive.namelist():
        if name.rsplit('/', 1)[-1].casefold() in {'sd.img', 'flash.bin', 'game.bin', 'gm0.c', 'gm0.zip'}:
            raise ValueError(f'Unexpected SAMD21 save, game or private source: {name}')


def check_zodiac_resources(archive, verified=()):
    artwork = []
    for item in archive.infolist():
        path = item.filename.casefold()
        leaf = path.rsplit('/', 1)[-1]
        if leaf.split('.', 1)[0] == 'sticker_zodiac':
            artwork.append(item)
        if (path.startswith(('assets/zodiac/', 'assets/ecliptic/')) or
                (path.startswith('assets/palm/') and item.filename not in verified) or
                leaf.endswith(('.prc', '.pdb', '.armz', '.armc')) or
                leaf in ('zodiac.rom', 'zodiac.zip', 'scummvm.zip', 'ecliptic', 'zodiac.bin')):
            raise ValueError(f'Unexpected Zodiac player input {item.filename}')
    if (len(artwork) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_zodiac\.webp', artwork[0].filename)
            or sha256(archive.read(artwork[0])).hexdigest() != ZODIAC_ART):
        raise ValueError('Missing or changed Zodiac device artwork')


def check_wince_resources(archive, cores):
    if not cores:
        return
    for name in archive.namelist():
        path = name.casefold()
        if (path.startswith(('assets/pocketpc/', 'assets/gizmondo/', 'assets/portable/',
                             'assets/registry/', 'assets/cargo/')) or
                path.endswith(('.crate', '.xap', '.cab', '.exe', '/cargo.lock', '/cargo.toml'))):
            raise ValueError(f'Unexpected WinCE input {name}')
    for core in cores:
        stem = 'sticker_' + core
        matches = [i for i in archive.infolist()
                   if i.filename.rsplit('/', 1)[-1].split('.', 1)[0].casefold() == stem]
        if (len(matches) != 1 or not matches[0].filename.startswith('res/drawable') or
                not matches[0].filename.endswith('.webp') or
                sha256(archive.read(matches[0])).hexdigest() != WINCE_ART[core]):
            raise ValueError(f'Unexpected or missing {core} sticker')


def check_wp7_resources(archive, verified=()):
    art = []
    for info in archive.infolist():
        path = info.filename.casefold()
        leaf = path.rsplit('/', 1)[-1]
        if leaf.split('.', 1)[0] == 'sticker_wp7':
            art.append(info)
        if (path.startswith(('assets/wp7/', 'assets/wpr/', 'assets/licenses/wp7/')) or
                leaf in ('engine.apk', 'portable-settings.bin', 'assemblies.blob', 'wp7.txt') or
                leaf.endswith(('.xap', '.ccgame')) or
                (leaf.endswith('.dll') and not (path.startswith('assets/patch/') and info.filename in verified)) or
                leaf.startswith(('libmonodroid', 'libmonosgen', 'libxamarin', 'libwp7', 'libwpr'))):
            raise ValueError(f'Unexpected WP7 runtime or game {info.filename}')
    if (len(art) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_wp7\.webp', art[0].filename)
            or sha256(archive.read(art[0])).hexdigest() != WP7_ART):
        raise ValueError('Missing or changed WP7 device artwork')


def check_gamepark_resources(archive, selected):
    artwork = dict(GAMEPARK_ART) if 'gp2x' in selected else {}
    for core in selected:
        artwork.update(PHONES.get(core, {}))
    for name in archive.namelist():
        path = name.casefold()
        leaf = path.rsplit('/', 1)[-1]
        if (path.startswith(('assets/gp2x/', 'assets/maemo/', 'assets/meego/',
                             'assets/motoezx/', 'assets/motomagx/')) or
                leaf.startswith(('libgp2x_', 'libqemu')) or
                leaf in {'gph.legacy', 'phone.legacy', 'payload.zip', 'moto.files', 'motoezx-kernel', 'phone-kernel',
                         'motoezx.img', 'motomagx.img', 'sailfish.img'} or
                leaf.endswith(('.deb', '.mpkg', '.pep', '.mgx', '.motostate', '.mot')) or
                leaf in {'card.pkg', 'gph.files', 'board.dtb', 'kernel', 'phones.img', 'boot.img'} or
                leaf.endswith(('.gpe', '.gph', '.gphstate', '.qcow2'))):
            raise ValueError(f'Unexpected GamePark input {name}')
        for core, models in PHONES.items():
            if core not in selected and any(leaf.split('.')[0] == 'sticker_' + model for model in models):
                raise ValueError(f'Unexpected GamePark phone artwork {name}')
    for model, expected in artwork.items():
        stem = 'sticker_' + model
        matches = [i for i in archive.infolist()
                   if i.filename.rsplit('/', 1)[-1].split('.', 1)[0].casefold() == stem]
        if (len(matches) != 1 or not re.fullmatch(r'res/drawable[^/]*/' + stem + r'\.webp', matches[0].filename)
                or sha256(archive.read(matches[0])).hexdigest() != expected):
            raise ValueError(f'Missing or changed GamePark device artwork for {model}')


def check_exen_resources(archive):
    artwork = []
    for item in archive.infolist():
        name = item.filename.rsplit('/', 1)[-1].casefold()
        if name in ('gensimu.exe', 'eeprom.dat', 'eeprom.bin') or name.endswith(('.exn', '.exnstate')):
            raise ValueError(f'Unexpected ExEn player input {item.filename}')
        if name.split('.', 1)[0] == 'sticker_exen':
            artwork.append(item)
    if (len(artwork) != 1 or not re.fullmatch(r'res/drawable[^/]*/sticker_exen\.webp', artwork[0].filename)
            or sha256(archive.read(artwork[0])).hexdigest() != EXEN_ART):
        raise ValueError('Missing or changed ExEn device artwork')


def check_linux_resources(archive, runners):
    for core in runners:
        base = 'sticker_' + core
        matches = [i for i in archive.infolist()
                   if i.filename.rsplit('/', 1)[-1].split('.', 1)[0].casefold() == base]
        if (len(matches) != 1 or not re.fullmatch(r'res/drawable[^/]*/' + base + r'\.xml', matches[0].filename)
                or not matches[0].file_size):
            raise ValueError(f'Missing or unexpected standalone {core} vector')
    if runners:
        for path in archive.namelist():
            name = path.rsplit('/', 1)[-1].casefold()
            if ((name.startswith('libzaurus_') and name != library('zaurus')) or
                    name in ('frond.apk', 'nand.bin', 'nand.img', 'disk.img', 'rootfs.img', 'zimage') or
                    path.casefold().startswith(('assets/didj/', 'assets/zaurus/'))):
                raise ValueError(f'Unexpected Linux guest input {path}')


class ReleaseResources:
    """Expose optimized drawables by resource name without changing the APK.

    AAPT2 shortens paths during release packaging. Resolve each sticker through
    resources.arsc and retain all physical paths for private payload checks.
    """
    def __init__(self, archive, dump):
        self.archive = archive
        self.aliases = {}
        self.targets = {}
        entries = archive.namelist()
        if entries.count('resources.arsc') != 1:
            raise ValueError('Expected a single Android resource table')
        seen = set()
        name = None
        for line in dump.splitlines():
            if line.startswith('    resource '):
                match = re.fullmatch(r'    resource 0x[0-9a-f]+ drawable/(sticker_[a-z0-9_]+)', line)
                name = match[1] if match else None
                if name and name in seen:
                    raise ValueError(f'Repeated sticker resource {name}')
                if name:
                    seen.add(name)
            elif name and line.strip():
                item = re.fullmatch(r'      \((nodpi)?\) \(file\) (res/[^/\s]+\.(xml|webp))( type=XML)?', line)
                if not item or name in self.aliases:
                    raise ValueError(f'Unexpected release sticker configuration for {name}')
                density, path, suffix, kind = item.groups()
                if ((density, suffix, kind) not in [(None, 'xml', ' type=XML'), ('nodpi', 'webp', None)]
                        or entries.count(path) != 1 or path in self.targets):
                    raise ValueError(f'Invalid packaged sticker for {name}')
                alias = f'res/drawable{"-nodpi" if density else ""}/{name}.{suffix}'
                if alias in entries:
                    raise ValueError(f'Physical and optimized sticker collision for {name}')
                self.aliases[name] = alias
                self.targets[path] = alias
        if not seen or seen != self.aliases.keys():
            raise ValueError('Missing optimized sticker files')
        self.logical = {alias: path for path, alias in self.targets.items()}

    def namelist(self):
        return self.archive.namelist() + list(self.logical)

    def infolist(self):
        records = self.archive.infolist().copy()
        for alias, path in self.logical.items():
            item = copy(self.archive.getinfo(path))
            item.filename = alias
            records.append(item)
        return records

    def open(self, name):
        if not isinstance(name, str):
            name = name.filename
        return self.archive.open(self.logical.get(name, name))

    def read(self, name):
        with self.open(name) as f:
            return f.read()


def check_apk(path, files, mixed, *, providers=(), optimized=False):
    check_paths(path, ('lib/', 'assets/licenses/', 'assets/rp2040/', 'assets/microvision/',
                       'assets/nokiageos/', 'assets/pmb887x/'))
    with ZipFile(path) as package:
        z = package
        if optimized:
            dump = subprocess.check_output(['aapt2', 'dump', 'resources', path], text=True)
            z = ReleaseResources(package, dump)
        entries = set(z.namelist())
        for entry in entries:
            if entry.casefold().startswith('assets/licenses/ndk-r28c-') and entry not in files:
                raise ValueError(f'Unexpected NDK notice {entry}')
        for name, data in files.items():
            if name not in entries or z.read(name) != data:
                raise ValueError(f'{path}: missing or changed {name}')
        if f'lib/{ABI}/{library("gameking")}' in files:
            art = 'assets/licenses/gameking-art.txt'
            allowed = {GAMEKING_ART, MAME_ART} if mixed else {GAMEKING_ART}
            if art not in entries or sha256(z.read(art)).hexdigest() not in allowed:
                raise ValueError(f'{path}: missing or changed {art}')
            if not mixed:
                for entry in entries:
                    if entry.casefold().endswith(('.pocketstate', '.gamekingstate')):
                        raise ValueError(f'Unexpected handheld state file {entry}')
                check_tiger_resources(z)
                check_educational_resources(z)
        if not mixed and f'lib/{ABI}/{library("zodiac")}' in files:
            # Only joint.py supplies pinned Palm and Symbian peers in this exact-byte map.
            check_zodiac_resources(z, files)
        handhelds = [c for c in ('gp2x', *PHONES) if f'lib/{ABI}/{library(c)}' in files]
        if not mixed and handhelds:
            check_gamepark_resources(z, handhelds)
        if not mixed and f'lib/{ABI}/{library("exen")}' in files:
            check_exen_resources(z)
        boards = [c for c in SAMD if f'lib/{ABI}/{library(c)}' in files]
        if boards and not mixed:
            check_samd_resources(z, boards)
        if not mixed:
            check_linux_resources(z, [c for c in RUNNERS if f'lib/{ABI}/{library(c)}' in files])
            check_wince_resources(z, [c for c in WINCE if f'lib/{ABI}/{library(c)}' in files])
            java_players = [c for c in PHONES if c in handhelds]
            if f'lib/{ABI}/{library("bada")}' in files:
                java_players.append('bada')
            pmb_stage.check_apk(z, files)
            if f'lib/{ABI}/{library(PMB)}' in files:
                java_players.append(PMB)
            for core, verifier in ISOLATED.items():
                selected = f'lib/{ABI}/{library(core)}' in files
                verifier.check_apk(z, selected)
                if selected:
                    java_players.append(core)
            if WP7_NOTICE in files:
                check_wp7_resources(z, files)
                java_players.append('wp7')
            elif WP7_NOTICE in entries:
                raise ValueError('Unexpected WP7 notice')
            portable_dex.verify(z, java_players, providers=providers)
        libraries = {library(core) for core in ([*JNI, *WINCE, *PIE] if mixed else selections())
                     if core not in JAVA_ONLY}
        guest = 'assets/rp2040/guest.rom' in files
        for name in entries:
            if name.endswith('/'):
                continue
            module = name.rsplit('/', 1)[-1].casefold()
            if name not in files and (module in libraries or
                                      guest and name.casefold().startswith('assets/rp2040/')):
                raise ValueError(f'{path}: unexpected portable component {name}')
            if not mixed and name not in files and (module in LEGACY_LIBS or name.casefold().startswith(LEGACY_ASSETS)):
                raise ValueError(f'{path}: private component in isolated candidate {name}')
    if mixed:
        print('Mixed private build. Legacy component exclusions were not applied.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    output = commands.add_parser('export', help='Write a new standalone source ZIP')
    output.add_argument('dest', type=Path)
    output.add_argument('--symbian', type=Path, help='Directory holding locked Dynarmic and Boost ZIPs')
    check = commands.add_parser('verify', help='Verify an isolated source ZIP or selected stages and APK')
    check.add_argument('--sources', type=Path)
    check.add_argument('--staged', action='store_true', help='Verify the builder outputs before assembly')
    check.add_argument('--apk', type=Path, help='Compare an actual APK with the staged files')
    check.add_argument('--readelf', type=Path)
    check.add_argument('--mixed', action='store_true', help='Allow private legacy components in a tester APK')
    for cmd in (check, output):
        options = selections() + ([PMB] if cmd is check else [])
        cmd.add_argument('--core', choices=options, action='append',
                         help='Repeat for a subset. Default is the shared portable target. Siemens requires an explicit stage.')
    args = parser.parse_args()
    cores = list(dict.fromkeys(args.core or selections()))
    try:
        if args.command == 'export':
            export(cores, args.dest, args.symbian)
            return
        if args.mixed and not args.apk:
            parser.error('--mixed only applies to an explicit private APK')
        if not (args.sources or args.staged or args.apk):
            parser.error('Select --sources, --staged or --apk')
        if args.sources and PMB in cores:
            parser.error('Check separate Siemens sources with tools/pmb887x-probe/kit.py verify')
        if args.sources:
            files = verify_zip(cores, args.sources)
            print(f'Verified {len(files)} standalone source inputs for {", ".join(cores)}')
        if args.staged or args.apk:
            files = staged(cores, args.readelf)
            if args.apk:
                check_apk(args.apk, files, args.mixed)
                print(f'{args.apk}: all selected stages match')
    except (OSError, ValueError, BadZipFile, subprocess.CalledProcessError) as exc:
        parser.error(str(exc))


if __name__ == '__main__':
    main()
