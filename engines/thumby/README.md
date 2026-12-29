# Original Thumby

The optional Android host runs the original 72 × 40 Thumby board inside the AbyssME game screen. A local WebView executes the TinyCircuits fork of RP2040js, MicroPython firmware and LittleFS. Game code runs on the emulated board. The emulator makes no network requests outside the per-game asset origin.

Open a Python file or a ZIP containing one arcade game. Keep companion modules, fonts and data beside the entry script. The importer preserves their relative paths under `/Games/<title>`. Loose and wrapped copies with identical game files share one card and save directory. An arcade preview video supplies library artwork when present. The shared game menu provides display settings, touch controls and physical mapping for the D-pad and B/A buttons.

The host rebuilds the initial flash deterministically and restores the sectors written by the game. Those sectors are named by block number under `thumby/data/<game-id>/flash-v1` and travel with an AbyssME library backup. This restores the game's own saved progress. Live CPU checkpoints and link-cable multiplayer have no implementation.

## System files

The public ARM64 build and the combined tester include both the RP2040 guest boot ROM and a MicroPython UF2 built from TinyCircuits’ emulator port. Importing a game is sufficient. To use your own files, choose **Install system files** on the Thumby shelf and select a compatible `bootrom.bin` or `emulator-firmware.uf2`. Each installed file overrides its bundled counterpart independently. Overrides live in `thumby/system` and travel with the library backup. Thumby Color uses a separate runtime.

## Build inputs

Use the [TinyCircuits editor snapshot](https://github.com/TinyCircuits/TinyCircuits-Thumby-Code-Editor/tree/5b3710cc100a). Stage the [RP2040 guest and its source archive](../rp2040-boot/README.md). Use an LF checkout at `5b3710cc100a5e9aefeb627bb5b4e166abebc879`, Node.js and TypeScript 4.1.3. The [editor lockfile](https://github.com/TinyCircuits/TinyCircuits-Thumby-Code-Editor/blob/5b3710cc100a5e9aefeb627bb5b4e166abebc879/rp2040js/package-lock.json) pins the compiler package. No editor install scripts or prebuilt emulator modules are needed. The last command below selects the optional debug host. Public ARM64 uses these inputs with the normal platform release flags.

```sh
git clone https://github.com/littlefs-project/littlefs /path/to/littlefs
git -C /path/to/littlefs checkout 1863dc7883d82bd6ca79faa164b65341064d1c16
# Activate Emscripten 3.1.68 in this shell.
bash engines/thumby/build-littlefs.sh /path/to/littlefs build/thumby/assets
npm install --prefix build/thumby/compiler --ignore-scripts --no-audit --no-fund typescript@4.1.3
python3 engines/thumby/prepare.py /path/to/TinyCircuits-Thumby-Code-Editor build/thumby/assets \
  --tsc build/thumby/compiler/node_modules/typescript/lib/tsc.js \
  --sources build/thumby/sources/thumby-editor
# With GNU Arm Embedded 10.3-2021.10 on PATH and Git, CMake, GNU Make and host GCC:
git clone --branch rp2040-emulator --depth 1 https://github.com/TinyCircuits/micropython /path/to/thumby-micropython
git -C /path/to/thumby-micropython checkout 09f2b86450f430ce5c19815bcc624502ce3948ec
bash engines/thumby/firmware/build.sh /path/to/thumby-micropython build/thumby/assets
./gradlew -PthumbyProbe=true :app:assembleFdroidDebug
```

[prepare.py](prepare.py) validates the [TypeScript units](rp2040.sources), the Python API, three bitmap fonts with their source images and the upstream notices. It builds 28 browser modules. The clock interface emits no code and the mock clock stays in the test directory. The original Thumby requires a 2 MiB flash image. The script corrects the editor snapshot's 16 MiB allocation before compilation. Debug servers, assemblers, distribution bundles and editor logos are excluded. On first boot the flash builder reserves the two old 216-byte logo files with zeros in their original order. This keeps earlier LittleFS saves aligned. Games reading those files directly see blank images.

For an editor-only export, add `--inputs /path/to/unpacked-inputs --sources /path/to/unpacked-sources/thumby-editor` to the preparation command. These options cover the editor subset only. Use the [complete board kit](../boards/README.md#complete-runtime-kit) to include the guest, firmware, LittleFS, toolchain notices and corresponding source subsets. The firmware build pins the frozen module order and preserves the December 10 SDK metadata and upstream commit date used by the signed catalogue guest. The first argument can be the exported editor directory for an offline rebuild. The public APK check compares the host files with this checkout and requires the separate guest dependencies.

```sh
python3 -B engines/thumby/test_prepare.py
python3 -B engines/thumby/prepare.py --verify build/thumby/assets
node engines/thumby/firmware/test.mjs
node engines/thumby/test-donut.mjs /path/to/extracted-rc11/assets build/thumby/assets
```

The Donut Clicker test uses Node 24 and the original RC 11 assets for its first run. It starts a fresh process with the replacement scripts and the saved flash pages. [Host results and limits](../../docs/checks/2026-12-26-board-runtimes.md).

The APK contains RP2040js and LittleFS built from pinned TypeScript and C sources with the AbyssME flash adapter. Staging includes their notices. [Original gameplay checks](../../docs/checks/2026-11-22-thumby.md) · [System-file import and existing-save checks](../../docs/checks/2026-11-22-license-remediation.md).

The guest build uses the PICO board’s 1,408 KiB LittleFS partition. It links compiler floating point in place of the SDK ROM shims and preserves the four TinyCircuits display and audio trap numbers. The staging script checks each UF2 record against the firmware partition and collects the notices. [MicroPython source](https://github.com/TinyCircuits/micropython/tree/09f2b86450f430ce5c19815bcc624502ce3948ec)
