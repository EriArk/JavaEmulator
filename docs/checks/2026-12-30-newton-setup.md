# Newton OS at Play, 30 December 2026

Local source on `main` for [#185](https://github.com/EriArk/JavaEmulator/issues/185)
and [#190](https://github.com/EriArk/JavaEmulator/issues/190), Apple Newton
shelf 48. The Newton host started at `6b86eaa1`. This is a Linux host
check. The [November device record](2026-11-29-newton.md)
predates these changes.

## Selection and recovery

The earlier [player](../../engines/newton/host/io/github/eriark/abyssme/newton/NewtonActivity.java)
checked for a file after starting the activity. It used the `rom` string in
`newton` preferences or a single restored file. Without a selection it
offered the document picker, even with several images already installed.
The [package directory](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/NewtonPackage.java)
supplies a title and no reliable device choice.

The [library](../../engines/newton/host/io/github/eriark/abyssme/newton/NewtonLibrary.java)
now uses the existing Newton system hint and [shared setup](../../app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java)
when no usable image is present. Play checks for a regular file named
`newton/firmware/<64 lowercase hex digits>.rom` in the active library,
exactly 8 MiB with byte zero equal to `EA`. It rejects symbolic links
at the engine, firmware directory and file. A saved session alone cannot
supply the OS. Settings still bypass the Play check.

- A valid preference wins. If it is absent or points to a missing file,
  one usable image can launch without rewriting the preference.
- Multiple candidates without a selection, or a damaged selected file
  beside a usable alternative, go to the Newton picker. It lists digest
  prefixes and marks the presence of `session.state` for the current card.
  The player can select an installed image or open the document picker.
  This route starts the activity before manual choice, so cancelling there
  can still count as a launch. Cancelling shared setup leaves history alone.
- Raw import selects the supplied image. Collection ZIPs retain the
  [existing ranking](../../engines/newton/README.md) of 2100, 2000, eMate,
  then other names, with archive order for ties. The selected entry must
  also pass its CRC. These names and the header cannot establish the model
  or confirm boot compatibility.
- The worker finishes writing the same preference before resuming. The
  player requests a preference reload for the separate `:newton` process.
  It checks SHA-256 against the filename on its worker before opening
  [Einstein](../../engines/newton/native/guest.cpp). A same-size substitution
  can pass Play, then return to the player picker before native open.
  Each card retains `newton/data/<game digest>/<ROM digest>.rom/`.
  The [backup format](2026-12-30-firmware-backup.md), native interface and
  build selections are unchanged.

## Reproduce

From the checkout root with the maintainer's local CPU wrapper and
OpenJDK 17.0.21.1, run

```bash
d=build/continuation-1229; source "$d/environment"; "$d/job" python3 -B tools/newton-probe/check.py
```

The wrapper shares `cpu.lock`, runs at nice 18, starts below 68 °C and
pauses at 77 °C. Each invocation has 21 seconds of active time.
The compiler targets Java 11. Both JVMs use one processor
and a 160 MiB heap limit. The [generator](../../tools/newton-probe/check.py)
creates two minimal PKG directories, sparse marker files, a ranked ZIP
and a ZIP with a changed payload byte. All data and classes are temporary
under ignored `build/continuation-1229`. No downloaded input, real game,
firmware or private backup was used.

The original wrapper stopped the combined run with exit 75 after its
600-second wall limit, during cooling pauses. The generated fixtures,
Android doubles and compiled shared classes were present. The separate
compiler and JVM commands below reused that temporary directory under a
2,400-second wall limit. These are the recorded split steps. The scratch
directory was removed after the check. For a fresh run use the single
command above, which generates its own directory.

```bash
d=build/continuation-1229
source "$d/environment"
work="$d/newton-setup-k67wnyqn"
host=engines/newton/host/io/github/eriark/abyssme/newton
"$d/job" javac -J-XX:+UseSerialGC --release 11 -proc:none -encoding UTF-8 \
  -classpath "$work/classes" -d "$work/classes" \
  "$host/NewtonLibrary.java" "$host/NewtonActivity.java" tools/newton-probe/NewtonSetupProbe.java
"$d/job" bash -c 'cd -- "$1" && exec java -XX:+UseSerialGC -ea -cp classes io.github.eriark.abyssme.newton.NewtonSetupProbe' bash "$work"
```

## Result

The separate compile and test both exited 0. The JVM reported
`Newton passed, 11 blocked, 12 installed, 5 player opens`. These are
repeated checks on the first card of a two-card ZIP with two distinct
installed images, including sets that require a manual choice.

- Empty document selection, cancelling setup, a short file and removal
  after worker validation left the play count at zero. The ranked ZIP
  resumed the original card once. Settings remained accessible. An
  unprepared trial was blocked and a prepared trial launched.
- The player opened the expected package and digest-specific directory
  on all five calls. Cancelling the in-game picker kept the player open.
  Raw re-selection, manual choice among local images, a missing selector,
  restoration of a pending document request and reimport kept the original
  card ID, custom title, favorite, flash and session markers.
- Checks covered bad size, header, ZIP CRC, non-image ZIP, wrong preference
  type, path traversal, linked paths, a directory in place of a file and a
  library switch. Replacing one image with another under the original
  filename stopped before guest open. Importing the original bytes repaired
  that path and reused the existing session directory.

The [shared ledger](../../tools/resource-audit/routes.tsv) recorded
`required` and `setup` for 48 at handoff. The shared audit was not rerun
as part of this probe.

## Limits

The [probe](../../tools/newton-probe/NewtonSetupProbe.java) compiles the
production registry, managed card, package reader, setup queue, Newton
library and activity. [Android stand-ins](../../tools/newton-probe/activity.py)
record picker callbacks and native open arguments. The test shares an
in-memory preference map across contexts. It cannot establish Android
cross-process cache coherence, provider behavior or durability. It does
not simulate storage replacement during a read or power loss. Session
and flash files are markers. No Android build, rendered layout, touch,
controller, FPS, audio, native loading, firmware boot, save decoding,
full backup round trip, device or release state was checked.
