# SPDX-License-Identifier: GPL-3.0-only
"""Prepare an original diagnostic or two offline source builds. Never fetch or run an upstream project."""

from hashlib import sha256
from math import pi, sin
from pathlib import Path
import re
from struct import pack
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from tide_lights import Art, GLYPHS, xnb

ROOT = Path('build/continuation-wp7-compat').resolve()
REVISION = '7d6e132d554673e95672d0b3bc75ffe2970c0e0d'
# Relative to carios23/Pong at REVISION. Never take other files from the tree.
FILES = {
    'LICENSE': '1a913e8ce5f94ac43f6ac6c020dacc92542eb629abde3421b2e67bcac4a7b818',
    'README.md': 'adab9571abaf3aa964e770e64a4c3ce87af6c5d7eecb0fcd377eb0f2afe2715e',
    'PongTwo/PongTwo/Game1.cs': '9da3d1fdfb1f13ce9e756b63340405323f3a47559a379df7f480620b97d47b15',
    'PongTwo/PongTwo/PongTwo.csproj': 'f332227e1c66c677372f51530f7c91e563cd48d5089a20b6d215eef20cbdb2b9',
    'PongTwo/PongTwo/Program.cs': 'd7c1aefac6fefc452840931f064fd4c75cf3792d0692f9edd62e316e55b9a914',
    'PongTwo/PongTwo/Properties/AppManifest.xml': 'f611dfc7e1e616ffaf7e949b4462db5211ea5edb14cba1b4819919e25c8a249d',
    'PongTwo/PongTwo/Properties/AssemblyInfo.cs': '14c5943f12ee93edcd6a8b37f0f73d5e9d6f280baa0e410d93b6057465df6b48',
    'PongTwo/PongTwo/Properties/WMAppManifest.xml': '6779f3b214e962424443eaa36487f9321d09887859f02e7d77f105ea49485a4c',
}


def inputs():
    result = {}
    for path, digest in FILES.items():
        data = (ROOT / 'upstream' / path).read_bytes()
        if sha256(data).hexdigest() != digest:
            raise ValueError('Check ' + path + ' at ' + REVISION)
        result[Path(path).name] = data
    return result


