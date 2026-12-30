# WP7 portable Player on Android

Self-instrumentation for #77 and #161 in the maintainer's isolated Android 13
x86_64 Waydroid sandbox. This test-only app has no permissions, launcher or
exported activity. It runs the production Player in its own test process.
It uses two generated XNA diagnostics, with no retail game or private runtime.

## Prepare from the repository root

```sh
d=build/continuation-1229
source "$d/environment"
p=tools/wp7-probe/android
out="$d/wp7-art-probe"
python3 -B "$d/gentle.py" python3 -B "$p/prepare.py" "$out/assets"
```

[prepare.py](prepare.py) verifies [Tide Lights 1.0.0.0](../tide_lights.py)
against the [recorded digest](../../../docs/checks/2026-12-29-wp7-portable.md).
It builds Chimes with the same [CLI emitter](../cli.py) and generated PCM.
Only `tide.xap` and `chimes.xap` enter the asset root. The runner checks both
digests before launch.

For the maintainer's isolated `test-build.py` workflow use
`$p/AndroidManifest.xml`, API 34, minimum 29 and only `$out/assets`.
The Java 8 source inputs for javac are `@"$p/production.args" "$p"/src/*.java`
with the Android framework on the compile classpath. Keep host checks,
framework classes and the rest of the build directory out of the package.

## Android shell in the isolated sandbox

```sh
runner=io.github.eriark.abyssme.wp7probe/io.github.eriark.abyssme.wp7.runtime.Wp7Probe
am instrument -w -e phase all "$runner"
```

Expect three phase reports, `PASS WP7 all` and result code `-1`. A failure
reports the step and frame count. Check `AbyssXNA` if Player exits early.

* `play` resets only the probe's Tide Lights card. Android window touches
  hold the center, drag, cancel and tap the upper left. PixelCopy reads the
  posted SurfaceView after at least three new frame submissions per check.
  All 15 lamps must match `73e7 → 6223 → 6223 → 6223 → 6200`. The saved
  mask must be `6200` before and after Player closes.
* `restore` reopens the same card, checks `6200`, taps the lower right,
  checks the clear banner and zero save, then replays to `73e7`.
* `audio` requires a `30c0c0` frame. The guest sets green for a successful
  mono Play and blue for a successful right-panned stereo Play. These
  results cover AudioTrack startup. They do not measure audible output.

For a process restart, run the command with `phase play` and then
`phase restore` without clearing data. Compare the reported PIDs.
`all` recreates the activity and session within one process.

## Host evidence on 2026-12-30

The 13 production files and two probe files compiled in small javac 17
groups targeting Java 8. A local JVM check under `$out` exercised the
pixel assertions, eight Tide Lights posts, save and reopen, four chimes
and all four combinations of simulated audio acceptance. No APK, ART,
Android rendering, physical input or release check ran here. The app
library, separate WP7 process, controller mapping and FPS HUD are outside
this probe. It reads the HUD's frame counter.
