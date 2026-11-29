# Brick Game on Retroid Pocket Classic

The combined private ARM64 build runs the E-23 Plus Mark II, sold as Brick Game 96 in 1. Its shelf imports a ZIP containing the 4,096-byte program `brke23p2.bin`, 640-byte melody ROM `e23plusmarkii96in1.srom` and segment display `brke23p2.svg`. No separate BIOS is required. The shelf captures the running LCD for the game card. [Shelf](../../screenshots/development/2026-11-28-brick-game/shelf-final.png) · Platform history (local device capture).

## Device checks on 2026-11-28

- Opened the supplied archive with the Android import handler and the shelf's file picker. A renamed and repacked archive retained the same game card, settings and save. Three Android instrumentation tests passed, covering set normalization, missing melody data, backup and restore, and touch controls.
- In the falling-block game, USB-injected controller events changed speed and level, started the game and operated its controls. Touch input rotated and moved the piece and paused play. The shared FPS overlay showed about 45–50 FPS during gameplay. A 15 FPS limit and interpolation also produced corresponding changes in the overlay. [Running game](../../screenshots/development/2026-11-28-brick-game/final-move.png).
- A 19-second Android playback capture measured −21.8 dB mean and −12.3 dB peak. This verifies digital audio. Speaker output, manual operation of the physical pad and the full set of built-in game modes remain unverified.
- Saved the board, updated the same app installation, reimported the game and restored the saved position. A separate native run reported 599 frames at 252 × 360, 248,296 nonzero audio samples and a successful 506,018-byte state round trip. [Restored board](../../screenshots/development/2026-11-28-brick-game/restored.png).
- Before and after the update, all 169 prior catalog records, 160 managed game cards and the checksums of 615 existing game-data files matched. The new files in game data were the checkpoint and two MAME configuration files.

## Sources

The private core uses libretro/mame revision `5f5a07748ce5c239c4118463ce8e6473743d4859` and a backport of the MAME Holtek audio implementation. The E-23 sound dividers, noise settings and launcher illustration are derived from the CC0 BrickEmuPy device configuration and drawing. [Build instructions](../../engines/gameking/README.md) · [MAME audio commit](https://github.com/mamedev/mame/commit/74875f30a743b98d01efeeae0c760b515f4d954b) · [E-23 hardware configuration](https://github.com/azya52/BrickEmuPy/blob/07fca03ac50ce39e13190de4f058ed65d5b6af22/assets/E23PlusMarkII96in1.brick).
