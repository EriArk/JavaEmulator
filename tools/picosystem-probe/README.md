# PicoSystem compatibility probe

This offline command runs an original RP2040 flash UF2 with a separately supplied DERP PicoSystem board. It records the board framebuffer and mono PCM at scripted guest times. It has no Android activity, speaker output or persistent flash storage. Use a separate output directory for each run.

## Build on Linux

Supply a checkout of [DERP](https://github.com/Daft-Freak/DERP/tree/9411555f3b4db5ebcffb33e2e0d8ca1287bc8ad8) with its pinned pico-sdk submodule, an SDL2 header directory and the [Raspberry Pi B2 boot ROM](https://github.com/raspberrypi/pico-bootrom-rp2040/releases/tag/b2). The test uses SDL event and pixel-format definitions from the headers. The SDL library and a window server are optional.

```sh
cmake -S tools/picosystem-probe -B build/picosystem-probe \
  -DDERP=/absolute/path/to/DERP -DSDL_HEADERS=/usr/include/SDL2 \
  -DCMAKE_BUILD_TYPE=Release
cmake --build build/picosystem-probe
llvm-objcopy -O binary /path/to/b2.elf /path/to/bootrom.bin
```

For the standalone Retroid check, cross-compile the same target for static AArch64 Linux/musl. With Zig 0.15.2 use compiler wrappers for `zig cc -target aarch64-linux-musl` and `zig c++ -target aarch64-linux-musl`, CMake system Linux, processor aarch64, executable linker flag `-static` and `-DCMAKE_LINK_DEPENDS_USE_LINKER=FALSE`. The test does not start a USB or debug server.

## Run

From an empty directory, run the executable with paths to the boot ROM, game and the matching sequence in this directory. The same invocation works from an ADB shell using the ARM64 executable.

```sh
/path/to/picosystem-probe /path/to/bootrom.bin /path/to/invader.uf2 /path/to/invader.seq
```

The sequence uses milliseconds of emulated time followed by `frame`, `down BUTTON` or `up BUTTON`. Guest buttons are `left`, `right`, `up`, `down`, `A`, `B`, `X` and `Y`. A frame produces a packed 16-bit image and prints its width, height and SDL pixel format. The board writes signed little-endian 48 kHz PCM to `audio.s16`. Report AC activity separately from a constant DC level. [Game editions, results and captures](../../docs/checks/2026-11-30-picosystem.md).
