#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare the locked Symbian inputs or their standalone bada OSP equivalents."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZIP_STORED, ZipFile, ZipInfo

HERE = Path(__file__).resolve().parent
LOCK = HERE.parents[1] / 'symbian/source-lock.json'
INPUTS = {
    'dynarmic': '2375a96d2848401986ff65c3e5c37aeca80253f5',
    'ext-boost': '717900f94b5e9acbc69377cdeee9d7f952ff725c',
}
NOTICES = [
    'dynarmic/LICENSE.txt', 'dynarmic/externals/fmt/LICENSE.rst',
    'dynarmic/externals/mcl/LICENSE', 'dynarmic/externals/oaknut/LICENSE',
    'dynarmic/externals/robin-map/LICENSE', 'ext-boost/LICENSE_1_0.txt',
]

# The offline kit keeps the Symbian archive name. Only Dynarmic has a second form.
STANDALONE_DYNARMIC_SHA256 = '23bd61194ff298d33d1b2d43ef86938cb741e36ad15a7aa79f281dc7c27c98ff'

# A32 on ARM64 and Linux x86-64. Keep the host-only Xbyak, Zycore and Zydis
# licenses in the source kit, separate from the Android runtime notice.
_BUILD_FILES = {
    'CMakeLists.txt', 'LICENSE.txt',
    'CMakeModules/CreateDirectoryGroups.cmake',
    'CMakeModules/DetectArchitecture.cmake',
    'CMakeModules/TargetArchitectureSpecificSources.cmake',
    'externals/CMakeLists.txt',
    'externals/fmt/CMakeLists.txt', 'externals/fmt/LICENSE.rst',
    'externals/fmt/src/format.cc', 'externals/fmt/src/os.cc',
    'externals/fmt/support/cmake/JoinPaths.cmake',
    'externals/fmt/support/cmake/fmt-config.cmake.in',
    'externals/fmt/support/cmake/fmt.pc.in',
    'externals/mcl/CMakeLists.txt', 'externals/mcl/LICENSE',
    'externals/mcl/CMakeModules/CreateTargetDirectoryGroups.cmake',
    'externals/mcl/CMakeModules/mclConfig.cmake.in',
    'externals/mcl/src/CMakeLists.txt', 'externals/mcl/src/assert.cpp',
    'externals/oaknut/CMakeLists.txt', 'externals/oaknut/LICENSE',
    'externals/oaknut/oaknutConfig.cmake.in',
    'externals/robin-map/CMakeLists.txt', 'externals/robin-map/LICENSE',
    'externals/robin-map/cmake/tsl-robin-mapConfig.cmake.in',
    'externals/xbyak/CMakeLists.txt', 'externals/xbyak/COPYRIGHT',
    'externals/xbyak/cmake/config.cmake.in',
    'externals/zycore/CMakeLists.txt', 'externals/zycore/LICENSE',
    'externals/zycore/cmake/zyan-functions.cmake',
    'externals/zycore/cmake/zycore-config.cmake.in',
    'externals/zydis/CMakeLists.txt', 'externals/zydis/LICENSE',
    'externals/zydis/cmake/zydis-config.cmake.in',
    'src/dynarmic/CMakeLists.txt',
}
_SOURCE_DIRS = (
    'externals/fmt/include/', 'externals/mcl/include/', 'externals/oaknut/include/',
    'externals/robin-map/include/', 'externals/xbyak/xbyak/',
    'externals/zycore/include/', 'externals/zycore/src/',
    'externals/zydis/include/', 'externals/zydis/src/',
)


def _build_input(path):
    if path in _BUILD_FILES:
        return True
    if path.startswith(_SOURCE_DIRS):
        return path.endswith(('.h', '.hpp', '.inc', '.c'))
    if not path.startswith('src/dynarmic/'):
        return False
    # Both backends use A64 headers even in A32 mode. The ARM64 backend
    # also compiles emit_arm64_a64*.cpp and the shared a64_types.cpp.
    if path.startswith('src/dynarmic/frontend/A64/'):
        return path.rsplit('/', 1)[-1] in ('a64_types.cpp', 'a64_types.h', 'a64_location_descriptor.h')
    if path.endswith(('.h', '.inc')):
        return True
    name = path.rsplit('/', 1)[-1]
    return (name.endswith('.cpp') and not name.startswith('a64_') and
            (not name.startswith('exception_handler_') or name == 'exception_handler_generic.cpp'))


def _pin(name):
    lock = {r['path']: r for r in json.loads(LOCK.read_text())['components']}
    pin = lock['src/external/' + name]
    if pin['revision'] != INPUTS[name]:
        raise ValueError(f'Unexpected Symbian dependency revision for {name}')
    return pin


def standalone_zip(data: bytes) -> bytes:
    """Select unmodified build inputs from the original pinned Dynarmic ZIP."""
    if sha256(data).hexdigest() != _pin('dynarmic')['sha256']:
        raise ValueError('Expected the original locked Dynarmic source archive')
    output = BytesIO()
    with ZipFile(BytesIO(data)) as src, ZipFile(output, 'w') as dest:
        for name in sorted(src.namelist()):
            if _build_input(name):
                entry = ZipInfo(name, (2000, 1, 1, 0, 0, 0))
                entry.create_system = 3
                entry.external_attr = 0o100644 << 16
                dest.writestr(entry, src.read(name), compress_type=ZIP_STORED)
    result = output.getvalue()
    if sha256(result).hexdigest() != STANDALONE_DYNARMIC_SHA256:
        raise ValueError('Unexpected standalone Dynarmic source archive')
    return result


def prepare(source, target):
    for name in INPUTS:
        pin = _pin(name)
        path = source / pin['archive']
        data = path.read_bytes()
        digest = sha256(data).hexdigest()
        standalone = name == 'dynarmic' and digest == STANDALONE_DYNARMIC_SHA256
        if not standalone and digest != pin['sha256']:
            raise ValueError(f'Unexpected bada dependency {path}')
        directory = target / name
        directory.mkdir(parents=True, exist_ok=False)
        with ZipFile(BytesIO(data)) as z:
            z.extractall(directory)
        if standalone:
            # fmt lists two documentation files as IDE sources. Drop those
            # references only in the extracted build tree, keeping the ZIP pristine.
            cmake = directory / 'externals/fmt/CMakeLists.txt'
            cmake.write_bytes(cmake.read_bytes().replace(b' README.rst ChangeLog.rst', b''))
    with (target / 'bada-osp.txt').open('wb') as out:
        out.write((HERE / 'NOTICE.txt').read_bytes())
        for file in NOTICES:
            out.write(f'\n--- {file} ---\n'.encode())
            out.write((target / file).read_bytes())
            out.write(b'\n')
    print('Verified Dynarmic and Boost for bada OSP')


if __name__ == '__main__':
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