def adapt(source):
    """Only for this pinned test build. The player has no title-dependent translations."""
    lines = source.decode('utf-8-sig').splitlines()

    # Keep the guest's own menu branches, motion, hit tests, scores, sounds and AI.
    # Supply bounded, deterministic substitutes for Random.Next and the two menu gestures.
    lines[24] = '''
          int seed = 23;
          int Next(int range) { return Next(0, range); }
          int Next(int low, int high)
          {
               seed = (seed * 25173 + 13849) & 65535;
               return low + seed % (high - low);
          }

          int lastId;
          long start;
          float lastX, lastY;
          GestureType gesture;
          bool Poll(TouchLocation point, GameTime time)
          {
               long now = time.TotalGameTime.Ticks;
               float dx = point.Position.X - lastX, dy = point.Position.Y - lastY;
               if (point.State == TouchLocationState.Pressed)
               {
                    bool twice = lastId != 0 && now - start < 4000000L && dx*dx + dy*dy < 1024;
                    lastId = twice ? 0 : point.Id;
                    lastX = point.Position.X;
                    lastY = point.Position.Y;
                    start = now;
                    gesture = GestureType.DoubleTap;
                    return twice;
               }
               if (point.Id != lastId || point.State != TouchLocationState.Moved) return false;
               if (dx*dx + dy*dy >= 1024) lastId = 0;
               if (lastId == 0 || now - start < 10000000L) return false;
               lastId = 0;
               gesture = GestureType.Hold;
               return true;
          }'''
    for i in (98, 100, 128, 129, 211, 233, 270):
        lines[i - 1] = ''
    # The VM initializes unknown value types to null. Roslyn elides an enum field's zero initializer.
    lines[114] += ' currentGS = GameState.Start;'
    for i in (200, 262, 359, 507):
        lines[i - 1] = 'for (int i = 0; i < touchCollection.Count; i++)'
        lines[i] += ' TouchLocation touchLocation = touchCollection[i];'
    for i in (209, 231, 268):
        lines[i - 1] = 'if (Poll(touchLocation, gameTime))'

    # The menu, end card and score marks use generated textures in place of fonts.
    lines[51] = 'Texture2D menu, end, mark;'
    lines[52] = ''
    lines[127] = '''
               menu = Content.Load<Texture2D>("Menu");
               end = Content.Load<Texture2D>("End");
               mark = Content.Load<Texture2D>("Mark");'''
    lines[643] = '''
               spriteBatch.Draw(menu, Vector2.Zero, Color.White);
               spriteBatch.Draw(mark, new Rectangle(112,324,228,5), fontcolor1p);
               spriteBatch.Draw(mark, new Rectangle(460,324,228,5), fontcolor2p);'''
    lines[677] = 'spriteBatch.Draw(end, Vector2.Zero, Color.White);'
    lines[891] = '''
               for (int i = 0; i < scoreRed; i++)
                    spriteBatch.Draw(mark, new Rectangle(174+i*18,30,12,20), fontcolor_score_red);
               for (int i = 0; i < scoreOrange; i++)
                    spriteBatch.Draw(mark, new Rectangle(614-i*18,30,12,20), fontcolor_score_orange);'''
    for start, stop in ((645, 669), (679, 693), (893, 899)):
        for i in range(start, stop + 1):
            lines[i - 1] = ''

    code = '\n'.join(lines)
    code = code.replace('gs.GestureType', 'gesture').replace('random.Next', 'Next')
    code = code.replace('Window.ClientBounds.Width', 'graphics.PreferredBackBufferHeight')
    code = code.replace('Window.ClientBounds.Height', 'graphics.PreferredBackBufferWidth')
    code = code.replace('Color.AntiqueWhite', 'new Color(250,235,215)')
    code = code.replace('Color.DarkRed', 'new Color(139,0,0)')
    code = re.sub(r'\bPoint (\w+) = new Point\((\d+), (\d+)\)', r'Rectangle \1 = new Rectangle(\2, \3, 0, 0)', code)
    code = re.sub(r'\.Begin\(SpriteSortMode\.\w+, BlendState\.\w+\)', '.Begin()', code)
    # Generated textures already have the destination sizes. No rotation or flip in this project.
    code, count = re.subn(r'\.Draw\((\w+),\s*(\w+|new Vector2\([^)]+\)),\s*'
                          r'(?:null|new Rectangle\([^)]+\)),\s*Color.White,\s*0,\s*Vector2.Zero,\s*'
                          r'(?:1|\(float\)0\.9),\s*SpriteEffects.None,\s*0\)',
                          r'.Draw(\1, \2, Color.White)', code)
    if count != 11:
        raise ValueError('Unexpected sprite calls')
    return (code + '\n').encode()


def prepare(out, files):
    out.mkdir()
    for name in ('original', 'adapted'):
        folder = out / name
        folder.mkdir()
        for path in ('LICENSE', 'AssemblyInfo.cs', 'Program.cs', 'Game1.cs'):
            data = files[path]
            if name == 'adapted' and path == 'Game1.cs':
                data = adapt(data)
            (folder / path).write_bytes(data)
            print(name, path, sha256(data).hexdigest())


