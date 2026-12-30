# Imported keypad positions on other native phones, 30 December 2026

Local Linux host check for #194 and #190 on `main`. The original
[TouchTemplate](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchTemplate.java)
matched `dbb7d8309e`. The [earlier rotation check](2026-12-30-touch-rotation.md)
covered a WIPI layout on the generic Java keypad.

## Reproduction

1. Generate a WIPI phone layout named `ActionProfile.abysslayout`. Assign
   7+9 to the 5 key, give it the caption `Pair` and set its width to 0.80
   in portrait and 1.20 in landscape. Encode and decode it with
   `TouchLayoutFile`, then select the imported profile as the global default.
2. Reopen WIPI, GNEX and BREW game configs. The underlying BREW keypad
   maps 5 to 0. Lay out the deck at density 1 and divide the width of
   5 by the width of 6. Press 5 at its center, then relayout or cancel
   and cancel once more to check for duplicate releases.
3. In GNEX save a landscape width of 0.70 and opacity 65. Change the shared
   widths to 0.90 and 1.10. Reopen GNEX, reset only `buttonGeometry`
   and save. Reopen again and export the resulting game layout.

Before the change GNEX and BREW both used 1.00 at all three sizes.
The two native phone keypads build distinct button objects even for
standard digits. Matching native buttons by object identity skipped
these positions. Automatic inheritance now translates standard phone
slots into the target keypad's IDs, including the landscape diagonals.
Call, Clear and End stay with the target. A source caption or hidden
flag is cleared on the copy when a custom binding or combination is
involved. Manual copies and the interchange format are unchanged.

## Results

Two new [TouchRotationTest cases](../../app/src/test/java/ru/playsoftware/j2meloader/config/TouchRotationTest.java)
failed before the change. All five passed afterward. The existing three
generic phone cases passed in both runs. The two new cases cover the GNEX
diagonal and field reset, as well as the BREW remap, captions, hidden
state and target-only key positions.

The separate file probe used byte-identical generated inputs. The table
shows the initial width ratios after selecting the profile. Portrait
(360×780) and square (480×480) agreed. Landscape used 800×400.

| Keypad | Before, portrait and square | Before, landscape | After, portrait and square | After, landscape | Action in both runs |
| --- | --- | --- | --- | --- | --- |
| WIPI | 0.80 | 1.20 | 0.80 | 1.20 | 7+9 |
| GNEX | 1.00 | 1.00 | 0.80 | 1.20 | 5 |
| BREW | 1.00 | 1.00 | 0.80 | 1.20 | 0 |

The source kept the caption `Pair`. The receiving keys displayed 5 and
0. Each press had a matching release and a second cancel produced no
additional event. Selecting the profile left all three game files
byte-identical.

The corrected run used three successive JVMs. After the shared edit,
GNEX kept 0.80 and 0.70 because a game overrides the whole geometry
field. BREW picked up 0.90 and 1.10. The edit left all three game
files untouched. Both GNEX saves used `GameEdits.Scope.PAGE`. After
the reset and restart, GNEX used 0.90 and 1.10 and kept opacity 65
as its only touch override. WIPI used the same widths and still sent
7+9. The checked configs kept Show FPS and the 176-pixel guest width.
The reimported GNEX export had source ID `gnex` and both updated widths.
Export left the GNEX game file byte-identical.

## Local commands and limits

Use the ignored workstation host files from the repository root.
The first JUnit invocation and the first `begin` are expected to fail.
Each command uses the shared CPU lock through `gentle.py`.

```sh
d=build/continuation-1229
source "$d/environment"
source build/continuation-touch-import-review/host
old=$(mktemp -d "$w/old.XXXXXX")
run=$(mktemp -d "$w/run.XXXXXX")
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/before" "$w/original/TouchTemplate.java" "$src/GameEdits.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/tests" "$tests/TouchRotationTest.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/tests" "$w/PhoneImport.java"
python3 -B "$d/gentle.py" java -cp "$w/before:$CLASSPATH" org.junit.runner.JUnitCore "$base.TouchRotationTest"
python3 -B "$d/gentle.py" java -cp "$w/before:$CLASSPATH" "$base.PhoneImport" "$old" begin
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/after" "$src/TouchTemplate.java"
python3 -B "$d/gentle.py" java org.junit.runner.JUnitCore "$base.TouchRotationTest"
python3 -B "$d/gentle.py" java "$base.PhoneImport" "$run" begin
python3 -B "$d/gentle.py" java "$base.PhoneImport" "$run" edit
python3 -B "$d/gentle.py" java "$base.PhoneImport" "$run" reset
cmp "$old/ActionProfile.abysslayout" "$run/ActionProfile.abysslayout"
```

The ignored `build/continuation-touch-import-review` directory holds the
host setup, probe, original template, `before.log`, `after.log`,
`baseline.log`, `begin.log`, `edit.log` and `reset.log`. Ubuntu OpenJDK 17.0.21.1
uses one active CPU, Serial GC, a 150 MiB heap and nice 18. The wrapper
starts or resumes below 73.5 °C and checks for a pause at 77 °C. Each
command has up to four seconds of active slices within 40 minutes.

The [transfer harness](2026-12-30-touch-transfer.md) and
[storage check](2026-12-30-layout-storage.md) supply existing local classes.
The codec uses Gson streaming instead of Android JSON reading. File I/O,
sparse arrays, drawing primitives and callbacks use host substitutes.
The controller defaults predate an unrelated Zodiac change. Dependencies
are Gson 2.9.0, JUnit 4.13.2 and Hamcrest Core 1.3. All inputs were
generated. No reporter file, game, firmware or download was used.
No Android picker, rendered UI, atomic recovery, physical input, gameplay,
device, Gradle, SDK, APK or live release check was performed.

### Integration check

Restricted the copy of target platform mappings to automatic phone
projection. The manual copy test now verifies that a previous BREW
mapping does not replace the editor's standard action. Recompiled
TouchTemplate and TouchRotationTest in the local `scope-hloP` directory
and ran those five tests again with it first on the host classpath.
All passed. The three-process exercise above preceded this restriction.
