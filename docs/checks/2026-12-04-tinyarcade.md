# Tiny Arcade on Retroid, December 4, 2026

Shelf 83 runs original TinyCircuits SD game binaries on the Retroid Pocket Classic. It imports game folders packaged as ZIPs, installs companion assets and extracts a frame from the original TSV menu preview. A player can also supply a loose BIN. The loader starts at the SD menu’s 64 KiB game origin. The hardware reference is the [Tiny Arcade kit](https://tinycircuits.com/products/tinyarcade). The CPU, linker layout and board pins follow the manufacturer's [board package](https://github.com/TinyCircuits/Arduino-Boards) and [joystick tutorial](https://learn.tinycircuits.com/Help/Developing-a-Game-For-Tiny-Arcade_Tutorial/).

## Original games

All six packages came from the [TinyCircuits SD catalog](https://github.com/TinyCircuits/TinyCircuits-Tiny-Arcade-Games/tree/04ff85be1019dfe594d9ad67858d06cdb01158ef/Tiny-Arcade-All-Games).

| Game | Scene observed on the physical Retroid |
| --- | --- |
| CutieCritters | Started a round, removed matching pieces and scored eight points. After correcting the revision-detection pin, screen Right moved the cursor one column and Down moved it one row. An injected controller direction moved it back to the previous column. [Touch surface and frame counter](../../screenshots/development/2026-12-04-tinyarcade/cutie-critters.png) |
| Flappy Birdz | Started a run and saw the bird and scrolling pipes. The SSD1331 power-on window spans the full screen even before the guest explicitly sets either axis. [Gameplay](../../screenshots/development/2026-12-04-tinyarcade/flappy-birdz.png) |
| ColorMonster | Rendered the Continue and New Game menu with character artwork. |
| Hecubus | Opened the dice tool and displayed a 2d6 result. |
| MicroVektoRoids | Opened the animated title and the Play menu. |
| Jumprope | Displayed the original record of eight on the game screen and after a cold launch. |

The digital audio capture during CutieCritters measured −23.0 dB mean and −3.6 dB peak. Screen and controller input were injected via ADB, with controller events going through the Retroid’s built-in input device. A temporary per-game profile mapped a controller face button to Right. Pressing it moved the cursor one column and the original profile was restored. Show FPS was enabled from the in-game Display menu and remained enabled after relaunch. Readings during the touch checks ranged from 29 to 37 FPS. The platform grid opened its offline [illustrated history card](../../screenshots/development/2026-12-04-tinyarcade/history.png) and the game list showed six games. These checks cover the listed scenes.

## SD writes, backup and install

A disposable copy of Jumprope’s SD card was prepared with its record file removed. The unmodified game created a four-byte HISCORE after a zero-point round. The original card was restored afterward. A separate host check displayed a known value of 37 from the same file format.

The Android instrumentation test detected the original CutieCritters ZIP, reimported the same game, checked its TSV-derived icon and companion SAV, and round-tripped the library backup into an isolated directory. The existing Gamebuino META import and SD backup instrumentation test also passed against the shared importer on the same build. All 7,309 inventoried paths and 187 monitored save hashes matched before and after the final in-place APK update. The temporary instrumentation package was removed. The private tester APK SHA-256 is `f97ffe6719a8e07801ba140f96dbe20d1bdd7585151cd0ede5bb1313a30f65ba`. The public release was unchanged.

<details>
<summary>Platform sticker</summary>

The [transparent cabinet illustration](../../design-concepts/platform-stickers/tinyarcade.webp) was generated from a reference photograph of the [manufacturer’s clear cabinet](https://tinycircuits.com/products/tinyarcade) using image generation with a reference image. The prompt was:

> Create an original realistic clean miniature device sticker, an isolated three-quarter product illustration of the TinyCircuits Tiny Arcade clear acrylic cabinet based on the reference. Match its stepped interlocking plexiglass edges, tiny blue circuit boards, recessed rectangular colour OLED, white joystick on the left and two black buttons on the right. Show a simple original pixel starfield on screen. Portrait silhouette centered and tightly framed, transparent background, no ground or text.

</details>
