# Tapwave Zodiac on Android

The private ARM64 build runs Tapwave Native Applications using [Ecliptic](https://github.com/vs-sr-dev/ecliptic/tree/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28). The Zodiac shelf recognizes the ARMC or ARMZ main module in a Palm application. Other Palm applications continue through the Palm OS shelf. Ecliptic implements the system calls used by native games and reads system databases from the owner's ROM.

Import a PRC or its original ZIP. The importer preserves SD-card content distributed under a PALM folder and follows CARD entries in Tapwave SimpleInstaller manifests. PDBs can accompany the application. The first launch offers a firmware picker for raw images, the 1.1 updater PRC and ZIPs containing the updater. Firmware can also be changed in the game menu. Game databases and card files are stored with the game. Save and exit flushes the guest databases. Each launch starts the application from its entry point.

The native process uses the shared Palm Android framebuffer and stereo PCM transport. The Android host supplies the shared stylus, physical mapping, virtual controls and source FPS display. Ecliptic drives its own real-time clock. Its Windows MIDI synthesizer is unavailable on Android.

For a private ARM64 build, run `engines/zodiac/native/build.sh` with the Android NDK, CMake, Ninja, Git and patch. Enable both `-PpalmProbe=true` and `-PzodiacProbe=true` for the combined debug APK. The build script pins the engine and dependencies and links them into a standalone runner. The APK includes the relevant upstream notices. Keep firmware, games and generated binaries outside Git. [Device checks](../../docs/checks/2026-11-29-zodiac.md)
