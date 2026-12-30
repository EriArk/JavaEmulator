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
    # Preserve the old adaptation for comparison. It explicitly sets the zero-valued enum.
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


def font(scale):
    """Generate an uncompressed XNA 4 SpriteFont, including a transparent RGBA atlas."""
    GLYPHS.update({
        '!': (4, 4, 4, 4, 4, 0, 4), 'J': (7, 2, 2, 2, 2, 18, 12),
        'Q': (14, 17, 17, 17, 21, 18, 13), 'W': (17, 17, 17, 21, 21, 21, 10),
        'X': (17, 17, 10, 4, 10, 17, 17), 'Z': (31, 1, 2, 4, 8, 16, 31),
        '0': (14, 17, 19, 21, 25, 17, 14), '1': (4, 12, 4, 4, 4, 4, 14),
        '2': (14, 17, 1, 2, 4, 8, 31), '3': (30, 1, 1, 14, 1, 1, 30),
        '4': (2, 6, 10, 18, 31, 2, 2), '5': (31, 16, 16, 30, 1, 1, 30),
        '6': (14, 16, 16, 30, 17, 17, 14), '7': (31, 1, 2, 4, 8, 8, 8),
        '8': (14, 17, 17, 14, 17, 17, 14), '9': (14, 17, 17, 15, 1, 1, 14),
    })
    letters = ' !0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz'
    w, h = scale * 5, scale * 7
    atlas = Art(16*w, 4*h, '000000')
    atlas.rgba[:] = bytes(len(atlas.rgba))
    bounds = bytearray()
    for i, letter in enumerate(letters):
        x, y = (i % 16) * w, (i // 16) * h
        atlas.text(x, y, scale, letter.upper(), 'ffffff')
        bounds += pack('<iiii', x, y, w, h)

    framework = 'Microsoft.Xna.Framework'
    names = ['SpriteFontReader', 'Texture2DReader', 'ListReader`1[[Microsoft.Xna.Framework.Rectangle, ' +
             framework + ']]', 'ListReader`1[[System.Char, mscorlib]]',
             'ListReader`1[[Microsoft.Xna.Framework.Vector3, ' + framework + ']]',
             'RectangleReader', 'CharReader', 'Vector3Reader']
    body = bytearray([len(names)])
    for name in names:
        reader = (framework + '.Content.' + name + ', ' + framework).encode()
        size = len(reader)
        if size >= 128:
            body.append(128 | (size & 127))
            size >>= 7
        body += bytes([size]) + reader + pack('<I', 0)
    body += pack('<BBBiiiii', 0, 1, 2, 0, atlas.w, atlas.h, 1, len(atlas.rgba)) + atlas.rgba
    n = len(letters)
    body += pack('<Bi', 3, n) + bounds
    body += pack('<Bi', 3, n) + pack('<iiii', 0, 0, w, h) * n
    body += pack('<Bi', 4, n) + letters.encode('utf-8')
    body += pack('<ifBi', scale*9, 0.0, 5, n) + pack('<fff', 0, w, scale) * n
    body.append(0)
    return b'XNBm\x05\x00' + pack('<I', len(body) + 10) + body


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


def control(out):
    for name in ('finally', 'finally-unoptimized'):
        write_card(out / name, 'Finally.dll', {
            'WMAppManifest.xml': b'<Deployment><App Title="Control" RuntimeType="XNA"/></Deployment>',
            'AppManifest.xaml': b'<Deployment EntryPointAssembly="Finally" EntryPointType="Finally.Control"/>',
        })


def package(out, files):
    manifest = files['AppManifest.xml'].replace(
        b'<Deployment ', b'<Deployment EntryPointAssembly="PongTwo" EntryPointType="PongTwo.Game1" '
    ).replace(b'<Deployment.Parts>', b'<Deployment.Parts><AssemblyPart Source="PongTwo.dll"/>')
    resources = {**assets(), 'LICENSE': files['LICENSE'], 'AppManifest.xaml': manifest,
                 'WMAppManifest.xml': files['WMAppManifest.xml']}
    original = {k: v for k, v in resources.items() if k not in
                ('Content/Menu.xnb', 'Content/End.xnb', 'Content/Mark.xnb')}
    original.update({'Content/fonts/score.xnb': font(4), 'Content/fonts/InGame.xnb': font(6)})
    write_card(out / 'original', 'PongTwo.dll', original)
    write_card(out / 'adapted', 'PongTwo.dll', resources)


if __name__ == '__main__':
    target = Path(sys.argv[1]).resolve()
    if target.parent != ROOT or target.name == 'upstream':
        raise ValueError('Use a new subdirectory of build/continuation-wp7-compat')
    if sys.argv[2] == 'meter':
        meter(target)
    elif sys.argv[2] == 'control':
        control(target)
    else:
        {'prepare': prepare, 'package': package}[sys.argv[2]](target, inputs())
