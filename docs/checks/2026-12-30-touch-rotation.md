# WIPI keypad positions on a Java phone, 30 December 2026

Local Linux host check for #190 and #194 on `main`. The original
[TouchTemplate](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchTemplate.java)
matched `aa98d655`. The [29 December check](2026-12-29-touch-inheritance.md)
covered the other direction, from a generic phone to WIPI.

## Reproduction and result

Set a generated WIPI `ActionProfile.abysslayout` as the global default.
The native keypad stored the portrait 5 key under
`tall:0:platform:wipi:platform:wipi:53` and the group under
`portrait:platform:0`. Java looked up `tall:0:literal:53` and
`portrait:0:0`. Before the fix the phone used **1.00 for both width and
group scale at all three sizes**. WIPI used the saved values.

Automatic inheritance now translates the shared keypad positions before
merging the other orientation and overlay mode. Native Call, Clear and End
have no generic key. The file format and manual template path are unchanged.
The first two [TouchRotationTest cases](../../app/src/test/java/ru/playsoftware/j2meloader/config/TouchRotationTest.java)
failed before the fix and passed afterward. They also cover the diagonal
ID, overlay separation and exclusion of a native remap.

The fixed probe used three successive JVMs and one generated library.
Each pair below gives the measured width of 5 divided by the width of 6,
then the group scale looked up using the deck's active placement ID.
The 360×780 and 480×480 results agreed throughout. Density was 1.

| Catalog change | WIPI tall or square | Java tall or square | WIPI 800×400 | Java 800×400 |
| --- | --- | --- | --- | --- |
| Select imported profile | 0.80 / 0.80 | 0.80 / 0.80 | 1.20 / 0.90 | 1.20 / 0.90 |
| Edit same profile | 1.10 / 0.86 | 1.10 / 0.72 | 0.75 / 0.77 | 0.75 / 0.90 |
| Clear selection | 1.00 / 1.00 | 1.00 / 0.72 | 1.00 / 1.00 | 1.00 / 0.90 |

After the first row, discard a Java width edit and save only the portrait
group scale of 0.72. The existing override covers the whole placement
field, so the landscape scale stays at 0.90. Each catalog write left both
game files byte-identical. Both retained Show FPS and the 176-pixel guest
width. Each simulated press of 5 produced one release on relayout or
cancel, including a second cancel to check for duplicate releases.

The before and after inputs matched byte for byte. A separate check
derived a version 1 fixture by removing the null chord and caption fields
from the generated version 2 file and changing its version. Both imports
produced byte-identical version 2 phone exports that decoded with both
orientations intact. No reporter file, game, firmware or download was used.

## Captions on a reassigned button

A separate regression set the WIPI 5 key to send 7 and made the button
hidden with the caption `Seven`. The first geometry change correctly
dropped the mapping on Java but kept the misleading caption and hidden
flag. The new test failed on that caption. The projection now discards
both properties if a different binding or a chord was removed. It keeps
the width, location and the caption of an unchanged key. The WIPI profile
still has its own caption and visibility on reuse. All three targeted
tests passed after recompiling only TouchTemplate. The extra run used
`labels-*` in the same local evidence directory. The three-JVM sequence
above ran before this caption adjustment.

## Local reproduction

Run each command separately from the project root. The ignored `host`
file selects the local JDK environment's 150 MiB heap, one active CPU,
Serial GC, the existing `build/continuation-touch-transfer` host classes,
Gson 2.9.0, JUnit 4.13.2 and Hamcrest Core 1.3. The first two Java runs
are expected to fail on the original class. The remaining runs should pass.

```sh
d=build/continuation-1229
source "$d/environment"
source build/continuation-touch-aspect/host
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/before" "$w/original/TouchTemplate.java" "$src/GameEdits.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/probe" "$w/RotationProbe.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/tests" "$tests/TouchRotationTest.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/after" "$src/TouchTemplate.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$w/probe" "$w/OlderFile.java"
base=ru.playsoftware.j2meloader.config
old=$(mktemp -d "$w/old.XXXXXX")
run=$(mktemp -d "$w/run.XXXXXX")
python3 -B "$d/gentle.py" java -cp "$w/before:$CLASSPATH" org.junit.runner.JUnitCore "$base.TouchRotationTest"
python3 -B "$d/gentle.py" java -cp "$w/before:$CLASSPATH" "$base.RotationProbe" 1 "$old"
python3 -B "$d/gentle.py" java org.junit.runner.JUnitCore "$base.TouchRotationTest"
python3 -B "$d/gentle.py" java "$base.RotationProbe" 1 "$run"
python3 -B "$d/gentle.py" java "$base.RotationProbe" 2 "$run"
python3 -B "$d/gentle.py" java "$base.RotationProbe" 3 "$run"
cmp "$old/ActionProfile.abysslayout" "$run/ActionProfile.abysslayout"
python3 -B "$d/gentle.py" java "$base.OlderFile" "$w"
```

The older-file check reads the retained `verified/ActionProfile.abysslayout`.
Logs are under `build/continuation-touch-aspect`. OpenJDK 17.0.21.1 ran
through the shared lock at nice 18. The fixture uses plain file I/O,
Gson streaming in place of Android JSON reading, rectangle and sparse
array substitutes and the layout and input subset of TouchDeck.

No Android build, rendered UI, physical input, actual game or release
verification. On Retroid, check existing games and saves after an in-place
update, then repeat the two-platform import, rotation, cancel, local edit,
restart and removal with touch and controller input.
