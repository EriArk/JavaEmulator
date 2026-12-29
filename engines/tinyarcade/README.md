# Tiny Arcade

The private ARM64 host runs TinyScreen+ SD menu game binaries on a SAMD21 CPU with a 96 × 64 SSD1331 OLED, DAC and writable FAT16 card. Import the original game ZIP to preserve assets, initial saves and the menu preview. A loose BIN works for games with embedded assets. The SD menu links programs at 0x10000. The direct game loader needs no BIOS. Standalone USB development sketches linked for a different origin need a different loader.

The directional pad and buttons 1 (left) and 2 (right) use the shared handheld input, graphics and mapping profiles. The Android renderer counts frames with guest OLED writes. A library backup carries the game, its resources, settings and its writable SD image.

## Standalone debug option

The [SAMD21 adapter](../samd21/README.md) uses the same importer and save directory.
Select `-PtinyarcadeProbe=true -PtinyarcadeCore=portable` for its isolated stage.
The [Linux checks](../../docs/checks/2026-12-29-samd21-portable.md) cover this option.
The following instructions describe the original private backend.

## Maintainer build

Use the gm0 checkout, SDL2 headers and Android NDK described in the [Gamebuino META build notes](../gamebuinometa/README.md). The two boards share CPU and SD code. Tiny Arcade has its own display, input, peripheral routing, loader origin and Android process.

```sh
bash engines/gamebuinometa/build-native.sh /path/to/gm0 build/tinyarcade/jniLibs/arm64-v8a tinyarcade
./gradlew -PtinyarcadeProbe=true :app:assembleFdroidDebug
```

The optional module includes the upstream [notices](bridge/src/main/assets/licenses/tinyarcade.txt). The device illustration was generated for this project. The player provides the games.
