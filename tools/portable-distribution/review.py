#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare selected portable inputs in a local commit with its Git archive."""
import argparse
import ast
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import re
import subprocess
import tarfile
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[2]
ART = 'design-concepts/platform-stickers'
# Input filenames before the bridges rename them. Key by shelf so shared
# modules, replacement engines and additions can be checked independently.
WEBP = {
    9: 'gp32', 15: 'gameking', 17: 'mre', 22: 'pocketpc', 23: 'gizmondo',
    28: 'hartung', 29: 'epoch', 37: 'microvision', 38: 'brick-e23',
    42: 'rzone', 43: 'gamecom', 49: 'zodiac', 52: 'vsmile', 53: 'leapster',
    56: 'gp2x', 57: 'wiz', 58: 'caanoo', 61: 'pmb', 62: 'n9000', 63: 'maemo',
    64: 'meego', 66: 'wp7', 67: 'bada', 73: 'exen', 82: 'gamebuinometa',
    83: 'tinyarcade', 87: 'motoezx', 88: 'motomagx',
}
IMAGES = {i: f'{ART}/{name}.webp' for i, name in WEBP.items()}
IMAGES[41] = 'engines/gameking/bridge/src/main/res/drawable/sticker_tigerlcd.xml'
for number, engine in [(69, 'picosystem'), (78, 'zaurus'), (79, 'didj')]:
    IMAGES[number] = f'engines/{engine}/portable/res/drawable/sticker_{engine}.xml'

