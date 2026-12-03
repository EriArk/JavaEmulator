# Letcool N350JP / SPMP8000

The optional Android shelf uses [SPMP8000Emu](https://github.com/AloysHF/SPMP8000Emu/tree/cca775bd98e820a42d8d917cd062414d79a58b76). The build accepts a Git checkout containing the pinned revision, uses its Cargo.lock and applies the local patches in a temporary source directory. The Android NDK and the Rust target `aarch64-linux-android` must be installed on the build server.

```sh
bash engines/spmp8000/build-core.sh /path/to/SPMP8000Emu /path/to/output
bash engines/spmp8000/build-native.sh /path/to/output/spmp8000emu_libretro_android.so
```

The CPU patch implements ARM-state register-indirect calls, including return through LR. The audio patch uses the core's software synthesizer by default. A libretro frontend can provide original instrument samples at `<system directory>/spmp8000/tonelib.bin`. The selected samples apply to the session across reset and state restore. The build excludes the firmware sample bank from its source staging directory. The upstream notice is in [LICENSE.spmp8000emu](LICENSE.spmp8000emu).

The libgame compatibility patch exposes the firmware entry points for eCos file descriptors, file status, errors and the clock. Directory handles and the current directory support cartridge browsers. The display device exposes RGB565 front and shadow buffers, and the renderer respects the guest viewport within a wider source buffer. The CPU implements ARMv5 register-pair loads and stores. The Android frontend follows guest framebuffer changes up to the core's 640 × 480 limit.

The test core loads a native NGame1.0 executable by file path. Keep companion files alongside it. The extension `.bin` alone cannot distinguish these games from a flash image or another system's cartridge. See the [Retroid results and remaining work](../../docs/checks/2026-11-30-spmp8000.md) for game-specific compatibility. Enable the module with `-Pspmp8000Probe=true` for a debug ARM64 build. The library imports a native BIN or a ZIP with one executable and its companion data, extracts available JPEG cover art, and keeps guest files inside the game directory. The shared game menu provides controller profiles, FPS and state save/load.


## Reproduce the guest audio check

Assemble the diagnostic, then pack it with the homebrew SDK's [mkbing](https://github.com/uli/libspmp8k/tree/5498e63cbe828f04dd3a7a2b8fb46da84e83d7cb/tools/bingtools). This guest uses the same function-table call for both runs.

```sh
clang --target=arm-none-eabi -mcpu=arm926ej-s -c native-midi.S -o tone.o
ld.lld -Ttext=0xa00000 -e _start -o tone.elf tone.o
llvm-objcopy -O binary tone.elf tone.raw
mkbing tone.raw tone.bin
```

Load `tone.bin` in the standalone core and measure the stereo PCM callback. Repeat with the optional bank in the frontend's system directory. Both runs should produce audio. The diagnostic leaves the screen blank.
