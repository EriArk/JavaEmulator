# SPDX-License-Identifier: GPL-3.0-only
"""Select the complete offline iPhone rebuild after the historical platform merge."""
from hashlib import file_digest, sha256
from io import BytesIO
import json
import os
from pathlib import Path
import shutil
import stat
import sys
from zipfile import ZipFile

import restore_platform as platform

ROOT = platform.ROOT
sys.path.insert(0, str(ROOT / 'engines/iphone'))
sys.path.insert(0, str(ROOT / 'tools/iphone-probe'))
import cargo_cache
import offline
from offline import check

PREFIX = 'supplements/iphone-16k/'
REPORT = PREFIX + 'inventory.json'
BASE = 'supplements/' + offline.SUPPLEMENT
# Restored Beta 1, the two templates, nine patches, Android host and locked Boost.
# Hash the entire freshly restored source tree before native compilation.
CHECKOUT_SHA256 = '1271b71208acdb93c8ef651b670e34d30f14e4cff706b3db70276f3003c7796e'
RECIPE = (
    *('engines/iphone/' + name for name in (
        'arguments.patch', 'compatibility.patch', 'sdl-host.patch', 'dynarmic.patch',
        'armv7.patch', 'arm64-halt.patch', 'playback.patch', 'display.patch', 'opensl-pause.patch',
        'openal-archive.patch', 'android_host.rs', 'build-core.sh', 'build-sdl.sh',
        'offline.py', 'prepare.py', 'tests/check_sdl_rebuild.py')),
    'tools/iphone-probe/cargo-inputs.sha256', 'tools/iphone-probe/cargo_cache.py',
    'tools/iphone-probe/cargo_graph.py',
)
RECIPE_SHA256 = '1965a8d8f1ee3f51ea7f16f8f90e0013c2bd7576812d3136dacfee3ee881eb68'
# The optional bundle extends the written pair only after the unchanged stage checks.
CREDIT_RECIPE = {
    'tools/iphone-probe/credits.py': '123d79bee6e2f3dc37d5f36c905b115150318c0a2a0b24f8433e856062ec135a',
    'tools/iphone-probe/notice-inputs.sha256': 'e7f89fd232462ee35d2dd7d79e5c6947d46331878d4440f9600e271deade466c',
    'tools/iphone-probe/bindings_notices.py': 'f81e1cedd54f1ab2d1faef277ba4e991fcb55f58e1b625c20f256ec02e328ccf',
}
CREDIT_INPUTS = {
    check.PREFIX + 'assets/licenses/iphone/SDL-yuv2rgb.txt':
        'f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18',
    check.PREFIX + 'assets/licenses/iphone/OpenAL-Soft-BSD-3Clause.txt':
        'b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff',
    check.PREFIX + 'assets/licenses/iphone/Khronos-GL-registry.txt':
        'a09477db54103cef8f5c3bc9c6b4f64c746cd153c50160278f77c4a2a01bc681',
    check.PREFIX + 'assets/licenses/iphone/gl-rs-2015.txt':
        '7eb15307bafc2e83b48490a5a4f1024f860d00c98b173fb5b8fa11e4e6692a31',
    check.PREFIX + 'assets/licenses/iphone/gl-rs-2015-2016.txt':
        'b185f94aadadfc7d2ddcb32b94c39d84e38cbcef2d8b6ee603ad4d0072802d94',
}


def regular(path):
    if not stat.S_ISREG(path.lstat().st_mode):
        raise ValueError(f'Expected a regular iPhone build file: {path}')
    return path


def checkout_digest(root):
    """Exclude only the output trees and generated toolchain of the two build scripts."""
    entries = {}
    for directory, dirs, files in os.walk(root):
        folder = Path(directory)
        if folder == root:
            dirs[:] = [name for name in dirs if name not in ('android-sdl', 'target')]
        if any((folder / name).is_symlink() for name in dirs):
            raise ValueError(f'Linked iPhone source directory in {folder}')
        for name in files:
            path = regular(folder / name)
            key = path.relative_to(root).as_posix()
            if key != 'abyss-toolchain.cmake':
                with path.open('rb') as stream:
                    entries[key] = file_digest(stream, 'sha256').digest()
    result = sha256()
    for key, digest in sorted(entries.items()):
        result.update(key.encode() + b'\0' + digest)
    return result.hexdigest()


