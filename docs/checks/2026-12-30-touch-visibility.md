# Automatic gamepad buttons, 30 December 2026

Local source and Linux host evidence for #190 and #194. The assigned
files on `main` at `672d0006` matched `9a1ef839` before editing.
Inputs were generated settings and the maintainer's existing captures.

## Reproduction and production route

Repeat the [square to phone move](2026-12-30-touch-gaps.md) with a phone
gamepad as the default for all platforms. Leave the game unassigned with
no mapping override. The earlier Waydroid captures are under
`build/test-runs/20261230-083636-i739a2sl/evidence/ui`.
`phone-new-espboy.png` shows two empty face buttons and **123**.
`phone-new-digits.png` shows twelve dashes after switching layers.
`phone-new-color.png` shows an empty soft key next to Menu on Thumby Color.

[`EspboyActivity`](../../engines/espboy/host/io/github/eriark/abyssme/espboy/EspboyActivity.java)
and [`ThumbyColorActivity`](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyColorActivity.java)
extend `BoardWebActivity`. Its parent
[`PackagedWebActivity`](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/PackagedWebActivity.java)
passes the engine-prefixed configuration directory to
[`HandheldActivity.prepareSession`](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java).
That loads the game and binds its target controls. When touch controls
are enabled, [`HandheldScreen`](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
draws and forwards events through
[`NativeTouchControls`](../../app/src/main/java/ru/playsoftware/j2meloader/input/NativeTouchControls.java)
to the same [`TouchDeck`](../../app/src/main/java/ru/playsoftware/j2meloader/input/TouchDeck.java)
used in the probe. This route was traced in source.

## Visibility and preservation

* When the selected default adapts a gamepad to a different control set
  without a phone keypad, `TouchTemplate` identifies the slots it had to
  leave unbound. An explicit source unbind remains available.
  `SharedProfiles` records those slots only in memory when applying the
  settings. A change of profile during an in-game trial suspends that
  decision. Undo restores it.
* Gameplay removes those keys from drawing and hit testing after placement
  and gap fitting. If all twelve number-layer keys are automatically
  unavailable, the deck closes that layer and omits **123**. The layout
  editor retains both layers for assignment. An available key restores
  access to the number layer.
* The mapping table is one override. A pre-existing table owns every entry,
  including any unbound values identical to the default. Explicit empty
  and null overrides stay intact. A standalone copy has no automatic
  classification until a shared default is resolved. Automatic adaptation
  alone adds no field to a catalog, game config or layout file. The
  per-game exception for new manual edits is described below.

## Host checks

Before the change, 30 tests passed in the gap, default, default binding,
inheritance and round-trip suites. The final run passed all 41 tests
with no skips. The logs contain 15 button and geometry cases in
`final-buttons`, 18 default and inheritance cases in `final-defaults`
and eight round-trip and fallback export cases in `final-exchange`.

The [gap tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchGapsTest.java)
kept the editor's R, L and **123** touch edges at 114–222, 222–318 and
318–534 px in the 540 × 846 deck at 240 dpi. Java retained all three.
ESPboy kept RGT and LFT at the same edges. Thumby Color kept Menu.
In gameplay both boards rejected touches on the removed switch and
Thumby Color also rejected the former L hit area.

The [visibility tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchAutoVisibilityTest.java)
use 540 × 846, 640 × 640 and 846 × 540 deck pixels at density 1.5.
The first five cases failed on the original deck because an unused button
was still present. An additional trial test caught stale suppression of
an identically mapped personal profile on a live model.
The corrected deck passed all seven visibility cases and eight gap
cases. A layout draft assigned ESPboy ESC to the left face button and
RGT to **#**. Both actions worked after saving and loading a fresh
model. Resetting the mapping override hid both unused slots again.
An added unbound button, its later assignment and a left stick stayed
available alongside the filtered buttons.

The comparison used a fixed generated catalog ID and separate output
directories on the original and updated classpaths. Java, ESPboy and
Thumby Color each used an inherited table, a remap with an explicit
unbind, an empty map and a null map. All 40 files matched byte for byte.
These comprise the catalog, 12 saved settings snapshots, 12 portable
configs, 12 v2 layouts and the three final game configs.

## Repeat locally

Run from the checkout root using the ignored
`build/continuation-touch-visibility` workspace. Its `paths` file points
to the host dependencies from the [gap checks](2026-12-30-touch-gaps.md),
including the prepared v2 reader, JDK 17, Gson 2.9.0, JUnit 4.13.2 and
Hamcrest 1.3. `deck.py` reuses the extraction in
`build/continuation-touch/prepare.py`. The unedited subset matched the
previous `after/TouchDeck.java`. The context stub directs test storage
to this workspace. Compilation targets Java 11.

```bash
d=build/continuation-1229
source "$d/environment"
source build/continuation-touch-visibility/paths
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/before" "$w/src/Context.java" "$p/config/GameEdits.java" "$w/src/TouchGapsTest.java" "$t"/Touch{RoundTrip,Default,DefaultBindings,Inheritance}Test.java
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/tests" "$w/src/VisibilityBytes.java" "$t/TouchLayoutFallbackExportTest.java"
python3 -B "$d/gentle.py" python3 -B "$w/deck.py" after
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/after" "$p/config"/{ProfileModel,SharedProfiles,TouchTemplate}.java
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/after" "$w/after/TouchDeck.java"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/tests" "$t"/Touch{AutoVisibility,Gaps}Test.java
python3 -B "$d/gentle.py" java -XX:+UseSerialGC org.junit.runner.JUnitCore "$base".Touch{AutoVisibility,Gaps}Test
python3 -B "$d/gentle.py" java -XX:+UseSerialGC org.junit.runner.JUnitCore "$base".Touch{Default,DefaultBindings,Inheritance}Test
python3 -B "$d/gentle.py" java -XX:+UseSerialGC org.junit.runner.JUnitCore "$base".Touch{RoundTrip,LayoutFallbackExport}Test
```

The original deck and config classes follow `$w/after` on the classpath.
The original gap test is under `$w/src`. Run the original five suites
without the two leading class directories. Use a fresh destination for
each file comparison.

```bash
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "${CLASSPATH#*:*:}" org.junit.runner.JUnitCore "$base".Touch{Gaps,Inheritance,DefaultBindings,RoundTrip,Default}Test
pair=$(mktemp -d "$w/compare-XXXXXX")
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -ea -cp "${CLASSPATH#*:}" "$base.VisibilityBytes" "$pair/before"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -ea "$base.VisibilityBytes" "$pair/after"
python3 -B "$d/gentle.py" diff -qr "$pair/before" "$pair/after"
```

The generated comparison files are in `stored-before` and `stored-after`.
The driver is `src/VisibilityBytes.java`. JUnit output is in `logs`.

## Limits

Only JVM layout, configuration and synthesized deck calls were exercised.
The host uses stand-ins for Android files, `RectF`, handlers and sparse
arrays, Gson's streaming JSON reader and a subset of the profile manager.
The editor check uses its deck factory and layout copy code. Drawing,
theme services, Android dialogs and legacy keypad services are outside
the harness. The captures above predate this change. No updated rendering,
Android run, controller, game, device, APK, upgrade or release state was
verified here.

## Waydroid control surface

The follow-up Android 13 x86_64 control probe used
`build/test-runs/20261230-095541-ki4frygc` and recorded its UI,
`results.log` and `journey.log` under
`build/test-runs/20261230-100053-tg4ixsk9/evidence`. All 27 targeted
tests passed. Created and moved a shared pad on the square screen,
selected it for all platforms, restarted on the phone, then exercised
Java, ESPboy and Thumby Color. In `ui/phone-new-espboy.png` and
`ui/phone-new-color.png` only usable buttons appear. The former digits
hit area did nothing. Java retained the switch. All slots remained
available in `ui/color-edit-all.png`.

One further defect appeared after binding the empty soft key to LB + RB
for Color only. The chord produced down 35, 42 and up 42, 35. The
editor saved the entire table as explicit, so `ui/color-override.png`
and `ui/color-post-chord-layer.png` show a returned switch and an empty
layer. The ESPboy default remained intact. These are production controls
in a diagnostic activity, without board execution, a combined APK or
physical input hardware.

## Partial game edits and controller confirmation

`ProfilesManager.copy` now carries the derived slots into the editor.
On the first single binding change to an adapted gamepad, the editor
records the remaining automatic slots in the game's optional
`touchInheritedUnbound`. Choosing **Unbound** explicitly removes that
slot from the list even when its numeric code does not change.
Resetting the mapping override drops the list. A full preset or a full
gamepad template also replaces it. The initial game-only fix did not
change the shared catalog or the `.abysslayout` schema. See the later
transfer fix below. There is no inference or
migration for existing full tables. The original host byte comparison
above predates this per-game addition.

`MenuPrompt` now starts plain text confirmations on **Cancel** and
handles left and right on the two buttons. Previously the first right
arrow selected the non-scrolling message and A moved to Cancel.
Long messages remain scrollable. Text input and the color chooser have
their own focus handling.

The incremental Waydroid follow-up used
`build/test-runs/20261230-101750-zkvsvmrv`. Eight Java inputs changed.
The nine targeted `TouchAutoVisibilityTest` methods passed on Android 13,
including undo, an explicit unbind with an unchanged code, clearing the
override, a single digit and a chord on a fresh read. See
`build/test-runs/20261230-102148-4d8l9388/evidence` for `results.log`,
`journey.log`, `actions.log`, `ui.sha256` and `ui/`.

1. Create FreshPad, move L and save at 640 × 640, 200 dpi. Use A to
   choose the global default. The UI hierarchy shows **Cancel**, then
   **OK** on one right press, **Cancel** on left, then right and A
   applied the profile. See `choose-all`, `focus-ok` and `focus-cancel`.
2. Reopen at 540 × 960, 240 dpi. Use the editor to recover the spare
   Color soft key, assign LB + RB and save. The new key sent 35 and 42
   down and released 42 then 35. ESPboy reported zero overrides.
3. In a new Android process (22791 then 23192) the same Color chord
   worked again. The region x 0–539 and y 485–887 matched pixel for
   pixel in `color-override`, `color-post-chord-layer`, `color-reopened`
   and `color-reopened-released`. Touching the former **123** location
   opened no layer and sent no action. Both temporary UIDs were removed.

The editor and buttons ran in a control harness with Android input
events. This does not verify hardware keys, an upgrade or game execution.

## Saving and sharing an adapted gamepad

With the preceding fix alone, saving a Thumby Color adaptation as a new
profile or exporting it could bring back twelve blank digits. A deliberately
empty # and twelve automatic gaps produced identical version 2 files.
Reproduction on the host is under
`build/continuation-1229/touch-export-visibility/observed.txt`.

Named profiles and portable backups now keep the classification alongside
the corresponding Gamepad mappings. A local edit to one slot keeps the
others. Previews copy the resolved classification when replacing the
editor model. A new target resolves actions for its own control set. No
classification is inferred from a full table of old unbound mappings.

The writer adds `bindings.automaticUnbound` only when necessary and uses
file version 3 in that case. A [placement hint](2026-12-30-touch-gaps.md#file-transfer-to-a-narrower-board)
can also require version 3 without a list of hidden slots. The list must contain 1 to 19 sorted, unique
IDs of unbound Gamepad slots without chords. Older readers reject version 3.
Ordinary exports remain version 2. Versions 1 and 2 still load. The 128 KiB
limit and the restriction to one touch layout still apply.

* 12 ordinary version 2 files matched the old writer byte for byte in a
  host comparison using Gson. All 18 visibility and codec tests passed
  with the host UI doubles in `build/continuation-1229/v3-current/suite.log`.
* The first Android compilation lacked the legacy keyboard arrays in the
  test double. The incremental build `20261230-105935-e5sgmdmg` used the
  real `LegacyLayout` and recompiled 11 of 90 inputs. Source hashes matched.
  In `20261230-110700-nfj8kcp6/evidence/results.log` all 42 tests passed
  on Waydroid Android 13 x86_64 with no skips. These covered 12 visibility
  cases, 6 file metadata cases, 4 round trips, 11 inheritance cases,
  5 template cases and 4 fallback exports. They included a named copy,
  a portable restore, selecting a global default, local exceptions, undo,
  individual empty slots and adapting a restored Color profile to ESPboy.
  Both temporary packages were removed.
* The Android suite used real layout code and file reads with a reduced
  app host. It did not include a manual exchange of a version 3 attachment
  between phones, physical hardware, or a combined build.
