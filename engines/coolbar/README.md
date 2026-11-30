# Coolbar / CBE

This optional debug module runs CBE handset games in the shared Android handheld host. Add a raw CBE or a ZIP containing a single game and its original companion directory layout. No firmware is required. The importer recognizes the CBE resource directories inside the application. Named handset icon sections are decoded locally, including the RGB565 palette variant of GIF. Other games use the shared preview capture. Reimporting the same standalone game as a ZIP preserves its library identity. Bundles with distinct companion data keep independent settings and save states.

The game receives the phone keypad, touchscreen or mapped controller touch zones. The frame callback reports the active LCD dimensions, including rotated output. Show FPS counts changed framebuffers. The core runs handset logic at 10 Hz and presents at 60 Hz. Use **Save state** and **Load state** in the game menu to keep the whole guest, including its virtual files. Online play and carrier billing are unavailable. The guest network service delivers offline callbacks.

## Private ARM64 build

Download the Android libretro archive from [CoolbarEmu v0.2.0](https://github.com/AloysHF/CoolbarEmu/releases/tag/v0.2.0). Source revision [88e9044](https://github.com/AloysHF/CoolbarEmu/tree/88e90440daab0bdc7bc141728b51841e0c730528) supplies the Rust ARM interpreter, audio engine, font dependency and save-state format. The build script checks the extracted ARM64 library digest before linking the Android adapter.

With the Android NDK selected in ANDROID_NDK_HOME, run:

```sh
bash engines/coolbar/build-native.sh coolbaremu-android/arm64-v8a/coolbaremu_libretro_android.so
```

Enable the module with `-PcoolbarProbe=true` for the combined debug APK. The upstream BSD-3-Clause notice is packaged with the module. Games, firmware and compiled upstream libraries are outside the source tree. [Device checks](../../docs/checks/2026-11-30-coolbar.md)

## Public ARM64 build

Run `bash engines/coolbar/build-public-core.sh /path/to/CoolbarEmu` with the Android NDK and Rust ARM64 target configured. The script uses the pinned v0.2.0 source and the lockfile in this directory. The public inputs carry the generated library, dependency notices and Unifont 15.1.05 license. The matching registry sources, including Symphonia, accompany the release.
