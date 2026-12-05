# In-Fusio ExEn V2

The optional ARM64 debug module runs ExEn gamelets on the [Handyplay VM](https://github.com/mohamedahmed166e/my-mre-emulator/tree/460b149302e9a52523bc314a37efabbee9f3d666/exen-core). Its Sagem myX-6 library tile uses the shared phone keypad, physical controller mapper, display settings, FPS overlay and play history.

## Install and play

1. Open the ExEn platform and choose **System files**. Import the original ExEn V2 simulator executable `gensimu.exe` (405,504 bytes, SHA-256 `4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189`). You can select the executable directly or import a ZIP containing it. The VM reads the framework and font from this file. An optional 2,048-byte `eeprom.dat` seeds each new game's settings.
2. Add an original `.exn` game or a game ZIP. Resource-directory validation, the internal game name and a content hash let the library recognize a renamed or repacked game. When the original icon decodes, it appears on the library card.
3. Open the game. Use **More → Handset screen size** for games targeting a different LCD. The default is 132 × 176. Changing handset size restarts the game. Display scaling and controller profiles use the common game menu.
4. **More → Save state** records the game, LCD, sound position and EEPROM. **Load state** restores the slot for the same game and LCD size. Library backup includes the installed package, system files, settings and per-game data.

## Maintainer build

Use Zig 0.15.2 and the Linux Android NDK (verified with 28.2.13676358). Check out Handyplay at `460b149302e9a52523bc314a37efabbee9f3d666`, set `ANDROID_NDK_HOME` and run `bash engines/exen/build-native.sh /path/to/Handyplay` in the build environment. The script prepares the patched VM, the ARM64 JNI library and its license under `build/exen`. Enable it with `-PexenProbe=true` in the combined debug build. The build takes no game or simulator image as input.

The VM modifications and Zig adapter are AGPL-3.0-only. The Android library and frontend are GPL-3.0-only. See [licensing](../../docs/LICENSING.md#in-fusio-exen) and [device checks](../../docs/checks/2026-11-30-exen.md). ExEn Reloaded was evaluated separately.

For the short-array, indexed-image and resource regressions, run the following with a patched Handyplay tree and Zig 0.15.2. Set `engine` to the absolute AbyssME `engines/exen` directory and `core` to the patched `exen-core` directory. Use an empty session directory with a locally supplied SDK simulator at `../../system/gensimu.exe`. The resource test generates its own EXN.

```sh
zig test -O ReleaseSafe --dep core --dep natives -Mroot="$engine/tests/compatibility.zig" \
  -Mcore="$core/core/exen.zig" --dep core -Mnatives="$core/natives/mod.zig"
```
