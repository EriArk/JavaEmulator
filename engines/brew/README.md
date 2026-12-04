# Qualcomm BREW handset games and Zeebo

The private ARM64 Android shelf uses the handset backend from Brew2Droid 1.1. The native runtime runs in the app's dedicated BREW process. On a Linux build host with the Android NDK 28.2.13676358, CMake 3.25 or newer, Ninja and Rust 1.99.1 (including the aarch64-linux-android target), run `engines/brew/build-native.sh`, then enable `-PbrewProbe=true` in the combined debug build. Generated libraries and dependency notices go under `build/brew/`. The script fetches the pinned handset source and the archive decoders (libarchive 3.8.11 and unarr 1.2.1). The standalone diagnostic under `probe/` has its own build instructions.

Use the shelf’s Add games action to select a handset game ZIP or RAR, multiple packages, or a ZIP containing individual game archives. Keep the MOD and its MIF, BAR and other companion files together. Saves follow the extracted game data across reimports. The shared controls include the phone keypad, soft keys, directions, physical mapping and touch zones. The in-game More menu provides a checkpoint and a per-game compatible bitmap background choice. Automatic uses a black initial buffer for Pac-Man and Mega Man Rush Marine 1.0.7 and 1.1.11. Rush Marine also starts at the handset resolution for its edition. The Black and Mask color choices override automatic background selection.

Handset games can use extensions supplied by another installed BREW package. For Mario Andretti Racing 3D v342, import a package containing the Swerve 2.2.422 RGB565 MOD and its MIF, then reopen the game. The importer keeps the extension with its source package.

See the [device checks](../../docs/checks/2026-11-29-brew.md) and [pinned source](https://github.com/samsixx6/Brew2Droid/tree/802895bc841fb133a6aaa7f5ab688f837053f361).

## Zeebo console

The same build flag includes shelf 55. The Android importer recognizes the console dump layout with a matching `mif/<id>.mif` and `mod/<id>/` directory. The shelf picker can also select packages directly. The console has its own process, configuration, controller layout, data and checkpoints. Sessions use the Zeebx console backend and software renderer with stereo Android audio. Native sticks feed the console axes. Custom stick bindings use the shared mapper. A digital D-pad can also steer axis-based games on devices without sticks. [Galaxy on Fire device checks](../../docs/checks/2026-11-29-zeebo.md)
