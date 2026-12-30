# Samsung bada OSP frame submission, 30 December 2026

Local Linux x86-64 work for [#75](https://github.com/EriArk/JavaEmulator/issues/75)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). The starting
OSP files on main matched `5120e909`. The separate Marmalade player is unchanged.

## Audio evidence

I used the local [BadaDoom 1.0.0 Wave inputs](2026-12-26-bada-osp.md#badadoom-100-for-wave)
from the author's project at `df9a10270e286c8dae463e47b06165b74e21b40f`.
The executable and shareware WAD matched SHA-256
`0cda964f6fdb9aaf2e3a28f7f1a95cc48fe6c45eccde6e7dda92ba17e19ccf75`
and `1d7d43be501e67d927e415e0b8f3e29c3bf33075e859721816f652a526cac771`.
Two other staged copies of the executable had the same digest. The local
routing test's `slam.oap` used the generated hard-float guest and a three-byte
S3E marker. I found no second authorized native game in the local OSP inputs.

The loader reported hard float, 168 imports and 2,860 relocations.
I checked the undefined dynamic symbols, needed libraries and defined sound
symbols. The executable imports OSP application, base, system and UI methods.
None of the 168 imports identifies an audio output call or a dynamic symbol
lookup. `I_InitSound`, `I_StartSound` and `I_InitMusic` are guest functions in
`.text`. The local `sound_module`, `music_module` and `sound_modules` symbols
are in `.bss`. Those names alone establish no sample format, playback callback
or buffer ownership. The three verified [bada-hle inputs](../../engines/bada/osp/prepare.py)
contain the GPLv3 text and ELF helpers. They supply no media API declaration.
A licensed interface description and a guest exercising it are still needed.
No audio path was added or heard.

## Host rendering

The [surface](../../engines/bada/osp/surface.cpp) previously queried four
uniform locations and sent all four values on every draw. It now resolves
locations once per linked program. The first draw uploads all values. Later
draws update the projection after a matrix operation and the tint and texture
flag after changes. Each surface starts with its own state. The
[service checks](../../engines/bada/osp/program.h) can use literal messages
without constructing temporary strings. The graphics bridge builds a detailed
error string only if GLES reports an error.

The [linker counters](../../tools/bada-probe/draw-counts.c) recorded calls up
to each `glReadPixels` in the native probe. I used fresh homes and eight frames
of BadaDoom. I injected a press at (55, 42) before frame 4 and a release at
the same position before frame 6. Both logs showed the title CRC32
`d4fa6cb6` at 0–3 and menu CRC32 `2927d3a0` at 4–7. The two stdout logs matched
byte for byte, SHA-256 `d505ff338674197ef818b2fe10de02f3e98d00d3b14f8cac4d6ae8fb9374e6cd`.

| Calls across eight frames | Previous | Changed |
| --- | ---: | ---: |
| Draw arrays | 112 | 112 |
| Vertex attribute pointers | 120 | 120 |
| Uniform location queries | 448 | 4 |
| Uniform uploads | 448 | 106 |
| Scalar C++ allocations through the wrapped symbol | 1,834,651 | 1,693,961 |

Allocation counts include startup and JIT work in statically linked code.
They omit driver internals and other allocators. Intervals ending at frames
2 and 3 dropped from 622 and 625 such calls to two each. These counts measure
work submitted on this host. No time or FPS improvement was measured.

The [generated ARM guest](../../tools/bada-probe/draw.c) passed
[`test_draw_state`](../../tools/bada-probe/test.py) with all 1,920,000 pixels
checked across five 800 × 480 frames. The sequence was white, red and green
halves, red and black halves, textured blue, then white with texturing off.
Frame 2 issued two draws with zero uniform uploads. The guest exited at 5.
The four older fixtures matched the [input check](2026-12-30-bada-input.md)
byte for byte. The new `draw.exe` SHA-256 was
`a9043fb7d228075d70c9296d3a5ccb025ec6405ec315903ffe415e8d734b422c`.
I also changed only the generated guest's `TRIANGLE_STRIP` constant from 5 to
`0xffff` in an ignored copy. Compiling it with the same hard-float flags and
requesting one frame with empty resource and home directories produced
`OpenGL ES rejected glDrawArrays`, status 1 and no frame.

## Reproduction

Use the cached Linux objects from the [compatibility check](2026-12-30-bada-compatibility.md)
and [26 December build](2026-12-26-bada-osp.md). I rechecked the three
bada-hle hashes, the combined notice, the earlier host probe and JNI digests,
and the pinned Dynarmic 6.6.2 archive of compiled objects
(`libdynarmic.a` SHA-256 `07e93ceccce3f4b859a11cddfa9aa86132b6c76bb0b52384086bdc02b331ff71`).
No new inputs were downloaded. The workstation's serial LLD wrapper and
cooling wrapper are local. Run each command separately from the checkout
root. Use a fresh output directory under the ignored work area.

```bash
d=build/continuation-1229
source "$d/environment"
run=(python3 -B "$d/gentle.py")
w="$PWD/build/continuation-osp-play/repeat"
old=build/wave-review/adapter
prev=build/continuation-osp
game=build/wave-review/original
exe="$game/Bin/BadaDoomApp.exe"
mkdir -p "$w"/{tmp,old-home,new-home}
export TMPDIR="$w/tmp" pkg="$PWD/build/wave-review/pkg/usr"
export LD_LIBRARY_PATH="$pkg/lib/x86_64-linux-gnu"
export LIBRARY_PATH="$LD_LIBRARY_PATH:$LIBRARY_PATH"
export LP_NUM_THREADS=1 EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1
export MESA_SHADER_CACHE_DISABLE=true ARM_CLANG="$pkg/bin/clang-17" ARM_LLD="$PWD/$prev/ld-serial"
"${run[@]}" readelf --dyn-syms -W "$exe" > "$w/dynamic"
awk '$7=="UND" && $8 {print $8}' "$w/dynamic" | cut -d@ -f1 | c++filt
"${run[@]}" readelf -Ws "$exe" > "$w/symbols"
"${run[@]}" readelf -dW "$exe" | grep NEEDED

for unit in surface phone cpu
do
    "${run[@]}" g++ -std=c++20 -O1 -DNDEBUG -fPIC -Wall -Wextra -Werror -fvisibility=hidden \
        -Iengines/bada/osp -I"$old/hle/src" -I"$old/generated" -Ibuild/bada-osp/work/dynarmic/src \
        -Ibuild/wave-review/headers -c "engines/bada/osp/$unit.cpp" -o "$w/$unit.o"
done
"${run[@]}" gcc -std=c11 -Wall -Wextra -Werror -Ibuild/wave-review/headers \
    -c tools/bada-probe/draw-counts.c -o "$w/draw-counts.o"
head=("$w/draw-counts.o" -Wl,--wrap={glUniform1i,glUniform3fv,glUniform4fv,glGetUniformLocation,glVertexAttribPointer,glDrawArrays,glReadPixels,_Znwm} "$old/main.o" -lz)
libs=("$prev/drive.o" "$old"/{program,runtime,format}.o
      "$old"/{libdynarmic,libZydis,libZycore,libmcl,libfmt}.a -lEGL -lGLESv2)
"${run[@]}" g++ -o "$w/old" "${head[@]}" "$prev/phone.o" "$old"/{surface,cpu}.o "${libs[@]}"
"${run[@]}" g++ -o "$w/new" "${head[@]}" "$w"/{phone,surface,cpu}.o "${libs[@]}"
for version in old new
do
    printf '4 0 55 42\n6 2 55 42\n' | "${run[@]}" "$w/$version" "$exe" "$game/Res" \
        "$w/$version-home" 8 > "$w/$version.log" 2> "$w/$version.stats"
done
cmp "$w/old.log" "$w/new.log"
"${run[@]}" bash tools/bada-probe/fixtures.sh "$w/samples"
"${run[@]}" python3 -B - "$w" <<'PY'
from pathlib import Path
import sys, unittest
sys.path.insert(0, 'tools/bada-probe')
import test
w = Path(sys.argv[1])
test.PROBE, test.fixtures = w / 'new', w / 'samples'
suite = unittest.TestSuite([test.OspTests('test_draw_state')])
raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
PY
```

Only `surface.cpp`, `phone.cpp` and `cpu.cpp` were rebuilt for the changed
player. Cached units still use the earlier inline diagnostic helper. The
counters apply to the objects listed above. The local run used the existing
quit sequence, whose only events in the eight-frame window are shown here.
A shell wrapper redirected the generated guest's stderr to retain the counts.

No full suite, game beyond the opening menu, save, Java or JNI execution,
Android build, physical controls, displayed FPS, device or release check.
