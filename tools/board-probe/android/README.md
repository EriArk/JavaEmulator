# Android WebView board probe

Standalone test sources for the isolated Waydroid Android 13 x86_64 sandbox.
The test-only package instruments itself. It has no Internet permission,
exported activity, launcher entry or dependency on an AbyssME installation.
Keep it off Retroid and out of release builds. Only the maintainer builds
and runs the Android package.

## Prepare locally

From the checkout root, use the existing joint stage, Node and GNU Arm
binutils. The commands below use the workstation's short-job wrapper.

```sh
d=build/continuation-1229
source "$d/environment"
p=tools/board-probe/android
out="$d/board-webview-probe"
python3 -B "$d/gentle.py" env PATH="$PWD/build/board-review/host/binutils/usr/bin:$PATH" \
  python3 -B "$p/prepare.py"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 8 \
  -cp build/retroid-check/tools/android.jar -d "$out/classes" \
  @"$p/production.args" "$p"/src/*.java
```

The preparer reads the build directory under the stage named in
`build/continuation-1229/stage-joint-path`. It checks both five-file payloads
with [runtime.py](../../../engines/boards/runtime.py), verifies the original
Thumby module set with [prepare.py](../../../engines/thumby/prepare.py)
and pins its LittleFS loader separately. It copies only the selected scripts,
pages, board modules, notices and generated inputs. No boot ROM, MicroPython
image or game is needed. The [browser fixture functions](../page.py) generate
the one-block UF2 and the [ESP diagnostic pair](../../espboy-probe/diagnostic.mjs).
Their hashes come from the [browser](../../../docs/checks/2026-12-30-boards-browser.md)
and [ESP display](../../../docs/checks/2026-12-30-esp-display.md) records.
The preparer refuses to overwrite a different asset tree.

## Maintainer protocol

Use the existing isolated test-build workflow with API 34, min API 29,
`$p/AndroidManifest.xml`, only `$out/assets` as the asset root and all
compiled classes from `$out/classes` for D8. Keep the manifest package
unchanged. The test-only installation needs the installer option `-t`.
Use only the authorized Waydroid serial. Run inside its Android shell.

```sh
runner=io.github.eriark.abyssme.boardprobe/ru.playsoftware.j2meloader.handheld.BoardProbe
am instrument -w -e suite all "$runner"
```

Replace `all` with one of the names below for a single check. Expect one
`PASS` per selected suite followed by `PASS all` for the full run.
The final bundle includes `failures=0` and result code `-1` on success.
Use `-r` with `am instrument` for raw bundles. A failed assertion gives
`FAIL`, result code `0` and an exception under the `BoardProbe` log tag.
Missing completion is inconclusive. Each run uses fresh random package
identities inside the probe's private files. Removing the test package
clears these files.

| Suite | Expected observations |
| --- | --- |
| `rc11` | Redirect only the missing board module paths to an empty asset namespace. Replay the [RC 11 launch guard](../../../docs/checks/2026-12-26-board-runtimes.md) from `4efdc2fcdca1` with an existing inert file for ESPboy. Expect `java.io.IOException: Native board runtime is unavailable in this build` on both boards. Check current board-specific errors for both files absent and for each file absent alone. Missing ESPboy modules must suppress the ROM request. |
| `color` | Open a generated UF2 through ThumbyColorActivity. Migrate sector 4095 from storage.json, check 4096 bytes and reject a short write. Match the flash pixel (16, 69, 165) and green then red pixels on held A and release. Destroy the Activity and WebView, reopen the same identity and check the sector and a quick tap. Observe blob URL revocation after each synthetic pagehide. |
| `esp` | Check the setup request and actual EspboyActivity launch with missing ROM. Reject the inert ELF as a system file. In the separate diagnostic Activity reject the invalid image without consuming legacy sector 7. Verify every RGBA channel of the 128 × 128 red, green, blue and white bands from the generated E9 and ELF, then observe worker URL revocation. |
| `thumby` | Open a generated ZIP containing only a no-op Python statement through ThumbyGameActivity. Expect the missing boot image error. Check real prompt replies for sector 351, an out-of-range index and a short write. Reopen and compare the manifest and all sector bytes through the WebView endpoints. |

## Boundaries

