# R-Zone HeadGear backlight and controls, 30 December 2026

Local Linux x86-64 check for #161 and #99 on `main`, starting at `408abb93`.
This follows the [standalone Tiger tests](2026-12-29-tiger-portable.md).
The [earlier cartridge checks](2026-12-30-early-handhelds.md) cover different boards.

## Visible defect

With the HeadGear LED on, fixed SVG marks kept their original colors while
switched segments glowed red. The [pinned layout](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/layout/rzone.lay#L10-L20)
multiplies the whole screen by RGB factors 1, 0.2 and 0.23. The
[renderer](../../engines/gameking/portable/segments.cpp) now applies these
factors when building the R-Zone pixel cache. Fixed marks retain their
premultiplied red and alpha. Switched shapes still use alpha as coverage.
An unlit display remains black. No CPU, control mapping or save format changed.

The [segment test](../../tools/gameking-probe/test-segments.cpp) failed
the first fixed mark and strip comparison in `backlight()` before the change.
The same test object passed after relinking, including overlapping layers,
LED off, all 256 Sharp and 320 Brick Game output indices and the existing
invalid mask cases.

| Generated fixed mark | Before, ARGB | After, ARGB |
| --- | --- | --- |
| White | `ffffffff` | `ffff333a` |
| Colored strip | `ff6496c8` | `ff641e2e` |
| Half opacity white on black | `ff7f7f7f` | `ff7f191d` |

## Input and restore

The [replay probe](../../tools/gameking-probe/test_lcd_controls.py) extends
the original [generated Sharp programs](../../tools/gameking-probe/fixtures.py)
with three fixed marks and a translucent switched edge. It uses the host
machine API and injects six frames per model. The first is idle, two hold
On (bit 12) or Tiger Start (bit 3), then three release the key. After the
third frame the candidate closes, reopens the same image and loads the
previous library's checkpoint. The reference continues uninterrupted.
A0 stays lit for the first released frame and clears on the next.

The old renderer failed at frame zero of `rztoshden` after passing Tiger.
The corrected renderer passed `rztoshden`, `rzbatfor`, `rzindy500` and
`tbatmana` against both the freshly linked baseline and the retained
29 December `build/tiger-check/trial.so`. Each comparison covered 24 frames.
The stereo buffers and all 460-byte checkpoints matched byte for byte,
including an immediate save after each load. Only the three fixed pixels
changed on each R-Zone frame. The translucent switched edge and the entire
Tiger frame matched.

## Local reproduction

The [Sharp manifest](../../engines/gameking/portable/SHARP.txt) matched the
local CC0 layout and BSD-3-Clause `rzone.cpp`, `sm510.cpp`, `sm510base.cpp`
and `sm511.cpp` under `build/tiger-check/ref`. The LunaSVG archive matched
`27-src_external_lunasvg.zip` in the [source lock](../../engines/symbian/source-lock.json).
All 41 local C, C++ and header files checked against the archive matched.
The existing `liblcd.a` had SHA-256
`277af4ff6eaf656387df82ed3e16a1e5624bd1a745f4207831fad034b8865928`.
The commands reuse the earlier host objects, including the December 29
machine wrapper. They require this workstation's ignored build directories.
The reference library `trial.so` had SHA-256
`70876a449b155145c1e5bf9f8199e6ff81e552fcf4ec9855f5dd3c599967bb47`.

```bash
d=build/continuation-1229
source "$d/environment"
out="$d/lcd-controls/repro"
p=engines/gameking/portable
t=tools/gameking-probe
svg=build/review-segments-agent
mkdir -p "$out"
ulimit -c 0
git show "408abb93:$p/segments.cpp" > "$out/segments.cpp"
flags=(-std=c++17 -O1 -Wall -Wextra -Werror -I"$p")
includes=(-DLUNASVG_BUILD_STATIC -DPLUTOVG_BUILD_STATIC -I"$svg/include" -I"$svg/plutovg/include")
python3 -B "$d/gentle.py" c++ "${flags[@]}" -c "$t/test-segments.cpp" -o "$out/test.o"
python3 -B "$d/gentle.py" c++ "${flags[@]}" "${includes[@]}" -c "$out/segments.cpp" -o "$out/before.o"
python3 -B "$d/gentle.py" c++ "${flags[@]}" "${includes[@]}" -c "$p/segments.cpp" -o "$out/after.o"
for version in before after
do
    python3 -B "$d/gentle.py" c++ "$out/test.o" "$out/$version.o" "$svg/obj/liblcd.a" -lm -o "$out/$version"
    python3 -B "$d/gentle.py" c++ -shared -Wl,-z,defs -o "$out/$version.so" "$out/$version.o" \
        build/tiger-check/{sharp,machine,microvision,brick}.o \
        build/review-gameking-agent/obj/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o \
        "$svg/obj/liblcd.a" -lz -lm
done
# Expected failures on the old renderer
python3 -B "$d/gentle.py" "$out/before"
python3 -B "$d/gentle.py" python3 -B "$t/test_lcd_controls.py" build/tiger-check/trial.so "$out/before.so"
# Expected passes
python3 -B "$d/gentle.py" "$out/after"
python3 -B "$d/gentle.py" python3 -B "$t/test_lcd_controls.py" "$out/before.so" "$out/after.so"
python3 -B "$d/gentle.py" python3 -B "$t/test_lcd_controls.py" build/tiger-check/trial.so "$out/after.so"
```

## Limits

Generated data only. No downloads, original game masks or programs, firmware,
user saves or MAME state conversion. Which commercial SVG masks contain
fixed marks remains unknown. Reopen and restore ran in one host process.
No independent rebuild of cached dependencies, Android build,
JNI, import, upgrade, physical or touch controls, hardware comparison,
Show FPS, full game, distribution or live release check.
