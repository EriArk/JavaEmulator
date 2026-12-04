# Casio Prizm / fx-CG on Retroid Pocket Classic

Shelf 86 runs color G3A add-ins on the private ARM64 build. The upstream loader selects the calculator model from the add-in. The games below use the original calculator programs with high-level OS emulation. A Casio firmware file is unnecessary. The shelf reads 92 × 64 color icons, opens from the platform grid and has an offline illustrated history. [Library](../../screenshots/development/2026-12-04-prizm/shelf.png) · [History](../../screenshots/development/2026-12-04-prizm/history.png)

| Original download | Observed on Retroid |
| --- | --- |
| [2048](https://github.com/wjtje/2048-fx-cg-10-20-50/releases/tag/v1.3) | Tiles moved and merged. Touch controls changed the score. Remapping the Retroid A button to Right produced a merge worth four points. The shared FPS overlay persisted across a cold launch and displayed 17 FPS during a sequence of moves. [Touch controls and FPS](../../screenshots/development/2026-12-04-prizm/fps-persisted.png) |
| [Snake](https://www.cemetech.net/downloads/files/x885/download) | Opened the main menu. EXE selected New game, the D-pad changed the highlighted level and preview, and confirming a level started the game with a visibly moving snake. |
| [Othello](https://www.cemetech.net/downloads/files/x763/download) | Drew the green board, four starting discs, player indicators and a moving selection cursor. |
| [Sokoban](https://www.planet-casio.com/Fr/programmes/programme4458-1-sokoban-calamari-jeux-reflexion.html) | Drew the first puzzle, crates, player and move counter. |
| [Laser Logic](https://www.planet-casio.com/Fr/programmes/programme4299-1-laser-logic-calamari-jeux-reflexion.html) | Opened the first puzzle with its colored laser after importing the G3A and LASER.dat together from a ZIP. [First puzzle](../../screenshots/development/2026-12-04-prizm/LaserLogic-play.png) |

ADB supplied the touch events and controller events through the Retroid input device. The original per-game mapping was restored after the remap check. The [Tone utility](https://github.com/joserodpt/casioCalcApps) produced seven consecutive one-second windows at 439 Hz in Android's playback capture, matching its 439 Hz generator setting. The audio measurement covers the serial-link sound path.

A purpose-built guest add-in incremented a file using the color OS Bfile calls. Cold launches through the ZIP importer read back 1 and 2. The diagnostic was removed afterward. Android instrumentation ran both monochrome and color import/backup checks, including duplicate packages, embedded icons, Laser Logic's companion levels and isolated backup restoration. Both tests passed.

The server-built APK updated the existing tester installation in place. All 7,380 inventoried file paths and 187 monitored save hashes matched across the update. The test instrumentation package was removed. The private tester APK SHA-256 is `fb9bf1ed09c001858612e834f6cd86fadcb084814f96bbd802f09861ac9a7110`.
