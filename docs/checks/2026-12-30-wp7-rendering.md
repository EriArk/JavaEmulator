# WP7 sprite sampling in PongTwo, 30 December 2026

Local Linux host work for #77 and #161 on main at `e06198ccc929`.
The independent player rounded the size of a scaled sprite, truncated its
position and sampled the top left of each destination pixel. In PongTwo
this moved the edges of the four control arrows. At (59, 54) the upper
left arrow was missing a colored pixel. Its base extended one row too far.

[Screen](../../engines/winphone/portable/Screen.java) now retains the
fractional destination through the batch. Each covered pixel center maps
back to the original source rectangle before flips. Clipping leaves that
mapping intact. A reusable row of at most 1,600 column indices avoids
repeating the division on every scanline. The position-only overload also
rejects non-finite coordinates. The source bounds, scale range of 0 to
1,024, 4,096 sprites and 4,194,304 pixel writes per tick still apply.
The isolated compilation emitted only Screen, Screen$Rect and Screen$Sprite.

## Guest and results

Used the [unmodified PongTwo build](2026-12-30-wp7-original.md#inputs)
with the [generated textures](../../tools/wp7-probe/csharp/compat.py).
Rechecked all eight pinned files from Christian Rios's MIT-licensed
[source](https://github.com/carios23/Pong/blob/7d6e132d554673e95672d0b3bc75ffe2970c0e0d/PongTwo/PongTwo/Game1.cs#L771-L888),
the source record, the three compiled C# inputs, the license and the
packaged DLL against the local record or cached originals. The game uses
the nine-argument Draw with zero origin, no rotation, white tint and
scale 0.9f. No download, asset copy or game rebuild.

The [Zune XNA blitter](../../engines/zune/runner/blit.mjs) provided an
independent nearest-neighbour reference. I ran it on generated opaque
triangles over transparent black at the guest's single-precision scale.
Compared the resulting masks and expected colors with four 36 × 24 areas
including transparent margins. The [guest check](../../tools/wp7-probe/csharp/PongProbe.java)
also checks the same pixels directly using the exact 9/10 ratio.

| 800 × 480 capture | Different pixels before, out of 3,456 | After | Changes outside the four areas |
| --- | ---: | ---: | ---: |
| Controller plus second contact, two arrows pressed | 150 | 0 | 0 |
| First collision after release, all arrows idle | 150 | 0 | 0 |

Each upper arrow differed at 56 pixels and each lower one at 19. I inspected
the captures. The menu PNG was byte-identical. Both short runs advanced 76
ticks with 75 accepted posts, one deliberate refusal, two overlapping effects
and a pause and resume. [RuntimeProbe](../../tools/wp7-probe/csharp/RuntimeProbe.java)
failed on the old three-to-two reduction and passed after the change,
including fractional placement, clipped origin, flip, exclusive bottom
edge and a destination of width Int32.MaxValue.

[StepChange](2026-12-30-wp7-gameplay.md) passed seven updates, five posts
and 200 units in 200 ms. [Meter](2026-12-30-wp7-compat.md#host-observations)
passed the voice and timing limits, pause save at beat 24, close at 25,
cold resume at 26 and exit during catch-up with beat 27 saved.

This checks the portable nearest-neighbour model. Native phone sampling,
linear filtering, rotation, fractional text layout and other blend modes
remain outside this result. Inputs, time and audio output were simulated.
No complete match, Android build, DEX, device, physical input, visible FPS,
installed saves, distribution or release state was checked. Selection,
packaging, Android code and the guest call table are unchanged.

## Focused reproduction

Run from the repository root with the existing read-only host caches from
the linked checks. The original captures and local comparison scripts are
in ignored `build/continuation-wp7-render`. Use a fresh directory below it
for each comparison. Each short CPU job uses the shared lock at nice 18,
starts below 73.5 °C and pauses at 77 °C.

```bash
set -e
d=build/continuation-1229; source "$d/environment"
root=build/continuation-wp7-render
mkdir -p "$root"
w=$(mktemp -d "$root/replay-XXXXXX")
mkdir -p "$w"/{before/original,after/original,meter,step,tmp,tests,classes}
wp=build/continuation-wp7-compat
gp=build/continuation-wp7-gameplay
p=tools/wp7-probe/csharp
pkg=io.github.eriark.abyssme.wp7.runtime
cp="$gp/after:$wp/saves-1230-test/classes:$wp/unmodified/classes"
export TMPDIR="$PWD/$w/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
python3 -B "$d/gentle.py" python3 -B - "$p" "$wp" "$gp" <<'PY'
import sys
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile
sys.path.insert(0, sys.argv[1])
from compat import inputs
wp, gp = map(Path, sys.argv[2:])
stock = wp / 'stock-check/original'
files = inputs()
for name in ('Game1.cs', 'Program.cs', 'AssemblyInfo.cs', 'LICENSE'):
    assert (stock / name).read_bytes() == files[name]
with ZipFile(stock / 'game.xap') as z:
    assert z.read('PongTwo.dll') == (stock / 'PongTwo.dll').read_bytes()
for path, digest in [
    (wp / 'upstream/sources.json', 'c963663c11051476bd569373e0ff399bab68b8fa298a45edffc446bf38e180f6'),
    (stock / 'PongTwo.dll', '1089a1972f51b5f9fe7689857a4316c9ef4534948449a4a2f7c52a6c2bffabee'),
    (stock / 'game.xap', '4ac599c409710b9baa66d27d4cee3bb1b752f12127665472723366e91984e9bc'),
    (gp / 'game.xap', '5c2ab710ae2ba61094a5aa1e393b3b237438d379cd415d6559d03a96241e131a'),
    (wp / 'meter-final/game.xap', 'e10a55c31d15bf677dc6b14e9e6aa2eec97779c657d6883c70817a9b98820dc3')]:
    assert sha256(path.read_bytes()).hexdigest() == digest, path
PY
ln -s "$PWD/$wp/stock-check/original/game.xap" "$w/before/original/game.xap"
ln -s "$PWD/$wp/stock-check/original/game.xap" "$w/after/original/game.xap"
ln -s "$PWD/$wp/meter-final/game.xap" "$w/meter/game.xap"
ln -s "$PWD/$gp/game.xap" "$w/step/game.xap"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.awt.headless=true -cp "$cp" "$pkg.PongProbe" "$w/before" original
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 8 -Xlint:all -Werror \
    -cp "$cp" -d "$w/tests" "$p/RuntimeProbe.java" "$p/PongProbe.java"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$w/tests:$cp" "$pkg.RuntimeProbe" 2>"$w/baseline.log" && exit 1
grep -F "three texels down to two pixel centers" "$w/baseline.log"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 8 -Xlint:all -Werror \
    -cp "$cp" -d "$w/classes" engines/winphone/portable/Screen.java
updated="$w/classes:$w/tests:$cp"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$updated" "$pkg.RuntimeProbe"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.awt.headless=true -cp "$updated" "$pkg.PongProbe" "$w/after" original
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$updated:$gp/before" "$pkg.StepChangeProbe" "$w/step/game.xap"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$updated" "$pkg.MeterProbe" "$w/meter" first
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$updated" "$pkg.MeterProbe" "$w/meter" second
```

The independent comparison uses Node and Pillow on the host. The extra
one-pixel offset leaves space for a leading transparent margin.

```bash
python3 -B "$d/gentle.py" node --input-type=module - "$w" <<'JS'
import {blitter} from './engines/zune/runner/blit.mjs';
import {writeFileSync} from 'node:fs';
const n = 36*24, scale = Math.fround(0.9);
for (const down of [0,1]) {
    const pixels = new Uint32Array(2*n);
    for (let i=0; i<16; ++i) {
        const row = n + (down ? 19-i : 4+i)*36;
        pixels.fill(0xffffffff, row+17-i, row+19+i);
    }
    blitter({HEAPU32:pixels})(0,36,24,n*4,36,0,0,36,24,1,1,0,0,scale,scale,0,-1,0);
    writeFileSync(process.argv[2]+'/'+down+'.mask', Uint8Array.from(pixels.subarray(0,n), x=>x ? 1 : 0));
}
JS
python3 -B "$d/gentle.py" python3 -B - "$w" <<'PY'
import sys
from pathlib import Path
from PIL import Image
w = Path(sys.argv[1])
assert (w/'before/original-menu.png').read_bytes() == (w/'after/original-menu.png').read_bytes()
for scene in ('controls', 'collision'):
    pressed = scene == 'controls'
    a, b = [Image.open(w/part/f'original-{scene}-regular.png') for part in ('before','after')]
    assert a.size == b.size == (800,480)
    counts = []
    for x,y,down,active in [(45,50,0,False),(45,420,1,pressed),(750,45,0,pressed),(750,420,1,False)]:
        color = (100,254,221) if active else (99,131,157)
        errors = 0
        for i, bit in enumerate((w/f'{down}.mask').read_bytes()):
            point = (x-1+i%36, y-1+i//36)
            expected = color if bit else (0,0,0)
            assert b.getpixel(point) == expected, point
            errors += a.getpixel(point) != expected
        counts.append(errors)
    assert counts == [56,19,56,19]
    assert sum(old != new for old,new in zip(a.getdata(),b.getdata())) == sum(counts)
PY
```
