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
## Optional managed card and player check

The [card probe](host/CardProbe.java) is a separate, private test-only
entry point. Do not put it or the XAPs in a distributable app. It requires
the production WP7 host, installer, controls and settings, in addition to
`production.args`. The standalone activity probe above has no such dependencies.

Use an isolated application ID and private empty storage. Retain the
portable bridge's EngineFactory, Wp7Close receiver, Wp7Launch and Player
manifest declarations with the actual `:wp7` process. Include the app's
screenshot settings provider under the test ID for appearance preferences.
Declare CardProbe only in this test application, exported with
`android:permission="android.permission.DUMP"`. In the test Application's
`onCreate`, after ordinary process setup, install the [input observer](host/GameInput.java)
only in the player process.

```java
if (getProcessName().equals(getPackageName() + ":wp7")) {
    registerActivityLifecycleCallbacks(new io.github.eriark.abyssme.wp7.GameInput());
}
```

Use the exact [local test XAPs](../../../docs/checks/2026-12-30-wp7-guest.md)
as `PongTwo.xap` and `SignalDock.xap` in the test assets. Package the default
properties too. The probe checks the input and installed SHA-256. Use the
disk-backed test builder for packaging and transfer. In a fresh isolated
test installation, launch `io.github.eriark.abyssme.wp7.CardProbe` with the
string extra `phase`. Watch `Wp7CardProbe` in the test UID's log.

1. `pong` checks the fresh card and sends two taps at the multiplayer menu.
   Check the frame numbers logged around the pair and the posted paddle.
   Use the game menu to exit and verify the player process is gone.
2. `zones` holds X alone for a miss, then X and Y together for a catch.
   The next five inputs come through the touch surface. Wait for six lights
   and `PASS zones`. Enable Show FPS in the menu and return to the library.
3. Confirm the player process has stopped, then stop only this test package
   without clearing its storage. `restore` must find the card with one play,
   its zones, the completed board and a numeric FPS sample.
4. For independent visual checks use `open` with string extra `layout` set to
   `modern` or `classic`. This installs Signal Dock if needed and leaves the
   controls to the operator. It does not run the score sequence. Check touch
   and controller focus on the game menu and both editors. Exit and remove
   the temporary package.

Use a fresh installation for the independent `pad` phase with `layout`
set to `modern`. It writes a game mapping with two center actions, a legacy
phone digit and one explicit unbind. There are no zones. PixelCopy checks
the boat position after an unused direction, the up-right diagonal, a tap
after releasing the diagonal and the left stick pushed right. Then open
Controller mapping, unbind A, save and return to the library. Stop this
test package without clearing storage. The next `open` can take a boolean
extra `verifyPad` set to true. It must read both center actions, both
unbinds and the original phone digit from the active profile. Inspect the
mapper on both interface styles. Remove the test package after use.

The [local check](../../../docs/checks/2026-12-30-wp7-card.md) records
the substituted shell components, observed workflow and hardware limits.
