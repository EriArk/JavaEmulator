# Gamebuino META on Retroid, December 4, 2026

Gamebuino META is shelf 82 in the private ARM64 build. The importer accepts standalone SAMD21 programs and single-game ZIPs containing a BIN and SD resources. Games with embedded assets can use a loose BIN. Games with external music or graphics need the author's data files. The importer reads the SDK's compiled sketch name when available because a game's SD directory can differ from its distributed filename. No system ROM is required.

Each game has its own writable FAT16 card. Library backups include the installed game, SD image, changed flash and per-game settings when present. The shared menu supports touch controls, physical mappings, controller profiles, display configuration and Show FPS. The optional backend and artwork are documented in the [module notes](../../engines/gamebuinometa/README.md).

## Games checked

| Original game | Observation on Retroid Pocket Classic |
| --- | --- |
| [Gruniożerca META](https://github.com/arhneu/gruniozerca-meta/tree/17b353868a62b813ed35eb724d1e2bb4cc6d96b8) | Entered Start Game, moved right, changed colour and scored a point. A second run used the on-screen A button. [Gameplay and touch layout](../../screenshots/development/2026-12-04-gamebuino-meta/gruniozerca.png) |
| [Donkey Kong Jr.](https://github.com/m1cr0lab-gamebuino/gb-donkey-kong-jr) | Pressing A started Game A. [Game screen](../../screenshots/development/2026-12-04-gamebuino-meta/donkey-kong-jr.png) |
| [EnGarde](https://github.com/ItsInsajd/EnGarde) | Reached the New Game, Tutorial and Credits menu. |
| [Picomon](https://github.com/deeph-z80/META-Picomon) | Displayed the introductory ringing-phone dialogue. |
| [DemonGirls](https://github.com/JuiceLizard/DemonGirls) | Displayed the opening logo. Later gameplay is unverified. |

Input checks used ADB to send taps and events through the built-in controller's Linux input device. Show FPS was enabled in the Display menu and remained visible after a cold launch. Captures read 31 FPS at Game Over and 35 FPS during play. These are individual counter readings.

## Stored score and SD layout

Gruniożerca wrote a 330-byte `gruniozerca-meta/SAVE.SAV` after scoring one point. Its entire card had the same SHA-256 before and after a cold launch and a zero-point round. The game nevertheless displayed a top score of zero in that round. The author's firmware initializes the top-score variable before calling `gb.begin()`. The SDK opens the save during that later call. The observed limit affects the game's displayed high score. [Game source](https://github.com/arhneu/gruniozerca-meta/blob/17b353868a62b813ed35eb724d1e2bb4cc6d96b8/gruniozerca-meta.ino#L14) · [SDK initialization](https://github.com/Gamebuino/Gamebuino-META/blob/master/src/Gamebuino-Meta.cpp)

The same game provided a regression case for SD audio. Its distribution directory is named `gruniozerca`. The SDK changes to `gruniozerca-meta` before opening relative WAV paths. The importer now puts the supplied SFX files under the directory the guest requests.

After the SD directory correction, the author’s three WAVs were present at the guest’s requested path. A digital capture of the title screen on Android recorded −16.0 dB mean and 0.0 dB peak. A separate Donkey Kong Jr. test loaded a diagnostic copy of its card with a last score of 37. The game displayed that value after cold launch. The original card was restored afterward.

## Build and library checks

The maintainer server built the private ARM64 tester. Its SHA-256 is `9ac6563ace6dddadf231ba64fa1f9cdda57f055b535a34d4d55ab1d9b92577f4`. The Retroid retained the existing application ID and signing certificate. Across the final in-place update, all 7,268 inventoried file paths and the 187 monitored save hashes matched. The device instrumentation test verified ZIP detection, reimport without a duplicate, the compiled sketch’s SD directory, and a backup round trip into an isolated library. Five games remain installed. The temporary test APK was removed. This build was installed on the maintainer’s Retroid only.
