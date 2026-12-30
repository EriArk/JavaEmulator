# SPDX-License-Identifier: GPL-3.0-only
"""Generate a small XNA guest that plays the same mono XNB at several pan positions."""

from struct import pack
import sys
from zipfile import ZipFile, ZipInfo

from cli import Assembly, u16, u32
from tide_lights import BOOL, FALSE, FIELD, FLOAT, POP, RET, STORE, THIS, VOID, XNA, xnb


def program():
    a = Assembly('Pan', 'Probe', 'Pan')
    game = a.reference(XNA + '.Game', XNA + '.Game')
    time = a.reference(XNA, XNA + '.GameTime')
    content = a.reference(XNA, XNA + '.Content.ContentManager')
    sound = a.reference(XNA + '.Audio', XNA + '.Audio.SoundEffect')
    tone = a.field('tone', sound)
    ctor = a.method('.ctor', VOID, flags=0x1886)
    ctor.emit(THIS, a.call(game, '.ctor', VOID), RET)
    load = a.method('LoadContent', VOID)
    load.emit(THIS, THIS, a.call(game, 'get_Content', content), a.literal('Tone'),
              a.load(content, sound), STORE, tone, RET)
    play = a.call(sound, 'Play', BOOL, FLOAT, FLOAT, FLOAT, virtual=True)
    update = a.method('Update', VOID, (time,))
    # A refused start ends this batch. Draw and the next Update must still run.
    for volume, pitch, pan in [(1, 0, -1), (1, 0, 1), (0.5, 1, -0.5),
                               (0.5, -1, 0.5), (0, 0, 1), (0.5, 0, 0)]:
        update.emit(THIS, FIELD, tone)
        for value in (volume, pitch, pan):
            update.emit(0x22, pack('<f', value))
        update.emit(play).branch(FALSE, 'done')
    update.emit(THIS, FIELD, tone, a.call(sound, 'Play', BOOL, virtual=True), POP)
    update.label('done').emit(RET)
    a.method('Draw', VOID, (time,)).emit(RET)
    return a.build(game)


def build(path):
    wave = u16(1, 1) + u32(16000, 32000) + u16(2, 16, 0)
    pcm = pack('<16h', 12000, -12000, 32767, -32768, 0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 0)
    tone = xnb('SoundEffectReader', u32(len(wave)) + wave + u32(len(pcm)) + pcm + u32(0, 0, 1))
    with ZipFile(path, 'x') as z:
        z.writestr(ZipInfo('WMAppManifest.xml'), b'<Deployment><App Title="Pan" RuntimeType="XNA"/></Deployment>')
        z.writestr(ZipInfo('AppManifest.xaml'), b'<Deployment EntryPointAssembly="Pan" EntryPointType="Probe.Pan"/>')
        z.writestr(ZipInfo('Pan.dll'), program())
        z.writestr(ZipInfo('Tone.xnb'), tone)


if __name__ == '__main__':
    build(sys.argv[1])