def candidate(inputs, stage, checkout, snapshot):
    if stage.is_symlink() or not stage.is_dir() or snapshot.resolve().is_relative_to(stage.resolve()):
        raise ValueError('Expected a separate iPhone stage directory')
    for output in check.OUTPUTS.values():
        path = regular(checkout / output)
        if path.resolve() != checkout.resolve() / output:
            raise ValueError(f'Linked iPhone build path: {path}')
    def copy_member(src, dest):
        path = Path(src)
        if check.PREFIX + path.relative_to(stage).as_posix() not in inputs:
            raise ValueError(f'Unexpected iPhone stage file: {path}')
        return shutil.copyfile(regular(path), dest, follow_symlinks=False)

    # Copy only known paths into private scratch. Preserve links so check_stage rejects them.
    shutil.copytree(stage, snapshot, symlinks=True, copy_function=copy_member)
    names = [name for name in inputs if name.startswith(check.PREFIX)]
    # These members can come from different historical layers. Give the existing
    # rebuild checks their final merged view without creating another platform ZIP.
    with ZipFile(BytesIO(), 'w') as reference:
        for name in names:
            archive, entry = inputs[name]
            reference.writestr(name, archive.read(entry))
        offline.resources(reference, checkout)
        check.check_stage(reference, snapshot, checkout)
    check.prepare.check_sdl(snapshot / check.SDL, snapshot / check.CORE)
    check.check_core(snapshot / check.CORE)
    return {name: snapshot / name.removeprefix(check.PREFIX) for name in names}


def select(inputs, sources, snapshot, stage, checkout, boost, cargo, *, credit_bundle=None):
    if BASE not in sources or any(name.startswith(PREFIX) for name in sources):
        raise ValueError('Missing Beta 1 source supplement or conflicting iPhone sources')
    selected = candidate(inputs, stage, checkout, snapshot)
    if checkout_digest(checkout) != CHECKOUT_SHA256:
        raise ValueError('Unexpected patched iPhone source tree')
    recipe = {name: regular(ROOT / name).read_bytes() for name in RECIPE}
    if platform.kit.runtime.digest(recipe) != RECIPE_SHA256:
        raise ValueError('Review the changed iPhone patches and build scripts')
    if credit_bundle is not None:
        for name, digest in CREDIT_RECIPE.items():
            path = regular(ROOT / name)
            if path.resolve() != ROOT.resolve() / name:
                raise ValueError(f'Linked iPhone credit source: {name}')
            recipe[name] = cargo_cache.checked(path.read_bytes(), digest, name)
    extras = {PREFIX + name: data for name, data in recipe.items()}
    extras.update({PREFIX + 'templates/' + name: data for name, data in offline.templates(checkout).items()})
    pins = {name: sha256(data).hexdigest() for name, data in extras.items()}
    lock = (offline.BUILDER / 'platform-archives.sha256').read_text().splitlines()
    pins[BASE], = [line.split()[0] for line in lock if line.split()[1] == offline.SUPPLEMENT]

    def include(name, path, digest):
        platform.check_pin(regular(path), digest)
        extras[PREFIX + name] = path
        pins[PREFIX + name] = digest

    components = json.loads((ROOT / 'engines/symbian/source-lock.json').read_text())['components']
    headers, = [item for item in components if item['path'] == 'src/external/ext-boost']
    include(headers['archive'], boost, headers['sha256'])
    for name, digest, _ in cargo_cache.archives(cargo_cache.packages(checkout)):
        include('cargo/' + name, cargo / name, digest)

    input_pins = {name: sha256(path.read_bytes()).hexdigest() for name, path in selected.items()}
    if credit_bundle is not None:
        import bindings_notices
        import credits
        # The supplied bundle stays closed to everything except SDL and OpenAL.
        # Derive the GL notices from the same archives included in the source ZIP.
        additions = credits.verified_inputs(checkout, credit_bundle, inputs)
        bindings = {credits.PREFIX + name: data
                    for name, data in bindings_notices.originals(checkout, cargo).items()}
        destinations = {name.casefold() for name in bindings}
        if any(name.casefold() in destinations for name in inputs) or not bindings.keys().isdisjoint(additions):
            raise ValueError('An iPhone binding credit would replace an existing input')
        additions.update(bindings)
        if {name: sha256(data).hexdigest() for name, data in additions.items()} != CREDIT_INPUTS:
            raise ValueError('Unexpected iPhone credit paths or contents')
        selected.update(additions)
        input_pins.update(CREDIT_INPUTS)
    inputs.update(selected)
    sources.update(extras)
    return {'checkout_sha256': CHECKOUT_SHA256, 'sources': pins, 'inputs': input_pins}


def verify(path, pins, prefix=PREFIX):
    """Check what was actually written, including the unchanged nested source archive."""
    with ZipFile(path) as archive:
        names = set(archive.namelist())
        extra = {name for name in names if name.startswith(prefix)} - pins.keys()
        if extra:
            raise ValueError(f'Unexpected iPhone member: {min(extra)}')
        for name, expected in pins.items():
            if name not in names:
                raise ValueError(f'Missing iPhone member: {name}')
            with archive.open(name) as stream:
                if file_digest(stream, 'sha256').hexdigest() != expected:
                    raise ValueError(f'Changed iPhone member: {name}')


def record(review, sources, data, digest):
    verify(data, review['inputs'], check.PREFIX)
    review['platform_inputs_sha256'] = digest
    sources[REPORT] = (json.dumps(review, sort_keys=True, indent=2) + '\n').encode()
    return {**review['sources'], REPORT: sha256(sources[REPORT]).hexdigest()}
