# PicoSystem firmware on Retroid Pocket Classic (30 November 2026)

See the [private Android shelf](#private-android-shelf) for the installed app results.

## Standalone feasibility check

Three original RP2040 game images ran on the USB-connected Retroid as a standalone ARM64 process with the DERP PicoSystem board. The [probe](../../tools/picosystem-probe/README.md) replays guest button presses and releases, captures the 240 × 240 board framebuffer, and records the PWM audio stream at 48 kHz. Invader also reached its title screen in upstream's interactive desktop frontend.

| Game and firmware source | Observed on Retroid | Audio capture |
| --- | --- | --- |
| [Invader](https://github.com/lummi01/Picosystem-Invader/blob/cd93bfb146352a9321a13c3cff288ea50e9a9c9e/invader.uf2) | A started the game. Moving right and left and holding fire hit aliens and raised the score from 0 to 50. [Combat capture](2026-11-30-picosystem/invader.png) | The later combat sequence contains sustained changing PCM, with over 1,300 signal transitions per second at 14–19 seconds. |
| [PiKart](https://rigare.itch.io/pikart) | Selected Finn Fox and drove on Fox Den Ring in Acorn Cup. The kart reached the grass after a steering input. Countdown and race timing are slow. At 61 seconds on the probe timeline, the first lap clock read 6.34 seconds. [Race capture](2026-11-30-picosystem/pikart.png) | Changing PCM during the menus and race. Speaker playback and fidelity remain unverified. |
| [Match 3, version 1.0.0](https://github.com/deckerego/picosystem-demo/releases/tag/1.0.0) | Moved the cursor across the board and exchanged vertically adjacent spheres with B. [Board capture](2026-11-30-picosystem/match3.png) | All 537,600 samples in the 11.2-second sequence held the same level. This scene produced silence. |

Only the guest input path was exercised. A real Android touch overlay, physical controller mapping, FPS overlay, normal library import, and persistence across launches still need an application host. The probe starts from a clean flash image on each run. Invader and PiKart reached the same final framebuffer on a second cold launch. No APK was installed during these checks.

## Inputs and engine choice

| Component | Revision or SHA-256 |
| --- | --- |
| [DERP](https://github.com/Daft-Freak/DERP/tree/9411555f3b4db5ebcffb33e2e0d8ca1287bc8ad8) and its Raspberry Pi SDK submodule | DERP `9411555f3b4db5ebcffb33e2e0d8ca1287bc8ad8`, SDK `a1438dff1d38bd9c65dbd693f0e5db4b9ae91779`. The board draws through PIO shortcuts and feeds GPIO 11 PWM to the audio callback. |
| [Raspberry Pi boot ROM B2](https://github.com/raspberrypi/pico-bootrom-rp2040/releases/tag/b2) | 16,384 bytes extracted from the published ELF with llvm-objcopy. SHA-256 `9c19b46f068c21f90d200c514faad4a0d5cecfc978f155b8c9d25cb6bc2efd81`. |
| Invader UF2 | `aa7738fa61d9273bf5b5263de23a937601e81bbdd9c1676ed7323c1aaf71b521` |
| PiKart UF2 from the author's download page | `4b5d00b0950709e1a79bbd650a17bf03055b6a9aa7face25dce327231f0cd726` |
| Match 3 UF2 | `5a2346e61719c9b8b22788fbf312898b16ac065559460bc0e180e0873d9660e5` |

DERP is a working reference for private tests. A project-wide distribution license was not identified in the inspected checkout. The separate pico-sdk headers have a BSD notice, SDL2 headers have their own license, and the B2 boot ROM has component-specific terms. The repository contains the original probe and test sequences. Engine sources, game firmware and the boot ROM are supplied separately. [DERP sources](https://github.com/Daft-Freak/DERP/tree/9411555f3b4db5ebcffb33e2e0d8ca1287bc8ad8) · [B2 terms and exceptions](https://github.com/raspberrypi/pico-bootrom-rp2040/blob/b2/LICENSE.TXT)

The next integration test is to drive these same firmware images through a PicoSystem display, input and PWM adapter for an engine with redistribution terms. The MIT pico-emu project implements RP2040 GPIO, PIO and PWM. Its board-level compatibility with these games is still open. Use Invader's score and PiKart's race clock for comparison. [pico-emu revision](https://github.com/danish9661/pico-emulator/tree/b83786f856eafee9158300234145747169643dec) · [Platform issue](https://github.com/EriArk/JavaEmulator/issues/112)

## Private Android shelf

Shelf **69** runs the same three original UF2 images inside the installed AbyssME handheld activity on Retroid Pocket Classic. The enabled private engine uses a separately installed RP2040 boot ROM, native board emulation and Android AAudio. The isolated command-line check above remains useful for comparing other engines.

| Check | Observed in the installed app |
| --- | --- |
| Library and setup | Opened the tile and its offline history, entered the games tab, and launched games from the shelf. Installed the B2 BIN and three UF2 games through the shared provider. A single-game ZIP deduplicated against raw Invader. The games acquired their own previews. [Shelf](../../screenshots/development/2026-11-30-picosystem/library.png) · [Offline history](../../screenshots/development/2026-11-30-picosystem/history.png) |
| Invader | Started with A, moved and fired. Shared display settings enabled a live 22 FPS reading during play. The touchscreen layout and Android gamepad key-event paths were exercised by ADB injection. Invader restored a high score of 10 from its own flash after an in-place update. [Game, controls and FPS](../../screenshots/development/2026-11-30-picosystem/invader.png) |
| Sound | Recorded 12.82 seconds of Android output during Invader. With the idle piezo DC level removed, mean level was −22.0 dBFS and peak was −12.1 dBFS. This verifies the mixed output path. Listening through the device speaker and hand-pressing its controls remain unverified. |
| Match 3 and PiKart | Match 3 displayed the board and accepted directional and face-button input. PiKart reached lap one of Acorn Cup at Fox Den Ring. Its countdown and race remain slow on the reference core. [Race](../../screenshots/development/2026-11-30-picosystem/pikart.png) |
| Retroid lifecycle | The isolated archive restore test covered the packages, system ROM, game data and settings. All 472 pre-existing library records and the hashes of 159 existing Java save files survived the in-place update. The inventory now holds 475 records. The instrumentation package was removed. |

The native library was compiled with Android NDK r28c on the build server. The private combined APK was assembled incrementally in the existing maintainer workspace and signed for the existing application ID. Public release contents were unchanged. [Private build recipe](../../engines/picosystem/README.md)
