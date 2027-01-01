#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Independently check the experimental touchHLE gles20 generator inputs, offline."""
import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tarfile
import tomllib
import xml.etree.ElementTree as ET

# Evidence for a single pair of build.rs and lib.rs files. Never used in selection.
BINDINGS = Path('src/gles/gl_bindings')
ORIGINAL = (
    'd7d5fc8b78ffca2826fce651e0cf04d18a5886980c6380a282b2d7ba55b22ae5',
    'c0e80a076a4475ebe49c493670de3e7e1bb77b5137c19b317b492f35a819907b',
)
EXPERIMENT = (
    '5fc0325c07e84e261707a54e707b8757d7ae7f74dd109f1456c267e16d285401',
    '2924104e06c3a30f9c9f6550a5c067f4c9890b12ad9dee1fa17e384f9af91395',
)
CARGO_LIST = 'f31a36a945a02b14c675d9cb335789884b4b45627f6c4b72a92a55b0ef637ebe'
REGISTRY = 'registry+https://github.com/rust-lang/crates.io-index'
DISCARD = 'GL_EXT_discard_framebuffer'
# Independent line scan of gl.xml 37212-37671, 37672-38103 and 43716-43723.
NAMES_SHA256 = '4c537265ec62da81cab7c533600f5fdac0e2e51a16d47cd8cc3f4b009f2c0717'
# Keep these independent of the assembler, the extractor and their byte offsets.
NOTICES = {
    'SDL-yuv2rgb.txt': 'f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18',
    'OpenAL-Soft-BSD-3Clause.txt': 'b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff',
    'Khronos-GL-registry.txt': 'a09477db54103cef8f5c3bc9c6b4f64c746cd153c50160278f77c4a2a01bc681',
    'gl-rs-2015.txt': '7eb15307bafc2e83b48490a5a4f1024f860d00c98b173fb5b8fa11e4e6692a31',
    'gl-rs-2015-2016.txt': 'b185f94aadadfc7d2ddcb32b94c39d84e38cbcef2d8b6ee603ad4d0072802d94',
}


def read(path, digest=None):
    if path.resolve() != path.absolute() or not path.is_file():
        raise ValueError(f'Expected an unlinked regular file: {path}')
    data = path.read_bytes()
    if digest is not None and sha256(data).hexdigest() != digest:
        raise ValueError(f'SHA-256 mismatch: {path}')
    return data


def inputs(root, lab):
    # With --lab require the old pair in the reference tree and BOTH changed
    # files in the experiment. A partial checkout alone cannot stand in for it.
    def pair(folder, hashes):
        for name, digest in zip(('build.rs', 'lib.rs'), hashes, strict=True):
            read(folder / BINDINGS / name, digest)

    pair(root, EXPERIMENT if lab is None else ORIGINAL)
    if lab is not None:
        pair(lab, EXPERIMENT)
    pins = read(Path(__file__).with_name('cargo-inputs.sha256'), CARGO_LIST)
    files = {}
    for line in pins.decode('ascii').splitlines():
        digest, name = line.split()
        files[name] = read(root / name, digest)
        if lab is not None:
            other = lab / name
            if Path(name) == BINDINGS / 'Cargo.toml' or other.exists() or other.is_symlink():
                read(other, digest)
    return tomllib.loads(files['Cargo.lock'].decode())['package']


def members(cache, packages, name, version, paths):
    package, = (p for p in packages if (p['name'], p['version']) == (name, version))
    if package['source'] != REGISTRY:
        raise ValueError(f'Unexpected registry for {name}')
    stem = f'{name}-{version}'
    # Check the entire original compressed archive before reading any member.
    data = read(cache / (stem + '.crate'), package['checksum'])
    wanted = {stem + '/' + path: path for path in paths}
    found = {}
    with tarfile.open(fileobj=BytesIO(data), mode='r:gz') as archive:
        for entry in archive:
            path = wanted.get(entry.name)
            if path is None:
                continue
            if not entry.isfile() or path in found:
                raise ValueError(f'Linked, irregular or duplicate source: {entry.name}')
            with archive.extractfile(entry) as stream:
                found[path] = stream.read()
    if found.keys() != set(paths):
        raise ValueError(f'Missing {stem} sources: {sorted(set(paths) - found.keys())}')
    return found


