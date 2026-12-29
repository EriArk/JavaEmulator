# Shared handheld controls and Show FPS on 30 December 2026

Local Linux host checks for #136 on the existing `main` workspace. The three
original Java files matched `c5591627` byte for byte. Other platform work was
in progress. No Android or distribution result follows from this run.

## What changed

- [HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
  refreshes the HUD when the running game's preview bar undoes a setting.
  The host sends the initial pause state and subsequent transitions. Opening
  the menu, losing focus, backgrounding, dismissing the menu and returning
  previously sent five pause commands before resume in the probe. Some
  backends save on each pause. Exit and restart now keep the old session
  paused, including a delayed dialog dismissal. A late startup callback
  cannot take over a newer successfully prepared session in the same process.
- In-place configuration changes release held keys, analog inputs and
  contacts. A key-up with a nonzero repeat count releases the button. A
  canceled Back or Menu release cannot open the menu.
- The existing [FpsCounter](../../app/src/main/java/javax/microedition/lcdui/overlay/FpsCounter.java)
  suspends sampling on window focus loss and detachment. It starts a fresh
  interval on return if still enabled. Changing the source or SWF label
  updates the current value immediately. No new Java counter, preference,
  limiter, layout or interpolation algorithm was added.
- [NativeHandheldProcess](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/NativeHandheldProcess.java)
  clears the previous frame flag on a screen announcement, rejects a
  mismatched output array without consuming the new frame and stops exposing
  frames on close. The reader drains queued PCM during a pause request and
  clears pending samples at the acknowledgement. An AudioTrack exception
  can silence that session while the parser continues to process other
  packets. Command submission and shutdown now use the same lock.

## What the counters measure

Source inspection only for the platform routes below. These checks do not
establish a rate for any actual game or validate a particular build selection.

- [HandheldScreen.poll](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
  advances its serial only when a frame is delivered. Extra redraws and
  GPU-generated intermediate frames do not increment it. Multiple producer
  frames can collapse to the most recent buffer. A static image can read
  zero. The count does not measure guest logic speed.
- The [JNI frontend](../../engines/handheld/native/frontend.h) consumes a
  fresh flag for the GameKing family including V.Smile and Leapster, GP32,
  MRE, GamePark, PicoSystem, Gamebuino META and Tiny Arcade. The
  [GamePark frontend](../../engines/gp2x/portable/frontend.c) submits video
  on a successful frame or restored screen. [ExEn](../../engines/exen/portable/session.cpp)
  consumes its VM presentation flag. Pocket PC and Gizmondo poll native
  frame data. The PMB887x display tracks produced and consumed buffers.
- Didj, Zaurus, native Palm and Zodiac use the shared packet reader. Only
  a complete `F` supplies pixels. `R`, `A` and `P` carry dimensions, PCM
  and pause acknowledgement. The handheld HUD measures consumed buffers.
  Portable Nokia GEOS overrides the serial with its count of delivered
  records, including the equal-image marker. The bada OSP player has its
  own producer serial. The separate WP7 player uses the shared HUD and
  [increments its property after a successful presentation](../../engines/winphone/portable/Xna.java).
  No engine counter was replaced.

## Checks and reproduction

**7 of 26 checks passed before the changes and 26 of 26 passed afterwards.**
The logs are `before.run`, `after.run` and `profile.run` in the ignored
`build/continuation-hud/logs` directory. The comparison used the same
fixtures in both runs.

- Twenty deliveries in 60 draw calls over 1000 ms read 20 FPS. The next
  static interval read zero. After a simulated 12-second pause, 25 frames
  over 1250 ms read 20 FPS. The direct supplier read 37 source FPS and then
  12 after a focus change that skipped 1000 intervening frames. A counter
  reset returned to the pending label.
- The gameplay checks include preview rollback, the menu and background
  sequence, a queued dismissal after restart, failure, exit, late readiness,
  switching sessions, held buttons, analog neutral, a direct pen contact,
  a controller touch zone and a configuration callback. Focus loss already
  released held inputs before the changes. Rotation did not.
- An `R F R` sequence used to return a zero-filled frame for the second
  announcement. A short destination threw and close left pixels readable.
  Both blocking and nonblocking audio paths previously submitted a queued
  PCM block after requesting pause. The new runs drained it without a write.
  Faults 0 through 5 cover normal partial writes, volume setup, pause, flush,
  release and a negative write result. All six reached the frame and exit
  callback and attempted one release. The tests do not measure how long
  already buffered hardware audio plays or interrupt a write in progress.

The [probe](../../tools/handheld-lifecycle-probe/LifecycleProbe.java) compiles
the unmodified source files selected for each run, including the shared screen,
controller input, touch zones and virtual axes. Its Android views, draw calls,
resources, clock, event queue, configuration storage, guest, audio device and
command sink are stand-ins. It directly feeds generated little-endian packets
to the Java reader. It starts no guest process. Each run uses only project
sources and generated values. No game, firmware or external download was used.

From the project root on this workstation, run the following in Bash. The
local environment supplies Ubuntu OpenJDK 17.0.21.1 and `cold_job`. The
scratch link uses the same CPU lock while keeping the heat log under the
probe directory. Each job starts below 68000 millidegrees on thermal zone 0,
at nice 18, with one CPU and a 160 MiB JVM heap. Exit 75 indicates a deferred
job. Repeat that step after cooling.

```bash
source build/continuation-1229/environment
out=build/continuation-hud
mkdir -p "$out"/{tmp,logs,before}
test -e "$out/cpu.lock" || ln -s ../continuation-1229/cpu.lock "$out/cpu.lock"
test "$out/cpu.lock" -ef "$d/cpu.lock" || exit 1
export TMPDIR="$PWD/$out/tmp"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"
d="$out"
probe=tools/handheld-lifecycle-probe
cold_job taskset -c 3 python3 -B "$probe/compile.py"
cold_job taskset -c 3 java -cp "$out/current/classes" ru.playsoftware.j2meloader.handheld.LifecycleProbe
```

For the comparison, the local `before` directory contains the three original
files. It can also be populated from the recorded commit. The baseline
probe intentionally returns a nonzero result.

```bash
src=app/src/main/java
for file in "$src"/javax/microedition/lcdui/overlay/FpsCounter.java \
            "$src"/ru/playsoftware/j2meloader/handheld/{HandheldActivity,NativeHandheldProcess}.java
do
    git show "c5591627:$file" > "$out/before/${file##*/}"
done
cold_job taskset -c 3 python3 -B "$probe/compile.py" "$out/before"
cold_job taskset -c 3 java -cp "$out/baseline/classes" ru.playsoftware.j2meloader.handheld.LifecycleProbe
```

The separate [profile probe](../../tools/handheld-lifecycle-probe/FpsProfileProbe.java)
passed with the existing [touch configuration harness](2026-12-29-touch-inheritance.md).
It used the local Gson 2.9.0 JAR and previously compiled profile classes.
The harness copies of DisplayPreview, ProfileModel, SharedProfiles and
GameEdits matched the current files. ProfilesManager uses the harness's
subset of production methods and file I/O substitutes. A new profile started
off. Preview and Undo worked. Keep and reload worked both ways and the
separate Java fixture retained `ShowFps=true`. Reload means a new model from
disk in the same JVM.

```bash
cp0=build/continuation-touch/run.k178Hq/classes:build/touch-check/gson.jar
cold_job taskset -c 3 javac -proc:none --release 11 -cp "$cp0" -d "$out/profiles" "$probe/FpsProfileProbe.java"
cold_job taskset -c 3 java -cp "$out/profiles:$cp0" ru.playsoftware.j2meloader.config.FpsProfileProbe "$out/tmp"
```

## Remaining checks and ownership

These are code observations for integration. No platform adapter was changed.

- [DidjActivity](../../engines/didj/host/io/github/eriark/abyssme/didj/DidjActivity.java)
  sets `closing` in `onDestroy()` and ignores a late `ready()`. If destruction
  precedes readiness, the host has no started core and the adapter can skip
  closing its machine. [ZodiacActivity](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacActivity.java)
  also sets `closed` only in `stopCore()`. A late ready callback that reaches
  the host is now rejected, but an adapter that never reports readiness
  still owns its pending launch. Both should close an outstanding machine
  on early destruction. Zaurus already checks this case. Calling every
  engine's stop function before initialization would also hit failed library
  loads and file-only imports.
- The private [Zodiac native host](../../engines/zodiac/native/android_host.cpp)
  can send a new size on a width change. ZodiacActivity updates its fields
  but does not override `framebufferGeometry()` to resize an existing screen.
  The reader now safely refuses unequal pixel counts. A private mode change
  still needs adapter verification. The standalone board uses a fixed size.
- [Gp2xPortable.exited](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPortable.java)
  sets `failure` while returning true. The local NokiaPlayer and MotoPortable
  candidates use the same order. HandheldScreen checks `error()` **before**
  `exited()` and posts finish immediately on true. A final native error
  discovered there can therefore be lost. Resolve the reason before
  signaling a clean exit or let the next poll report the error.
- [PmbSession.pause](../../engines/pmb887x/host/io/github/eriark/abyssme/pmb887x/PmbSession.java)
  sends a machine command. Its separate mono AudioTrack and scheduled
  keypad writes are outside the shared packet reader. Queue draining
  and delayed key transitions during pause need their own check.

The [existing Android HUD tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/FrameRateHudTest.java)
were read only. No Gradle, SDK, APK, JNI build, device, adb, actual controller,
real audio, GPU, rendering, safe-area or Android scheduling test ran. No real
game or save, upgrade, per-engine cadence, cold Android launch, catalog,
distribution or live release state was verified. The earlier private Retroid
results were not repeated. The local historical `build/checks/fps-136` evidence
directory was absent. Per-engine acceptance remains open.
