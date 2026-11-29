# Microvision on Retroid Pocket Classic

The private combined ARM64 build adds shelf 37 under the existing GameKing/MAME build option. The 1979 console has a 16 × 16 LCD, a piezo speaker, a rotary control and twelve membrane switches. The cartridge supplies the CPU, wiring and button overlay. The launcher uses the Evan-Amos photograph and the history gallery includes eight localized articles. Platform grid (local device capture).

## Import and controls

Import the original single-game ZIP, a raw BIN or an MV file. Known images use the MAME software list to identify the cartridge regardless of its filename and to configure clock, paddle circuitry, switch mask and output wiring. The core also accepts uncatalogued 1 KiB or 2 KiB images under the .mv extension using the driver's raw cartridge defaults. A matching MVEM snapshot can supply cover art. The app keeps one card per ROM digest. No system BIOS is required. The test game and its overlays remain user-supplied.

For Super Blockbuster, the touch deck shows **Speed** and **Go**. Left and right turn the knob in increments. Touching or dragging across the game sets its position directly. Other cartridges use a numbered switch matrix for remapping. Display options, the FPS counter, physical and touch mappings and per-game save states use the existing handheld menus.

## Checks on 2026-11-28

- The 2,048-byte BIN in the supplied MVEM archive matched the catalog's Super Blockbuster, SHA-1 `1b758369849cc7dea3918774244f747895607377`. The archive's US variant name refers to its artwork. The original ZIP launched from the normal import handler and appeared with its cover. Opening the same BIN separately preserved one card. [Retroid library](../../screenshots/development/2026-11-28-microvision/shelf-final.png).
- Speed changed the game setting from 1 to 2. Go served the ball. Controller events injected over USB moved the paddle between the left and right of the court. Touch events selected speed, served and moved the paddle. The game ran with the shared FPS display enabled. Digital capture of the game session measured −24.1 dB mean and −5.6 dB peak. [Game with touch controls](../../screenshots/development/2026-11-28-microvision/played.png).
- The game menu saved a 6,270,736-byte checkpoint. After the APK update and a cold launch from the BIN, loading it restored a court with gaps in its bricks. [Restored court](../../screenshots/development/2026-11-28-microvision/state-final.png).
- The Android touch-deck regression test passed on the Retroid for both Microvision layouts in four viewport sizes, including hit targets and release on cancel. The 169 existing catalog records, 159 managed game cards and 612 prior game-data files matched the before-update snapshot. Only the Super Blockbuster card and its save-state file were added.

Other Microvision games, an Intel 8021 cartridge, full playthroughs and manual operation of a physical controller were outside this run.

## Runtime and sources

The optional GameKing build now includes the Microvision driver by Wilbert Pol and hap (BSD-3-Clause) and the upstream CC0-1.0 software list. The combined MAME payload follows the existing private GameKing distribution status. Build it with the [GameKing instructions](../../engines/gameking/README.md). [Pinned driver](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/miltonbradley/microvision.cpp) · [Pinned cartridge catalog](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/hash/microvision.xml).
