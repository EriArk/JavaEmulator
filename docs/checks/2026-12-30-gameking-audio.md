# GameKing DAC reload timing on GM-218 and GM-220

30 December 2026 · #161 and #94 · Linux x86-64 · shared `main`, starting at `30f3e83119`.

## What changed

The [portable board](../../engines/gameking/portable/timetop.cpp) dropped the
fractional CPU cycle on **every** 32,768 Hz sound timer reload. At the shortest
period the old code requested DAC service every 183 cycles at 6 MHz or 244 at
8 MHz. Both sequences ran ahead of the programmed rate. The
[reviewed ST2204 reference](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/cpu/m6502/st2204.cpp#L442-L465)
sets request bit 1 and schedules the next event in oscillator ticks. The
[board clocks and signed DAC](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/handheld/gameking.cpp#L282-L322)
come from the same revision in the [existing notice](../../engines/gameking/portable/NOTICE.txt).
I used the local copies under `build/pocket-review/mame`.

One tick lasts exactly 46,875 or 62,500 units of 1/256 CPU cycle. The board
now requests service on the first whole cycle at or after the deadline and
deducts the excess from the next interval. The [CPU snapshot](../../engines/gameking/portable/core65.h)
uses its former trailing padding byte for this fraction. [Register saves](../../engines/gameking/portable/core65.c)
preserve it. File offset 43 was zero in the four earlier slots checked.
All existing offsets, the v1 header and the 43,232-byte file length remain
unchanged. Old players cannot continue the fractional timing. An old save
cannot reconstruct fractions already lost.

## Measurements

The [generated diagnostic](../../tools/gameking-probe/test_gameking_audio.py)
waits for the DAC interrupt at vector $FFF6 and increments $14 once per
request. In the adapted CPU the timer starts on cycle 18 and INC executes
seven cycles after interrupt entry. The probe counts elapsed periods directly
from the sample index at 48 kHz. It checks both channels, including signed
wrap, for four frames of 800 pairs per case.

| Control and period | GM-218 wrong pairs before | GM-220 wrong pairs before | After per model |
| --- | ---: | ---: | ---: |
| $74, 1 oscillator tick | 1,938 | 1,934 | 0 |
| $74, 9 oscillator ticks | 225 | 50 | 0 |
| $71, 64 oscillator ticks | 0 | 0 | 0 |
| $44, 192 CPU cycles | 0 | 0 | 0 |
| $14, 48 × 4 CPU cycles | 0 | 0 | 0 |

Across both models 4,147 of 32,000 pairs differed before and zero after.
All ten cases matched the saved phase at frame one and reproduced the
three remaining PCM buffers and final state after close and reopen in
the same process. Both libraries loaded and immediately resaved each
other's frame-one slots byte for byte. The two CPU clock controls also
matched the prior first frame of PCM and the full slot.

The [previous timer checks](../../tools/gameking-probe/test.py) passed on
both models. Four [earlier slots](2026-12-30-early-handhelds.md) from the
two generated programs at frame 36 and two GM-218 games at frame 208
matched on immediate resave. The next 28 frames matched the previous
library by SHA-256 over pixels, stereo PCM and final state in each case.

## Game audio remains open

I checked Inufuto's cached GameKing entries for
[Aerial Mini](https://inufuto.web.fc2.com/8bit/aerial/#gameking) and
[AntiAir Mini](https://inufuto.web.fc2.com/8bit/antiair/#gameking).
Both list directional movement and A to shoot. Each local 128 KiB image
matched the author's ZIP member and the [existing digest](../../tools/gameking-probe/test.py).
After 161 scripted frames, holding Right+A for 108 frames produced four
$4B calls per game and 86,400 zero stereo pairs per game. The
[test launcher](../../tools/gameking-probe/fixtures.py) counts those calls
and returns without mixing. The timing correction cannot supply that
missing service. No synthetic game sounds or replacement firmware were added.

No authorized GM-218 or GM-220 system image was available for this check.
GM-220 ran diagnostics only. No retail cartridge, speaker output, hardware
timing, full game, user save, JNI, Android build, device input, Show FPS,
upgrade, distribution or live release check. The prior
[device record](2026-11-21-gameking.md) used a different engine.

## Reproduction

Run from the checkout root in Bash with the local objects from the
[slot checks](2026-12-30-early-handheld-saves.md). The 23 cached inputs
matched the manifest. Regenerating just the CPU adapter offline reproduced
both cached files. Only two translation units were compiled. Each short
command used the shared lock at nice 18 through `gentle.py`. The old
library is expected to fail the timing comparison.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
mkdir -p build/continuation-gameking-audio
o=$(mktemp -d "$PWD/build/continuation-gameking-audio/recheck.XXXXXX")
export TMPDIR="$o"
p=engines/gameking/portable
t=tools/gameking-probe
a=build/continuation-early-save/candidate
r=build/review-gameking-agent/obj
dep=build/gameking-portable/sources
lib=libabyssgameking_portable.so
python3 -B "$d/gentle.py" bash -ec '(cd "$1" && sha256sum --quiet -c -) < "$2/inputs.sha256"' _ "$dep" "$p"
python3 -B "$d/gentle.py" sha256sum -c build/continuation-early-save/candidate.sha256
python3 -B "$d/gentle.py" env PYTHONPATH="$p" python3 -B - "$dep" "$o" "$r" <<'PY'
from pathlib import Path
import prepare, sys
dep, out, old = map(Path, sys.argv[1:])
prepare.gameking_cpu(dep, out / "st2204")
for f in ("vrEmu6502.h", "vrEmu6502.c"):
    assert (out / "st2204" / f).read_bytes() == (old / "st2204" / f).read_bytes()
    print(f, "matches cached adapter")
PY
python3 -B "$d/gentle.py" cc -O2 -std=gnu11 -fPIC -I"$o/st2204" -c "$p/core65.c" -o "$o/core65.o"
python3 -B "$d/gentle.py" g++ -std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC -c "$p/timetop.cpp" -o "$o/timetop.o"
python3 -B "$d/gentle.py" g++ -shared -Wl,--gc-sections,-z,defs,-soname,"$lib" \
    -o "$o/$lib" "$a"/{machine,frontend}.o "$o"/timetop.o "$a"/{hartung,epoch}.o \
    build/continuation-leapster/integration/leapster-*.o build/continuation-vsmile/join/vsmile-*.o \
    build/continuation-gamecom-play/gamecom.o build/gamecom-check/bin/{sm8521,audio}.o \
    build/tiger-check/{sharp,segments,microvision,brick}.o "$o/core65.o" "$r"/{cpu-*,epoch-*,src-machine.cpp}.o \
    build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
python3 -B "$d/gentle.py" sha256sum "$o/$lib"
probe="$t/test_gameking_audio.py"
if python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$a/$lib" >"$o/final-before.log" 2>&1
then
    echo "Unexpected baseline pass"
    exit 1
fi
cat "$o/final-before.log"
grep -qx '4147 incorrect stereo pairs' "$o/final-before.log"
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$o/$lib" --previous "$a/$lib" 2>&1 | tee "$o/final-after.log"
```

The optional checks below reuse only the earlier private files and generated
snapshots on this workstation. No download is required.

```bash
python3 -B "$d/gentle.py" env PYTHONPATH="$t" python3 -B - "$a/$lib" "$o/$lib" <<'PY' | tee "$o/replay.log"
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile
import sys, test, fixtures
old, new = map(test.Core, sys.argv[1:])
base = Path("build/continuation-early-handhelds/cross")
for name in ("gameking", "gamekin3", "aerial", "antiair"):
    folder = base / name
    cmd = folder / "test.portable"
    _, boot, cart = cmd.read_text().splitlines()
    if name in ("aerial", "antiair"):
        fn = name + ".gk"
        data = Path(cart).read_bytes()
        assert sha256(data).hexdigest() == test.EXTERNAL[fn]
        with ZipFile(Path(cart).with_name(name + "_bin.zip")) as z:
            assert z.read(name + ".bin") == data
        assert Path(boot).read_bytes() == fixtures.jump_bank()
        start = 208
    else:
        assert (Path(boot).read_bytes(), Path(cart).read_bytes()) == fixtures.timetop(name == "gamekin3")
        start = 36
    save = (folder / "old.slot").read_bytes()
    assert len(save) == 43232 and save[43] == 0
    def replay(core):
        assert core.open(cmd) and core.load(save) and core.save() == save
        result = core.play(name, start, start + 28)
        core.close()
        return result
    result = replay(new)
    assert replay(old) == result
    print(name, *result)
PY
python3 -B "$d/gentle.py" env PYTHONPATH="$t" python3 -B - "$o/$lib" <<'PY' | tee "$o/timers.log"
from pathlib import Path
from tempfile import TemporaryDirectory
import sys, test
with TemporaryDirectory() as tmp:
    test.check_timers(test.Core(sys.argv[1]), Path(tmp))
PY
for title in aerial antiair
do
    python3 -B "$d/gentle.py" python3 -B "$t/test_gameking_audio.py" --lib "$o/$lib" \
        --homebrew "build/pocket-review/fixtures/$title.gk" 2>&1 | tee "$o/$title.log"
done
```

The local run is in `build/continuation-gameking-audio/run.J1w54A`. See `inputs.log`,
`build.log`, `final-before.log`, `final-after.log`, `replay.log`, `timers.log`,
`aerial.log` and `antiair.log`. The prior library SHA-256 was
`9ebc695b932c4e77b7b29359cdbda14ed97853d8a9cc5debdcfbab3fa0f4288f`.
The candidate was
`68c4d5774ffd63f64146ff1320dac7a125db3e0f63c4c9fc05ccd8d2cca38659`.
