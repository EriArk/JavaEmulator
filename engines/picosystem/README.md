# Pimoroni PicoSystem

The private ARM64 module runs native RP2040 game firmware inside the shared handheld activity. Open the PicoSystem shelf, then add a UF2 or a ZIP with one game. Each card gets its own writable flash, graphics and controller settings, play history, preview and library backup. The on-screen layout and controller mapper expose the D-pad and A/B/X/Y. Guest-completed display transfers drive the shared FPS counter.

## Private build

Use [DERP at 9411555f](https://github.com/Daft-Freak/DERP/tree/9411555f3b4db5ebcffb33e2e0d8ca1287bc8ad8) with its pinned pico-sdk submodule, SDL2 headers, Python 3 and the Android NDK. The build links the emulator with the AbyssME JNI and AAudio frontend. SDL is used for constants and event types. The Android app does not open a separate SDL window.

```sh
export ANDROID_NDK_HOME=/opt/android-sdk/ndk/28.2.13676358
export SDL_HEADERS=/path/to/SDL2/include
engines/picosystem/build-native.sh /path/to/DERP build/picosystem/jniLibs/arm64-v8a
./gradlew -PpicosystemProbe=true :app:assembleFdroidDebug
```

Stage the [RP2040 guest and its source archive](../rp2040-boot/README.md) before building the APK. The platform uses this guest by default and accepts an optional 16 KiB boot ROM through **Install system files**. The B2 test image was extracted with `llvm-objcopy -O binary b2.elf bootrom.bin` from [Raspberry Pi's B2 release](https://github.com/raspberrypi/pico-bootrom-rp2040/releases/tag/b2). The installation dialog accepts raw BIN and ZIP. Games may persist records by writing flash. The adapter checkpoints changed 4 KiB sectors atomically and restores them over the original UF2 on launch. It does not provide emulator save states.

A project-wide DERP redistribution grant remains unverified. The optional source adapter is in the repository. The DERP core binary and games remain external and the public release configuration excludes this engine. [Device tests](../../docs/checks/2026-11-30-picosystem.md#private-android-shelf)
