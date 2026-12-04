# Game & Watch simulators

The optional ARM64 Android module imports MADrigal `.mgw` simulators individually or from a ZIP. Cabinet artwork, segment displays, controls and sounds come from the imported package. There is no separate firmware step. The Game & Watch shelf also accepts MGW simulators of LCD games made by other manufacturers.

The native core is André Leiradella’s [GW-Libretro](https://github.com/libretro/gw-libretro/tree/91d599b951e7bfe7e040347f58667cba20074adc). AbyssME maps the pointer to cabinet coordinates and stores each game’s guest registry under its content digest. The older simulator API supports direct taps on the cabinet options and movement sprites exposed by the game form. Select cycles cabinet commands and Start activates the selected command. The virtual deck and configurable physical controls cover games with different layouts. The core does not serialize a running round.

The same shelf accepts original Nintendo Ball when the combined build also includes `-PgamekingProbe=true`. Import the AC-01 ZIP with its program and segment SVG. This game uses MAME and supports full save states through the game menu. [Ball device check](../../docs/checks/2026-11-28-ball.md).

## Maintainer build

Check out the upstream revision linked above into a dedicated writable source directory. With the Android NDK in `ANDROID_NDK_HOME`, run `bash engines/gamewatch/build-native.sh /path/to/gw-libretro` from the project root. The script applies the Android Lua library, cabinet input and session cleanup patches and builds both libraries in `build/gamewatch/jniLibs/arm64-v8a`. Add `-PgamewatchProbe=true` to the private combined debug build. Notices are packaged under `bridge/src/main/assets/licenses`. The APK contains the adapter, core and platform sticker. Supply game files separately.

[Retroid results and screenshots](../../docs/checks/2026-11-28-gamewatch.md).

For a host regression check, compile [warm-cabinet.c](tests/warm-cabinet.c) against the patched host libretro library and its `src/libretro.h`. Pass one or more local MGW paths, optionally prefixing a path with `!` for a cabinet expected to fail during Lua initialization. The driver opens each cabinet three times in one process.