# Spot checks across directory boundaries. These do not describe a build graph.
INPUTS = {
    '': 'LICENSE app/src/main/assets/licenses/GPL-3.0.txt settings.gradle app/build.gradle '
        'app/proguard-portable.pro app/src/fdroidDebug/AndroidManifest.xml',
    'app/src/main/assets/boards/common/': 'board.html screen.js worker.js',
    'app/src/main/java/ru/playsoftware/j2meloader/':
        'applist/LibraryNavigation.java applist/LibraryQuery.java catalog/EzplusPackages.java catalog/JskyPackages.java '
        'catalog/BoardFirmware.java handheld/BoardRuntime.java handheld/BoardWebActivity.java '
        'applist/AppItem.java applist/SaveCardAction.java handheld/ManagedGameLibrary.java '
        'catalog/HandheldBackup.java catalog/SourceIdentity.java',
    # Both joint.provider_classes and the host fixture generator resolve the switch constants.
    'app/src/main/java/ru/playsoftware/j2meloader/catalog/':
        'ExternalLibrary.java LinuxPhoneDeb.java MotoEzxPackage.java MotoMagxPackage.java '
        'SailfishRpm.java SiemensFlash.java',
    'tools/': 'portable_cores.py portable_matrix.py portable_dex.py platform_catalogue.py test_portable_cores.py '
              'test_portable_matrix.py restore-symbian-sources.py test_restore_symbian_sources.py',
    'tools/resource-probe/': 'check.py',
    'tools/gp32-probe/': 'blank.py song.py yanl.py test.py setup_host.py Reserve.java Gp32RestorePair.java '
                         'Gp32SaveCardTest.java Gp32SetupTest.java',
    'tools/remote-build/': 'build-portable.sh container-build.sh portable_kit.py restore_platform.py '
                           'prepare_platform.py verify_platform.py platform-archives.sha256 test_portable_kit.py '
                           'test_prepare_platform.py test_restore_platform.py test_verify_platform.py joint.py test_joint.py joint-public.sha256 test_joint_driver.py '
                           'joint_apk.py test_joint_apk.py joint_linux.py test_joint_linux.py '
                           'Dockerfile Dockerfile.portable portable-rust.sha256 run.sh Invoke-RemoteBuild.ps1',
    'tools/portable-distribution/': 'review.py test_review.py ndk.py indirect.py test_ndk.py preview.groovy blackberry.groovy '
                                   'joint_sources.py test_joint_sources.py',
    'tools/wince-probe/': 'relink.py',
    'tools/wince-probe/fonts/': 'verify.py sfnt.py checks.py rebuild.py',
    'tools/linux-guest-probe/': 'build.sh prepare.py check.py',
    'docs/catalogue/': 'published.json tester.properties shelves.tsv',
    'design-concepts/': 'game-genre-taxonomy.json',
    'engines/': 'handheld/portable.gradle handheld/preview.gradle handheld/native/frontend.h handheld/native/checkpoint.h '
                'handheld/native/lz4-checkpoint.h symbian/source-lock.json '
                'blackberry/bridge/build.gradle tamagotchi/bridge/build.gradle '
                'webgames/assets/webgames/session.js boards/esp.sources boards/support/firmware.sources '
                'boards/support/color.sources thumby/rp2040.sources '
                'tinyarcade/native/tiny-board.h didj/native/host.cpp didj/native/android.patch '
                'zaurus/runner.cpp zaurus/disk.h zaurus/session-save.h '
                'arm/sky/arm.c arm/sky/arm.h mre/native/pack-font.py '
                'picosystem/native/flash.h picosystem/native/uf2.h exen/portable/jni/bridge.cpp '
                'arm/sky/prepare.py boards/runtime.py boards/pico.sources boards/kit.py boards/support.py boards/test_kit.py boards/verify.gradle '
                'thumby/prepare.py picopad/runtime-files.sha256 picosystem/native/frontend.c gamebuinometa/native/frontend.c '
                'gp2x/mobile/stb.sha256 gp2x/mobile/exports.map gp2x/portable/prepare.py gp2x/motorola-portable/prepare.py '
                'mre/portable/prepare.py winphone/bridge/src/portable/AndroidManifest.xml '
                'picosystem/portable/pico.patch didj/native/android.patch didj/portable/sky.patch '
                'didj/portable/sources.sha256 zaurus/portable/spitz.patch zaurus/portable/sources.sha256 '
                'pocketpc/session-clock.patch pocketpc/fmod.rs gizmondo/host.patch mre/native/pack-font.py '
                'bada/osp/sources.py bada/osp/prepare.py bada/osp/CMakeLists.txt exen/portable/notice.txt '
                'exen/portable/build-android.sh gp2x/motorola-portable/portable.patch '
                'winphone/bridge/src/portable/assets/licenses/wp7-portable.txt',
    'engines/winphone/bridge/src/portable/java/': 'PlayerSession.java Player.java EngineLoader.java',
    'engines/winphone/portable/': 'Assembly.java Bytes.java FinallyClause.java Interpreter.java LegacyRandom.java '
                                   'Screen.java Settings.java SpriteFont.java Touches.java Xap.java Xna.java',
    'engines/gameking/portable/': 'prepare.py inputs.sha256 MICROVISION.txt BRICK.txt SEGMENTS.txt '
                                  'SHARP.txt GAMECOM.txt leapster/NOTICE.txt vsmile/NOTICE.txt',
    'engines/gameking/bridge/src/': 'portable/assets/licenses/gameking-art.txt main/assets/licenses/gameking-art.txt '
                                    'main/assets/microvision/catalog.xml '
                                    'main/assets/vsmile-cart-crcs.txt main/assets/leapster-cart-crcs.txt',
    'engines/samd21/': 'bridge.gradle build.sh gamebuinometa.txt tinyarcade.txt',
    # The replacement probe checks both JNI signatures, even if a bridge disappears from ls-tree.
    'engines/pocketpc/host/': 'com/pockethle/app/NativeBridge.java',
    'engines/gizmondo/host/': 'io/github/eriark/abyssme/pocketpc/GizmondoBridge.java',
    'engines/wince-portable/': 'RELINK.md bridge.gradle build.py prepare.py workspace.py wince_sources.py notices.py '
                               'sky.c sky.h sky.rs '
                               'notices.sha256 inputs.sha256 sources.sha256 pc.lock giz.lock pc.registry giz.registry',
    'engines/rp2040-boot/': 'stage.py build.sh README.md guest.S math.S',
    'engines/webos/bridge/src/main/assets/': 'webos/mojo.js',
    'engines/espboy/assets/': 'espboy/index.html espboy/display.js espboy/player.js licenses/espboy-art.txt',
    'engines/thumby/color/assets/': 'color/index.html color/guest-fs.js color/screen.js color/worker.js '
                                    'licenses/thumby-color-art.txt',
    'engines/thumby/bridge/src/main/assets/': 'thumby/index.html thumby/runtime.js licenses/thumby-art.txt '
                                             'licenses/thumby-runtime.txt licenses/thumby-re15.txt',
}
# test_prepare_platform imports the optional candidate on Python 3.11+. Keep its Git
# recipe explicit. Never import the archived selector or follow its paths into a checkout.
IPHONE_CANDIDATE = 'tools/remote-build/iphone_candidate.py'
IPHONE_RECIPE = {
    'engines/iphone/' + name for name in (
        'arguments.patch', 'compatibility.patch', 'sdl-host.patch', 'dynarmic.patch',
        'armv7.patch', 'arm64-halt.patch', 'playback.patch', 'display.patch', 'opensl-pause.patch',
        'openal-archive.patch', 'android_host.rs', 'build-core.sh', 'build-sdl.sh',
        'offline.py', 'prepare.py', 'tests/check_sdl_rebuild.py')
} | {'tools/iphone-probe/cargo-inputs.sha256', 'tools/iphone-probe/cargo_cache.py',
     'tools/iphone-probe/cargo_graph.py'}
