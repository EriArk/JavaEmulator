# ExEn V2 horizontal and vertical image shifts, 30 December 2026

Local Linux work on main at `e0a8477e` for #60 and #161. The optional
[VM](../../engines/exen/portable/vm.cpp) now handles
`FX.doShiftHorizontal` (105) and `FX.doShiftVertical` (106). The default
player and package selection are unchanged.

## What changed on screen

The [renderer](../../engines/exen/portable/graphics.cpp) moves each row or
column by a signed byte in addition to the supplied origin. It clips writes
to the destination, uses the existing colour and transparency handling and
reads a snapshot when drawing onto the same image. The local
[V2 notes, section 2.3](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/re/NATIVES.md)
describe the extra source advance for a negative x in the vertical effect.
At x = −1 the first visible source column is 2.

The [generated graphics cases](../../tools/exen-probe/test-graphics.cpp)
passed for both axes, a nonzero clip, overlapping copies, a colour key,
extreme origins, short and empty offset arrays and invalid arguments.
The [session probe](../../tools/exen-probe/test-compat.cpp) calls the two
framework methods by signature from the host after the original generated
gamelet checks. It reverses their order in the second process. The previous
VM exited with status 1 at native 105 on record and 106 on replay.

With the change, both processes drew a red and blue checkerboard with a
triangular displacement from −8 to +8 pixels. Each effect delivered no
frame before `Gamelet.update()` and exactly one afterwards. All 23,232 ARGB
pixels per frame matched an independent calculation from destination to
source. I inspected both 132 × 176 RGB captures. The horizontal effect moved
the vertical edges and the vertical effect moved the horizontal edges.
The exposed edges stayed white. CRC32 of the 69,696 RGB bytes was
`f0f1586b` for horizontal and `1e36479b` for vertical.

The 893-byte generated EXN, EEPROM, slot, PCM and final VM state all matched
the [earlier run](2026-12-30-exen-compat.md) and the pre-change run byte
for byte. The state CRC32 remained `d4f18395`. Separately, Crazy Cobra
[Special pills](2026-12-30-exen-play.md) still reached scroll 12 on the
128 × 141 LCD and returned to the same final row (`b8d40dae`) after
scrolling up. This game was a regression check. The two FX calls were
exercised with generated pixels only.

## Limits

The portable player uses the full source dimensions and the available
offsets. It does not retain a separate source clip size. Short arrays leave
the remaining strips untouched. Only 8-bit targets draw these effects.
Other FX methods, hardware parity and use in a commercial game's own effects
remain unverified. No full suite, stage run, JNI, Android build, device,
touch, controller, Show FPS, audio playback, upgrade or release check.

## Reproduction

I checked the owner's three files against the local provenance ledger and
the [recorded hashes](2026-12-29-exen-runtime.md#inputs-and-scope).
The existing player read the simulator as data. No download, extraction or
simulator execution. All outputs stayed under ignored `build/`. Use Bash
from the repository root with the matching local caches. The wrapper
serializes short commands under the shared thermal lock at niceness 18.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
exen_short() {
    d=build/continuation-1229
    source "$d/environment"
    python3 -B "$d/gentle.py" "$@"
}
src=engines/exen/portable
probe=tools/exen-probe
cache="$d/exsave-5fnvfx"
old=build/continuation-exen-play
fixture="$PWD/build/exen-review/files"
root=build/continuation-exen-followup
mkdir -p "$root"
out=$(mktemp -d "$root/run.XXXXXXXX")
mkdir "$out"/{tmp,system,obj,before,lcd}
export TMPDIR="$PWD/$out/tmp"
ln -s "$fixture/gensimu.exe" "$out/system/gensimu.exe"
ln -s "$fixture/flash/eeprom.dat" "$out/system/eeprom.dat"
exen_short sha256sum "$fixture/gensimu.exe" "$fixture"/flash/{download1.exn,eeprom.dat}
grep -vE '  engines/exen/portable/(graphics|vm)\.cpp$' "$cache/init.sha256" |
    exen_short sha256sum --quiet -c -
exen_short sha256sum --quiet -c - <<HASHES
1a1bffbe9c0256555e8f702f0a564c5b4a5deb2632ff53c5c0051936cbab02b2  $cache/obj/session.o
664cb0f4dc1eaed5cadb3208a87f7fe971084e55dc231d0f6570da831d2a0b1c  $old/obj/graphics.o
06ac35b6b0ac035e504e901d863bb2338877bd29f2c31b31132a387ac76b8900  $old/gameplay.o
HASHES
cp "$cache"/obj/*.o "$out/before/"
cp "$old/obj/graphics.o" "$out/before/graphics.o"
cp "$out"/before/*.o "$out/obj/"
cxx=(c++ -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -I"$src" -I"$probe")
for unit in vm graphics
do
    exen_short "${cxx[@]}" -c "$src/$unit.cpp" -o "$out/obj/$unit.o"
done
exen_short "${cxx[@]}" "$probe/test-graphics.cpp" "$out"/obj/*.o -l:libz.so.1 -o "$out/test-graphics"
exen_short "$out/test-graphics"
exen_short "${cxx[@]}" -c "$probe/test-compat.cpp" -o "$out/check-compat.o"
exen_short c++ -pthread "$out/check-compat.o" "$out"/obj/*.o -l:libz.so.1 -o "$out/current"
exen_short env EXEN_CAPTURE=1 "$out/current" record "$out/visible" "$out/system"
exen_short "$out/current" replay "$out/visible" "$out/system"
exen_short diff -qr --exclude='*.rgb' build/continuation-exen-1230/diagnostic "$out/visible"
exen_short c++ -pthread "$out/check-compat.o" "$out"/before/*.o -l:libz.so.1 -o "$out/previous"
# The previous interpreter stops after writing the original diagnostic files.
exen_short "$out/previous" record "$out/prev" "$out/system" || test "$?" -eq 1
exen_short "$out/previous" replay "$out/prev" "$out/system" || test "$?" -eq 1
exen_short diff -qr --exclude='*.rgb' "$out/prev" "$out/visible"
exen_short c++ -pthread "$old/gameplay.o" "$out"/obj/*.o -l:libz.so.1 -o "$out/gameplay"
printf '[Manuf.003]\nEXEN_DISPLAY_WIDTH=128\nEXEN_DISPLAY_HEIGHT=141\n' >"$out/lcd/display.ini"
exen_short "$out/gameplay" instructions "$fixture/flash/download1.exn" "$out/lcd" "$out/system"
```
