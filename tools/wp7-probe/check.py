# SPDX-License-Identifier: GPL-3.0-only
"""Audit the portable source inputs and generate isolated host fixtures. Run from the root."""

import hashlib
from pathlib import Path
import sys
from xml.etree import ElementTree
import zipfile

from tide_lights import build


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def check(condition, what):
    if not condition:
        raise ValueError(what)


def inputs():
    base = Path('engines/winphone')
    bridge = base / 'bridge'
    portable = bridge / 'src/portable'
    files = {p.relative_to(portable).as_posix() for p in portable.rglob('*') if p.is_file()}
    check(files == {'assets/licenses/wp7-portable.txt', 'AndroidManifest.xml',
                    'java/EngineLoader.java', 'java/Player.java', 'java/PlayerSession.java'},
          'Unexpected portable bridge inputs')
    check(all(p.suffix == '.java' for p in (base / 'portable').rglob('*') if p.is_file()),
          'Unexpected portable core inputs')
    art = Path('design-concepts/platform-stickers/wp7.webp')
    notice = portable / 'assets/licenses/wp7-portable.txt'
    gradle = (bridge / 'build.gradle').read_text()
    for path in (art, notice):
        check(digest(path) in gradle, 'Changed portable input ' + str(path))
    check("getOrElse('wpr')" in gradle and "sourceSets.main.java.srcDir 'src/wpr/java'" in gradle,
          'Check the private default')
    selection = gradle.split('if (portable) {', 1)[1].split('} else {', 1)[0]
    for token in ('src/portable/AndroidManifest.xml', 'src/portable/java', '../portable',
                  'src/portable/assets', 'jniLibs.setSrcDirs([])'):
        check(token in selection, 'Check portable source selection ' + token)
    check('build/wp7' not in selection and 'src/wpr' not in selection, 'Private inputs selected')
    app = ElementTree.parse(portable / 'AndroidManifest.xml').find('application')
    ns = '{http://schemas.android.com/apk/res/android}'
    player = 'io.github.eriark.abyssme.wp7.runtime.Player'
    activities = {a.get(ns + 'name'): a for a in app.findall('activity')}
    check(player in activities and activities[player].get(ns + 'process') == ':wp7' and
          activities[player].get(ns + 'exported') == 'false' and
          not any(name.endswith('.Open') for name in activities), 'Check the portable activity route')
    for source, activity in [('portable', player), ('wpr', player.rsplit('.', 1)[0] + '.Open')]:
        loader = (bridge / 'src' / source / 'java/EngineLoader.java').read_text()
        check(f'ENTRY = "{activity}"' in loader, 'Wrong activity in ' + source)
    check('EngineLoader.ENTRY' in (base / 'host/Wp7Launch.java').read_text() and
          'new Wp7Controls()' in (base / 'host/EngineFactory.java').read_text(), 'Shared launch route')
    for path in ('host/Wp7Controls.java', 'portable/Xna.java'):
        check('"abyssme.wp7.frames"' in (base / path).read_text(), 'Check shared FPS counter')
    java = [path for directory in (base / 'host', base / 'portable', portable / 'java')
            for path in directory.rglob('*.java')]
    for path in java:
        code = path.read_text()
        for token in ('engine.apk', 'mono.MonoPackageManager', 'DelegateLastClassLoader', 'loadLibrary(',
                      'java.net.', 'TideLights', 'Bay.Lanterns', 'PongTwo', 'SignalDock'):
            check(token not in code, 'Unexpected player dependency in ' + str(path))
    print(f'Source inventory OK for {len(java)} Java files, portable manifest, notice and sticker')


def prepare(output):
    roots = (Path('build/continuation-wp7').resolve(), Path('build/continuation-wp7-compat').resolve())
    if output.resolve().parent not in roots:
        raise ValueError('Use a new folder directly under a WP7 test directory')
    output.mkdir(parents=True)
    build(output)
    game = output / 'play/game.xap'
    with zipfile.ZipFile(game) as z:
        check(z.testzip() is None, 'Incomplete generated XAP')
        check(z.read('TideLights.dll')[:2] == b'MZ', 'Missing generated assembly')
        check(z.read('ApplicationIcon.png').startswith(b'\x89PNG'), 'Missing generated artwork')
        app = ElementTree.fromstring(z.read('WMAppManifest.xml')).find('App')
        check(app.get('RuntimeType') == 'XNA' and app.get('Title') == 'Tide Lights', 'Unexpected XAP')
        print('TideLights.dll SHA-256', hashlib.sha256(z.read('TideLights.dll')).hexdigest())
    print('Tide Lights XAP SHA-256', digest(game))


if __name__ == '__main__':
    inputs()
    if len(sys.argv) > 1:
        prepare(Path(sys.argv[1]))