NEW = {
    61: 'pmb887x/portable/sources.py pmb887x/portable/assets.sha256 pmb887x/portable/Dockerfile '
        'pmb887x/portable/rom.c gp2x/launch.c',
    62: 'nokiageos/portable/prepare.py nokiageos/portable/origin.py nokiageos/portable/selection.py '
        'nokiageos/portable/plan.py nokiageos/portable/sources.sha256 nokiageos/portable/upstream.sha256 '
        'nokiageos/portable/boot16.S',
}
GRANTS = {
    'app/src/main/assets/boards/common/thumby-zero-timeout.txt': '14d9842e9467ce5948c4180091d0df2cc09e859fde9a7d3da7d4e993e18fcc40',
    'engines/webos/bridge/src/main/assets/licenses/webos-art.txt':
        '71e23705bc28e1b5bdac601cd0f6191073ce5df7fff273c2bf6c45c2f917113c',
    'engines/patch-licenses/pico-emulator.txt': '84a438709d54092b97528e5ec7062a7d8a2cfca84e5a165a6821df8301c0a7a3',
    'engines/gameking/bridge/src/main/assets/licenses/gameking-art.txt':
        '6d8aea3f7f9f7edd7fc228aa4314400a21611d59d1c2b06e145b2b35e6570c81',
    'engines/patch-licenses/didjemu.txt': '43e86cda77fdfbae61e09ea0076a55205aee1e5d2589d5b3ed0d4277b065857d',
    'engines/patch-licenses/PocketHLE.txt': '1a851dbea95a8881bd9ca9792827d54f0c66aeb59fe0e1959e15e9c4872ce988',
}
# Direct copies from Git. The joint inventory starts at the package root,
# while the separate Siemens inventory starts inside assets/.
NOTICE_SOURCES = {
    'tools/remote-build/joint-public.sha256': {
        'engines/gameking/tama/vendor/LICENSE': 'assets/licenses/TamaLIB-GPL.txt',
        'engines/tamagotchi/bridge/src/main/assets/licenses/Tamagotchi.txt': 'assets/licenses/Tamagotchi.txt',
    },
    'engines/pmb887x/portable/assets.sha256': {
        'engines/pmb887x/portable/NOTICE.txt': 'licenses/pmb887x/NOTICE.txt',
    },
}
BRIDGES = ('gp32 gameking mre pocketpc gizmondo zodiac gp2x winphone bada picosystem exen zaurus '
           'didj gamebuinometa tinyarcade pmb887x nokiageos').split()
