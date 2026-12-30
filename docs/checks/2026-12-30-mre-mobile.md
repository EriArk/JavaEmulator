# ABookPlayer karaoke on portable MRE, 30 December 2026

Local Linux x86-64 only for #58 and #161. Inspected `main` at `04db385e`.
The last portable MRE change was `eb365c80`. This check uses the existing
VXP and a generated WAV and cue file on a temporary C drive. It exercises
Karaoke Mode, outside the [earlier folder check](2026-12-30-mre-guest.md).

## What changed

* **Missing cues.** ABookPlayer derives `Pilot.lrc` from `Pilot.wav`.
  The old player showed BEGIN, MIDDLE and END with that spelling.
  Changing only the extension to `.LRC` gave “No LRC Loaded” at all six
  steps, cue area CRC32 `bb8ce2fd`. The [drive](../../engines/mre/portable/storage.c)
  now tries a unique ASCII case match for a missing regular filename
  on read-only open or attribute lookup. The first corrected view differed
  in 863 cue pixels from the failing view.
* **Missing timing adjustment.** Even with the exact filename, the offset
  was blank or showed stray characters after input. The guest formats
  it with `%+.1f`. The [formatter](../../engines/mre/portable/standard.c)
  rejected the flag and left the destination unchanged. It now accepts
  `+` on `d`, `i`, `f` and `g` and places zero padding after the sign.
  With just this change and the original lowercase slot, all six views
  matched the lowercase control outside rows 43–58 below the clock.
  Inspected the RGB565 captures at 240 × 320. The offset now reads
  `+0.0s`, `+0.5s` or `-0.5s`. The existing last duration digit still
  overlaps the previous-track symbol in the bottom row.

## Guest sequence and results

The [probe](../../tools/mre-probe/karaoke.py) supplies two seconds of
44.1 kHz stereo 16-bit PCM, 60 distinct blocks of 1,470 frames, and
three original cues at 0, 500 and 1,000 ms. After the first frame,
injected OK played block 0. Left softkey, Down ×3 and OK opened Modes.
The probe saved here, **before** the guest opened the cue file.

| Injected action | PCM block, zero-based | Offset | Highlight | CRC32 below clock |
| --- | ---: | --- | --- | --- |
| OK, Karaoke Mode | 1 | +0.0 s | BEGIN | `c8d0af82` |
| Tap (216, 50) | 2 | +0.5 s | MIDDLE | `48412406` |
| Down | 3 | +0.0 s | BEGIN | `c8d0af82` |
| Tap (150, 50) | 4 | −0.5 s | BEGIN | `81f0eab5` |
| Up | 5 | +0.0 s | BEGIN | `c8d0af82` |
| Tap (120, 272), seek to one second | 30 | +0.0 s | END | `068f4f29` |

The combined change passed with `Pilot.LRC` from a fresh launch and in
a second process loading the **old** uppercase v1 slot. Immediate
reserialization matched all 11,374,096 slot bytes, SHA-256
`366104c431cbc97edff70bcd0a1d94737ec11f6bfbbfc3a22a474e6b2ce79f53`.
Each run matched all 8,820 stereo frames in the table byte for byte,
combined PCM CRC32 `051aea54`. The WAV and LRC bytes stayed intact.
All six images excluding the top 22 clock rows matched each other and
the formatter-only lowercase control byte for byte. Concatenated SHA-256
was `7f7f776dc0e9b91c974ecf4e7cf4424d9c31b1910a2d9bce0aba7f7c72dab861`.
The probe separately checks the offset in rows 40–65 and cues in 66–265.

## Limits and inputs

Exact filenames win. A fallback must reach the end of the directory
within 4,096 reads without an error or a second match. Dot-prefixed
names, directories and links are ineligible. Parent directories,
non-ASCII bytes, writable opens and deletion still require exact spelling.
The [focused C checks](../../tools/mre-probe/test-services.c) passed
with two distinct `Ж.LrC` and `Ж.LRC` contents, a failed ambiguous read,
a symlink, a different parent case and lowercase `ж`. Direct and
va_list formatting covered both signs, zero padding, double alignment
and rejection of width 257, precision 21 and `%+s`. No directory
limit stress test or general printf compatibility claim.

