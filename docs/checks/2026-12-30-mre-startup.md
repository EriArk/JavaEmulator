# MRE activity startup, 30 December 2026

Local debug source for #58 and #161. Linux x86-64, JVM only. Inspected
`main` at `eb365c80eb5d`. The [earlier mtmine64 check](2026-12-30-mre-world.md)
recorded 12.5071 host CPU seconds for a fresh world. That run was not repeated.

## Ownership and timing

[JNI start](../../engines/handheld/native/frontend.h#L282) sets pause, calls
[the portable opener](../../engines/mre/portable/frontend.c#L46) or
[the private opener](../../engines/mre/native/frontend.c#L16), then creates
the frame thread. The portable path calls `mre_open` on the caller. The
private path changes the working directory and loads the game. JNI stop
joins the frame thread. Java start, stop and checkpoint share one class lock.

[MreGameActivity](../../engines/mre/host/io/github/eriark/abyssme/mre/MreGameActivity.java)
keeps the storage guard, installed card lookup, profile and
[session selection](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java#L89)
on the UI thread. [MreStartup](../../engines/mre/host/io/github/eriark/abyssme/mre/MreStartup.java)
orders drive preparation, private asset registration, start, checkpoints
and stop on one process-wide worker. The worker retires when idle.
Only the attached activity receives the result on the UI thread. The
existing screen and focus, resume and menu rules control the initial pause.
There is no new loading screen.

[Shared close](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java#L341)
skips `stopCore()` before `sessionStarted()`. A replacement calls `finish()`
on its predecessor. Finish and recreation detach a pending launch, and
destruction covers both pending and attached sessions. Detach drops the
receiver immediately and queues cleanup before the next open. A successful
abandoned start is stopped even if the UI never handles its result. Failed
opens do not own a core. Already requested saves precede shutdown.

This does not interrupt an open already in JNI or undo guest writes. A new
game can wait in the worker queue for an earlier open and stop. A slow card
or profile lookup can still delay the UI. Session selection now precedes
drive preparation, so a drive error can arrive after the previous activity
has closed. Native code, the shared host and the two save formats are unchanged.

## Linux evidence

Ubuntu OpenJDK `17.0.21.1+2-1-24.04.1-Ubuntu`, Java 11 target.
The [probe](../../tools/mre-probe/StartupProbe.java) runs the production
startup helper and drive preparation against temporary files. Latches
hold fake native calls and a separate queue holds UI callbacks.

* 11 simulated opens, seven successes, seven matching stops. No stale
  success, failure or checkpoint delivery. A second detach was harmless.
* Checked private and portable paths, the old-slot notice flag, success
  and failure, replacement during open and save, cancellation before open,
  stop without UI dispatch and delayed delivery after replacement.
* A false result, a linkage error and a runtime exception reached the
  current receiver. An invalid drive root failed before the open callback.

From the checkout root with the workstation's local CPU guard, run each
leaf separately. Logs from this run are in the ignored
`build/continuation-1229/mre-start/{compile,startup}.log`.

```bash
d=build/continuation-1229
source "$d/environment"
w="$PWD/$d/mre-start"
h=engines/mre/host/io/github/eriark/abyssme/mre
mkdir -p "$w"
export TMPDIR="$w" JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -Djava.io.tmpdir=$w"
python3 -B "$d/gentle.py" taskset -c 0 javac --release 11 -proc:none -Xlint:all -Werror \
    -d "$w/classes" "$h"/{MreStorage,MreStartup}.java tools/mre-probe/StartupProbe.java
python3 -B "$d/gentle.py" taskset -c 0 java -cp "$w/classes" \
    io.github.eriark.abyssme.mre.StartupProbe "$w"
```

### Additional local activity check

A separate JVM run compiled the changed activity with the actual shared
`HandheldActivity` and `HandheldScreen`. The local fixture uses the
[shared Java stand-ins](../../tools/handheld-lifecycle-probe/compile.py),
a manually dispatched main queue, fake installed IDs and synchronized
Java substitutes for JNI start, checkpoint and stop. No SDK, native
library or game was loaded. The check passed with seven matching stops.

* Switching during a blocked open finished the first activity. The second
  attached paused, resumed on the normal lifecycle path and survived the
  first activity's late destruction.
* A blocked save preceded replacement. Old input, pause, speed, frame
  and exit callbacks did not reach the replacement.
* Finish, destruction and recreation each closed a successful open before
  UI delivery. A rejected start reached the existing error path. The
  simulated private path registered assets before opening.

The extra fixtures and `standins.log`, `host-compile.log` and `activity.log`
are local only in `$w`. With those fixtures and the classes above, run
from the checkout root in the same Bash shell.

```bash
python3 -B "$d/gentle.py" taskset -c 0 python3 -B "$w/standins.py"
python3 -B "$d/gentle.py" taskset -c 0 javac --release 11 -proc:none \
    -cp "$w/classes" -d "$w/host" -sourcepath "$w/stubs" \
    "$w/ActivityProbe.java" "$h/MreGameActivity.java" \
    app/src/main/java/javax/microedition/lcdui/overlay/FpsCounter.java \
    app/src/main/java/ru/playsoftware/j2meloader/{handheld/{HandheldActivity,HandheldScreen},input/{ControllerInput,ControllerZones,VirtualAxes},ui/{NativeFrame,PictureScale}}.java
python3 -B "$d/gentle.py" taskset -c 0 java -Dwork="$w/activity-work" \
    -cp "$w/host:$w/classes" io.github.eriark.abyssme.mre.ActivityProbe
```

## Android checks still open

1. On the existing installation, confirm the library and saves remain
   visible. Use a separate fresh world and a known saved session. Check
   first-frame latency and main-thread responsiveness during startup.
2. Use Back, Home and resume, lose focus, recreate and switch to another
   MRE game while opening. Check for a responsive return, a single active
   game, correct pause and audio, and no stale alert, toast or input.
3. Check an open error and retry, touch and physical controls, Show FPS,
   save/load, rapid relaunch and cold restore. Check the old-slot notice
   and private asset/audio path separately in the matching configurations.

No Android build, platform runtime, hardware, gameplay, upgrade or release
verification in this run. Live release state was not rechecked.