PAYLOAD = re.compile(
    r'\.(?:apk|aab|aar|dex|jar|exe|dll|so(?:\.\d+)*|o|a|wasm|zip|7z|rar|gz|tgz|xz|tar|whl|crate|deb|'
    r'bin|[bdp]?rom|uf2|img|fdpack|qcow2|sav|sram|tgc|gxb|fxe|fpk|smc|gpe|gph|prc|pdb|armz|xap|vxp|exn|geo|'
    r'vsmile|leapster|cab|mgx|mpkg|pep|jks|keystore|\w*state)$|'
    r'/(?:kernel|zImage|brom\.c|brom_data\.h|dsp_rom\.c|reference\.properties|keystore\.properties)$', re.I)


def git(*args):
    return subprocess.check_output(['git', '--no-optional-locks', *args], cwd=ROOT,
                                   env={**os.environ, 'GIT_ALLOW_PROTOCOL': '', 'GIT_LITERAL_PATHSPECS': '1'})


def recipe_source(name):
    """Only project source files in selected build areas. No private engines or cached binaries."""
    if PAYLOAD.search(name):
        return False
    # Only select the folder regression once it exists in the requested Git tree.
    if name == 'tools/gp32-probe/Gp32FolderTest.java':
        return True
    if name.startswith('engines/'):
        parts = name.split('/')
        if len(parts) < 3:
            return False
        engine, folder = parts[1:3]
        if folder == 'host':
            return engine in BRIDGES and name.endswith('.java')
        if folder == 'bridge':
            return (engine in BRIDGES and parts[3:5] in (['src', 'main'], ['src', 'portable'], ['src', 'nokia'])
                    and name.endswith(('/AndroidManifest.xml', '.java')))
        if not ((engine in BRIDGES and folder == 'portable') or
                (engine, folder) in {('bada', 'osp'), ('gp2x', 'mobile'), ('gp2x', 'motorola-portable')} or
                engine in {'wince-portable', 'boards', 'samd21', 'handheld', 'rp2040-boot'}):
            return False
        return name.endswith(('.java', '.c', '.cpp', '.h', '.hpp', '.S', '.inc', '.def', '.txt', '.py', '.rs',
                              '.map', '.patch', '.sha256', '.sources', '.sh', '.gradle'))
    return name.startswith(('tools/nokiageos-probe/', 'tools/linux-guest-probe/', 'tools/pmb887x-probe/')) and (
        name.endswith(('.py', '.sh', '.cpp', '.c', '.h')))


def read_sample(data, requested):
    """Read only regular Git archive members. Never extract links or honor tar metadata."""
    contents = {}
    folded = set()
    with tarfile.open(fileobj=BytesIO(data), mode='r:') as tar:
        for entry in tar:
            if entry.isdir():
                continue
            name = entry.name
            if (not entry.isfile() or not entry.size or name not in requested or
                    any(s in ('', '.', '..') for s in name.split('/')) or ':' in name or '\\' in name or
                    name.casefold() in folded):
                raise ValueError(f'Unexpected archive entry {name}')
            folded.add(name.casefold())
            contents[name] = tar.extractfile(entry).read()
    check_notices(contents)
    check_iphone_recipe(contents)
    return contents


def check_iphone_recipe(contents):
    """Match the archived candidate's literal pin using engines/boards/runtime.py's digest."""
    if IPHONE_CANDIDATE not in contents or not IPHONE_RECIPE <= contents.keys():
        return  # Missing inputs are reported together by main.
    pins = [node.value for node in ast.parse(contents[IPHONE_CANDIDATE]).body
            if isinstance(node, ast.Assign) and any(isinstance(t, ast.Name) and t.id == 'RECIPE_SHA256'
                                                   for t in node.targets)]
    digest = sha256()
    for name in sorted(IPHONE_RECIPE):
        digest.update(name.encode() + b'\0' + sha256(contents[name]).digest())
    if len(pins) != 1 or not isinstance(pins[0], ast.Constant) or pins[0].value != digest.hexdigest():
        raise ValueError(f'Wrong iPhone recipe digest in {IPHONE_CANDIDATE}')


