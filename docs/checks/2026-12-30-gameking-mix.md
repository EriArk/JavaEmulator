# GameKing timer 1 writes and the two silent homebrew games

30 December 2026 · Local Linux x86-64 checks on shared `main`, starting at
`e0a8477ef6da`. Follow-up to [DAC timing](2026-12-30-gameking-audio.md) and
[early handhelds](2026-12-30-early-handhelds.md).

**The GM-218 and GM-220 cores now keep a running timer 1 interval when a
program writes its next count.** A repeated write previously silenced a
generated interrupt-driven DAC program. Both GM-218 homebrew games still
produce silence with the generated launcher.

## What the games requested

I checked the cached GameKing sections for Inufuto's [Aerial Mini](https://inufuto.web.fc2.com/8bit/aerial/#gameking)
and [AntiAir Mini](https://inufuto.web.fc2.com/8bit/antiair/#gameking).
Each local 128 KiB cartridge matched the corresponding author ZIP member
and [existing SHA-256](../../tools/gameking-probe/test.py). The cached
[AntiAir calling convention](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Sound.asm#L4-L51),
[table writer](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/MakeSoundRom.csx#L12-L18)
and input lists for [Aerial](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/aerial/makefile#L84-L107)
and [AntiAir](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/makefile#L63-L84)
matched the individual Git object IDs in that local tree. The names below
refer to the input order in those makefiles. Aerial's own `Sound.asm`
was absent from the cache.

The [optional launcher probe](../../tools/gameking-probe/fixtures.py) records
the arguments at $0F80 before the cartridge can reuse the script. Each game
requested a rate ($44), stop ($4E), a one-shot start effect ($4B) and
looping music ($4A). The scripts held an ID and $FF. The repeat argument
was 1 for effects and 0 for music. After 161 scripted frames I held
Right+A for 108 frames. All **215,200 stereo pairs per game** were zero
across the full 269 frames.

| GM-218 game | Rate index | Start / music IDs | Calls overall | Effect IDs during Right+A | ADPCM bytes checked |
| --- | ---: | --- | ---: | --- | ---: |
| Aerial Mini | 3 | 4 / 6 | 10 | 0, 0, 0, 0 | 74,922 |
| AntiAir Mini | 4 | 3 / 5 | 12 | 0, 0, 0, 1 | 79,151 |

ID 0 is fire and ID 1 is highBang. In separate generated runs the
[cartridge probe](../../tools/gameking-probe/test_gameking_commands.py)
copied the header pointer, all seven or six table entries at file offset
$8000, every payload and its zero pad through ST2204 DMA. Every byte
matched the local cartridge. Both 56,250-byte music streams crossed two
32 KiB bank boundaries during those transfers.

### Interpretation and blocker

These reads establish that the compressed data is accessible. The games
delegate playback to a service. The launcher logs and returns without
decoding, mixing, setting busy flags or writing samples. The local Git tree
lists `Adpcm.csx` and `EncodeWav.csx`, but the corresponding blobs were
absent. The table writer gives a rate example for index 5. It does not
establish the frequencies for 3 and 4, the ADPCM predictor or how to mix
the channels. I did not infer these from file lengths or synthesize tones.
No firmware service was implemented. No download or third-party program,
audio payload, system image or save was added to the source.

## Independent timer defect

AJR's pinned BSD-3-Clause ST2204 reference
[reschedules T0C](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/cpu/m6502/st2204.cpp#L357-L362)
on a live write. [T1C](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/cpu/m6502/st2204.cpp#L394-L418)
leaves the scheduled event in place. [On expiry](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/cpu/m6502/st2204.cpp#L300-L317)
auto-reload selects the pending value. I read the copy under
`build/pocket-review/mame`, SHA-256
`7adbfd7d10a37f688dc2404a343d38594857cf4964515778622421676ac3c305`.

The [board](../../engines/gameking/portable/timetop.cpp) now stores the
new $27 reload separately from the active TCLK count. Writes before clock
start still set both. Timer 0, oscillator mode and the DAC reload timer
keep their earlier behavior. The [diagnostic](../../tools/gameking-probe/test_gameking_tclk.py)
starts with 81 ticks remaining at CPU/2048 and increments $14 from the
interrupt handler. A single write sets a four-tick load. The loop case
rewrites the original count continuously. Pair indices start at zero.

| Three frames per case | GM-218 wrong pairs before | GM-220 wrong pairs before | Wrong after per model |
| --- | ---: | ---: | ---: |
| T1 without a live write | 0 | 0 | 0 |
| T0 live write, auto-reload | 0 | 0 | 0 |
| T1 live write, no auto-reload | 1,262 | 946 | 0 |
| T1 live write, auto-reload | 2,335 | 2,351 | 0 |
| T1 continuous writes | 1,073 | 1,405 | 0 |

The first T1 step moved from pair 65 to 1,327 on GM-218 and 49 to 995 on
GM-220 for the single write. Continuous writes previously gave no step
and now give the same first step as the unmodified count. Both channels
matched across all 24,000 pairs, down from 9,372 wrong pairs. The earlier
32,000-pair DAC test and the LCD, oscillator timer and wake checks passed.

All ten new cases matched the next two PCM buffers and final state after
close and reopen in the same process. The eight cases with no further
writes after frame one also exchanged slots in both directions with the
previous library. The loop keeps exercising the changed behavior after
load, so its two cross-version continuations were excluded. The 43,232-byte
v1 layout is unchanged. Four earlier test slots at frame 36 (generated)
or 208 (homebrew) resaved byte for byte. SHA-256 over the next 28 frames,
stereo PCM and final state matched the earlier record for each.

These are host results against a software reference. The timer fix does
not explain the missing mixer. No authorized firmware was used. GM-220 ran
diagnostics only. No personal save, complete game, retail game, speaker,
hardware timing, JNI, Android, device, Show FPS, upgrade, distribution or
live release check.

## Reproduction

Use Bash at the checkout root with the ignored objects from the
[previous host run](2026-12-30-gameking-audio.md#reproduction).
Only `timetop.cpp` needs recompilation. Before editing, the same compile
command produced a byte-identical copy of `$base/timetop.o`. The shared
`gentle.py` wrapper uses nice 18, a single CPU lock, starts below 73.5 °C
and pauses at 77 °C. The old library is expected to fail the new test.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
mkdir -p build/continuation-gameking-mix
o=$(mktemp -d "$PWD/build/continuation-gameking-mix/recheck.XXXXXX")
export TMPDIR="$o"
p=engines/gameking/portable
t=tools/gameking-probe
base=build/continuation-gameking-audio/run.J1w54A
lib=libabyssgameking_portable.so
python3 -B "$d/gentle.py" g++ -std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC \
    -c "$p/timetop.cpp" -o "$o/timetop.o"
a=build/continuation-early-save/candidate
r=build/review-gameking-agent/obj
python3 -B "$d/gentle.py" g++ -shared -Wl,--gc-sections,-z,defs,-soname,"$lib" \
   -o "$o/$lib" "$a"/{machine,frontend}.o "$o"/timetop.o "$a"/{hartung,epoch}.o \
   build/continuation-leapster/integration/leapster-*.o build/continuation-vsmile/join/vsmile-*.o \
   build/continuation-gamecom-play/gamecom.o build/gamecom-check/bin/{sm8521,audio}.o \
   build/tiger-check/{sharp,segments,microvision,brick}.o "$base/core65.o" "$r"/{cpu-*,epoch-*,src-machine.cpp}.o \
   build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
python3 -B "$d/gentle.py" sha256sum "$base/$lib" "$o/$lib"
probe="$t/test_gameking_tclk.py"
if python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$base/$lib" >"$o/final-before.log" 2>&1; then
    echo "Unexpected baseline pass"
    exit 1
fi
grep -qx '9372 incorrect stereo pairs' "$o/final-before.log"
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$o/$lib" --previous "$base/$lib" 2>&1 | tee "$o/final-after.log"
python3 -B "$d/gentle.py" python3 -B "$t/test_gameking_audio.py" --lib "$o/$lib" --previous "$base/$lib"
python3 -B "$d/gentle.py" env PYTHONPATH="$t" python3 -B - "$o/$lib" <<'PY'
from pathlib import Path
from tempfile import TemporaryDirectory
import sys, test
with TemporaryDirectory() as tmp:
    test.check_timers(test.Core(sys.argv[1]), Path(tmp))
PY
```

The additional offline checks require the local author cache, the two
homebrew ZIPs and the four generated test slots. The original launcher
and the new probe have different program CRCs. The old slots use the
original launcher.

```bash
export GIT_NO_LAZY_FETCH=1 GIT_ALLOW_PROTOCOL=
c=build/pocket-review/Cate_examples
pin=fd08c61be8122dd0d157599f63c3b9d1f3c914ba
python3 -B "$d/gentle.py" bash -ec '
    cd "$1"
    for file in gameking/{aerial,antiair}/makefile gameking/antiair/{Sound.asm,MakeSoundRom.csx}
    do
        test "$(git hash-object "$file")" = "$(git rev-parse "$2:$file")"
        echo "Verified $file"
    done
    git cat-file --batch-all-objects --batch-check="%(objectname)" --unordered >"$3/objects"
    for file in gameking/antiair/{Adpcm,EncodeWav}.csx gameking/aerial/Sound.asm
    do
        id=$(git rev-parse "$2:$file")
        if grep -qx "$id" "$3/objects"
        then echo "Available $file"
        else echo "Missing $file $id"
        fi
    done
' _ "$c" "$pin" "$o"
python3 -B "$d/gentle.py" env PYTHONPATH="$t" python3 -B - "$o/$lib" <<'PY' | tee "$o/replay.log"
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile
import sys, test, fixtures
core = test.Core(sys.argv[1])
root = Path("build/continuation-early-handhelds/cross")
for name in ("gameking", "gamekin3", "aerial", "antiair"):
    folder = root / name
    cmd = folder / "test.portable"
    _, boot, cart = cmd.read_text().splitlines()
    if name in ("aerial", "antiair"):
        data = Path(cart).read_bytes()
        assert sha256(data).hexdigest() == test.EXTERNAL[name + ".gk"]
        with ZipFile(Path(cart).with_name(name + "_bin.zip")) as z:
            assert z.read(name + ".bin") == data
        assert Path(boot).read_bytes() == fixtures.jump_bank()
        start = 208
    else:
        assert (Path(boot).read_bytes(), Path(cart).read_bytes()) == fixtures.timetop(name == "gamekin3")
        start = 36
    save = (folder / "old.slot").read_bytes()
    assert len(save) == 43232
    assert core.open(cmd) and core.load(save) and core.save() == save
    print(name, *core.play(name, start, start + 28))
    core.close()
PY
cmp "$o/replay.log" "$base/replay.log"
f=build/pocket-review/fixtures
for title in aerial antiair; do
    python3 -B "$d/gentle.py" python3 -B -u "$t/test_gameking_commands.py" --lib "$o/$lib" --homebrew "$f/$title.gk" 2>&1 | tee "$o/final-$title.log"
done
```

Evidence in `build/continuation-gameking-mix/` includes `sources.log`,
`author.log`, `homebrew-inputs.log`, `final-{aerial,antiair}.log`,
`final-{before,after}.log`, `dac.log`, `other-timers.log`, `replay.log`,
`checked.sha256` and `candidate.sha256`. Previous library SHA-256
`68c4d5774ffd63f64146ff1320dac7a125db3e0f63c4c9fc05ccd8d2cca38659`.
Candidate SHA-256
`030cb1e8de9acbdee60f95b7a3ff174c9ca037f27fff0aef661f282817f9b5e7`.
