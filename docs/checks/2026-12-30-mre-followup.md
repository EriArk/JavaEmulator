# MediaTek MRE playback past 16 seconds, 30 December 2026

Local Linux x86-64 check for #58 and #161 on the independent portable player.
Both libraries used the [shared ARM update](2026-12-30-thumb-shared.md)
from `ccd550e0`. This comparison isolates the MRE change. It does not
establish whether either guest executed an affected Thumb instruction.

## ABookPlayer 1.3

The [probe](../../tools/mre-probe/test.py) generated stereo 16-bit WAVs.
A contained 520,637 frames at 8 kHz (65.079625 seconds, 2,082,592 bytes
including the header). B contained 2,940 frames at 44.1 kHz. The previous
[mixer](2026-12-30-mre-playback.md) exhausted its 705,600 output frames
while preparing A. Injected OK produced 1,470 silent frames in block one.

The changed [decoder](../../engines/mre/portable/sound.c) played the expected
first block. A tap on the time display, six digit keys for `00:01:09`
and OK reached the distinct final part of A at **65 seconds**. The
[guest source](https://github.com/STACORP/abookplayer-vxp/releases/download/v1.3/abook.cpp)
reads duration in whole seconds and clamps the jump before passing
milliseconds to file playback (lines 1903–1910 and 1950–1957).

- The probe checked the first 1,470 frames after the jump and saved an
  active voice. Pause gave a silent block. Resume gave another 1,470 frames
  of A, then 571 of A and 899 of B in the next block. Both channels matched
  an independent cumulative sample count. The two resumed blocks had
  PCM CRC32 `711c34b9` in both the original and a fresh process.
- The new v3 slot replayed and serialized identically at 11,374,096 bytes.
  A v1 label, a zero rate, an oversized frame count and a count inconsistent
  with duration each failed with a valid payload CRC. The current machine
  stayed byte-identical. Saving during B returned to v1.
- The [native probe](../../tools/mre-probe/test-services.c) checked 8-bit
  mono at 8 kHz with 128,000 and 128,001 samples, the exact capacity and
  one byte over. It checked millisecond positions, half volume, zero
  padding at EOF and continued playback after changing guest RAM.
- The previous short WAV loop still gave `3e1851f1`. Four blocks from
  a generated 5,014-byte MP3 matched before and after, CRC32 `2481b272`.
  The cached ABookPlayer v1 and [Peanut 2.3.0 v2](2026-12-30-mre-gameplay.md)
  slots round-tripped byte for byte. ABookPlayer reproduced B block 25
  (zero-based). Peanut reproduced the held and released diagnostic frames
  `c08bb7c3` and `4292f055` after an injected right softkey release.

## Limits

The [voice](../../engines/mre/portable/vm.h) still stores one clip. Short
WAVs and MP3 use the existing 44.1 kHz stereo buffer. Longer PCM WAVs
use that space for a 12-byte format record and up to **2,822,388 bytes**
of complete source frames. The mixer converts only the requested interval
using the absolute output position. This extends lower data rates, including
8 kHz mono and stereo. It cannot extend 44.1 kHz 16-bit stereo beyond
16 seconds. The input cap stays 4 MiB. MP3 clips that decode to more than
16 seconds are still rejected. No streaming, MIDI or change to the
four-callback block limit.

[Checkpoints](../../engines/mre/portable/machine.c) with a long WAV require
v3 support even when paused. The existing optional live output record and
its matching rules still apply. A v3 slot with a live output was not tested.
No continuous minute-long run, audible playback, Android build, JNI, device,
physical controls, FPS, upgrade, full game, distribution or live release
check. No external retrievals or bundled programs, media or SDK inputs.

## Offline reproduction

Run in Bash at the checkout root with the local caches from the linked
checks. Results and generated inputs stayed in ignored
`build/continuation-1229/mre-followup-ST215ihr`. The
[author release](https://github.com/STACORP/abookplayer-vxp/releases/tag/v1.3)
metadata cached at `$old/upstream/abookplayer-vxp.json` matched the VXP
and source digests (`1155513b…3c77c80` and `5d29a1b7…1729a5b`).
The [SkyEmu](../../engines/arm/sky/prepare.py) and
[MRE](../../engines/mre/portable/prepare.py) inputs matched their pins.
Only ARM, machine, sound and the focused native probe were compiled.

```bash
set -e
d=build/continuation-1229
source "$d/environment"
w=$(mktemp -d "$PWD/$d/mre-followup-XXXXXXXX")
mkdir "$w"/{tmp,baseline,session,native,loop}
export TMPDIR="$w/tmp" MRE_LIB="$w/libmre.so"
src="$PWD/build/mre-portable/sources"
p="$PWD/engines/mre/portable"
old="$PWD/build/continuation-mre"
prev="$PWD/build/continuation-mre-gameplay"
audio="$PWD/build/continuation-mre-audio"
player="$PWD/build/mre-review/fixtures/ABookPlayer-v1-3.vxp"
probe=tools/mre-probe/test.py
flags=(-std=gnu11 -O1 -fPIC -Wall -Wextra -Werror)
python3 -B "$d/gentle.py" sha256sum "$player" "$old/upstream/abook.cpp" \
    "$src/sky/"{LICENSE,src/arm7.h} "$src/minimp3/"{LICENSE,minimp3.h} \
    "$src/unifont-16.0.04.hex.gz" "$audio/libmre.so" engines/arm/sky/arm.c
python3 -B "$d/gentle.py" cc "${flags[@]}" -Wno-unused-function -Wno-unused-parameter \
    -fwrapv -fno-strict-aliasing -isystem "$src/sky/src" -c engines/arm/sky/arm.c -o "$w/arm.o"
common=("$w/arm.o" "$old"/{font,loader,standard,graphics,resources}.o "$prev/storage.o")
python3 -B "$d/gentle.py" cc -shared -Wl,-z,defs "${common[@]}" \
    "$audio"/{machine,sound}.o -lm -lz -o "$w/before.so"
if python3 -B "$d/gentle.py" env MRE_LIB="$w/before.so" python3 -B "$probe" \
    --abook-long "$player" "$w/baseline" >"$w/baseline.log" 2>&1
then
    exit 1
fi
grep 'Long WAV start mismatch at stereo frame 0, 1470 remaining, silent=True' "$w/baseline.log"
python3 -B "$d/gentle.py" cc "${flags[@]}" -isystem "$src/minimp3" -c "$p/sound.c" -o "$w/sound.o"
python3 -B "$d/gentle.py" cc "${flags[@]}" -c "$p/machine.c" -o "$w/machine.o"
python3 -B "$d/gentle.py" cc -shared -Wl,-z,defs "${common[@]}" \
    "$w"/{machine,sound}.o -lm -lz -o "$MRE_LIB"
python3 -B "$d/gentle.py" python3 -B "$probe" --abook-long "$player" "$w/session"
python3 -B "$d/gentle.py" python3 -B "$probe" --abook-long "$player" "$w/session"
python3 -B "$d/gentle.py" cc "${flags[@]}" -I"$p" tools/mre-probe/test-services.c \
    -Wl,-rpath,"$w" "$MRE_LIB" -o "$w/check"
python3 -B "$d/gentle.py" "$w/check" "$w/native" --audio
python3 -B "$d/gentle.py" python3 -B "$probe" --abook-loop "$player" "$w/loop"
```

### Prior slots in fresh drives

```bash
python3 -B "$d/gentle.py" python3 -B - "$player" "$old" "$audio" "$prev" <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, 'tools/mre-probe')
import test as t
player, old, audio, prev = map(Path, sys.argv[1:])
peanut = player.with_name('peanut.vxp')
assert peanut.read_bytes() == (old / 'upstream/peanut.author').read_bytes()
for app, slot, version in [(player, audio / 'aligned/slot', 1),
                           (peanut, prev / 'session/slot.mrestate', 2)]:
    assert t.sha256(app.read_bytes()).hexdigest() == t.PROGRAMS[app.name]
    data = slot.read_bytes()
    assert t.struct.unpack_from('<I', data, 4)[0] == version
    with t.TemporaryDirectory() as root:
        if version == 2:
            drive = Path(root) / 'fs/e/peanutvxp'
            drive.mkdir(parents=True)
            (drive / 'input.gb').write_bytes(t.peanut_input(battery=True))
        assert t.lib.mre_open(bytes(app), root.encode()), t.lib.mre_error()
        assert t.load(data) and t.save() == data
        if version == 1:
            t.frame()
            assert bytes(t.pcm) == t.track_block(1, 25)
        else:
            assert t.frame() == 0xc08bb7c3
            t.lib.mre_key(1, -7)
            assert t.frame() == 0x4292f055
        t.lib.mre_close()
        assert not t.lib.mre_error()
    print(app.name, version, len(data), t.sha256(data).hexdigest())
PY
```

### Generated MP3 comparison

Only this host check uses the workstation's existing libmp3lame encoder.
The player uses its pinned minimp3 decoder in both runs.

```bash
python3 -B "$d/gentle.py" python3 -B - "$player" "$w" <<'PY'
from pathlib import Path
import ctypes as c
import os, sys
sys.path.insert(0, 'tools/mre-probe')
import test as t
player, w = map(Path, sys.argv[1:])
assert t.sha256(player.read_bytes()).hexdigest() == t.PROGRAMS[player.name]
lame = c.CDLL('libmp3lame.so.0')
lame.lame_init.restype = c.c_void_p
enc = c.c_void_p(lame.lame_init())
assert enc and lame.lame_init_params(enc) == 0
pcm = (c.c_int16 * 22050)(*([12000, -6000] * 25 + [-12000, 6000] * 24) * 225)
out = c.create_string_buffer(32768)
n = lame.lame_encode_buffer_interleaved(enc, pcm, 11025, out, len(out))
assert n >= 0
m = lame.lame_encode_flush(enc, c.byref(out, n), len(out) - n)
assert m >= 0 and not lame.lame_close(enc)
tracks = []
for lib in ['before.so', 'libmre.so']:
    os.environ['MRE_LIB'] = str(w / lib)
    t.lib = t.native()
    with t.TemporaryDirectory() as root:
        drive = Path(root) / 'fs/c'
        drive.mkdir(parents=True)
        (drive / 'probe.mp3').write_bytes(out.raw[:n+m])
        assert t.lib.mre_open(bytes(player), root.encode()), t.lib.mre_error()
        t.frame()
        t.key(-5)
        blocks = []
        for _ in range(4):
            t.frame()
            blocks.append(bytes(t.pcm))
        tracks.append(b''.join(blocks))
        t.lib.mre_close()
        assert not t.lib.mre_error()
assert tracks[0] == tracks[1] and any(tracks[1])
print(n + m, len(tracks[1]), hex(t.crc32(tracks[1])))
PY
```
