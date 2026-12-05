# BlackBerry SHIFT performance and Formula 1 firmware

## BlackBerry OS7

The comparison used the same 480 × 360 Need for Speed SHIFT OS7 COD suite, an isolated copy of its RMS database and the same Retroid Pocket Classic. An Android instrumentation runner loaded each interpreter into the same Chaquopy/EGL environment. Each run started a fresh process. It applied inputs at the same presentation counts and advanced guest time by 40 ms per frame. Times below use real elapsed time. These are single runs on the Retroid. The Galaxy S21 Ultra in the original report was unavailable.

The interpreter batches two compiler-generated array loops used for signed byte expansion and vertex copying. It also reduces local-register and interface dispatch overhead. The interpreter handles unrecognized loops, overlapping copies and exceptional accesses through its ordinary path. Twenty host tests passed, including comparisons with the ordinary interpreter for negative bytes, bounds and overlapping arrays.

| Scene | Counted frames | Before | After |
| --- | ---: | ---: | ---: |
| Main menu | 390–420 | 3.86 FPS | 5.04 FPS |
| Starting grid | 530–590 | 1.57 FPS | 1.96 FPS |
| Race in progress | 710–740 | 0.96 FPS | 1.01 FPS |

The grid and race measurements used separate input sequences. In the longer run the car reached the measured race frame in 293.3 seconds, down from 367.7 seconds. On-track rendering still takes about a second per frame. Dynamic scenes can differ between runs. [Retroid menu and race frames](../../screenshots/development/2026-12-05-formula-shift/shift-retroid.jpg)

## Formula 1

Both samples matched the upstream v1.0 release byte for byte. For play in the combined tester, import the author's Gamebuino META ZIP directly into the **Gamebuino META** library. On Retroid it reached the racing screen and responded to directional input. [Upstream download](https://github.com/joyrider3774/formula1_embedded/releases/download/v1.0/GamebuinoMeta_Formula1.zip) · [Retroid screenshot](../../screenshots/development/2026-12-05-formula-shift/formula-gamebuino-retroid.jpg)

| Upstream file | SHA-256 | Target and import behavior |
| --- | --- | --- |
| ESPboy_Formula1.bin | `0c9f0241b17bf094cb194a65a2518b2d6c078a5bb35556b09f46b16bf401747d` | ESP8266 Arduino firmware. The ESPboy shelf accepts Little Game Engine programs and identifies board firmware in both individual BINs and ZIP imports. |
| ThumbyColor_Formula1.uf2 | `3bf377eccf459dbe1c05dd75eb36a0cd603d06cd368a052ce98a281ea7c940fb` | Native RP2350 Cortex-M33 firmware. Importing a UF2 through the Thumby Color shelf explains that it accepts MicroPython games in PY or ZIP format. |

Separate desktop experiments ran the original binaries and reconstructed the LCD from SPI traffic. The ESP8266 experiment used a local silicon ROM and a 4 MiB flash image with erased space filled with `FF`. The RP2350 experiment started the second core in the boot-ROM launch handshake, then captured GC9107 commands and pixels. Both reached the racing display. These experiments are outside the Android APK. Audio, physical controls and save persistence for the two native images were not verified. [ESPboy and Thumby Color display captures, left to right](../../screenshots/development/2026-12-05-formula-shift/formula-board-displays.png) · [ESP8266 core revision](https://github.com/openshwprojects/BekenEmulator/tree/29a723f002ef8646ab3a8916be56d1f2ee659fd9) · [RP2350 core revision](https://github.com/danish9661/pico-emulator/tree/b83786f856eafee9158300234145747169643dec)

## Availability

The signed Beta 5 ARM64 release and combined tester contain the same BlackBerry interpreter bytecode. The signing certificates match the preceding builds. The tester updated the existing Retroid installation in place. Its inventory of 7,947 library file paths and all 11 save-file hashes checked for BlackBerry and Gamebuino META matched before and after installation. The installed package produced the expected import messages for both original files. SHIFT also reached the track through the signed app UI. Speaker volume remained zero. [Installed tester on Retroid](../../screenshots/development/2026-12-05-formula-shift/shift-installed.jpg)

| Download | SHA-256 |
| --- | --- |
| Public ARM64 | `068b2f5e650e29f3459b73ba6d3e479d2d3647216a7f49a436c0520e62bd4dfe` |
| Combined tester | `4d99debcaf49f9fafa29d41622d613031b27a77a20f6e7e0abcf85554a0a6580` |
