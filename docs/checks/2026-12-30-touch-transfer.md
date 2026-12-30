# Export a locally remapped touch button, 30 December 2026

Local Linux host work for #190 and #194 on `main`. This follows the
[inheritance checks](2026-12-29-touch-inheritance.md). Only the three new
[TouchRoundTripTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchRoundTripTest.java)
cases are in this comparison.

## Reproduction

1. Import a generated Gamepad layout with a left stick, the 123 switch and
   a top button bound to 1+3. Save it as the shared default.
2. In one game, assign the number layer's 5 button to 0 and save. Leave the
   combinations inherited. In the shared layout, assign that same button to
   7+9. Reopen the game and tap 123, then 5.
3. The button presses and releases 0. Export the game's effective layout.
   The original exporter failed with `IOException: Invalid layout` during
   its own decode check. It included both the local 0 binding and the
   inherited 7+9 combination. The deck ignores a combination when its first
   key differs from the button's action.

[TouchTemplate](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchTemplate.java)
now checks the first key when taking a detached copy. It omits conflicting
combinations for explicitly mapped keys and extra buttons. It leaves the
game's inherited data in place. The file format and incoming file validation
are unchanged. The change does not infer missing bindings or migrate settings.

## Host checks

**Two failures before the fix, three passes after it.** The original
`TouchTemplate.java` matched `1fc279a046` byte for byte. The number layer
case and the GP32 case both stopped at the first-key check in
[TouchLayoutFile](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchLayoutFile.java).

- At density 1, the reopened game sent 0 at 360×780. After export, decode
  and application to a fresh draft, the button sent 0 at 800×400. A second
  game sent 7+9 at 480×480. All three released their keys. The 1+3 action,
  original shared selection and local remap survived. The source game still
  held the inherited combination after export.
- The GP32 copy retained a local B binding on A and the matching Select+Start
  combination on a wide toggle. Reversing which binding conflicted kept A+B
  on A and just Start on the toggle. Both source combinations stayed intact.
  These are model checks without GP32 input events.
- A generated incoming file with its primary action changed from 1 to 2
  but its combination still set to 1+3 was rejected in both runs.

## Local commands and limits

From the repository root on this workstation, run each command separately.
The original comparison exits with status 1. The final command uses the
same compiled test class with a separate copy of the changed template.

```sh
d=build/continuation-1229; source "$d/environment"; "$d/job" bash build/continuation-touch-transfer/check.sh prepare
d=build/continuation-1229; source "$d/environment"; "$d/job" bash build/continuation-touch-transfer/check.sh before
d=build/continuation-1229; source "$d/environment"; "$d/job" bash build/continuation-touch-transfer/check.sh after
```

The ignored `build/continuation-touch-transfer` directory contains the helper,
source snapshot and logs `prepare.log`, `before.log` and `after.log`. It reads
the earlier local stand-ins from `build/continuation-touch/prepare.py` and
`build/touch-check/h.py`. The local dependencies are Ubuntu OpenJDK 17.0.21.1,
Gson 2.9.0, JUnit 4.13.2 and Hamcrest Core 1.3. The helper uses
`javac --release 11`, one active processor, Serial GC and a 150 MiB heap.
The shared job wrapper uses nice 18 and the common CPU lock, starts below
68 °C and pauses at 77 °C. The three commands started at 66, 63 and 65 °C
respectively. The template passed `git diff --check`. The harness compared
`SharedProfiles.java` and `ProfileModel.java` with their local source copies
and found no changes.

All layouts, catalogs and game settings are generated. No player file,
game, firmware or download was used. The host uses the project config
read and write methods, profile resolution, layout codec and deck input
logic. Gson streaming replaces Android JSON reading. File writes, sparse
arrays, rectangles and callbacks use stand-ins. Reopening reads files into
new models in one JVM. No Android storage recovery, document picker, sharing
intent, UI rendering, real device transfer, game launch or physical input
was tested. No Gradle, SDK, APK or release check was run.
