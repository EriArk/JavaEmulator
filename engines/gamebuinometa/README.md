# Gamebuino META

The private ARM64 module runs SAMD21 games on the 160 × 128 colour display. Select a standalone game BIN or a ZIP containing the program and its SD files. Games that stream audio or graphics need their companion files. Preserve the original resource paths inside the ZIP. The importer uses the compiled SDK sketch name for the SD working directory when the program includes it. A loose BIN can run games with embedded assets. No BIOS is required.

AbyssME creates a writable FAT card on first launch. The SD image and guest flash changes live in the game's data directory and travel with a library backup. Reimporting the same package keeps its data. ZIP editions use the archive digest so resource revisions can coexist. The in-game menu provides graphics, frame rate, artwork, touch controls and physical profiles. The device layout includes the D-pad, A, B, Menu and Home. Start and Select initially map to Menu and Home.

## Standalone debug option

The [SAMD21 adapter](../samd21/README.md) uses the same importer and save directory.
Select `-PgamebuinometaProbe=true -PgamebuinometaCore=portable` for its isolated stage.
The [Linux checks](../../docs/checks/2026-12-29-samd21-portable.md) cover this option.
The following instructions describe the original private backend.

## Private build

Use r043v's [gm0](https://github.com/r043v/gm0/tree/152ebe5c5021450c2b20f771b493312c68d03adc) at the pinned revision. Set `ANDROID_NDK_HOME` to NDK 28.2 and `SDL_HEADERS` to an SDL2 include directory. Run the following in the checkout:

```sh
bash engines/gamebuinometa/build-native.sh /path/to/gm0 build/gamebuinometa/jniLibs/arm64-v8a
./gradlew -PgamebuinometaProbe=true :app:assembleFdroidDebug
```

The build selects the META board and uses the Android audio and display frontend. A frame becomes eligible for the shared display counter after the guest writes LCD pixels. The sector writer updates the game's own SD image. The upstream aggregate license is CC BY-NC-SA 4.0 with separate MIT notices. The module is opt-in for private builds. The [component notices](bridge/src/main/assets/licenses/gamebuinometa.txt) cover the emulator and console illustration. The player supplies all games.
