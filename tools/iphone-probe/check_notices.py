#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check a private notice_inventory.py result without reopening any compressed archives."""
from hashlib import sha256
import json
from pathlib import Path
import re
import sys
import unittest

from notice_inventory import NOTICE, ROOT, declaration, graph

INVENTORIES = {
    # Original review, then the ES2 generator and binding include.
    'c0dfea876c0b3865a7644aae75fd5f88b1e8bcd90ca2fdb45b0784a771abb874',
    'e70b6440790b063706700d4a759c43ebf0c62c623bc51c3df7612148cf7f7107',
}


class NoticeTests(unittest.TestCase):
    def setUp(self):
        # The wrapper must be traversed before removing touchHLE names. The other
        # version of the same dependency is reachable only through a build edge.
        keys = [ROOT, ('touchHLE_wrapper', '0.3.0'), ('dep', '1.0.0'), ('dep', '2.0.0')]
        self.locked = {key: {} for key in keys}
        packages = [dict(id=str(i), name=name, version=version, authors=[], source=None,
                         license='MIT') for i, (name, version) in enumerate(keys)]
        self.nodes = [dict(id=p['id'], features=[], deps=[]) for p in packages]
        self.metadata = dict(packages=packages, resolve=dict(root='0', nodes=self.nodes))
        self.edge(0, 1, None)
        self.edge(1, 2, 'build', None)
        self.edge(0, 3, 'build')
        self.edge(2, 3, 'dev')

    def edge(self, parent, child, *kinds):
        self.nodes[parent]['deps'].append(dict(pkg=str(child), dep_kinds=[
            dict(kind=k, target=None) for k in kinds]))

    def test_reachability_and_versions(self):
        _, normal, original = graph(self.metadata, self.locked)
        self.assertEqual(normal, {('dep', '1.0.0')})
        self.edge(1, 3, None)
        _, normal, changed = graph(self.metadata, self.locked)
        self.assertEqual(normal, {('dep', '1.0.0'), ('dep', '2.0.0')})
        self.assertNotEqual(original, changed)

    def test_metadata_scope(self):
        original = graph(self.metadata, self.locked)[2]
        self.metadata['packages'][0]['manifest_path'] = '/moved/Cargo.toml'
        self.nodes.reverse()
        self.assertEqual(original, graph(self.metadata, self.locked)[2])
        self.nodes[-1]['features'].append('static')
        self.assertNotEqual(original, graph(self.metadata, self.locked)[2])

    def test_missing_kind(self):
        self.edge(3, 2)
        with self.assertRaisesRegex(ValueError, 'Missing dependency kinds'):
            graph(self.metadata, self.locked)

    def test_unrecognized_kind(self):
        self.edge(3, 2, 'normal')  # Cargo metadata encodes normal as JSON null.
        with self.assertRaisesRegex(ValueError, 'Unexpected dependency kind'):
            graph(self.metadata, self.locked)

    def test_duplicate_and_wrong_source(self):
        self.nodes.append(self.nodes[0])
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            graph(self.metadata, self.locked)
        self.nodes.pop()
        self.metadata['packages'][1]['source'] = 'changed'
        with self.assertRaisesRegex(ValueError, 'unlocked'):
            graph(self.metadata, self.locked)

    def test_declaration(self):
        self.assertEqual(declaration({'license': 'MIT / Apache-2.0 OR MIT'}), 'Apache-2.0 OR MIT')
        self.assertEqual(declaration({'license': 'MIT AND Zlib'}), 'MIT AND Zlib')

    def test_filenames(self):
        for name in ('license', 'LICENCE', 'COPYING', 'LICENSE-WHATWG', 'license-apache-2.0'):
            self.assertTrue(NOTICE.fullmatch(name))
        for name in ('libwinapi_oemlicense.a', 'licenses.rs', 'bsd.h'):
            self.assertFalse(NOTICE.fullmatch(name))


class EvidenceTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        data = (review / 'inventory.json').read_bytes()
        if sha256(data).hexdigest() not in INVENTORIES:
            raise ValueError('Unreviewed notice inventory')
        cls.data = json.loads(data)
        cls.files = {name: (review / name).read_bytes() for name in cls.data['files']}

    def test_retained_bytes(self):
        self.assertEqual({name: sha256(data).hexdigest() for name, data in self.files.items()},
                         self.data['files'])
        for prefix, count in [('cargo/', 250), ('source/', 39), ('assets/', 12)]:
            self.assertEqual(sum(n.startswith(prefix) for n in self.files), count)

    def test_archive_coverage(self):
        rows = self.data['packages']
        generated = {(r['name'], r['version']) for r in rows if r['generator']}
        normal = {(r['name'], r['version']) for r in rows if r['arm64'] == 'normal'}
        self.assertEqual((len(rows), len(generated), len(normal)), (134, 90, 78))
        self.assertFalse(normal - generated)
        self.assertIn(('windows-sys', '0.59.0'), generated - normal)
        self.assertIn(('windows-sys', '0.61.0'), normal)
        self.assertEqual({r['name'] for r in rows if not r['direct_files']}, {
            'mach_object', 'sdl2-sys', 'gl_generator', 'khronos_api',
            'winapi-i686-pc-windows-gnu', 'winapi-x86_64-pc-windows-gnu',
        })

    def test_internal_resources(self):
        # src/licenses.rs:228-276, the branch omitted by the upstream external-files test.
        guest = 'assets/touchHLE_dylibs/'
        fonts = 'assets/touchHLE_fonts/'
        for name in [guest + 'COPYING.libz', guest + 'COPYING.libxml2',
                     fonts + 'LICENSE.liberation', fonts + 'LICENSE.noto']:
            self.assertTrue(self.files[name].decode().strip())
        readme = self.files[guest + 'README.md'].decode()
        _, start, tail = readme.partition('## Original Apple license acknowledgements')
        excerpt, end, _ = tail.partition('; a copy of the GPL is included below.')
        self.assertTrue(start and excerpt.strip() and end)

    def test_dynarmic(self):
        prefix = 'source/vendor/dynarmic/'
        build = self.files['source/build.rs'].decode()
        marker, = re.findall(r'let dynarmic_license_oneline =\s*"([^"]+)";', build)
        readme = self.files[prefix + 'README.md'].decode().replace('\r\n', '\n')
        _, heading, legal = readme.partition('\nLegal\n-----\n')
        self.assertTrue(heading and marker in legal)
        summary = ' '.join(legal.split())
        externals = prefix + 'externals/'
        unmatched = {name.split('/')[0] for path, data in self.files.items()
                     if path.startswith(externals)
                     and (name := path.removeprefix(externals)).count('/') == 1
                     and ' '.join(data.decode().split()) not in summary}
        self.assertEqual(unmatched, {'mcl', 'zycore', 'zydis'})

    def test_native_credits(self):
        staged = 'assets/licenses/iphone/'
        self.assertEqual(self.files[staged + 'MPL-2.0.txt'], self.files['source/LICENSE'])
        self.assertEqual(self.files[staged + 'SDL.txt'], self.files['source/vendor/SDL/LICENSE.txt'])
        texts = [v for k, v in self.files.items() if k.startswith('assets/')]
        for name in ['src/licenses.rs', 'vendor/dynarmic/README.md',
                     'vendor/dynarmic/LICENSE.txt', 'vendor/PVRTDecompress/LICENSE.md']:
            texts.append(self.files['source/' + name])
        for row in self.data['packages']:
            if row['generator']:
                texts.extend(author.encode() for author in row['authors'])
        for credit, component, code in [
            (b'Adrien Descamps', 'SDL/src/video/yuv2rgb/LICENSE', 'SDL/src/video/yuv2rgb/yuv_rgb.c'),
            (b'Archontis Politis', 'openal-soft/BSD-3Clause', 'openal-soft/alc/alu.cpp'),
        ]:
            self.assertIn(credit, self.files['source/vendor/' + component])
            self.assertIn(credit, self.files['source/vendor/' + code])
            self.assertFalse(any(credit in text for text in texts))


if __name__ == '__main__':
    review = Path(sys.argv.pop(1))
    unittest.main()