GCC 13.3.0, glibc 2.39 and Python 3.12.3. The cached STACORP
[v1.3 release](https://github.com/STACORP/abookplayer-vxp/releases/tag/v1.3)
metadata matched both local files by size and SHA-256. The accompanying
MIT [source](https://github.com/STACORP/abookplayer-vxp/releases/download/v1.3/abook.cpp)
was read for the LRC lookup (1444–1501), display (2215–2265), keys
(3453–3479) and pen handling (3801–3822). Only the unmodified VXP ran.

| Input or local link | Bytes if applicable | SHA-256 |
| --- | ---: | --- |
| ABookPlayer-v1-3.vxp | 143,117 | `1155513bef42ad95a526031bcddbfe2540b196d2da1900f8a4a7853ce3c77c80` |
| abook.cpp | 214,417 | `5d29a1b7f421c6cddd3eba89264a088c771e9c68ba1570ccdc93f380b1729a5b` |
| Pilot.wav | 352,844 | `5ad0f61af4b6862e8f5dad9d8378f1c35dbc2976caa7f8c4305cfc2c4012fbf2` |
| Pilot.lrc or Pilot.LRC | 50 | `f85ecee94fd9bb663b235bdd9f83f8f9da71b12278dfcf70dd7aff30d45a5699` |
| Original library | | `41a93400fbac068b33d4f2018a77fb093404900d9989bebeea2577e470fc2ad8` |
| Formatter only | | `8e5a8e626c8c3406450f4c783995508c742b1fd4b0bfc89ef52f5eaabe4e04ab` |
| Both fixes | | `8998e5b41088c533474e9d4b6f546956694d746886cec1900ea875db4a616eb7` |

Reused the [prepared objects](2026-12-30-mre-world.md#offline-reproduction)
after checking their digests against `inputs.log` and `candidate.log`.
The shared ARM adapter was `61848211`, blob `3701db76b764efe93e2980dec3ec48d55f70a177`.
Cached [SkyEmu](../../engines/arm/sky/prepare.py), minimp3 and
[Unifont 16.0.04](../../engines/mre/portable/prepare.py) inputs matched their pins.
No clock or metering wrappers. Only standard, storage and the focused
C probe were compiled.

## Offline reproduction

Use Bash at the checkout root with the above caches and a case-sensitive
filesystem. The two initial observations and formatter control used
inline Python. The probe below reproduces their inputs and checks the
corrected pixels, so both original runs should fail after saving their
slots. Expect offset failures on the lowercase control and both offset
and cue failures on uppercase. Use a fresh temporary directory each time.

```bash
set -eo pipefail
d=build/continuation-1229
source "$d/environment"
mre_mobile_leaf() { python3 -B "$d/gentle.py" taskset -c 0 "$@"; }
p=engines/mre/portable
t=tools/mre-probe
old=build/continuation-mre
world=$d/mre-world
base=$d/mre-followup-ST215ihr
player=build/mre-review/fixtures/ABookPlayer-v1-3.vxp
w=$(mre_mobile_leaf mktemp -d "$PWD/$t/.mobile-XXXXXXXX")
export TMPDIR="$w" MRE_LIB="$w/libmre.so"
flags=(-std=gnu11 -fPIC -Wall -Wextra -Werror)
common=("$world/arm.o" "$old"/{font,loader,graphics,resources}.o "$base/sound.o" "$world/machine.o")
mre_mobile_leaf sha256sum "$player" "$old/upstream/abook.cpp" "${common[@]}" "$world/storage.o" "$old/standard.o"
mre_mobile_leaf cc -shared -Wl,-z,defs "${common[@]}" "$old/standard.o" "$world/storage.o" -lm -lz -o "$w/before.so"
original_karaoke() {
    local tag=$1
    shift
    if mre_mobile_leaf env MRE_LIB="$w/before.so" python3 -B "$t/karaoke.py" "$player" \
        "$w/$tag" --captures "$w/$tag" "$@" >"$w/$tag.log" 2>&1
    then
        return 1
    fi
    mre_mobile_leaf grep 'AssertionError: Karaoke mismatch' "$w/$tag.log"
}
original_karaoke ref --exact
original_karaoke before
mre_mobile_leaf cc "${flags[@]}" -O1 -c "$p/standard.c" -o "$w/standard.o"
mre_mobile_leaf cc -shared -Wl,-z,defs "${common[@]}" "$w/standard.o" "$world/storage.o" -lm -lz -o "$w/signed.so"
mre_mobile_leaf env MRE_LIB="$w/signed.so" python3 -B "$t/karaoke.py" "$player" "$w/ref" \
    --exact --cold --captures "$w/signed"
mre_mobile_leaf cc "${flags[@]}" -O3 -c "$p/storage.c" -o "$w/storage.o"
mre_mobile_leaf cc -shared -Wl,-z,defs "${common[@]}" "$w"/{standard,storage}.o -lm -lz -o "$MRE_LIB"
mre_mobile_leaf python3 -B "$t/karaoke.py" "$player" "$w/session" --captures "$w/first"
mre_mobile_leaf python3 -B "$t/karaoke.py" "$player" "$w/before" --cold --captures "$w/cold"
mre_mobile_leaf python3 -B - "$w" <<'PY'
from hashlib import sha256
from pathlib import Path
import sys
w = Path(sys.argv[1])
frames = sha256()
for i in range(6):
    ref, old, signed, new, cold = [(w / name / f'{i}.rgb').read_bytes()
                                  for name in ('ref', 'before', 'signed', 'first', 'cold')]
    assert len(new) == 153600 and signed[22*480:] == new[22*480:] == cold[22*480:]
    assert ref[22*480:43*480] == new[22*480:43*480] and ref[59*480:] == new[59*480:]
    assert old[66*480:266*480] != new[66*480:266*480]
    frames.update(cold[22*480:])
print(frames.hexdigest())
PY
mre_mobile_leaf cc "${flags[@]}" -O1 -I"$p" "$t/test-services.c" -Wl,-rpath,"$w" "$MRE_LIB" -o "$w/check"
mre_mobile_leaf mkdir "$w/native"
mre_mobile_leaf "$w/check" "$w/native" --karaoke
```

The generated drives, captures, slots and binaries are temporary. No
guest or media is included. No previous game suite or mtmine64 run,
Android build, device, physical input, audible output, Show FPS,
app upgrade, distribution review or live release check.
