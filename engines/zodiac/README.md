# Tapwave Zodiac on Android

## Experimental standalone runner

Shelf 49 tracks [platform issue 85](https://github.com/EriArk/JavaEmulator/issues/85) and [licensing task 161](https://github.com/EriArk/JavaEmulator/issues/161). The opt-in `portable` runner loads version 1 Tapwave Native Applications from ARMC or gzip ARMZ resource 1. It uses the shared SkyEmu ARM interpreter, its own Palm and Tapwave service subset and system zlib. It takes no ROM, SDK, Unicorn, SDL or Palm emulator. Keep the private runner for applications outside this subset.

On a Linux host, run `bash engines/zodiac/portable/build.sh host` and then `python3 tools/zodiac-probe/check.py build/zodiac-portable`. The generated guest needs GNU Arm Embedded binutils, the host C compiler and zlib development files, Python 3 and a JDK. Set `ABYSSME_SKYEMU_SOURCES` for offline builds. The shared preparation script verifies the pinned ARM header and MIT text. See the [host checks](../../docs/checks/2026-12-29-zodiac-portable.md) for the low-load commands, optional upstream guest and exact limits.

Select `-PzodiacProbe=true -PzodiacCore=portable` for isolated ARM64 F-Droid debug. It can inspect PRCs without the Palm project and does not prompt for firmware. The portable bridge expects the output of `bash engines/zodiac/portable/build.sh android` under `build/zodiac-portable`. The `.so` is a standalone ARM64 executable launched over the shared handheld pipe. Android packaging and play remain unverified.

The library keeps its existing game and profile IDs. The first portable launch copies an existing SD card once and uses `zodiac/data/<id>/portable/{card,ram}` thereafter. It never converts the private database directory. Save and exit flushes the card. Preferences persist across cold starts. There are no CPU snapshots, 68k execution, ROM services, record database support or MIDI synthesis.

### Optional ScummVM test

The [OpenQuest probe](../../tools/zodiac-probe/openquest.py) accepts local copies of two pinned GPL releases. It creates a test ZIP with a single application PRC, the native ScummVM 0.11.1 SCUMM module, its status bitmaps, an INI and the ScummC OpenQuest demo. The stock ScummVM ZIP contains a 68k frontend and separate engine databases. Keep both original archives and the prepared test ZIP outside Git and the app stage.

Tap the title to begin. Home sends Escape during the intro. Fn opens the game menu. Select Save, a slot and Save again. Wait for the in-game save to complete before closing the runner. The slot stays under `card/PALM/Programs/ScummVM/Saved` in the portable game directory. [Host evidence and exact commands](../../docs/checks/2026-12-29-zodiac-portable.md#scummvm-graphics-and-openquest)

## Private Ecliptic runner

The private ARM64 build runs Tapwave Native Applications using [Ecliptic](https://github.com/vs-sr-dev/ecliptic/tree/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28). The Zodiac shelf recognizes the ARMC or ARMZ main module in a Palm application. Other Palm applications continue through the Palm OS shelf. Ecliptic implements the system calls used by native games and reads system databases from the owner's ROM.

Import a PRC or its original ZIP. The importer preserves SD-card content distributed under a PALM folder and follows CARD entries in Tapwave SimpleInstaller manifests. PDBs can accompany the application. The first launch offers a firmware picker for raw images, the 1.1 updater PRC and ZIPs containing the updater. Firmware can also be changed in the game menu. Game databases and card files are stored with the game. Save and exit flushes the guest databases. Each launch starts the application from its entry point.

The native process uses the shared Palm Android framebuffer and stereo PCM transport. The Android host supplies the shared stylus, physical mapping, virtual controls and source FPS display. Ecliptic drives its own real-time clock. Its Windows MIDI synthesizer is unavailable on Android.

For a private ARM64 build, run `engines/zodiac/native/build.sh` with the Android NDK, CMake, Ninja, Git and patch. Enable both `-PpalmProbe=true` and `-PzodiacProbe=true` for the combined debug APK. The build script pins the engine and dependencies and links them into a standalone runner. The APK includes the relevant upstream notices. Keep firmware, games and generated binaries outside Git. [Device checks](../../docs/checks/2026-11-29-zodiac.md)
