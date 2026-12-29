# Frame delivery across handheld checkpoint loads

30 December 2026 · #136 and #161 · local Linux host only

This follows [the four early handhelds](2026-12-30-early-handhelds.md) at
`5934a38c`. The signal under test is the return value of the native
`frame()` method and the pixels it copies. [HandheldScreen.poll](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
counts a submission when this method returns true.

The [shared frontend](../../engines/handheld/native/frontend.h) now hides
the pending frame during the core load. It releases the frame lock before
calling the adapter under the core lock. A successful load leaves only
newly submitted video available. A rejected load with no replacement
leaves the old frame available once. No pixel buffer copy or per-frame
counter is needed for the restore. The GameKing model filter and separate
restore wrapper have been removed.

## Callers reviewed

- [Fixed-size slots](../../engines/handheld/native/checkpoint.h) are used by
  BBK, Gamate, both GameKing adapters, standalone GP32, Mega Duck, both MRE
  adapters, SnowFish, Supervision and WQX.
- [LZ4 slots](../../engines/handheld/native/lz4-checkpoint.h) are used by
  Dingoo, Coolbar, LavaX and SPMP8000. Coolbar, LavaX and SPMP8000 write
  pixels directly under the shared frame lock. Coolbar reports only changed
  LCD content or dimensions.
- [Standalone MRE](../../engines/mre/portable/frontend.c) replaces
  `retro_unserialize` at the checkpoint include. Its successful restore clears
  pending input and calls `video()` synchronously with the restored LCD.

## Host probe

The [C probe](../../tools/handheld-frame-probe/check.c) compiles the adapter
source with the repository's Linux audio and log stubs and a small JNI
function table. The only inputs are generated pixels and a 64-byte state
buffer. The LZ4 cases use a four-byte literal block containing three bytes
of test data. The probe checks slot length and zero padding on reload.
The fake core compares bytes without decompressing or emulating a game.

| Adapter group | At `5934a38c` | With shared restore |
| --- | --- | --- |
| Supervision, Mega Duck, standalone GP32 | Old frame after a successful load without video | 3 passed |
| Dingoo, Coolbar, LavaX, SPMP8000 | Same stale delivery with LZ4 slots | 4 passed |
| Standalone MRE | Old frame during load, correct redraw after return | 1 passed, restored LCD delivered once and pending key cleared |

All eight cases checked saves, truncation before core entry, core rejection
with and without pending video, a short destination and single delivery.
The stub checked that the frame mutex was available inside the loader and
polled reentrantly. The seven adapters without MRE's redraw also exercised
a null video callback, a synchronous replacement on success and failure,
and polling before and after that replacement. Slot lengths were 64 bytes
for fixed-size saves, 36 for Dingoo and Coolbar, 26 for LavaX and 44 for
SPMP8000.

Run from the repository root on the maintainer workstation.

```bash
d=build/continuation-1229
source "$d/environment"
"$d/job" taskset -c 3 bash tools/handheld-frame-probe/check.sh
```

For the comparison, run the same probe in an isolated copy of the original
headers and adapters. The last command is expected to fail on that revision.

```bash
out=$(mktemp -d "$d/checkpoint-frames.XXXXXX")
"$d/job" taskset -c 3 bash -e -o pipefail -c '
    base=$1/base
    mkdir -p "$base/tools"
    git archive 5934a38c engines/handheld/native engines/arm/sky/arm.h \
        engines/{supervision,megaduck,dingoo,coolbar,lavax,spmp8000}/native/frontend.c \
        engines/gp32/portable/{frontend.c,board.h,machine.h,card.h} \
        engines/mre/portable/{frontend.c,mre.h,vm.h} \
        tools/moto-linux-probe/include/android/log.h tools/gp2x-probe/include | tar -x -C "$base"
    cp -R tools/handheld-frame-probe "$base/tools/"
    bash "$base/tools/handheld-frame-probe/check.sh"
' _ "$out"
```

## GameKing regression

The unchanged [EarlyHandhelds JNI test](../../tools/gameking-probe/EarlyHandhelds.java)
passed four new sessions and four cold restores in separate JVMs. The cold
run read copies of the prior run's generated states and checked byte-identical
immediate resaves. GM-218 and GM-220 each used 43,232 bytes, Hartung 3,836
and Epoch 3,024. The test checks rejection of a damaged state, pending video,
pause, successful rewind, resume and stop.

I verified the 17 non-Cub entries of the local input manifest and compared
all nine earlier files byte for byte with [freshly generated diagnostics](../../tools/gameking-probe/fixtures.py).
The run reused the earlier generated images and warm slots. Only the two
changed GameKing translation units and the two Java classes were recompiled.
Linking reused the other local objects from the [earlier check](2026-12-30-early-handhelds.md).
Their source builds were not repeated. Local outputs are under
`build/continuation-1229/checkpoint-frames.FoXlqX`.

```bash
set -eu
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/checkpoint-frames.XXXXXX")
prior=build/continuation-early-handhelds
port=engines/gameking/portable
old=build/review-gameking-agent/obj
"$d/job" taskset -c 3 bash -e -o pipefail -c '
    grep -v " cub/" engines/gameking/portable/inputs.sha256 | (cd build/gameking-portable/sources && sha256sum --quiet -c -)
    python3 -B tools/gameking-probe/fixtures.py "$1/images"
    for f in "$1/images"/*; do cmp "$f" "build/continuation-early-handhelds/images/${f##*/}"; done
' _ "$out"
"$d/job" taskset -c 3 cc -std=gnu11 -fPIC -fvisibility=hidden -O1 -Wall -Werror \
    -Wno-unused-function -Wno-sign-compare -Itools/moto-linux-probe/include -Itools/gp2x-probe/include \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c "$port/frontend.c" -o "$out/frontend.o"
"$d/job" taskset -c 3 g++ -std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC -I"$old" \
    -Ibuild/gameking-portable/sources/maestro/src -c "$port/machine.cpp" -o "$out/machine.o"
"$d/job" taskset -c 3 g++ -shared -Wl,--gc-sections,-z,defs,-soname,libabyssgameking_portable.so \
    -o "$out/libabyssgameking_portable.so" "$out"/{machine,frontend}.o "$prior"/trial/{epoch,timetop}.o \
    build/continuation-leapster/integration/leapster-*.o build/continuation-vsmile/join/vsmile-*.o \
    build/continuation-gamecom-restore/gamecom.o build/gamecom-check/bin/{sm8521,audio}.o \
    build/tiger-check/{sharp,segments,microvision,brick}.o "$old"/{core65,cpu-*,epoch-*,hartung,src-machine.cpp}.o \
    build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
"$d/job" taskset -c 3 javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$out/classes" \
    engines/gameking/host/io/github/eriark/abyssme/gameking/PocketCore.java tools/gameking-probe/EarlyHandhelds.java
jvm=(java -XX:+UseSerialGC -Xcheck:jni -ea -Djava.library.path="$out" -cp "$out/classes" \
     io.github.eriark.abyssme.gameking.EarlyHandhelds "$prior/images")
"$d/job" taskset -c 3 "${jvm[@]}" "$out/warm"
"$d/job" taskset -c 3 "${jvm[@]}" "$out/cold" "$prior/warm"
```

## Limits

The C probe simulates the core call and its timing on one thread. Only
the four GameKing-family diagnostics used a live runner and JVM. Other
callers received source review only. No private game or firmware input,
downloads, all-core build, Android package, device, visible FPS, audio
acceptance or release verification. The change affects pending native
delivery only. It does not erase an image already copied to the screen.
