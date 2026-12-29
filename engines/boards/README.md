# Native ESPboy and Thumby Color firmware

The experimental firmware runtimes share the existing ESPboy and Thumby Color libraries. The native game runs offline in a WebAssembly worker with its own CPU, RAM and flash. Android supplies the board's 128 × 128 SPI screen, buttons and speaker. Shared game controls handle pause, speed, screen layout and controller mappings. Each card stores changes to its flash under its own data directory.

On ESPboy, import an ESP8266 Arduino image as BIN or as a single game in a ZIP. Use **Install system files** to install the 64 KiB ESP8266 silicon ROM. The tested ROM has SHA-256 `32f199bf10da9a08c6c4e1b556b29c7606656b8a6d04e4f17d5afa74e5d98c68`. LGE games use the existing LGE interpreter. On Thumby Color, import a Cortex-M33 UF2 or a ZIP containing one such image. Python games use the Tiny Game Engine. Firmware headers identify the chip family. The game must also target the board's peripherals.

## Build

Run `bash engines/boards/prepare.sh` on the build server with Emscripten 4.0.21 on PATH. Enable the usual ESPboy and Thumby Color Gradle probes for the combined build. The preparation script checks out pinned source, applies the board patches, and stages the JavaScript loader, WebAssembly module and license for each runtime under `build/`. Keep player-provided ROMs and games outside the staging directories.

