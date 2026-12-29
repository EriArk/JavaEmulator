# SPDX-License-Identifier: GPL-3.0-only
"""Wrap an ordinary Roslyn game assembly and generated assets. No reference DLLs."""
import hashlib
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from tide_lights import Art, GLYPHS, assets


def package(out):
    roots = (Path('build/continuation-wp7').resolve(), Path('build/continuation-wp7-compat').resolve())
    if out.resolve().parent not in roots:
        raise ValueError('Choose a test folder directly under a WP7 test directory')
    dll = (out / 'SignalDock.dll').read_bytes()
    if dll[:2] != b'MZ':
        raise ValueError('Build SignalDock.dll first')
    GLYPHS['X'] = (17, 17, 10, 4, 10, 17, 17)
    header = Art(400, 40, '081730')
    header.text(12, 7, 2, 'SIGNAL DOCK', 'ffda7e')
    header.text(12, 26, 1, 'DRAG TO CATCH SIX SIGNALS', '87e4db')
    header.box(0, 38, 400, 2, '133d59')
    icon = Art(64, 64, '081730')
    icon.box(13, 43, 38, 6, '6aebd8')
    icon.box(19, 49, 26, 4, '133d59')
    icon.box(28, 10, 8, 22, 'ffd560')
    icon.box(21, 17, 22, 8, 'ffd560')
    icon.box(29, 18, 6, 6, 'ffffff')
    generated = assets()
    files = {'SignalDock.dll': dll, 'Content/Title.xnb': header.texture(),
             'Content/Chime.xnb': generated['Content/Chime.xnb'],
             'Content/Win.xnb': generated['Content/Clear.xnb'], 'Icon.png': icon.png()}
    files['WMAppManifest.xml'] = b'''<Deployment xmlns="http://schemas.microsoft.com/windowsphone/2009/deployment"
 AppPlatformVersion="7.1">
 <App xmlns="" Title="Signal Dock" Version="1.0.0.0" RuntimeType="XNA"
   ProductID="{5b80223d-8d03-42f7-b631-fc39396d125b}" Author="AbyssME" Publisher="AbyssME">
   <IconPath>Icon.png</IconPath><Tasks><DefaultTask Name="_default"/></Tasks>
 </App>
</Deployment>'''
    files['AppManifest.xaml'] = b'''<Deployment xmlns="http://schemas.microsoft.com/client/2007/deployment"
 EntryPointAssembly="SignalDock" EntryPointType="SignalDock.Harbor" RuntimeVersion="4.0.50826.0">
 <Deployment.Parts><AssemblyPart Source="SignalDock.dll"/></Deployment.Parts>
</Deployment>'''
    dump = out / 'signal'
    dump.mkdir()
    path = dump / 'game.xap'
    with ZipFile(path, 'x') as z:
        for name, data in files.items():
            info = ZipInfo(name, (2026, 12, 30, 0, 0, 0))
            info.create_system = 3
            z.writestr(info, data, compress_type=ZIP_DEFLATED)
    with ZipFile(path) as z:
        assert z.testzip() is None and z.read('SignalDock.dll') == dll
        assert [name for name in z.namelist() if name.lower().endswith('.dll')] == ['SignalDock.dll']
    print('SignalDock.dll', hashlib.sha256(dll).hexdigest())
    print('Signal Dock XAP', hashlib.sha256(path.read_bytes()).hexdigest())


if __name__ == '__main__':
    package(Path(sys.argv[1]))
