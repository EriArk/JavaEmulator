# PicoSystem compatibility probe

This offline command runs an original RP2040 flash UF2 with a separately supplied DERP PicoSystem board. It records the board framebuffer and mono PCM at scripted guest times. It has no Android activity, speaker output or persistent flash storage. Use a separate output directory for each run.

## Portable core

The [portable candidate](../../engines/picosystem/README.md) runs the same sequences with a separate writable flash directory for each game. It captures 240 × 240 XRGB8888 frames, counts transitions in the 48 kHz sample stream and reopens the image before exit. It has no Android surface or speaker. From the repository root, with your own fixtures and the [source-built guest](../../engines/rp2040-boot/README.md), run the following.

```sh
bash engines/picosystem/portable/build.sh host
probe=build/picosystem-portable/probe
rom=build/rp2040-boot/assets/rp2040/guest.rom
out=$(mktemp -d build/pico-check-XXXXXXXX)
mkdir "$out/invader" "$out/match3" "$out/pikart" "$out/formula1"
{ cat tools/picosystem-probe/invader.seq; printf '95000 frame\n170000 frame\n'; } > "$out/long.seq"
"$probe" "$rom" /path/to/invader.uf2 "$out/long.seq" "$out/invader"
printf '1700 frame\n' > "$out/title.seq"
"$probe" "$rom" /path/to/invader.uf2 "$out/title.seq" "$out/invader"
"$probe" "$rom" /path/to/match3.uf2 tools/picosystem-probe/match3.seq "$out/match3"
"$probe" "$rom" /path/to/pikart.uf2 tools/picosystem-probe/pikart-2ee290cb.seq "$out/pikart"
"$probe" "$rom" /path/to/PicoSystem_Formula1.uf2 tools/picosystem-probe/invader.seq "$out/formula1"
c++ -std=c++17 -O2 tools/picosystem-probe/test-flash.cpp -o "$out/test-flash"
"$out/test-flash" "$out/pages"
```

The [December check](../../docs/checks/2026-12-26-board-runtimes.md) used an updated PiKart image with an additional start prompt. Use the sequence matching the game hash. The final two commands exercise the shared save-file implementation with a synthetic UF2. They need only a C++17 compiler and an unused output path.

## DERP build on Linux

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
