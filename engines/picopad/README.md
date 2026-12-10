# PicoPad / picogame (private Android build)

The platform runs Python games written for the picogame API on the 320 × 240 PicoPad. Open a single Python program, or a ZIP containing the game's code.py, Python modules and resources. The game runs offline inside the Android app. The importer reads the title and icon from metadata.json when available. Compiled RP2040 firmware is a separate format.

The optional module is enabled with `-PpicopadProbe=true -PthumbyColorProbe=true`. It shares the Python package importer, guest filesystem tracking and library backup with the existing handheld host. The runtime exposes the D-pad and A/B/X/Y, the Android game audio output, a private 4 KiB NVM and writable files next to each game's script. Speed and pause apply at game frame boundaries. The FPS counter counts presented game frames.

Run `python3 engines/picopad/prepare.py` to stage the pinned VM and sound files for the optional build.

## Runtime inputs

- The native picogame renderer and MicroPython VM come from the [Maker Class playground](https://picogame.makerclass.cz/playground/). The local files are the `r026` builds of [micropython.mjs](https://picogame.makerclass.cz/play/vendor/micropython.mjs?v=r026) (SHA-256 ecab96744a41e0612a6eb0ae2bc9d40344d9ad2e16b4bec65b6505f2c6da5921) and [micropython.wasm](https://picogame.makerclass.cz/play/vendor/micropython.wasm?v=r026) (SHA-256 9660eb03ea6dcfa3359b05380e7d82e2498b577c376f6b68d214481e2773c229).
- Board helpers and the ten signature sound effects come from [picogame revision 11c4a657](https://github.com/MakerClassCZ/picogame/tree/11c4a657f649314aa88590c696cc36aa2460221a). The original MIT notice and upstream credits accompany the private assets. The host plays the kit sounds and square-wave tone API. Arbitrary CircuitPython synthio programs and hardware peripherals require separate compatibility checks.
- The device image is [Pájeníčko's hardware photograph](https://github.com/Pajenicko/Picopad/blob/main/hardware/images/picopad.jpg). The combined APK and downloaded VM remain local. Before a public build, reconcile the exact VM build sources and component notices.

## CircuitPython source games

Open the original game ZIP, including its assets and any bundled libraries. Source using PicoPad switches and displayio routes directly to the PicoPad shelf. For portable Stage/ugame source, choose PicoPad when prompted or import from the PicoPad shelf. The game runs from its own directory.

| Area | Implemented scope |
| --- | --- |
| displayio | Indexed Bitmap, mutable Palette with transparency, single-bitmap TileGrid, nested Group position/scale/visibility, manual refresh and dirty refresh during cooperative waits. |
| Text and buttons | Multiline Label with the r026 terminalio default font and active-low digitalio.DigitalInOut switches. |
| Stage and sound | The MIT picogame-stage port uses the native picogame scene, BMP banks, sprites and frame clock. ugame plays WAV streams through Android, including replay, stop and mute. |
| Scheduling | Guest time accounts for pause and speed. The bundled asyncio compatibility path supports cooperative sleep and a top-level loop running concurrent coroutines through gather. |

For recognized foreign CircuitPython bytecode modules, the worker supplies source implementations for the display text package/label and asyncio entry point in the session. Compatible game-supplied Python source takes precedence. Other incompatible bytecode requires matching Python source. The host starts the game entry script; hardware boot scripts, RP2040 firmware, additional font libraries and the full CircuitPython API are outside the tested scope. [Retroid results and fixtures](../../docs/checks/2026-12-10-picopad-circuitpython.md)
