# GameKing, Hartung and Epoch compatibility on 30 December 2026

Linux x86-64 host checks for [#161](https://github.com/EriArk/JavaEmulator/issues/161),
[#94](https://github.com/EriArk/JavaEmulator/issues/94),
[#110](https://github.com/EriArk/JavaEmulator/issues/110) and
[#100](https://github.com/EriArk/JavaEmulator/issues/100). Work began on
`main` at `79f72aa1` while other changes were in progress. This follows the
[December 26 standalone checks](2026-12-26-standalone-handhelds.md).
Only the four original cartridge models were exercised. No change to the
selected backend, other players, source pins or notices.

## Reproduced defects

- **GM-218 and GM-220.** Rewriting ST2204 timer 1 mode at $26 before
  expiry kept the oscillator counter at zero. Even changing just the
  auto-reload bit restarted it. The [adapter](../../engines/gameking/portable/timetop.cpp)
  now masks the five writable bits and restarts the count on a clock or
  divider change, following [T1M](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/cpu/m6502/st2204.cpp#L369-L392).
  A polling diagnostic saw no request with repeated writes and a request
  with one write before the fix. The new interrupt handler test increments
  the DAC at 128 Hz. Both models now step from 0 to 128 to 256 at stereo
  pair indices 375 and 750 of 800, including with alternating $18 and $08.
- **Hartung Game Master.** An 8 KiB diagnostic read 11, 255, 255, 255 at
  $8010, $A010, $C010 and $E010. A 16 KiB image read 11, 12, 255, 255.
  The [loader](../../engines/gameking/portable/machine.cpp) now repeats
  the original bytes across the window as specified by the
  [board](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/handheld/gmaster.cpp#L251),
  [linear slot](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/bus/generic/carts.cpp)
  and [read semantics](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/bus/generic/rom.cpp).
  Both LCDs returned 11, 11, 11, 11 and 11, 12, 11, 12 respectively.
  The 32 KiB control returned 11, 12, 13, 14 in both builds. Checkpoints
  still identify the actual file by length and CRC, even when the mapped
  bytes of two files are identical. These sizes occur in the
  [catalogue](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/hash/gmaster.xml).
- **Epoch Game Pocket Computer.** The [LCD adapter](../../engines/gameking/portable/epoch.cpp)
  ignored $7E, $BE and $FE and always displayed page 0 first.
  [Hitachi HD44102CH, figure 5](https://bitchin100.com/files/hardware/HD44102.PDF#page=14)
  specifies four cyclic page orders. Each controller now selects its own
  top page while retaining its write cursor. Generated instructions tested
  all four starts on each controller, both halves of the right LCD, a
  $7E data byte, page wrap and restore. The six selector bits occupy the
  previously zeroed byte at offset 2991 in the v1 payload, offset 3019 in
  the file. Phase and all preceding fields retain their offsets. Old saves
  start at page 0. An older player ignores the selector byte. A reserved
  bit set with a recomputed CRC was rejected without changing live state.
- **All four models.** With a pending frame, pause and a successful load,
  the first JNI poll previously returned the old frame on all four.
  The [portable frontend](../../engines/gameking/portable/frontend.c) clears
  the pending delivery under the frame lock only on successful restore for
  these models. A failed load and a short destination preserve the pending
  frame. A second poll, successful paused restore or stop returns no frame.
  This tests the boolean delivery signal for Show FPS used by
  [HandheldScreen.poll](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java).
  The shared checkpoint header is unchanged. Other users of that header
  would need separate checks before generalizing the behavior.

## Inputs and replay

The 17 applicable offline files matched [inputs.sha256](../../engines/gameking/portable/inputs.sha256).
The four existing local test files matched both the [runner's SHA-256 values](../../tools/gameking-probe/test.py)
and the corresponding ZIP members in `build/pocket-review/fixtures`. I checked
the cached author's pages for [Aerial](https://inufuto.web.fc2.com/8bit/aerial/#gameking),
[AntiAir](https://inufuto.web.fc2.com/8bit/antiair/#gameking) and
[Chris Covell's demo](https://www.chrismcovell.com/GamePokekon/#downloads).
The Epoch system file matches the previously supplied edition, CRC32
`ee1ea65d`. No software or firmware was downloaded. No game, system image,
capture or state is included in the source changes.

| Host input | Frames | Distinct frames before / after save | PCM changes | State bytes |
| --- | ---: | ---: | ---: | ---: |
| GM-218 diagnostic | 64 | 2 / 2 | 51,200 | 43,232 |
| GM-220 diagnostic | 64 | 2 / 2 | 51,200 | 43,232 |
| Hartung diagnostic | 64 | 2 / 2 | 9,409 | 3,836 |
| Epoch diagnostic | 64 | 2 / 2 | 6,249 | 3,024 |
| Epoch built-in sliding puzzle | 240 | 42 / 9 | 3,294 | 3,024 |
| 1st Pokekon Demo | 1,830 | 110 / 382 | 8,066 | 3,024 |
| Aerial Mini on GM-218 | 451 | 83 / 108 | 0 | 43,232 |
| AntiAir Mini on GM-218 | 451 | 68 / 108 | 0 | 43,232 |

Each suffix matched uninterrupted execution immediately and in a new
process by SHA-256 over all pixels, stereo PCM and final checkpoint bytes.
PCM changes count left-channel transitions, with the prior sample reset to
zero at each test interval. The core produces 800 stereo pairs per nominal
60 Hz step at 48 kHz. This measures generated samples. Captures show the
shuffled puzzle, the music player and scrolling scene from the demo,
active Aerial play and 500 points in AntiAir.

The [original test launcher](../../tools/gameking-probe/fixtures.py) runs
the two 128 KiB cartridges without a system mixer. A separate diagnostic
counts [sound command $4B](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Sound.asm)
in test RAM. From the same frame-161 save, 108 steps each of idle, Right,
A and Right+A produced four distinct video sequences per game. Command
counts were 0, 0, 4, 4 for Aerial and 1, 0, 2, 4 for AntiAir. Neither
cartridge produced audible samples with the launcher.

The native tests exercised all mapped key bits, chords and releases,
including the Start and Select swap and both Epoch rows. The
[JNI probe](../../tools/gameking-probe/EarlyHandhelds.java) used two JVMs,
the actual PocketCore methods, a host AAudio sink and log stubs. It checked
125% speed selection, direction plus action, release, pause, a corrupt
slot, a foreign directory, frame consumption, exit and relaunch. All four
cold resaves were byte-identical. Generated `slot.gamekingstate` sentinels
remained intact. Only temporary `slot.pocketstate` files were written.

The previous host library had SHA-256
`d369188fea60a49e97f138ff42d441b23e283665fd7607e2c59ced42a7c917b9`.
The candidate had SHA-256
`eba4ee64839d1041d55bd58e5f089dd372578030f9834efb477de7c87e443eb7`.
For all eight cases the candidate loaded newly generated previous-library
saves, preserved the complete file on immediate resave and matched the next
28 frames, PCM and final state. A fresh JVM loaded separate copies and
matched frame 1 of the native neutral-input sequence at 10% speed. That
probe allows up to ten reference frames in case polling skips a frame.
The previous player cannot recover a display selection it never recorded.

## Reproduction on this workstation

Run in Bash from the checkout root with the prior offline inputs, Linux
objects and OpenJDK 17.0.21.1 available. Only four translation units are
rebuilt. The link uses the existing dependencies of the combined library.
The common job wrapper acquires the CPU lock, starts below 68000 on thermal
zone 0 at nice 18 and pauses work during heat. Each invocation is limited
to 21 active seconds. Exit 75 requires retrying that individual command.
All new runs below use a fresh directory under the ignored evidence root.

```bash
set -eu -o pipefail
umask 077
ulimit -c 0
source build/continuation-1229/environment
job=build/continuation-1229/job
root="$PWD/build/continuation-early-handhelds"
mkdir -p "$root"
out=$(mktemp -d "$root/recheck.XXXXXX")
mkdir -p "$out"/{trial,tmp,classes}
export TMPDIR="$out/tmp"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"
port=engines/gameking/portable
probe=tools/gameking-probe
dep=build/gameking-portable/sources
old=build/review-gameking-agent/obj
integration=build/continuation-leapster/integration
base="$integration/libabyssgameking_portable.so"
trial="$out/trial/libabyssgameking_portable.so"
"$job" taskset -c 3 bash -ec 'grep -v " cub/" "$1/inputs.sha256" | (cd "$2" && sha256sum -c -)' _ "$port" "$dep"
"$job" taskset -c 3 cc -std=gnu11 -fPIC -fvisibility=hidden -O1 -Wall -Werror -Wno-unused-function -Wno-sign-compare \
    -Ibuild/pocket-review/jni -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c "$port/frontend.c" -o "$out/trial/frontend.o"
flags=(-std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC -I"$old" -I"$dep/maestro/src")
for unit in machine epoch timetop
do
    "$job" taskset -c 3 g++ "${flags[@]}" -c "$port/$unit.cpp" -o "$out/trial/$unit.o"
done
"$job" taskset -c 3 g++ -shared -Wl,--gc-sections,-z,defs,-soname,libabyssgameking_portable.so \
    -o "$trial" "$out"/trial/{machine,epoch,timetop}.o "$out/trial/frontend.o" "$integration"/leapster-*.o \
    build/continuation-vsmile/join/vsmile-*.o build/continuation-gamecom-restore/gamecom.o \
    build/gamecom-check/bin/{sm8521,audio}.o build/tiger-check/{sharp,segments,microvision,brick}.o \
    "$old"/{core65,cpu-*,epoch-*,hartung,src-machine.cpp}.o build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
"$job" taskset -c 3 python3 -B "$probe/test.py" --early-only --lib "$trial" \
    --external build/pocket-review/fixtures --captures "$out/captures"
"$job" taskset -c 3 python3 -B "$probe/fixtures.py" "$out/images"
"$job" taskset -c 3 javac -proc:none --release 11 -d "$out/classes" \
    engines/gameking/host/io/github/eriark/abyssme/gameking/PocketCore.java "$probe/EarlyHandhelds.java"
jvm=(java -Xcheck:jni -ea -Djava.library.path="$out/trial" -cp "$out/classes")
pkg=io.github.eriark.abyssme.gameking
"$job" taskset -c 3 "${jvm[@]}" "$pkg.EarlyHandhelds" "$out/images" "$out/warm"
"$job" taskset -c 3 "${jvm[@]}" "$pkg.EarlyHandhelds" "$out/images" "$out/cold" "$out/warm"
```

Omit `--external` and its path for generated cases only. The optional
cross-version comparison used these extra local scripts and the same
four private inputs. They write fresh copies under the new run directory.

```bash
"$job" taskset -c 3 env PYTHONPATH="$probe" python3 -B "$root/cross.py" "$base" "$trial" "$out/cross"
"$job" taskset -c 3 javac -proc:none --release 11 -cp "$out/classes" -d "$out/classes" "$root/Cross.java"
"$job" taskset -c 3 "${jvm[@]}" "$pkg.Cross" "$out/cross" "$out/cross-jni"
```

A separate generated-only run passed with ASan and UBSan on `machine.cpp`,
`epoch.cpp` and `timetop.cpp`. Add `-fsanitize=address,undefined` to the C++
compile and link, plus `-fno-sanitize-recover=all -fno-omit-frame-pointer`
to the compile. Run the Python test under the same job wrapper with
`LD_PRELOAD=$(gcc -print-file-name=libasan.so)`,
`ASAN_OPTIONS=detect_leaks=0:abort_on_error=1` and
`UBSAN_OPTIONS=print_stacktrace=1`. The reused objects, C frontend and
JVM were outside sanitizer coverage.

Original evidence is in `build/continuation-early-handhelds/logs/`,
including `provenance`, `available`, `digests`, `repro-before`, `repro-after`,
`pending-before`, `pending-after`, `all-early`, `jni-first`, `jni-second`,
`cross-version`, `cross-jni` and `sanitized`. Raw frames are in
`final-captures/` under that evidence root.

## Remaining limits

No authorized local GM-218 or GM-220 firmware, GM-220 cartridge or
Hartung firmware and game pair surfaced in the available test collections.
The two GameKing homebrew results use the GM-218 model only. GM-220 and
Hartung coverage is diagnostic only. The Epoch demo is a homebrew demo
with a scrolling scene. No retail title or full game was tested.
The original [GameKing](2026-11-21-gameking.md),
[Hartung](2026-11-22-hartung.md) and [Epoch](2026-11-22-epoch.md)
device records used a different engine.

No old user data, real MAME state, import, backup, upgrade, Android build,
device, physical or touch controls, speaker, rendered Show FPS overlay,
interpolation, real-time rate or hardware accuracy was tested. No
distribution or live release check was performed.
