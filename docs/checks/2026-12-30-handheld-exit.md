# Handheld launch and exit checks, 2026-12-30

Local JVM follow-up to [the shared lifecycle checks](2026-12-30-handheld-lifecycle.md)
for #136. The three pre-change files matched `6234929b` byte for byte. The
shared activity, process reader, FPS counter and previous probes stayed unchanged.

## What changed

- [DidjActivity](../../engines/didj/host/io/github/eriark/abyssme/didj/DidjActivity.java)
  validates the cartridge ID before loading its profile and claims the session
  before preparing the runtime on a worker. Previously an older worker could
  replace a newer game. A late completion removes its own temporary tree.
- Didj and [ZodiacActivity](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacActivity.java)
  release a pending process on finish or destruction even before the first
  ready packet. The shared host still closes started sessions. Failed runners
  are released before the alert. Late callbacks cannot reopen the screen or
  override the result. Zodiac accepts one outstanding save request and retains
  the portable retry and private failure paths.
- [HandheldScreen](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
  keeps a previously reported error and reads the final error again when
  `exited()` returns true. It captures that result once before posting to the
  UI thread. An already finishing or destroyed activity and a detached view
  ignore that post. A focus change cannot trigger another exit poll.
- Zodiac reports subsequent LCD sizes through `framebufferGeometry()`.
  Reallocating the buffer preserves the presentation count. Copies for the
  renderer, recent games and touch zones wait for actual pixels at the new
  size. No controls, HUD layout or FPS preferences changed.

## Host evidence

| JVM check | Passed | Local log under `build/continuation-hud/exit/logs` |
| --- | ---: | --- |
| ExitProbe with the three original files | 9/39 | `baseline.run` |
| ExitProbe with the three edited files | 39/39 | `current.run` |
| Unchanged LifecycleProbe compiled separately | 26/26 | `standalone.run` |

The [exit probe](../../tools/handheld-exit-probe/ExitProbe.java) uses generated
directories, IDs, empty files, pixels and messages. Its in-memory Process
substitute feeds the real NativeHandheldProcess reader and the two activity
listeners. Tests also invoke retained listeners directly after closure so that
the reader's own callback filter cannot mask a stale activity callback.

- Pending finish, destroy and game replacement were exercised on both sides
  of process creation. The tests check Didj runtime cleanup and retention of
  the generated user directory. Both hosts received normal and error packets
  before and after readiness. Zodiac also received a legacy package result,
  repeated save requests, a failed save and a portable retry.
- The synthetic Zodiac sequence was 320 × 240, a fresh frame, 480 × 320,
  a draw without pixels and a fresh frame. The serial stayed at 1 across the
  size announcement, reached 2 on the new pixels and stayed there on redraw.
- The probe compiles the Java players Gp2xPortable, NokiaPlayer and MotoPortable
  with generated JNI results. A small host uses the two current exit and error
  delegation methods from Gp2xActivity. Before the change all five terminal
  errors produced a normal finish. GP2X, Maemo, MeeGo, MotoEZX and MotoMAGX
  now report the captured error once and still finish on clean exit. Other
  cases cover an earlier error, focus changes, detachment, a concurrent finish,
  destruction, in-place rotation and recreation.
- LifecycleProbe used its original JVM stand-ins. Coverage includes focus,
  controls, pause, FPS cadence, audio faults and teardown.

## Reproduction

Run from the repository root with the local JDK 17 environment, CPU 3 and
the two local candidate sources in `engines/gp2x/mobile/java` and
`engines/gp2x/motorola-portable/java`. No downloads are needed. The new
probe reuses the Android stand-ins in `build/continuation-hud/current/src`.
They were already present from the earlier lifecycle check.

The shared `cold_job` takes the same `build/continuation-1229/cpu.lock` for
each command, waits for thermal_zone0 below 68000 millidegrees and more
than 3400000 KiB available memory, then runs one job at nice 18. The
environment sets one active JVM processor, a 160 MiB maximum heap, tier 1
compilation and no perf data. The commands also use Serial GC, Java 11
source compatibility and a 15 second limit on each test JVM.
The final six compile and test commands started between 61000 and 66000
millidegrees according to `logs/heat`. These are start readings only.

```bash
source build/continuation-1229/environment
out=build/continuation-hud/exit
mkdir -p "$out"/{tmp,logs,before}
test -e "$out/cpu.lock" || ln -s ../../continuation-1229/cpu.lock "$out/cpu.lock"
test "$out/cpu.lock" -ef "$d/cpu.lock" || exit 1
export TMPDIR="$PWD/$out/tmp"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"
d="$out"
set -o pipefail
probe=tools/handheld-exit-probe
pkg=ru.playsoftware.j2meloader.handheld
test -f build/continuation-hud/current/src/android/app/Activity.java ||
    cold_job taskset -c 3 python3 -B tools/handheld-lifecycle-probe/compile.py

git show 6234929b:app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java > "$out/before/HandheldScreen.java"
git show 6234929b:engines/didj/host/io/github/eriark/abyssme/didj/DidjActivity.java > "$out/before/DidjActivity.java"
git show 6234929b:engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacActivity.java > "$out/before/ZodiacActivity.java"
cold_job taskset -c 3 python3 -B "$probe/compile.py" "$out/before"
# The baseline reports failures and returns 1.
cold_job taskset -c 3 timeout 15s java -cp "$out/baseline/classes" "$pkg.ExitProbe"
cold_job taskset -c 3 python3 -B "$probe/compile.py"
cold_job taskset -c 3 timeout 15s java -cp "$out/current/classes" "$pkg.ExitProbe"

base="$out/standalone"
mkdir -p "$base/tools/handheld-lifecycle-probe"
cp tools/handheld-lifecycle-probe/{compile.py,LifecycleProbe.java} "$base/tools/handheld-lifecycle-probe/"
test -e "$base/app" || ln -s "$PWD/app" "$base/app"
cold_job taskset -c 3 python3 -B "$base/tools/handheld-lifecycle-probe/compile.py"
cold_job taskset -c 3 timeout 15s java -cp "$base/build/continuation-hud/current/classes" "$pkg.LifecycleProbe"
```

## Limits

Nokia and Motorola were local player candidates. Their app selection and
packaging remain unverified. The private Gp2xSession path was read only. It
returns false on a diagnostic and exposes that error on the next normal poll.
The private Zodiac host sends a size announcement on width changes. The
portable runner uses a fixed size. The probe checks ordered announcements
and frames. It cannot resolve an unannounced change or prove ordering if
equal-area modes swap before the UI receives the new dimensions.

No native program, firmware, ROM, game or user save was used. No Gradle,
SDK, APK, Android device, real picker, storage import, audio output, GPU,
rendering, physical controller or live release check ran. Actual startup,
concurrent device events and per-engine FPS acceptance remain open.