[production.args](production.args) lists unmodified production sources.
PackagedWebActivity supplies the HTTPS origin, local request interception,
content policy, session injection, Android prompt handling and storage.
The test surface places a WebView directly in the Activity. Stand-ins supply
private paths, key constants and unused handheld menu and settings APIs.
Canvas reads test guest output before Android display composition. Input
comes from the Java key sink. Restart means a new Activity and WebView in
the same process. The missing files are simulated in one package. No
historical APK or reporter installation is opened.

EspDiagnosticActivity serves only fixed diagnostic inputs to the real
worker after checking the module. It cannot establish that a silicon ROM
or real game will boot. Original Thumby stops before guest execution.
These tests cover neither the library UI, virtual display, physical input,
audio, FPS overlay, cold process restart, APK upgrade nor release acceptance.

## Real Formula 1 session in a private Android library

The [ESPboy check](../../../docs/checks/2026-12-30-esp-race.md) uses a
different test application. The classes in `host/` are for the production
handheld screen, installed-card and settings implementations. Do not
combine them with the minimal WebView stubs in `src/`.

Use a clean, offline, debuggable `android:testOnly` APK in a disposable
Android instance. Keep the launcher protected by `android.permission.DUMP`
and preserve the production private player process. Register
`FormulaScreen` as an application activity callback in that player process.
Include the real ESPboy module, common board scripts, settings, profiles
and the [counter geometry test](../../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/CounterMargins.java).
Keep the guest and owner-supplied system file out of the package.
Use the documented local test-build wrapper for APK work.

Pass `phase` as a string extra to [FormulaCard](host/FormulaCard.java).

1. `prepare` checks counter placement and reports the test-only external
   files directory. Only on a fresh test install, stage the two matching
   local files there. Both digests are pinned in the test.
2. `install` installs the game and the system file separately, checks the
   setup request, enables FPS on this card and opens the player. Start a
   race. Use both touch and a direction key. Let all three collisions finish
   with a positive score. Leave through the game menu.
3. `inspect` checks the played card, installed files, profile and the
   game's sector and CRC. Stop both processes of the test package.
4. `restore` opens the same card. Start a new race while capturing the
   first score change. Leave and run `inspect` once more.
5. Use `python3 -B tools/board-probe/android/host/check-race.py LOG` on
   threadtime logcat for this test UID with tags `FormulaCard`,
   `FormulaScreen` and Android runtime errors. Keep the log and original
   captures private. Remove only the test install and restore display settings.

The score comparison samples the LCD below the host overlay. Inspect
uncropped Android screenshots as well. The counter can hide a digit even
when all guest-side checks pass.

## Two Thumby shelves in the same private library

Use the same offline host protocol with the reviewed original Thumby,
Thumby Color and RP2040 Thumby boot assets. Leave the optional PicoSystem
guest and test games out of the APK. Register
[DonutScreen](host/thumby/DonutScreen.java) only in the original Thumby
player process and FormulaScreen in the Color process. Protect both test
entry points with the same DUMP permission. Use an empty test library.

1. Start [DonutCard](host/thumby/DonutCard.java) with `phase=prepare`.
   Verify the private path. Stage the [catalogue game](../../../docs/checks/2026-12-30-thumby-donut.md)
   as `DonutClicker.py` and the [Color release](../../../docs/checks/2026-12-10-native-boards.md)
   as `ThumbyColor_Formula1.uf2` there. Verify hashes after transfer.
2. `install` opens the new original Thumby card. Wait for the counter
   to show 0, tap A once and wait for both the displayed 1 and the flash
   marker with backup. Exit through the menu. The guest wrote its own save.
3. `archive` wraps that script and imports the ZIP. Check for one play.
   Stop all processes of this test package. Start `restore`, observe the
   counter before any guest input, then exit and run `inspect`. Expect two
   plays. Stop the test package.
4. Follow the FormulaCard sequence above with the string extra `board=color`
   on each step. Use the UF2 alone. The Color player has no ESPboy ROM
   requirement. Stop the test package again. Start DonutCard with
   `phase=shelves`. Expect two cards with two plays each.
5. Save threadtime logs for this test UID, including both Card and Screen
   tags and Android runtime errors. Check both guest records against them.

```sh
host=tools/board-probe/android/host
python3 -B "$host/check-donut.py" "$log"
python3 -B "$host/check-race.py" --color "$log"
```

Keep the original screenshots and logs private. Uninstall the dedicated
test package and restore the display settings. [Observed behavior and
limits](../../../docs/checks/2026-12-30-thumby-cards.md).
