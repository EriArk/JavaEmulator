# Exporting touch combinations after clearing a mapping, 30 December 2026

Local Linux host work on `main` for #190 and #194. The
[earlier export fix](2026-12-30-touch-transfer.md) covered an explicit
replacement key. This case concerns a game that has cleared its mapping
table and still inherits combinations. The original
[TouchLayoutFile](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchLayoutFile.java)
matched `8919ab03e6` byte for byte.

## Reproduction

1. Import a generated `ActionProfile.abysslayout` with the Gamepad bottom
   button assigned to 8. Select it as the shared default. Clear the mapping
   table in a game and save. The override is an empty JSON object.
2. Add 1+3 on the top button and 7+9 on the right button in the shared
   profile. Reopen the game. The deck resolves the top button to 1+3
   because it normally sends 1. The right button still sends 5.
3. Export the game layout. The original encoder failed its own readback
   with `IOException: Invalid layout`. Both combinations lacked explicit
   first keys in the file. The encoder now writes the matching first key
   and omits the inactive combination in the exported copy. The incoming
   file rules and format versions are unchanged.

## Results

**Three of four new tests failed before the change. All seven targeted
tests passed afterward.** The four
[fallback cases](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchLayoutFallbackExportTest.java)
ran with the same compiled test class in both runs. The final run also
included the three existing
[round-trip cases](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchRoundTripTest.java).

- The reopened Gamepad and the imported copy produced the same key codes.
  The game kept its empty mapping and both inherited combinations. The
  game file and catalog remained byte-identical across export.
- The phone 5 key and GP32 A retained their combinations without changing
  the original template's null mapping tables. The original test stopped
  on the phone export before reaching GP32.
- The LavaX Gamepad diagonals used the mapped vertical key or the
  horizontal key when the vertical direction was unbound. Both retained
  codes 280 and 281 in the expected order.
- An incoming file missing its explicit first key was rejected in both
  runs, even though the combination started with the button's default.

These comparisons read the deck's resolved key arrays at 480 × 480 and
density 1. The host's binding and key resolution methods matched the
current source. Its controller defaults predate changes for other systems.

## Storage checks

A separate host probe discarded a detached draft after reopening the
same generated file. It checked a name collision with different case
and surrounding spaces, a duplicate catalog ID, an unknown source ID
in a file and a default selection, and a simulated failure at the start
of a catalog write. The original game and catalog bytes survived. Saving
again under `ActionProfile (2)` produced two distinct IDs. The original
default, game assignment, opacity 46 and empty mapping override survived.
The probe supplied the second name itself. It did not run the picker,
name suggestion or Back event.

## Local commands and limits

The initial comparison used the [existing host classes](2026-12-30-touch-transfer.md)
and a new `TouchTemplate` compilation. Local logs under
`build/continuation-layout-storage` include `before.log`, `after.log` and
`run.log`. The original code failed three new tests.

During integration the layout exporter switched to the same
[three-argument resolver](../../app/src/main/java/ru/playsoftware/j2meloader/input/TouchMappings.java)
as the deck. This avoids reimplementing diagonal and per-platform
fallbacks. Only the visibility of the existing overload changed.
The final compilation included both changed production files. A fresh
run of all seven tests and the storage probe passed. Output paths are
recorded in `build/continuation-layout-storage/last-integration`.

With the existing compiled test and probe classes on the workstation,
repeat this focused comparison from the checkout root with

```sh
bash build/continuation-1229/replay/verify-layout-fallback.sh
```

The local JDK 17 ran `javac -proc:none --release 11` and JUnit 4.13.2 with
Gson 2.9.0 and Hamcrest Core 1.3. Each invocation used nice 18, one active
JVM processor, Serial GC and a 150 MiB heap. The shared lock wrapper
starts or resumes below 73.5 °C and checks for a pause at 77 °C. It
allows four seconds of active slices within 40 minutes per invocation.

All data was generated. No reporter file, game, firmware or download was
used. The host substitutes Gson streaming for Android JSON reading and
uses plain file I/O, sparse array and graphics stand-ins. The storage
probe injects failure before opening the output stream. Reopening reads
files in one JVM. No Android atomic recovery, process restart, rendered
UI, physical input, device, Gradle, SDK, APK or release verification.
