# Portrait gamepad gaps, 30 December 2026

Local Linux host check for #194 and #190 on `main`. The original
[TouchDeck](../../app/src/main/java/ru/playsoftware/j2meloader/input/TouchDeck.java)
and [ButtonGeometry](../../app/src/main/java/ru/playsoftware/j2meloader/input/ButtonGeometry.java)
matched `f152cef7` before editing. Only generated settings were used.

## Reproduction and result

1. Set a generic gamepad as the local touch default. On a 640 × 640 deck
   at 200 dpi, move L from (174, 277) to (289, 278) in the 345 px preview.
   This corresponds to a deck delta of (115, 1) multiplied by 640/345.
   Leave R, the D-pad and 123 in place. Save the profile after moving L.
2. Read the saved catalog into a fresh profile for Java, ESPboy or Thumby
   Color. Use a 540 × 846 deck at 240 dpi inside the 540 × 960 phone.
   Both decks select `tall:1:soft_left`. The horizontal offset scales with
   screen width while the default key width also depends on density.
3. Check the touch bounds and press on both sides of the shared edges.
   The normal face is inset by 3 dp per side. The original 36 px overlap
   in the touch bounds accounts for roughly 27 px of painted overlap.

| Horizontal touch bounds in deck pixels | R | L | 123 |
| --- | --- | --- | --- |
| Original Java reproduction, rounded | 114–222 | 186–294 | 318–534 |
| Updated Java, ESPboy and Thumby Color | 114–222 | 222–318 | 318–534 |

The 96 px gap holds a 64 dp wide key. L kept its original Y and height.
On Java the edges emitted the expected -7 and -6 press and release events.
ESPboy kept 9 and 7. Thumby Color kept Menu on 9 and the unbound L
emitted nothing. Tapping 123 opened the digit keys on all three.

The pre-change references were the owner's generated `pad0.png`, `pad1.png`
and `phone-new-{espboy,java,color}.png` under
`build/test-runs/20261230-080211-ln2nk0ig/evidence/ui`.
The table reports host geometry. Updated Android rendering, input gestures,
physical controls, APKs, games and release state were not checked here.

## Limits and preservation

A new move records the source width/height ratio as `gapAspect` only for
a clear space between the other soft key and 123. Both neighbours must
remain stationary. The key must be within a quarter of a row of their
vertical center. A narrower aspect can correct a collision only while the
key center remains inside that same unobstructed gap. It moves horizontally
as little as possible. Shrinking is limited to one eighth of the original
width and a minimum of 48 dp. Other controls and saved offsets stay fixed.

The move itself bypasses correction. A subsequent drag starts from the
visible center. Old profiles without the hint keep their positions, including
overlaps. Move the key again on the source deck to opt in. The check skips
wide layouts, compact mode, sticks, custom group placements, hidden or
resized row controls, a blocked gap and insufficient space.

The [eight host tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchGapsTest.java) passed with no
skips. Four failed on the original code. Coverage includes a full-width fit
against either neighbour, a clear target, square and landscape positions,
intentional overlap, repeated drag deltas, a zero delta, a game override
after reapplying the default and recovery after clearing that override.

With the fit and a plain nullable field, four preservation checks failed.
[SharedProfiles](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java)
serializes nulls in control snapshots. With the exact offset 0.25, adding
`"gapAspect":null` made `sameDefinition` return false and `capture` create
a `buttonGeometry` override when called before `resolve`. The field adapter
omits only an absent hint. The fixture simulates that ordering with a
generated old snapshot. It does not run a complete config migration.
Local catalogs must preserve nonempty hints. Version 1 and 2 file exchange
and older client compatibility are separate checks.

## Repeat the focused checks

Use the ignored local workspace below from the project root. It contains
the prepared host subset of TouchDeck from `build/continuation-touch/prepare.py`
with the layout, pointer and key handling code intact. The unmodified subset
matched `build/continuation-touch-transfer/src`. The harness substitutes
RectF, handler and sparse array implementations and omits drawing, themes
and Android legacy keypad services. The run used JDK 17, Gson 2.9.0,
JUnit 4.13.2 and Hamcrest 1.3. SharedProfiles and TouchTemplate were compiled
from the local sources matching `f152cef7`.

