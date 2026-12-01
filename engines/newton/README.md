# Apple Newton private Android host

Shelf 48 imports Newton OS packages and ZIPs containing one or more packages. The installed card retains the package and its digest. The firmware picker accepts an 8 MiB raw ARM ROM or a collection ZIP. When the archive contains several models, the picker prefers MessagePad 2100, then 2000. Selecting a raw ROM chooses that exact image. Each game and ROM digest has its own internal flash and atomic Einstein session state. A fresh guest queues the package for installation. Complete the Newton welcome tour and open the game in Extras. The in-game menu also allows package installation and firmware selection.

The private adapter runs Einstein's CPU in the Newton activity process. Guest display updates feed the shared handheld framebuffer and source FPS overlay. Pen input uses the shared stylus and controller touch-zone path. Digitised Newton sound is delivered to a mono Android AudioTrack at 22,050 Hz. Einstein supplies its real-time clock. Fast-forward is unavailable with this backend.

For an ARM64 private combined build use the upstream Android preview from 2026-11-29, matching [Einstein sources](https://github.com/pguyot/Einstein/tree/ad5f2ff40b6ce4e3a7d631789a61bae3c8016d18) and [cDCL headers](https://github.com/ekoeppen/cDCL/tree/6fe3f238fb67c316a37d666ff9c8eafb188e181e). Set CXX to the NDK arm64 clang++ targeting API 29. Run the preparation script, then add `-PnewtonProbe=true` to the combined debug build. The combined app already supplies libc++_shared. The Newton adapter links to the pinned C++ ABI. ROMs, applications and guest flash remain user-supplied. Public distribution requires a separate review of the core, embedded ROM extension, dependencies, corresponding source and notices.

```sh
python3 engines/newton/prepare.py Einstein_android_arm64_sdl_v2026.11.29.apk /path/to/Einstein /path/to/cDCL
```

## Public ARM64 build

Build 329 compiles Einstein and SDL 3.2.16 from source. AbyssME provides the
Android file, thread, checksum and session-stream operations used by Einstein.
cDCL runs on the build host to assemble the Newton drivers. The embedded REx
includes the display, pen, sound, flash and keyboard drivers. NewtTest and
NTHelp are omitted. Players install their own 8 MiB Newton ROM and PKG games.

Prepare the Einstein, SDL, cDCL and NCT directories beside each other as
described in the release source supplement. Use a host C++ compiler, CMake
3.28 or newer, Ninja, arm-none-eabi GCC and binutils, and Android NDK r28c:

```sh
bash "$ABYSSME/engines/newton/native/build-public-drivers.sh"
bash "$ABYSSME/engines/newton/native/build-public-android.sh"
mkdir -p "$ABYSSME/build/newton-public"
cp -R out/jni "$ABYSSME/build/newton-public/"
```

Both scripts operate on scratch source trees. The Android library uses the
AbyssME support code under `native/android-support`. The build-time Newton
headers are pinned at NCT_Projects b7f0d2013452abdbbdff71757dd0f5231a18b129.
