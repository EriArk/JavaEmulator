# Nokia Communicator held directions, 30 December 2026

Local Linux x86-64 check on `main` for shelf 62, #103 and #161.
The checkout was at `14d00492d37d5cbdf5aad583c6ffcc012759de49` at the start.
The [linked host](2026-12-30-geos-link.md) could lose directional repeat
when the player tapped Enter while holding Up. The BIOS received one Up
and one Enter. It received no further Up presses over eight guest ticks.
Down with F2 and Right with a brief Left press had the same problem.

The [portable input adapter](../../engines/nokiageos/portable/front.cpp)
keeps distinct presses in order. On release it considers only the most
recent key still held. If that key is an arrow and the AT keyboard has
stopped repeating, the [preparation step](../../engines/nokiageos/portable/prepare.py)
provides a helper that restarts the guest's initial repeat delay. It issues
no immediate press. An active repeat keeps its timing. Releasing another
key cannot restart typing or a held Enter.

## Guest check

The [probe](../../tools/nokiageos-probe/interaction.py) booted an original
[512-byte sector](../../tools/nokiageos-probe/interaction.S) on a new
sparse disk in a temporary directory. It used only the generated second
configuration from the earlier link check. The sector requested a 250 ms
delay and 33 ms interval via INT 16h. Each case started with a pause and
resume to clear held keys, then an F1 delimiter and the listed inputs in
one command batch. The guest drew a scan code and elapsed BIOS tick per
row in VGA mode 12h. The host decoded the runner's 640 × 200 frames and
required at least two repeats of the expected direction, starting at tick
3–6, or no further key as appropriate. Each window lasted eight ticks.

Five of eight cases passed before the change and all eight passed after it.
The table counts only additional presses after the initial input. In the
three corrected cases, the first repeat arrived at tick 5. Both runners
exited with status zero after Q with stdin still open.

| Injected input | Before | After |
| --- | --- | --- |
| Up down twice without release | 6 Up | 6 Up |
| Hold Up and tap Enter | None | 5 Up |
| Hold Down and tap F2 | None | 5 Down |
| Hold Right and tap Left | None | 5 Right |
| Press Left then Down and release Left | 6 Down | 6 Down |
| Hold Up, tap Enter and release Up | None | None |
| Hold Right, tap Enter, pause and resume | None | None |
| Hold Enter and tap Left | None | None |

## Inputs and limits

The cached runner matched the [earlier digest](2026-12-30-geos-link.md#results)
`f9d178b4d554ce226ff53abd68a5d581ab158fabd9b55c0a5b7a7dada5258306`.
The incrementally linked runner had SHA-256
`d1981e3c83020cb2083a82393c5a0d5cabeb648bde8faecc0af18c351e10169c`.
The configuration and test sector are checked by SHA-256 in the probe.
Preparation checked all 166 files from the [reviewed selection](2026-12-29-geos-portable.md)
and produced the same two source lists. Only units 40 and 90 were compiled.
The other 92 objects came from the cached Linux link. No download or fresh
upstream audit. Original inputs, guest files and the old runner stayed intact.

These are injected runner commands at 1000% speed. Tick counts measure
guest time only. The check excludes human timing, sustained pause, keyboard
layouts, real Nokia targets or games, Android builds, visible Show FPS,
audio, physical or touch controls, devices, updates and release state.

## Reproduce

Run from the repository root with the cached Linux objects and configuration
from the link check. Use a fresh ignored directory for each repeat. Each
CPU command below uses the shared lock and nice 18 with the short workstation
wrapper, starting below 73.5 °C and pausing at 77 °C. The active budget is
four seconds per invocation. The original output directory was
`build/continuation-geos-interaction`, including `before.log` and `after.log`.

```bash
d=build/continuation-1229
source "$d/environment"
set -eu
umask 077
unset CPATH C_INCLUDE_PATH CPLUS_INCLUDE_PATH LIBRARY_PATH
export LC_ALL=C SOURCE_DATE_EPOCH=946684800
cache=build/continuation-geos-link
work=build/continuation-geos-interaction/repeat
probe=tools/nokiageos-probe
recipe=engines/nokiageos/portable
export TMPDIR="$PWD/$work/tmp"
mkdir -p "$TMPDIR"
python3 -B "$d/gentle.py" as --32 "$probe/interaction.S" -o "$work/interaction.o"
python3 -B "$d/gentle.py" objcopy -O binary --only-section=.text "$work/interaction.o" "$work/interaction.bin"
config="$cache/guest/data/second/portable.conf"
# Expect status 1 and three failed cases on the cached host.
rc=0
python3 -B "$d/gentle.py" python3 -B "$probe/interaction.py" "$cache/host-runner" "$config" "$work/interaction.bin" >"$work/before.log" 2>&1 || rc=$?
cat "$work/before.log"
test "$rc" = 1

python3 -B "$d/gentle.py" python3 -B "$recipe/prepare.py" prepare build/continuation-geos/verified "$work/src"
mapfile -t defs < "$work/src/defines.list"
flags=(-O0 -fPIE -fno-strict-aliasing -ffunction-sections -fdata-sections
       "${defs[@]}" -include retro_endianness.h "-ffile-prefix-map=$PWD=."
       "-ffile-prefix-map=$PWD/$work=." -I"$recipe/include" -I"$work/src/dosbox-svn/src"
       -I"$work/src/libretro-common/include" -I"$work/src/dosbox-svn/include" -DGEOS_HOST)
python3 -B "$d/gentle.py" g++ -std=gnu++14 "${flags[@]}" -c "$work/src/dosbox-svn/src/hardware/keyboard.cpp" -o "$work/40.o"
python3 -B "$d/gentle.py" g++ -std=gnu++14 "${flags[@]}" -c "$recipe/front.cpp" -o "$work/90.o"
python3 -B "$d/gentle.py" g++ -O0 -pie -Wl,--no-undefined,--gc-sections,-z,text,-z,relro,-z,now,-z,noexecstack,--build-id=sha1 \
    -Wl,--export-dynamic-symbol=abyssme_nokiageos_portable_v1 \
    "$cache/obj/"{1..39}.o "$work/40.o" "$cache/obj/"{41..89}.o "$work/90.o" "$cache/obj/"{91..94}.o \
    -lm -pthread -o "$work/host-runner"
python3 -B "$d/gentle.py" python3 -B "$probe/interaction.py" "$work/host-runner" "$config" "$work/interaction.bin" >"$work/after.log" 2>&1
cat "$work/after.log"
```