def tone(frequency, size):
    rate = 16000
    pcm = [round(12000 * sin(2*pi*frequency*i/rate) * (1-i/size)) for i in range(size)]
    wave = pack('<HHIIHHH', 1, 1, rate, rate * 2, 2, 16, 0)
    return xnb('SoundEffectReader', pack('<I', len(wave)) + wave + pack('<I', 2*size) +
               pack('<%dh' % size, *pcm) + pack('<III', 0, 0, size // 16))


def assets():
    GLYPHS['W'] = (17, 17, 17, 21, 21, 21, 10)
    data = {}
    for key, color in (('RedRectangle', 'ff5060'), ('OrangeRectangle', 'ffac44')):
        data['Images/' + key] = Art(20, 100, color).texture()
    ball = Art(42, 42, '000000')
    ball.rgba[:] = bytes(len(ball.rgba))
    for y in range(42):
        half = round((21**2 - (y-20.5)**2)**0.5)
        ball.box(21-half, y, 2*half, 1, 'ffffff')
    data['Images/WhiteBall'] = ball.texture()
    for key, color in (('', '63839d'), ('_pressed', '64fedd')):
        for suffix, down in (('', False), ('_down', True)):
            arrow = Art(36, 24, '000000')
            arrow.rgba[:] = bytes(len(arrow.rgba))
            for i in range(16):
                arrow.box(17-i, 19-i if down else 4+i, 2*i+2, 1, color)
            data['Images/arrow' + suffix + key] = arrow.texture()
    data['Mark'] = Art(1, 1, 'ffffff').texture()
    for key in ('Menu', 'End'):
        art = Art(800, 480, '0c1828')
        title = 'TOUCH TEST' if key == 'Menu' else 'ROUND ENDED'
        art.text(402 - len(title)*15, 116, 5, title, '64fedd')
        art.text(239, 190, 3, 'HOLD OR DOUBLE TAP', 'b3d7eb')
        if key == 'Menu':
            art.text(138, 266, 3, 'ONE PLAYER', 'ff5060')
            art.text(477, 266, 3, 'TWO PLAYERS', 'ffac44')
        data[key] = art.texture()
    for i, name in enumerate(('boxing_bell', 'blip', 'fanfare', 'loser', 'boo', 'applause')):
        data['Audio/' + name] = tone(330 + 110*i, 32000 if not i else 1600*i)
    return {'Content/' + key + '.xnb': value for key, value in data.items()}


def write_card(folder, assembly, entries):
    code = (folder / assembly).read_bytes()
    path = folder / 'game.xap'
    with ZipFile(path, 'x') as z:
        for key, data in {**entries, assembly: code}.items():
            z.writestr(ZipInfo(key, (2026, 12, 30, 0, 0, 0)), data, compress_type=ZIP_DEFLATED)
    with ZipFile(path) as z:
        if (z.testzip() is not None or z.read(assembly) != code or
                [p for p in z.namelist() if p.lower().endswith('.dll')] != [assembly]):
            raise ValueError('XAP verification failed')
    print(folder.name, 'DLL', sha256(code).hexdigest(), 'XAP', sha256(path.read_bytes()).hexdigest())


def meter(out):
    write_card(out, 'Meter.dll', {
        'Content/Tone.xnb': tone(330, 32000),
        'WMAppManifest.xml': b'''<Deployment xmlns="http://schemas.microsoft.com/windowsphone/2009/deployment"
 AppPlatformVersion="7.1"><App xmlns="" Title="Meter" Version="1.0.0.0" RuntimeType="XNA"
 ProductID="{8762431b-d4b2-42d2-9dfa-a448cc9eb202}" Author="AbyssME" Publisher="AbyssME">
 <Tasks><DefaultTask Name="_default"/></Tasks></App></Deployment>''',
        'AppManifest.xaml': b'''<Deployment xmlns="http://schemas.microsoft.com/client/2007/deployment"
 EntryPointAssembly="Meter" EntryPointType="Meter.Beat" RuntimeVersion="4.0.50826.0">
 <Deployment.Parts><AssemblyPart Source="Meter.dll"/></Deployment.Parts></Deployment>''',
    })


def package(out, files):
    manifest = files['AppManifest.xml'].replace(
        b'<Deployment ', b'<Deployment EntryPointAssembly="PongTwo" EntryPointType="PongTwo.Game1" '
    ).replace(b'<Deployment.Parts>', b'<Deployment.Parts><AssemblyPart Source="PongTwo.dll"/>')
    resources = {**assets(), 'LICENSE': files['LICENSE'], 'AppManifest.xaml': manifest,
                 'WMAppManifest.xml': files['WMAppManifest.xml']}
    for name in ('original', 'adapted'):
        write_card(out / name, 'PongTwo.dll', resources)


if __name__ == '__main__':
    target = Path(sys.argv[1]).resolve()
    if target.parent != ROOT or target.name == 'upstream':
        raise ValueError('Use a new subdirectory of build/continuation-wp7-compat')
    if sys.argv[2] == 'meter':
        meter(target)
    else:
        {'prepare': prepare, 'package': package}[sys.argv[2]](target, inputs())
