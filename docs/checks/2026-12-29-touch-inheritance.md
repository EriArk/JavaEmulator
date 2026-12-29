# Touch layout inheritance and game exceptions, 29 December 2026

**Local host checks only.** This follows [#190](https://github.com/EriArk/JavaEmulator/issues/190), [#194](https://github.com/EriArk/JavaEmulator/issues/194), the [shared default checks](2026-12-28-touch-default.md) and the [Retroid preflight](2026-12-29-touch-retroid.md). Both issue bodies were read on 29 December. The four configuration files saved before these edits matched `7f3f988c` on the shared `main` branch byte for byte. This report covers the local changes below.

## Results

The same 43 host cases produced **10 failures before the fixes and 43 passes after them**. The 32 existing cases passed in both runs. Of the 11 new [inheritance cases](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchInheritanceTest.java), the ordinary game edit and reset already worked. The other ten exposed the following problems.

- [TouchTemplate](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchTemplate.java) keeps the other orientation and separate overlay positions when only some positions are supplied. Removing foreign Gamepad captions and hidden flags no longer changes existing wide buttons. The phone variant is selected before merging WIPI positions. The previous merge replaced the imported 1.2× width with the old 1.0× width.
- Automatic Gamepad conversion looks up the shared Select and Start roles before using the controller defaults. GP32 Select previously produced no press. A foreign Gamepad leaves the Playdate dial available and no longer displays a second stick after dropping all its actions. An extra button retained for another layout keeps its chord. A replacement with the same ID does not acquire that chord.
- [SharedProfiles](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java) uses the selected default while a named assignment is absent from the catalog. The stored assignment and local exceptions survive. Restoring the original entry reconnects the game.
- [ProfileModel](../../app/src/main/java/ru/playsoftware/j2meloader/config/ProfileModel.java) records the last bound target in the optional game field `touchControlSet`. A portable configuration exported without a running host previously replaced GP32 A (−5) with the source phone digit 7 (55). Export now resolves the current shared values for the saved target. The test checked a matching catalog, a different library with a renamed game folder, and byte-for-byte preservation of the exported game's source config. The target field stays outside `.abysslayout`. Older configs gain that context when a host binds controls and the game config is saved. No platform is inferred from a directory name.
- [ProfilesManager.openGameConfig](../../app/src/main/java/ru/playsoftware/j2meloader/config/ProfilesManager.java) now reports a read error if settings remain unreadable after loading and recovery. Previously, opening settings replaced a truncated game file with defaults. The test retained the truncated bytes, restored the generated original and reopened its left-handed Split layout.

## Follow-up on unreadable game settings

[ManagedGameLibrary.loadGameSettings](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibrary.java) and [HandheldActivity.prepareSession](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java) now use `ProfilesManager.loadGameConfig`. Only a missing configuration permits a fresh model. The host still configures a new game in memory before its first save. A failed read stops the launch before closing the previous session, binding controls or consuming a trial. The existing `openGameConfig` entry point still saves a new configuration immediately.

[ConfigActivity](../../app/src/main/java/ru/playsoftware/j2meloader/config/ConfigActivity.java) cancels a failed load and disables the pause save, including on reload. [CompatibilityTestActivity](../../app/src/main/java/ru/playsoftware/j2meloader/config/CompatibilityTestActivity.java) passes read failures to its preparation error handler. Legacy XML migration requires both JSON and its backup to be absent. Automatic preset loading validates the source first and copies only the selected settings file and a missing keypad. Explicit preset loading also checks the requested configuration before replacing either game file.

**Four of six caller checks failed before this follow-up. All six passed afterwards.** The old library returned a fresh model for truncated JSON, session preparation reached platform configuration, the editor replaced a one-byte file with a 5,582-byte preset and the compatibility path accepted the replacement. The corrected checks retained the original settings, keypad and draft markers. First open and reopen through both handheld methods and migration of a lone XML fixture passed in both runs.

The final **54 passes** include those six local checks, the original 43 and five [GameConfigReadTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/GameConfigReadTest.java) cases. These cover deferred GP32 initialization and reload, empty, truncated or JSON `null` settings alongside an older XML file, an unreadable lone backup or XML file, keeping an existing keypad or seeding a missing one, and rejecting a damaged preset for both new and configured games.

## Mophun, Symbian, WP7 and legacy settings

The four further callers identified by the source review now use the checked loader. [MophunGameActivity](../../engines/mophun/java/ru/playsoftware/j2meloader/mophun/MophunGameActivity.java) reaches its existing launch error handler before claiming a trial if the confirmed file is unreadable. [SymbianGameSettings](../../engines/symbian/app/io/github/eriark/abyssme/symbian/SymbianGameSettings.java) keeps both phone storage paths and installs the Symbian button defaults only for a new game. [Wp7Controls](../../engines/winphone/host/Wp7Controls.java) reports a failed load and finishes the affected player before installing a session that could save settings.

[MigrationUtils](../../app/src/main/java/ru/playsoftware/j2meloader/util/MigrationUtils.java) checks the legacy binding data and the destination before removing `pref_key_mapping`. It preserves a named default and any active binding table. The imported preset becomes active when both the old and active binding tables are absent. An identical saved preset can be reused on retry. A newly written table must survive a reload before the source preference is removed. Invalid or empty mappings, read or save errors and a failed preference commit stop the version update.

Version zero copies game XML under `config.xml`, keeps the originals and skips existing settings, backups and keypads. To avoid exporting unrelated Android preferences, XML import requires a matching converted game or game data directory and excludes preference files ending in `_preferences.xml`. The old `default` directory can move to `templates/default` only after a checked load and when the destination is absent.

**14 of 17 checks failed with the four original files. All 17 passed with the changes, plus two additional checks for 19 passes in this step.** The snapshots of the four files matched `b264868d` byte for byte. The remaining profile code included the preceding fixes in both runs. The original version-zero path replaced a damaged one-byte game file with 49 bytes of XML. The original preference migration discarded mappings on failure and changed a selected template from `favorite` to `default`.

- Seven engine checks covered Mophun trial retention and reuse after repair, a first open and Split reload, both Symbian storage paths, UID validation, new and edited physical bindings, WP7 session rejection, stale callbacks, first save and FPS reload.
- Ten migration checks covered a broken destination and repair, short JSON objects, raw and string-encoded key/value arrays, partial or duplicate input, active preset and keypad preservation, a failed write, a missing write on readback, preference commit failure and retry, old and conflicting default directories, version markers and version-zero file copying. The two additional checks covered repair at the old path, a newer profile format and a file obstructing the destination directory.

No direct call to `MigrationUtils.check` was found in the non-ignored production sources. The tests invoke it explicitly. This change does not enable a migration at startup.

`MicroLoader`, `KeyMapperActivity` and `LobbyRoomModel` stop on a null result. `SharedProfileDialog` skips unreadable games when counting references and clearing assignments during deletion, and rejects them during bulk assignment. Those paths do not write a replacement model over a failed read. A skipped game can still reference a deleted catalog entry.

## Coverage

- The game edit case imported a generated layout, selected it, saved a GP32 button width through `GameEdits`, reopened the config, edited the shared width and checked a second game. Resetting just `buttonGeometry` picked up the newer width. Clearing the default retained the local button size, vibration, 176×220 guest size and a three-byte sibling file. The existing override unit is the entire geometry field.
- GP32, Dingoo and GameKing received Select, Start, A and B presses and releases through `TouchDeck` at 360×780, 480×480 and 800×400. GP32 also received both shoulders. Split used widths 360, 400, 558, 562 and 800 at height 400 to distinguish wide button geometry from side groups above 1.4×. These are logical coordinates at density 1. The Playdate case checked dock input and dial capture and cancellation. The Zeebo case checked same-set analog retention and conversion to generic phone, Caanoo and Thumby Color.
- The run included all four `TouchDefaultTest` cases, the `TouchDefaultBindingsTest` sweep, 14 `SharedProfilesTest` cases excluding binary Legacy capture, nine `TouchTemplateTest` cases excluding the two activity editors and the combined Legacy/Split case, and four `SettingsTrialTest` cases covering interrupted drafts, layout save during a picture trial, retry and undo after reopening. The damaged catalog and truncated game tests intentionally log read errors.

## Reproduction and limits

Run from the project root on this workstation. The ignored local helper reads the existing `build/touch-check/h.py` stand-ins into a fresh directory under `build/continuation-touch`. It uses the local Ubuntu OpenJDK 17.0.21.1 from `build/board-review/java-test`, Gson 2.9.0 from `build/touch-check`, and JUnit 4.13.2 and Hamcrest Core 1.3 from `build/pocket-review/jni`. All layouts, configs and file markers are generated in temporary directories. No reporter file, game, firmware or external download was used.

```sh
nice -n 18 flock -w 10 build/continuation-1229/cpu.lock taskset -c 3 bash build/continuation-touch/check.sh
```

Prefix the command with `BEFORE=1` to use the saved configuration sources. The helper runs one job with `javac --release 11`, a 150 MiB heap, one active processor and Serial GC. It checks `thermal_zone0` before compilation and testing. If it exits with 75 after compilation, repeat the command with `REUSE=build/continuation-touch/run.XXXXXX`, substituting the printed work directory after cooling below 75000 millidegrees. The helper, dependencies and logs are local. The regression tests live in the Android test tree.

The comparison logs in `build/continuation-touch` are `host.pS6my6` for the original sources and `host.FjDwfe` for the corrected sources. Their corresponding compile logs are `host.X26eAy` and `host.QgiMXW`. Both runs used the same test methods and the application's leading-slash config filenames. Dependency versions were checked against the local JAR manifests.

For the follow-up, use the same limits and cooling procedure with the following local helper. Prefix it with `BEFORE_READ=1` for just the six caller checks against snapshots taken after the first fixes and before this follow-up.

```sh
nice -n 18 flock -w 10 build/continuation-1229/cpu.lock taskset -c 3 bash build/continuation-touch/read-check/check.sh
```

The caller comparison used `host.XzTq70` and `host.APPiLE` for compilation and testing before the follow-up, then `host.BYxiqq` and `host.IrRZKb` for the final run. The helper compiles the actual loading methods and editor pause method in small host classes. Session close, intent flags, preferences and editor callbacks are stand-ins. The XML stand-in recognizes only the generated 128-pixel fixture. The backup-only check exercises the failed read with plain file I/O. Android XML parsing, backup restoration, permission errors, concurrent writes, complete activity lifecycles and engine startup were not tested.

For the four further callers, run the following separate local check. Prefix it with `BEFORE_EXTERNAL=1` to repeat the original 17 cases on the snapshots. The same CPU, heap and temperature limits and `REUSE` procedure apply. Before running the corrected classes the shell allowed three seconds for cooling if the initial temperature was at least 75000 millidegrees.

```sh
nice -n 18 flock -w 10 build/continuation-1229/cpu.lock taskset -c 3 bash build/continuation-touch/external-check/check.sh
```

The original compile and test logs are `host.rc01KJ` and `host.2vRgci`. The corrected logs are `host.C7yVVE` and `host.XpgfCm`. Compilation started at 64000 and 73000 millidegrees respectively. Both invocations stopped after compilation for cooling. The test runs started at 64000 and 65000. Expected read and write errors appear in the logs.

This helper compiles the complete `MigrationUtils` and `SymbianGameSettings`, the phone directory selector, the Mophun loading block and the WP7 creation callback, session loading block and save method. It uses the production sparse array adapter and four preset builders with synthetic Android key IDs. Host substitutes cover preference storage, callbacks, JSON array wrappers, the XML fixture and injected write failures. These checks do not exercise Android preference durability, an actual database move, the complete player classes or a real upgrade. The local tests and fixtures stay in the ignored build directory.

The harness uses the production profile logic, the game config methods, the layout copy methods and the layout and pointer parts of the deck. It substitutes Gson streaming, plain file I/O, basic rectangles and sparse arrays, button defaults from the key mapper and synchronous test callbacks. Drawing, timers and Android Legacy services are excluded. Reopening means reading files into new models in one JVM. The portable check uses the per-game config APIs. No ZIP transfer, Android atomic recovery, process restart, rendered preview, device input, actual game or save, Gradle, SDK, APK, Retroid update or release verification was performed. Live release state was not rechecked.