```bash
d=build/continuation-1229
source "$d/environment"
w=build/continuation-touch-gaps-FzuUWU
lab=build/continuation-touch-transfer
integration=build/continuation-layout-storage/integration-ZWSy
base=ru.playsoftware.j2meloader.config
export CLASSPATH="$w/classes:$integration/bin:$lab/classes:build/touch-check/gson.jar:build/pocket-review/jni/junit-4.13.2.jar:build/pocket-review/jni/hamcrest-core-1.3.jar"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -d "$w/local-tests" app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchGapsTest.java
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$w/local-tests:$w/current:$w/after:$CLASSPATH" org.junit.runner.JUnitCore "$base.TouchGapsTest"
```

The last command loads the field adapter from `current` and the revised
deck from `after`. For the original failure use `$w/local-tests:$CLASSPATH`.
For the comparison without the adapter use
`$w/local-tests:$w/plain:$w/after:$CLASSPATH`. Both comparison runs
intentionally return a failing JUnit status.

## File exchange and Android follow-up

The [file codec](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchLayoutFile.java)
initially omitted the optional source aspect from both the writer's copy and the
reader's expected shape. Local profiles retain the hint. Neither v1 nor
v2 defines that field. Existing files still use their original offsets.
A receiving device cannot infer a deliberate gap from a v2 file alone.
Move the key into a gap on that device to record a local hint.

I compiled the core file, template, shared-profile, model and mapping classes
from `cffc2af0` and the working tree into separate host classpaths.
Android's streaming JSON reader was substituted with Gson's JVM reader.
Both read the other's generated files with the right name, controls and
offset. Corresponding v2 outputs matched byte for byte for phone (798),
ESPboy (799) and Thumby Color (805). Both decoded the v1 forms and rejected
an unexpected aspect in both formats. Inputs, driver, checksums and log
remain under `build/continuation-1229/v2-sharing-WHrFtD`. This check did
not run the historical Android APK.

On Android 13, API 33, Waydroid x86-64, the new [round-trip case](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchRoundTripTest.java)
and all eight geometry cases ran as part of 24 passing focused tests
including inheritance and platform bindings. The isolated probe compiled
six changed Java inputs. It uses the production editor, shared control
store, file reader and deck with a test activity and input sink.

I created `FreshPad` on the square screen and dragged L by the amount in
step 1. Controller Up, A selected Save profile. The next A opened the
all-platform action, Right and A confirmed. After another process started
on the 540 × 960 phone, the catalog still showed one default. I inspected
the rendered decks and sent touchscreen events. On Java, x=221 emitted
−7 and x=222 and 317 emitted −6. ESPboy emitted 57 and 55 respectively.
At x=319 both could switch to digits. Thumby Color kept Menu on 57 and
left the moved key unbound. The two edge taps on that key emitted no
events. LB and A still emitted 42 and −5. The three decks opened with
no game overrides. Wide layout preservation was checked in the geometry
tests. The earlier [three-screen reference](2026-12-30-touch-android.md)
remains separate.

Private build `20261230-083149-qqp7vfm2` and
`build/test-runs/20261230-083636-i739a2sl/evidence` retain input hashes,
`results.log`, `actions.log`, `journey.log`, screen captures, session results
and package removal. The touch APK SHA-256 was
`54afc88e61d9a9dcfa1190a7adcadc3a454413b73cb697d57f2cdf89a610800d`.
Both temporary packages were removed. No game engine, physical controller,
Retroid, new ARM64 build or public release was tested in this follow-up.

## File transfer to a narrower board

A real Android screen exposed a difference between selecting a local
profile and exchanging a file. After copying an adapted square layout
through a file, the two soft keys on the ESPboy diagnostic screen overlapped
by 36 pixels. Its right key ended at x = 222 while the left key started
at 186. The local version kept its gap. See [board screens and evidence](2026-12-30-board-touch.md).

Version 3 now includes `gapAspect` only where the editor recorded an
unobstructed portrait Gamepad soft-key gap. This is independent of the list
of automatically hidden slots. Either piece of information requires a v3
reader. The normal geometry rules still respect deliberate overlaps,
manual sizes, obstructions and the opposite orientation. No old positions
are inferred. The v1 and v2 readers still reject the extra field.
Unmarked ordinary files still use v2.

[TouchGapsTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchGapsTest.java)
failed before the change at 185.99998 instead of 222 for the Color source.
The new case covers both the original phone profile and its Color adaptation,
the saved named copy, the new default and both hit edges.
[TouchRoundTripTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchRoundTripTest.java)
checks version selection, exact re-encoding, invalid values and invalid
targets. With the host JSON reader, all 20 cases passed (9 gap, 4 round
trip, 6 metadata, 1 byte-comparison test). The latter covers 12 ordinary
outputs. See `build/continuation-1229/gap-file/{before.log,fixed/after.log}`.
The independent Android pass used the platform reader and live input.