The ESP8266 CPU and peripheral models come from [BekenEmulator (GPL-3.0)](https://github.com/openshwprojects/BekenEmulator/tree/29a723f002ef8646ab3a8916be56d1f2ee659fd9). The RP2350 CPU and peripherals come from [pico-emulator (MIT)](https://github.com/danish9661/pico-emulator/tree/b83786f856eafee9158300234145747169643dec). The RP2350 board uses the core's replacement boot ROM. The ESPboy board reads the silicon ROM installed by the player. The bridge and build scripts use the repository's GPL-3.0 license.

[Formula 1 device checks](../../docs/checks/2026-12-10-native-boards.md)

## Preparing a complete platform build

RC 11 ARM64 included the shared worker without either board module. It can run LGE and Tiny Game Engine titles, but native ESPboy BIN and Thumby Color UF2 titles need a corrected APK. Installing a ROM cannot add the missing module. Keep the library and installed system files. [Archive inspection and host checks](../../docs/checks/2026-12-26-board-runtimes.md).

Prepare both boards for a public ARM64 build. A single debug probe can select just `esp` or `pico`. Use Python 3.10+, Git, Bash and Linux Emscripten 4.0.21. The pinned [ESP](esp.sources) and [RP2350](pico.sources) compilation units replace discovery through upstream makefiles. [runtime.py](runtime.py) verifies the source subsets, removes the ESP8266 fallback tables and preassembled bridge code, and checks every staged file. Each board contains only `core.js`, `core.wasm`, `LICENSE.txt`, `NOTICE.txt` and `emscripten.txt`. Stage the [LGE SDK](../espboy/README.md) and [Color Python engine](../thumby/color/README.md) separately.

```sh
bash engines/boards/prepare.sh
python3 -B engines/boards/runtime.py verify
python3 -B engines/boards/test_runtime.py
python3 -B engines/boards/runtime.py export --inputs /path/to/unpacked-inputs --sources /path/to/unpacked-sources
```

The source archive gets `boards/esp/` and `boards/pico/`. Both contain the verified input to the local patches. The inputs ZIP gets `build/espboy/assets/boards/esp/` and `build/thumby-color/assets/boards/pico/`. Run the [release checks](../../docs/RELEASING.md) against the final ZIPs and signed APK. Do not archive a raw checkout, the preparation workspace or a player's files.

To restore on an offline builder, point `ABYSSME_BOARD_SOURCES` at the extracted `boards` directory and run the same preparation command. The compiler, patches and toolchain notices must match. Review and retest any hash change before updating a pin. The output check runs before the app build and as part of `:app:verifyProductionApks` for platform releases.

For a host regression on Node 24, supply [Formula 1 v1.0](https://github.com/joyrider3774/formula1_embedded/releases/tag/v1.0) as `ESPboy_Formula1.bin` and `ThumbyColor_Formula1.uf2` and a separately obtained `esp8266.rom`. Run `node engines/boards/test-worker.mjs /path/to/fixtures`. A final argument `esp` or `pico` runs only that board. The test uses the real worker with controlled time and input, checks changing video, PCM and flash, then starts a new worker to check the score display. Android instrumentation class `ru.playsoftware.j2meloader.handheld.BoardAssetsTest` checks packaged assets without game fixtures.

## Complete runtime kit

For an ARM64 platform build, stage both native boards and their companion interpreters from the same application checkout. Use the [ESPboy](../espboy/README.md), [original Thumby](../thumby/README.md), [Color](../thumby/color/README.md) and [guest ROM](../rp2040-boot/README.md) steps. Include the editor export at `build/thumby/sources/thumby-editor`. The commands below use the same pinned checkouts, including initialized submodules, and empty destinations. The two support lists select the [Color engine](support/color.sources) and [original guest](support/firmware.sources). Each line starts with a relative directory followed by its files. The selector reads committed objects so local patches from earlier builds cannot leak into the exported sources.

```sh
python3 -B engines/boards/support.py lge "$LGE" build/boards/support/lge
python3 -B engines/boards/support.py littlefs "$LITTLEFS" build/boards/support/littlefs
python3 -B engines/boards/support.py color "$COLOR_MP" build/boards/support/color
python3 -B engines/boards/support.py firmware "$ORIGINAL_MP" build/boards/support/firmware
python3 -B engines/boards/kit.py verify
python3 -B engines/boards/kit.py export build/board-kit
```

The export contains two **partial** ZIPs. Feed them to the [platform preparation helper](../../tools/remote-build/prepare_platform.py) with the [reviewed release layers](../../tools/remote-build/platform-archives.sha256). It replaces the complete board directories, including old firmware credits, while retaining other platforms. Never append duplicate ZIP members. Use the [release checks](../../docs/RELEASING.md#arm64-platform-runtime-checks) on the complete archives and the signed candidate.

### Offline rebuild

Use an empty application source checkout. Set `SRC` to the extracted platform sources root and `INPUT` to the extracted platform inputs root. Have the pinned toolchains installed on the builder. Only the boot ROM source ZIP is needed from inputs. Run the following commands from the application root.

```sh
# Emscripten 4.0.21
ABYSSME_BOARD_SOURCES="$SRC/boards" bash engines/boards/prepare.sh

# Emscripten 3.1.68, TypeScript 4.1.3, Node.js
python3 -B engines/espboy/prepare.py "$SRC/board-support/lge" build/espboy/assets
bash engines/thumby/build-littlefs.sh "$SRC/board-support/littlefs" build/thumby/assets
bash engines/thumby/color/build.sh "$SRC/board-support/color" build/thumby-color/assets
python3 -B engines/thumby/prepare.py "$SRC/thumby-editor" build/thumby/assets \
    --tsc "$TSC_JS" --sources build/thumby/sources/thumby-editor

# GNU Arm Embedded 10.3-2021.10, CMake, host GCC and GNU Make
bash engines/thumby/firmware/build.sh "$SRC/board-support/firmware" build/thumby/assets

# Arm GNU 15.3.Rel2 for the two guest ROMs
rom=build/rp2040-boot/assets/rp2040
mkdir -p "$rom"
cp "$INPUT/$rom/guest-source.zip" "$rom/"
python3 -m zipfile -e "$rom/guest-source.zip" build/boot-source
for mode in guest thumby; do
    bash build/boot-source/build.sh build/boot-source "build/boot-$mode" "$mode"
    cp "build/boot-$mode/rp2040.rom" "$rom/$mode.rom"
done
python3 -B engines/boards/kit.py verify
for module in espboy thumby-color thumby rp2040-boot; do
    diff -rq "$INPUT/build/$module/assets" "build/$module/assets"
done
```

To reproduce the two partial archives as well, copy the reviewed support sources through their selectors and export to a new directory.

```sh
for group in lge littlefs color firmware; do
    python3 -B engines/boards/support.py "$group" "$SRC/board-support/$group" "build/boards/support/$group"
done
python3 -B engines/boards/kit.py export build/board-kit
```

Run `python3 -B engines/boards/test_kit.py` for small packaging fixtures. Run `node engines/boards/test-companions.mjs` after staging for an LGE LCD and EEPROM check and a Color Python display, audio, input and save check. Both guest programs are synthetic. [Reproduction results and limits](../../docs/checks/2026-12-26-board-runtimes.md#offline-distribution-rehearsal).
