# LavaX handheld runtime

The optional ARM64 module runs LavaX dictionary games on the shared Android handheld player. It accepts a loose LAV, a PAC containing an executable, or a ZIP with one game and its companion directories. Keep directories such as `LavaData/` and `GVMdata/` alongside the program in a ZIP. No dictionary firmware is required.

## Build on the Android build server

Use the pinned [LavaXEmu source](https://github.com/AloysHF/LavaXEmu/tree/14d4295101c68be1db6abd7188d4c9aa02b15885), Rust with the `aarch64-linux-android` target, Python 3 and the Android NDK. Obtain `unifont-16.0.04.hex.gz` from [GNU Unifont](https://unifoundry.com/pub/unifont/unifont-16.0.04/font-builds/) and the 12px monospaced BDF archive from [Fusion Pixel 2026.11.10](https://github.com/TakWolf/fusion-pixel-font/releases/tag/2026.11.10). Both input digests are pinned in the script.

```sh
bash engines/lavax/build-core.sh /sources/LavaXEmu /sources/fonts/unifont-16.0.04.hex.gz /sources/fonts/pixel.zip /tmp/lavax-core
bash engines/lavax/build-native.sh /tmp/lavax-core/liblavaxemu.so
```

Add `-PlavaxProbe=true` to the combined debug build. Gradle packages the native libraries, notices, and launcher sticker. The build generates the bitmap tables from the two fonts. Games, the reference VM image, user media and a prebuilt core are excluded from source control.

## Controls and saves

The player supplies the D-pad, Enter, Esc, letter keys, Space and page keys. The in-game keyboard accepts text and F1–F6. Physical controller targets include function keys and Shift. The shared player provides display and input profiles, the FPS overlay and touch input.

Game-created files are persisted per title in `lavax/data/<id>/medium.bin`. More → Save state and Load state use a separate checkpoint in that directory. Library backup includes the installed game, companions, player profile and data. The guest Beep command produces a short synthesized tone. See the [device checks](../../docs/checks/2026-11-30-lavax.md) for games and measured output.
