# ESPboy Play and firmware setup, 30 December 2026

Local source on main for [#185](https://github.com/EriArk/JavaEmulator/issues/185),
[#190](https://github.com/EriArk/JavaEmulator/issues/190) and
[#113](https://github.com/EriArk/JavaEmulator/issues/113).

## What Play checks

[EspboyLibrary](../../engines/espboy/host/io/github/eriark/abyssme/espboy/EspboyLibrary.java)
reads the installed program header through [BoardRuntime](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/BoardRuntime.java).
This works for older cards and LGE imports named `.bin`. A native game
needs both the APK's ESP board module and a user-supplied silicon ROM.
The shared setup prompt only asks for that ROM if the module check passes.
Direct player entry also checks the exact ROM size and the existing
[BoardFirmware](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/BoardFirmware.java)
digest before serving the worker. Thumby Color keeps its separate module
and empty system image.

A missing or damaged module still needs a replacement APK. Importing
firmware cannot add a missing JavaScript or WebAssembly asset. See the
[board asset and save checks](2026-12-30-board-followup.md).
The preflight checks for readable script data and the WebAssembly header.
It cannot prove that the module runs on the installed WebView.

## Linux JVM evidence

Compiled with JDK 17 targeting Java 11. The [probe](../../tools/espboy-probe/EspboySetupProbe.java)
uses the actual library, install and launch logic, setup dialog callbacks,
ESPboy activity overrides and board resource loader with Android stand-ins.

- A generated native BIN and its nested ZIP import resolve to the same
  card. With no board engine or a broken WASM header, the runtime error
  takes priority. Raw LGE still opens without a ROM. The Pico resources
  remain readable when ESP resources fail.
- Missing, empty, short, all-zero 64 KiB and oversized ROMs fail.
  Play and settings take separate paths. A failed selection does not
  count as a play.
- Repeated with the reviewed local board pair, existing private Formula 1
  BIN and the local ESP8266 ROM. Installation resumed the pending launch
  once. Invalid replacement kept the good file. Two fresh player instances
  read back the game, ROM, module and a pre-existing flash marker. Removing
  the ROM requested setup again without removing that marker.

Reproduce from the checkout with a fresh output directory. Supply only
authorized local files for the optional second run.

```bash
d=build/continuation-1229
source "$d/environment"
work=$(mktemp -d "$d/esp-XXXXXX")
"$d/job" python3 -B tools/espboy-probe/check.py --compile "$work/classes-stage"
"$d/job" python3 -B tools/espboy-probe/check.py --classes "$work/classes-stage"
"$d/job" python3 -B tools/espboy-probe/check.py --classes "$work/classes-stage" \
    --inputs build/continuation-boards-followup/review/board-inputs.zip \
    --rom build/board-review/fixtures/esp8266.rom --bin build/board-review/fixtures/ESPboy_Formula1.bin
```

The run checked file routing without executing firmware or gameplay.
No user library was used. No APK was built. The revised Android
[asset tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/handheld/BoardAssetsTest.java),
real dialog, process restarts, WebView and Retroid remain unverified here.
