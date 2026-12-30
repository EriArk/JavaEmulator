# SPDX-License-Identifier: GPL-3.0-only
"""Stage only the original Tide Lights and a generated audio diagnostic."""

from hashlib import sha256
from io import BytesIO
from pathlib import Path
from struct import pack
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cli import Assembly
from tide_lights import BOOL, FIELD, FLOAT, INT, MUL, RET, STORE, THIS, TRUE, VOID, XNA, build


def audio_program():
    """Play two effects once. Draw their return values in green and blue."""
    a = Assembly('Chimes', 'Probe', 'Chimes')
    game = a.reference(XNA + '.Game', XNA + '.Game')
    time = a.reference(XNA, XNA + '.GameTime')
    color = a.reference(XNA, XNA + '.Color', True)
    device = a.reference(XNA + '.Graphics', XNA + '.Graphics.GraphicsDevice')
    content = a.reference(XNA, XNA + '.Content.ContentManager')
    sound = a.reference(XNA + '.Audio', XNA + '.Audio.SoundEffect')
    tone = a.field('tone', sound)
    started, mono, stereo = (a.field(name, BOOL) for name in ('started', 'mono', 'stereo'))

    a.method('.ctor', VOID, flags=0x1886).emit(THIS, a.call(game, '.ctor', VOID), RET)
    load = a.method('LoadContent', VOID)
    load.emit(THIS, THIS, a.call(game, 'get_Content', content), a.literal('Chime'),
              a.load(content, sound), STORE, tone, RET)

    update = a.method('Update', VOID, (time,))
    update.emit(THIS, FIELD, started).branch(TRUE, 'done')
    update.emit(THIS).number(1).emit(STORE, started)
    update.emit(THIS, THIS, FIELD, tone, a.call(sound, 'Play', BOOL, virtual=True), STORE, mono)
    update.emit(THIS, THIS, FIELD, tone)
    for value in (0.5, 0.0, 1.0):  # Half volume, normal pitch, fully right.
        update.emit(0x22, pack('<f', value))
    update.emit(a.call(sound, 'Play', BOOL, FLOAT, FLOAT, FLOAT, virtual=True), STORE, stereo)
    update.label('done').emit(RET)

    draw = a.method('Draw', VOID, (time,))
    draw.emit(THIS, a.call(game, 'get_GraphicsDevice', device)).number(48)
    for result in (mono, stereo):
        draw.emit(THIS, FIELD, result).number(192).emit(MUL)
    draw.emit(a.call(color, '.ctor', VOID, INT, INT, INT, new=True),
              a.call(device, 'Clear', VOID, color, virtual=True), RET)
    return a.build(game)


def prepare(assets):
    assets.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=assets.parent) as temp:
        build(Path(temp))
        tide = (Path(temp) / 'play/game.xap').read_bytes()
    if sha256(tide).hexdigest() != '5b71034baf1d23c776367d493fc55c4eb500247169ea1d9ea3ea0c3636dbceff':
        raise ValueError('Unexpected Tide Lights package')
    audio = BytesIO()
    with ZipFile(BytesIO(tide)) as source, ZipFile(audio, 'w') as package:
        package.writestr(ZipInfo('WMAppManifest.xml'),
                         b'<Deployment><App Title="Chimes" RuntimeType="XNA"/></Deployment>')
        package.writestr(ZipInfo('AppManifest.xaml'),
                         b'<Deployment EntryPointAssembly="Chimes" EntryPointType="Probe.Chimes"/>')
        package.writestr(ZipInfo('Chimes.dll'), audio_program())
        package.writestr(ZipInfo('Chime.xnb'), source.read('Content/Chime.xnb'))
    files = {'tide.xap': tide, 'chimes.xap': audio.getvalue()}
    for path in assets.iterdir():
        if path.name not in files or path.is_symlink() or path.read_bytes() != files[path.name]:
            raise ValueError(f'Unexpected asset {path}')
    for name, data in files.items():
        path = assets / name
        if not path.exists():
            with path.open('xb') as output:
                output.write(data)
        print(sha256(data).hexdigest(), path)


if __name__ == '__main__':
    prepare(Path(sys.argv[1]))
