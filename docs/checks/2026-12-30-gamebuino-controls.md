# Gamebuino Classic controls before first launch, 30 December 2026

Local Linux host work for #113, #190 and #194. The baseline for
[GamebuinoLibrary](../../engines/gamebuino/host/io/github/eriark/abyssme/gamebuino/GamebuinoLibrary.java)
was the file at `286e199f`.

## Why a remap could disable two buttons

The library card and the player both bind the `gamebuino` layout.
[CartridgeLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/CartridgeLibrary.java)
also fills empty mapping tables with Libretro defaults. The Classic player
uses the web host, whose [key handler](../../engines/gamebuino/host/io/github/eriark/abyssme/gamebuino/GamebuinoGameActivity.java)
accepts Soft Right for B and Soft Left for C. It ignores the digits 9 and 7.
On a fresh Native arrows profile the card therefore showed different
bindings from the player. Changing just A in the library copied the entire
resolved table into a custom profile, which disabled Start and Select in play.

Classic now skips the inherited Libretro preset. The existing resolver
supplies Start → B and Select → C in both places. Saved tables can contain
intentional numeric bindings, so the fix leaves those tables intact.
Selecting Native arrows restores the defaults on a card whose Native arrows
profile is still untouched. Gamebuino META and the shared controls are unchanged.

## Host setup

The [JUnit regression](../../tools/gamebuino-probe/GamebuinoControlsTest.java)
calls the Classic library through a `CartridgeLibrary` reference so it also
exercises the inherited implementation on the baseline. It compares every
resolved input, edits A in a copy of Native arrows and checks sparse,
unbound and previously copied numeric mappings.

The additional local `CardProbe.java` imports a generated two-byte Intel HEX
record (`:020000000000FE` followed by `:00000001FF`, each with a line feed)
through `ManagedGameLibrary.installStream`. Each case has a fresh directory.
The record is only a card fixture. No game or firmware is executed.

The lab uses the project sources for both Classic classes, the cartridge
and managed libraries, Libretro keys, the platform resolver, controller
input, controller zones and the sparse array JSON adapter. It reuses the
touch-transfer JVM classes for the profile model, shared profiles and
`GameEdits`. The lab uses the application's profile load, save and copy
methods, the mapping methods from `KeyMapper`, and the editor and player
input paths extracted by `extract.sh`. The editor copy includes the extra
8-way numpad preset. Android views, key constants, storage services and
WebView evaluation use substitutes. The lab sends button events directly
to `ControllerInput` and records the JavaScript emitted by the Classic activity.

## Results

Four of six JUnit cases failed on the baseline. All six passed after
recompiling only `GamebuinoLibrary.java`.

| Scenario | Baseline | With the change |
| --- | --- | --- |
| Fresh card and independent first start | Card Start/Select were 57/55 (digits 9/7), player −7/−6. | The entire maps agreed. Start sent B and Select sent C. Reading the card alone created no config file. |
| Change only A to C before play | The saved profile sent C for A, then nothing for Start or Select. | While holding Up, A, Start and Select sent C, B and C with releases. A second player instance read the same values. Returning to Native arrows restored A, B and C. |
| Existing overrides | Both preservation tests passed. | A sparse Start → A and unbound Select survived. A full table with Start/Select → 9/7 still sent neither action. Opening each saved profile and preparing player input left its JSON byte-identical. |

The fresh player also sent Left plus B and C, released Left on input clear,
and mapped physical A/B/X to guest A/B/C. L2/R2 still produced no Classic
button. A separate Node check replayed the eight JavaScript calls from
the Up scenario through the project's [classic.js](../../engines/gamebuino/bridge/src/main/assets/gamebuino/classic.js).
With simulated time and a stub button bank, B, C and Up released on tick
four. Deactivation reset a held B. No AVR core or browser was involved.

In a separate JVM, `OldCard.java` opened a copy of the actual profile
written by the failing baseline remap. Both Native arrows and Custom 1
already contained 9/7. Opening the card and preparing the player preserved
all 27,513 bytes. On this copy, explicitly binding Start to B and Select
to C restored both actions after reopening and kept A mapped to C.
Holding physical B and Start together produced one B press and one release.

## Reproduction

The ignored workstation lab is `build/continuation-gamebuino-1230`. It
depends on the existing `continuation-touch-transfer` and
`continuation-zodiac-controls` fixtures. It uses JDK 17.0.21.1,
`javac -proc:none --release 11`, one processor, a 150 MiB heap,
Serial GC and JUnit 4.13.2.
Run these commands from the repository root with the prepared lab. The
baseline step intentionally exits 1 with four failures.

```bash
w=build/continuation-gamebuino-1230
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" bash "$w/stubs.sh"
python3 -B "$d/gentle.py" bash "$w/extract.sh"
for stage in input stubs before tests run-before after run-after
do
    python3 -B "$d/gentle.py" bash "$w/lab.sh" "$stage" > "$w/logs/$stage.log" 2>&1 ||
        [[ "$stage" == run-before && $? == 1 ]] || break
done
python3 -B "$d/gentle.py" node --single-threaded --jitless --max-old-space-size=48 "$w/bridge.js" "$w/logs/run-after.log"
python3 -B "$d/gentle.py" bash "$w/legacy.sh" compile
python3 -B "$d/gentle.py" bash "$w/legacy.sh" run
```

The local fixtures and logs stay outside Git. No Android screen, controller
hardware, touch path, linked profile, settings trial, actual gameplay,
APK, device update or release was checked.
