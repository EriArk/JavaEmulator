# Samsung bada OSP overlapping touches, 30 December 2026

Private Linux x86-64 check for #75 and #161, starting at `31d0c730` on main.
The [BadaDoom 1.0.0 Wave executable and shareware WAD](2026-12-26-bada-osp.md#badadoom-100-for-wave)
matched both recorded SHA-256 values. The [cached probe](2026-12-30-osp-guest.md)
matched `8355f8e21256ac4d4d6bdd57d3affe7f3658d1926ba1ec30308fb63ada4f034b`.
Each process used an empty test home and the same unmodified inputs.

## Wrong selection after a lift

The [sequence](../../tools/bada-probe/contacts.seq) opens the main menu,
holds Down at (200, 420), taps Up at (200, 175) and moves the first contact
one pixel right within Down. It then lifts the first contact and taps Enter.
The previous [phone](../../engines/bada/osp/phone.cpp) always returned 0 from
`TouchEventInfo::GetPointId`. After Up was released, the tiny move repeated
Down and selected Options. The native player now assigns separate points
and event objects to contacts 0 and 1 within the same allocations.

| Zero-based frames | Previous CRC32 | Changed CRC32 |
| --- | --- | --- |
| 3, 6, 9 · New Game, Options, New Game | `2927d3a0`, `b35048bf`, `2927d3a0` | Same |
| 13–14 · cursor animation | `e5c3e8c7` | Same |
| 15–17 · after the move | `c20cec2d` | `e5c3e8c7` |
| 18–21 · Enter | `93db1e21` | `b3677614` (episode menu) |

All 15 frame CRCs through frame 14 matched. The [regression check](../../tools/bada-probe/test.py)
failed on the repeated action in the old log and passed on the changed log.
I compared frame 15 before the fix with the first Down in the saved
`build/continuation-osp/loaded.log` and frames 17 and 21 after the fix with
`build/wave-review/original/save2/frames`. These were existing menu traces.
No captures or game data are included.

## Reproduction

Use the local [cached objects](2026-12-30-osp-guest.md#reproduction), G++ 13.3.0
and software GLES. The six reused player objects, ELF header and static
Dynarmic 6.6.2 library matched the earlier hash lists. Only two translation
units were compiled. The changed probe SHA-256 was
`725aed4fc0851bfb209592e108971ff80ef7437bde7d47912b09339c0e233953`.
Run from the checkout root in a fresh directory. The original local logs
are under `build/continuation-1229/osp-session`.

```bash
d=build/continuation-1229
source "$d/environment"
run=(python3 -B "$d/gentle.py" taskset -c 3)
mkdir -p "$d/osp-session"
w=$(mktemp -d "$PWD/$d/osp-session/verify-XXXXXXXX")
mkdir "$w"/{tmp,before,after}
export TMPDIR="$w/tmp" LP_NUM_THREADS=1 EGL_PLATFORM=surfaceless
export LIBGL_ALWAYS_SOFTWARE=1 MESA_SHADER_CACHE_DISABLE=true
export LD_LIBRARY_PATH="$PWD/build/wave-review/pkg/usr/lib/x86_64-linux-gnu"
export LIBRARY_PATH="$LD_LIBRARY_PATH:$LIBRARY_PATH"
old=build/wave-review/adapter
guest=build/continuation-osp-guest
game=build/wave-review/original
seq=tools/bada-probe/contacts.seq
flags=(-std=c++20 -O1 -DNDEBUG -fPIC -Wall -Wextra -Werror -fvisibility=hidden
       -Iengines/bada/osp -I"$old/hle/src" -I"$old/generated"
       -Ibuild/bada-osp/work/dynarmic/src -Ibuild/wave-review/headers)
"${run[@]}" g++ "${flags[@]}" -c engines/bada/osp/phone.cpp -o "$w/phone.o"
"${run[@]}" g++ "${flags[@]}" -c tools/bada-probe/main.cpp -o "$w/main.o"
"${run[@]}" g++ -o "$w/probe" "$w/main.o" -lz "$w/phone.o" build/continuation-osp-play/cpu.o \
    "$guest/surface.o" build/continuation-osp/drive.o "$old"/{program,runtime,format}.o \
    "$old"/{libdynarmic,libZydis,libZycore,libmcl,libfmt}.a -lEGL -lGLESv2
args=("$game/Bin/BadaDoomApp.exe" "$game/Res")
sed -e 's/^9 6 /9 0 /' -e 's/^12 8 /12 2 /' "$seq" > "$w/before.seq"
"${run[@]}" "$guest/probe" "${args[@]}" "$w/before" 22 < "$w/before.seq" > "$w/before.log"
"${run[@]}" "$w/probe" "${args[@]}" "$w/after" 22 < "$seq" > "$w/after.log"
"${run[@]}" python3 -B - "$w" <<'PY'
import sys
from pathlib import Path
sys.path.insert(0, 'tools/bada-probe')
import test
work = Path(sys.argv[1])
try:
    test.check_contacts((work / 'before.log').read_text(), reference=True)
except AssertionError as error:
    assert 'repeated the menu action' in str(error), error
else:
    raise AssertionError('Expected the previous probe to repeat Down')
test.check_contacts((work / 'after.log').read_text(), reference=True)
PY
```

The [probe](../../tools/bada-probe/main.cpp) takes press, move and release
as 0–2 for contact 0 and 6–8 for contact 1. Only the second press and lift
use the new codes. The old probe needed both contacts sent as 0–2.
I ran the probes directly under cooling and called `check_contacts` with
`reference=True` on their logs. The full external suite was not run.

Only the native host received two contacts. Existing three-argument calls
default to contact 0 when recompiled. The Java player still forwards one
contact. No JNI, Android, controller, device, FPS, sound, level play,
save, release or Marmalade check in this pass.