def check_notices(contents):
    """Use the archived manifests. The caller reports all missing inputs together."""
    for name, pin in GRANTS.items():
        if name in contents and sha256(contents[name]).hexdigest() != pin:
            raise ValueError(f'Wrong license notice {name}')
    for manifest, sources in NOTICE_SOURCES.items():
        if manifest not in contents:
            continue
        pins = {}
        for line in contents[manifest].decode('ascii').splitlines():
            fields = line.split()
            if len(fields) != 2 or fields[1] in pins:
                raise ValueError(f'Invalid or duplicate notice entry in {manifest}: {line}')
            pins[fields[1]] = fields[0]
        for source, member in sources.items():
            if source in contents and sha256(contents[source]).hexdigest() != pins.get(member):
                raise ValueError(f'Wrong license notice {source} for {member} in {manifest}')


def save_sample(target, contents):
    if target.exists() or target.is_symlink():
        raise ValueError(f'Choose a new checkout directory: {target}')
    with TemporaryDirectory(dir=target.parent) as scratch:
        tree = Path(scratch) / 'sample'
        for name, data in contents.items():
            path = tree / name
            path.parent.mkdir(parents=True, exist_ok=True)
            with path.open('xb') as stream:
                stream.write(data)
        tree.rename(target)


def inputs(ids):
    paths = {base + name for base, names in INPUTS.items() for name in names.split()}
    paths.add(IPHONE_CANDIDATE)
    paths.update(IPHONE_RECIPE)
    paths.update('tools/iphone-probe/' + name for name in (
        'credits.py', 'bindings_notices.py', 'notice-inputs.sha256', 'check_gles20.py'))
    paths.update('tools/remote-build/' + name for name in (
        'iphone-pair.sh', 'iphone_pair.py', 'iphone_link.py', 'prepare_platform.py'))
    paths.update('engines/iphone/' + name for name in (
        'bridge/build.gradle', 'bridge/src/main/AndroidManifest.xml',
        'host/io/github/eriark/abyssme/iphone/IphoneActivity.java',
        'host/io/github/eriark/abyssme/iphone/IphoneLibrary.java'))
    paths.update(f'engines/{name}/bridge/build.gradle' for name in BRIDGES)
    paths.add(f'{ART}/README.md')
    paths.add('engines/patch-licenses/README.md')
    paths.update(GRANTS)
    paths.update(f'engines/handheld/ndk-r28c/assets/licenses/ndk-r28c-{lib}.txt'
                 for lib in ('compiler-rt', 'libcxx', 'libcxxabi', 'libunwind'))
    for folder in ('gp32/portable', 'gameking/portable', 'mre/portable', 'zodiac/portable', 'gp2x/portable',
                   'gp2x/mobile', 'gp2x/motorola-portable', 'bada/osp', 'picosystem/portable'):
        paths.update(f'engines/{folder}/{file}' for file in ('build.sh', 'NOTICE.txt'))
    for directory in ('zaurus', 'didj'):
        paths.add(f'engines/{directory}/portable/NOTICE.txt')
    for name in ('gp32/GP32-device-art', 'mre/mre-art', 'mre/mre-unifont', 'pocketpc/pocketpc-art',
                 'gizmondo/gizmondo-art', 'gp2x/GP2X-device-art', 'gp2x/Wiz-device-art',
                 'gp2x/Caanoo-device-art', 'gp2x/MotoEZX', 'gp2x/MotoMAGX', 'gp2x/Linux-handsets'):
        folder, file = name.split('/')
        paths.add(f'engines/{folder}/bridge/src/main/assets/licenses/{file}.txt')
    for number, engine in [(61, 'pmb887x'), (62, 'nokiageos')]:
        if number in ids:
            paths.update('engines/' + p for p in NEW[number].split())
            paths.update(f'engines/{engine}/portable/{file}' for file in ('NOTICE.txt', 'build.sh'))
            paths.add(f'tools/{engine}-probe/check.py')
    if 61 in ids:
        paths.update('tools/pmb887x-probe/' + name for name in
                     ('configure.py', 'collect.py', 'kit.py', 'receipt.py', 'PhoneTest.java', 'PauseTest.java'))
        paths.update(('tools/remote-build/build-pmb.sh', 'tools/remote-build/test_pmb_build.py'))
    if 62 in ids:
        paths.update('tools/nokiageos-probe/' + name for name in
                     ('GeosProbe.java', 'GeosSetupProbe.java', 'boot-probe.S', 'diagnostic.S', 'interaction.S'))
        paths.update(('app/src/main/res/values/nokiageos.xml',
                      'app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java',
                      'app/src/main/java/ru/playsoftware/j2meloader/catalog/GeosPackage.java'))
    for manifest, sources in NOTICE_SOURCES.items():
        if manifest in paths:
            paths.update(sources)
    return paths


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('revision', nargs='?', default='HEAD')
    cli.add_argument('--sample', type=Path, help='Save inputs for offline checks in a fresh directory. '
                    'No upstream kits, APK or complete distribution. Does not run code from the revision.')
    args = cli.parse_args()
    rev = git('rev-parse', '--verify', '--end-of-options', args.revision + '^{}').decode().strip()
    if git('cat-file', '-t', rev).strip() not in (b'commit', b'tree'):
        cli.error('Pass a Git commit or tree')
    source = git('cat-file', 'blob', rev + ':tools/portable_matrix.py')
    matrix, = [ast.literal_eval(n.value) for n in ast.parse(source).body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SELECTIONS' for t in n.targets)]
    ids = set().union(*(numbers for _, numbers in matrix.values()))
    public = set(json.loads(git('cat-file', 'blob', rev + ':docs/catalogue/published.json'))['arm64'])
    print(rev, len(matrix), 'modules,', len(ids - public), 'additional shelves, already published IDs', sorted(ids & public))
    files = inputs(ids)
    roots = [f'engines/{n}' for n in BRIDGES + ['samd21', 'arm', 'handheld', 'wince-portable', 'rp2040-boot', 'boards']]
    roots += ['tools/remote-build', 'tools/portable-distribution', ART]
    roots += [f'tools/{p}-probe' for p in 'linux-guest bada exen gameking gp2x gp32 leapster moto-linux mre nokia-linux '
              'nokiageos picosystem pmb887x samd21 wince wp7 zodiac'.split()]
    tracked = set(git('ls-tree', '-rz', '--name-only', rev, '--', *roots, *sorted(files)).decode().split('\0')[:-1])
    files.update(name for name in tracked if recipe_source(name))
    requested = files | set(IMAGES.values())
    data = git('archive', '--format=tar', rev, '--', *sorted(requested & tracked))
    contents = read_sample(data, requested)
    sent = set(contents)
    print(len(files & sent), '/', len(files), 'sampled build, notice and catalogue files exported')
    print(sum(IMAGES.get(i) in sent for i in ids), '/', len(ids), 'selected shelf images exported')
    print(len(tracked), 'tracked paths screened by name')
    failures = set(files - sent)
    for path in sorted(failures):
        print('missing input', path)
    for path in sorted(p for p in tracked if PAYLOAD.search(p)):
        print('inspect tracked payload', path)
        failures.add(path)
    for number in sorted(ids | IMAGES.keys()):
        path = IMAGES.get(number)
        if number in ids and path in sent:
            continue
        status = 'exported' if path in sent else 'absent from archive'
        if path not in tracked:
            status = 'missing in commit' if path else 'unmapped'
        print(number, 'selected' if number in ids else 'outside matrix', status, path or '')
        if number in ids or number not in NEW:
            failures.add(number)
    if args.sample and not failures:
        save_sample(args.sample, contents)
    print('Static sample only. No dependency, licensing or APK acceptance.')
    return int(bool(failures))


if __name__ == '__main__':
    raise SystemExit(main())
