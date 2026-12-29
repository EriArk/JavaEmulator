# In-Fusio ExEn V2

The optional ARM64 debug module runs ExEn gamelets on the [Handyplay VM](https://github.com/mohamedahmed166e/my-mre-emulator/tree/460b149302e9a52523bc314a37efabbee9f3d666/exen-core). Its Sagem myX-6 library tile uses the shared phone keypad, physical controller mapper, display settings, FPS overlay and play history.

## Install and play

1. Open the ExEn platform and choose **System files**. Import the original ExEn V2 simulator executable `gensimu.exe` (405,504 bytes, SHA-256 `4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189`). You can select the executable directly or import a ZIP containing it. The VM reads the framework and font from this file. An optional 2,048-byte `eeprom.dat` seeds each new game's settings.
2. Add an original `.exn` game or a game ZIP. Resource-directory validation, the internal game name and a content hash let the library recognize a renamed or repacked game. When the original icon decodes, it appears on the library card.
3. Open the game. Use **More → Handset screen size** for games targeting a different LCD. The default is 132 × 176. Changing handset size restarts the game. Display scaling and controller profiles use the common game menu.
4. **More → Save state** records the game, LCD, sound position and EEPROM. **Load state** restores the slot for the same game and LCD size. Library backup includes the installed package, system files, settings and per-game data.

## Independent player for the existing shelf

The [C++20 player](portable/) is an opt-in development build. The default remains Handyplay. Both use the existing library, imported EXN, external simulator, keypad and LCD setting. The independent implementation reads the simulator as data. No simulator executable, class blocks, font, game or seed EEPROM is included.

For Linux, use GCC with C++20, zlib development files and Bash. The first command runs eight generated suites. The second adds the pinned, externally supplied [Crazy Cobra fixture](../../docs/checks/2026-12-29-exen-runtime.md), two generated games using the external framework, cold process checks and the Java bindings. Set `JAVA_HOME` to a host JDK 17 or newer for that run. The probe writes to a fresh temporary directory and deletes it on exit.

```sh
bash tools/exen-probe/check.sh
bash tools/exen-probe/check.sh /path/to/private/simulator
```

For a future ARM64 debug check on the build server, set `ANDROID_NDK_HOME` to an NDK with C++20 support and run `bash engines/exen/portable/build-android.sh`. Select `-PexenProbe=true -PexenCore=portable` in the debug build. This option expects only `jniLibs/arm64-v8a/libabyssexen_portable.so` and `assets/licenses/exen-portable.txt` under `build/exen-portable`. The [bridge](bridge/build.gradle) rejects the portable selection with `platformRelease` or `armv7`. Android compilation and playback remain unverified.

The independent player stores its own `portable/eeprom.bin` and `portable/slot.exnstate` inside each game's existing data directory. A new card starts from the optional plain system EEPROM or a blank image. A damaged private EEPROM stops startup to avoid losing progress. The VM records the clock, timer position, current melody and oscillator in each new snapshot. Old host EXP1 files load without audio position. Handyplay snapshots and per-game EEPROM remain in their original paths and require that player.

## Maintainer build

Use either a clean Handyplay checkout at `460b149302e9a52523bc314a37efabbee9f3d666` or the original `exen-vm.tar.gz` member of `AbyssME-0.9.0-beta.2-platform-sources.zip`. The latter works offline without Git. Keep the tarball intact. Its SHA-256 is `3b74ebe5b69a88b5ade480ddc7936fb4def9511032ea30d332a663b5de318e26`.

The [source helper](prepare_sources.py) checks the archive revision and the names and contents of all 107 files under `Handyplay/exen-core` and `Handyplay/LICENSE` before copying them into a fresh temporary directory. The checkout path rejects staged, modified and untracked files and reads both the core and license from the pinned commit. Both paths apply the Android, image and SMS patches and copy `SpriteList.zig`.

### Offline source check

Run from the AbyssME root with Bash, Python 3.8+ (standard library) and GNU patch. The first command extracts the single member into a scratch directory. Skip it if the tarball is already available.

```sh
unzip -p /path/to/AbyssME-0.9.0-beta.2-platform-sources.zip exen-vm.tar.gz > /path/to/scratch/exen-vm.tar.gz
vm=/path/to/scratch/exen-vm.tar.gz
bash engines/exen/build-native.sh --check-sources "$vm"
python3 -B engines/exen/tests/test_sources.py "$vm" /path/to/AbyssME-1.0.0-rc.11-app-source.zip
```

`--check-sources` runs the build's preparation steps, checks for the Zig session, C frontend, melody and shared handheld headers, reports the prepared tree digest and removes the temporary files. It takes no output directory and requires neither Zig nor the NDK. The [regression test](tests/test_sources.py) checks the 108-file result against the RC11 patches and sprite implementation (SHA-256 `b9b3bb472255e504b6f82dc854ebc4be087951120ddd072cad6ee43e95d4052b`). The optional RC11 ZIP checks the unchanged files byte for byte. The three files now selecting a player have separate pins for their original archive contents. These checks cover source preparation only.

### ARM64 build environment

Use Zig 0.15.2 and the Linux Android NDK (verified previously with 28.2.13676358). Set `ANDROID_NDK_HOME` and run `bash engines/exen/build-native.sh "$vm"` or `bash engines/exen/build-native.sh /path/to/Handyplay`. An optional second argument overrides the default `build/exen` output directory for the ARM64 JNI library and license. Enable it with `-PexenProbe=true` in the combined debug build. The build takes no game or simulator image as input.

The VM modifications and Zig adapter are AGPL-3.0-only. The Android library and frontend are GPL-3.0-only. See [licensing](../../docs/LICENSING.md#in-fusio-exen) and [device checks](../../docs/checks/2026-11-30-exen.md). ExEn Reloaded was evaluated separately.

For the short-array, indexed-image and resource regressions, run the following with a patched Handyplay tree and Zig 0.15.2. Set `engine` to the absolute AbyssME `engines/exen` directory and `core` to the patched `exen-core` directory. Use an empty session directory with a locally supplied SDK simulator at `../../system/gensimu.exe`. The resource test generates its own EXN.

```sh
zig test -O ReleaseSafe --dep core --dep natives -Mroot="$engine/tests/compatibility.zig" \
  -Mcore="$core/core/exen.zig" --dep core -Mnatives="$core/natives/mod.zig"
```
