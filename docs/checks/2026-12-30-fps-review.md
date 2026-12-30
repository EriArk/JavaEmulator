# Show FPS after a delayed frame count read, 2026-12-30

Local Linux JVM check for #190, #161 and #136 on `main`. The original
[FpsCounter](../../app/src/main/java/javax/microedition/lcdui/overlay/FpsCounter.java)
matched `a7f01e069d`. This follows the [lifecycle](2026-12-30-handheld-lifecycle.md),
[exit](2026-12-30-handheld-exit.md) and [checkpoint](2026-12-30-checkpoint-frames.md)
checks. Only the timestamp order in the shared HUD changed.

## Measurement and result

[HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
normally supplies the serial advanced by [HandheldScreen.poll](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
on a delivered buffer, as used by ExEn and MRE. Portable
[GEOS](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosActivity.java)
supplies its delivered record count. [bada](../../engines/bada/host/BadaActivity.java)
reads a synchronized counter, including [OspPlayer.presented()](../../engines/bada/host/OspPlayer.java)
for OSP. These paths received source review only.

The HUD took the initial timestamp after reading the count but subsequent
timestamps before reading it. Frames produced while waiting for a read
were included in that sample while the wait time fell into the next one.
Both timestamps now follow the count read.

The [probe](../../tools/handheld-frame-probe/FpsProbe.java) drives the shared
activity with Show FPS on and a generated serial advancing every 50 ms.
The virtual clock advances 12 seconds while paused, 100 ms inside the
resume baseline read and 50 ms inside the first scheduled read. Each
callback starts 1,000 ms after the previous read completes.

| HUD sample | Before | After |
| --- | --- | --- |
| Cold interval | 20 FPS | 20 FPS |
| Resume | … FPS | … FPS |
| 21 new frames in 1,050 ms | 21 FPS | 20 FPS |
| 20 new frames in 1,000 ms | 19 FPS | 20 FPS |

The HUD was hidden with no timer on pause. Each tick found one callback
and destruction left none. Waits are simulated, with no measured lock
latency or game cadence implied.

## Reproduction

Run at the repository root with the existing [exit check's standalone lifecycle
classes](2026-12-30-handheld-exit.md#reproduction). The original HUD compiled
byte for byte like the cached class. The other harness classes were reused.
The workstation environment supplies Ubuntu OpenJDK 17.0.21.1, one active
JVM processor and a 160 MiB heap. Each short command uses the common CPU
lock at nice 18. The local wrapper starts below 73500 millidegrees on
thermal zone 0 and pauses bursts at 77000.

```bash
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/fps-review.XXXXXX")
base=build/continuation-hud/exit/standalone/build/continuation-hud/current/classes
pkg=ru.playsoftware.j2meloader.handheld
f=app/src/main/java/javax/microedition/lcdui/overlay/FpsCounter.java
git show "a7f01e069d:$f" > "$out/FpsCounter.java"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -encoding UTF-8 \
    -cp "$base" -d "$out/before" "$out/FpsCounter.java" tools/handheld-frame-probe/FpsProbe.java
# Expected to fail on the two post-resume rates.
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/before:$base" "$pkg.FpsProbe"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -encoding UTF-8 \
    -cp "$base" -d "$out/after" "$f"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/after:$out/before:$base" "$pkg.FpsProbe"
```

The two runs returned 1 and 0 respectively. Compiled output stayed under
`build/continuation-1229/fps-review.jnqfJY`. The clock, callbacks, views and
profile storage are JVM stand-ins. No external data, game, firmware, native
runner, Gradle, SDK, APK, Android device, actual display, GPU interpolation
or release state was tested. Earlier suites and per-player acceptance were
outside this focused run.