def scopes(xml):
    """Named XML requirements for this exact Gles2 (3, 0) Core call, without aliases."""
    tree = ET.fromstring(xml)
    features = [f for f in tree.findall('feature')
                if f.get('api') == 'gles2' and f.attrib['number'] <= '3.0']
    if [(f.get('name'), f.get('number')) for f in features] != [
            ('GL_ES_VERSION_2_0', '2.0'), ('GL_ES_VERSION_3_0', '3.0')]:
        raise ValueError('Unexpected GLES feature set')
    ext, = (e for e in tree.findall('extensions/extension') if e.get('name') == DISCARD)
    if 'gles2' not in ext.attrib['supported'].split('|'):
        raise ValueError('Discard extension unavailable for gles2')
    result = {}
    for block in [*features, ext]:
        if block.find('remove') is not None:
            raise ValueError('Review removals before changing this projection')
        result[block.attrib['name']] = {
            (item.tag, item.attrib['name']) for item in block.findall('require/*')
            if item.tag in ('command', 'enum')}
    symbols = set().union(*result.values())
    declared = {('command', n.text) for n in tree.findall('commands/command/proto/name')}
    declared.update(('enum', n.attrib['name']) for n in tree.findall('enums/enum'))
    if symbols - declared:
        raise ValueError(f'Undefined registry input: {min(symbols - declared)}')
    result['union'] = symbols
    return result


def fingerprint(symbols):
    lines = ''.join(f'{kind}\t{name}\n' for kind, name in sorted(symbols))
    return sha256(lines.encode('ascii')).hexdigest()


def check_notices(notices, assets):
    if {k: sha256(v).hexdigest() for k, v in notices.items()} != NOTICES:
        raise ValueError('Changed source notice set or bytes')
    if assets is not None:
        names = {name.casefold() for name in notices}
        actual = {p.name for p in assets.iterdir() if p.name.casefold() in names}
        if actual != notices.keys():
            raise ValueError('Missing or ambiguous optional credit names')
        for name, data in notices.items():
            if read(assets / name) != data:
                raise ValueError(f'Changed credit: {name}')


def verify(root, cache, lab=None, assets=None):
    packages = inputs(root, lab)
    registry = members(cache, packages, 'khronos_api', '3.1.0', ['api/xml/gl.xml'])
    generator = members(cache, packages, 'gl_generator', '0.14.0',
                        ['generators/global_gen.rs', 'registry/mod.rs'])
    xml = registry['api/xml/gl.xml']
    notices = {
        'SDL-yuv2rgb.txt': read(root / 'vendor/SDL/src/video/yuv2rgb/LICENSE'),
        'OpenAL-Soft-BSD-3Clause.txt': read(root / 'vendor/openal-soft/BSD-3Clause'),
        'Khronos-GL-registry.txt': b''.join(xml.splitlines(True)[3:24]),
        'gl-rs-2015.txt': b''.join(generator['generators/global_gen.rs'].splitlines(True)[:13]),
        'gl-rs-2015-2016.txt': b''.join(generator['registry/mod.rs'].splitlines(True)[:13]),
    }
    check_notices(notices, assets)
    report = scopes(xml)
    if fingerprint(report['union']) != NAMES_SHA256:
        raise ValueError('Unexpected gles20 XML inputs')
    return report


def summary(symbols):
    commands = sum(kind == 'command' for kind, _ in symbols)
    return f'commands={commands} enums={len(symbols) - commands} sha256={fingerprint(symbols)}'


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, help='Patched checkout, or old reference with --lab')
    parser.add_argument('cache', type=Path, help='Original .crate directory')
    parser.add_argument('--lab', type=Path, help='Partial experiment with the binding crate')
    parser.add_argument('--assets', type=Path, help='Also compare five files in licenses/iphone/')
    args = parser.parse_args()
    try:
        report = verify(args.root, args.cache, args.lab, args.assets)
    except (OSError, ValueError, KeyError, tarfile.TarError, ET.ParseError) as error:
        parser.error(str(error))
    print('Checked five source notices and two locked crates. XML inputs only.')
    for label, items in report.items():
        print(label, summary(items))
