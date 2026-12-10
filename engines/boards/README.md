# Native ESPboy and Thumby Color firmware

The experimental firmware runtimes share the existing ESPboy and Thumby Color libraries. The native game runs offline in a WebAssembly worker with its own CPU, RAM and flash. Android supplies the board's 128 × 128 SPI screen, buttons and speaker. Shared game controls handle pause, speed, screen layout and controller mappings. Each card stores changes to its flash under its own data directory.

On ESPboy, import an ESP8266 Arduino image as BIN or as a single game in a ZIP. Use **Install system files** to install the 64 KiB ESP8266 silicon ROM. The tested ROM has SHA-256 `32f199bf10da9a08c6c4e1b556b29c7606656b8a6d04e4f17d5afa74e5d98c68`. LGE games use the existing LGE interpreter. On Thumby Color, import a Cortex-M33 UF2 or a ZIP containing one such image. Python games use the Tiny Game Engine. Firmware headers identify the chip family. The game must also target the board's peripherals.

## Build

Run `bash engines/boards/prepare.sh` on the build server with Emscripten 4.0.21 on PATH. Enable the usual ESPboy and Thumby Color Gradle probes for the combined build. The preparation script checks out pinned source, applies the board patches, and stages the JavaScript loader, WebAssembly module and license for each runtime under `build/`. Keep player-provided ROMs and games outside the staging directories.

The ESP8266 CPU and peripheral models come from [BekenEmulator (GPL-3.0)](https://github.com/openshwprojects/BekenEmulator/tree/29a723f002ef8646ab3a8916be56d1f2ee659fd9). The RP2350 CPU and peripherals come from [pico-emulator (MIT)](https://github.com/danish9661/pico-emulator/tree/b83786f856eafee9158300234145747169643dec). The RP2350 board uses the core's replacement boot ROM. The ESPboy board reads the silicon ROM installed by the player. The bridge and build scripts use the repository's GPL-3.0 license.

[Formula 1 device checks](../../docs/checks/2026-12-10-native-boards.md)
