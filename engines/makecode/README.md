# MakeCode Arcade on Android

The combined ARM64 debug build imports an Arcade project from a source ZIP, a MakeCode PNG cartridge, or a .mkcd / .mkcd-arcade project. A ZIP can contain the project inside a directory. Cartridge artwork becomes the library cover. The host compiles the project on first launch and runs the MakeCode board simulator inside AbyssME. Games have separate storage for Arcade settings and use the shared backup, display and control menus. The board exposes directions, A, B and Menu.

## Preparing the optional host

Run `python3 engines/makecode/prepare.py` from the repository root on the build machine. It stages four Microsoft CDN assets under `build/makecode/assets/makecode` and verifies each SHA-256. Add `-PmakecodeProbe=true` to the combined debug build. The APK carries the target, compiler worker and simulator. The Retroid can compile and play the two tested source projects offline without firmware or a desktop editor.

The pinned releases are PXT 13.1.29, Arcade 4.1.32 and common packages 14.1.7. The bridge ships their MIT licenses, the PXT third-party notice and the artwork credit. See [asset pins](prepare.py) and [bundled notices](bridge/src/main/assets/licenses/). A board-specific UF2 firmware image has no import path. Compatibility with additional extensions depends on the sources and simulator APIs available offline. Multiplayer, board peripherals and complete playthroughs were outside these checks.

## Retroid Pocket Classic, 2026-11-28

- [Space Destroyer](https://github.com/microsoft/pxt-arcade/blob/0642e6159d3f/docs/blocks-games/space-destroyer.md) launched from a source ZIP. Injected Linux controller events on the Retroid moved the ship to the left and fired at falling asteroids.
- [Memory](https://github.com/microsoft/pxt-arcade/blob/d33d588c5969b2d378dfbd071a603c3f067e2b13/docs/blocks-games/memory.md) launched from a PNG written by the PXT cartridge encoder. The touch deck moved the selection and a wrong answer cost one life. Digital audio capture recorded the sequence at −31.1 dB mean and −18.1 dB peak. The FPS display showed 50 in the captured frame.
- After the in-place APK update, importing the same Memory project from .mkcd-arcade opened the existing card and retained the run counter. All 169 prior catalog entries, 157 managed cards and 610 game-data files matched the pre-update snapshot. The two Arcade games added two cards and two storage files.
- Three Android instrumentation tests passed, covering import, ordinary PNG rejection and backup/restore of an isolated project with guest data. Button events were injected over USB. Device screenshots (local device capture).

## Platform sticker

The [transparent PyBadge sticker](../../design-concepts/platform-stickers/makecode.webp) was created with ImageGen using the [front photograph in Microsoft's hardware catalog](https://github.com/microsoft/pxt-arcade/blob/d33d588c5969b2d378dfbd071a603c3f067e2b13/docs/static/hardware/pybadge.jpg). Generation prompt:

> Extract only the genuine front of the pictured Adafruit PyBadge handheld board onto transparency for a small platform icon. Preserve board silhouette, perspective, all button locations, black display and original blue and white PCB. Remove tabletop and its shadow. No framing, text additions or backdrop.
