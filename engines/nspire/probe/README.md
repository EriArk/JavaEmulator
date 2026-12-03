# TI-Nspire CX hardware probe

The probe uses [Firebird f75e590](https://github.com/nspire-emus/firebird/tree/f75e590fd43365654ea2bbe6683f15b54e57abfb) and its pinned gif-h submodule. It builds the headless interpreter for Linux or Android ARM64. The core accepts a Boot1 ROM and a writable flash image. The flash builder here targets the first-generation non-CAS CX, hardware A. Keep the ROM, update, flash image and games in a private working directory.

## Prepare the flash image on Linux

Use an upstream checkout with submodules initialized. Run these commands from the AbyssME root. Set `firebird` to the checkout and `work` to an existing output directory. `update` points to the original first-generation CX `.tco` package.

```sh
probe=engines/nspire/probe
python3 "$probe/extract-boot2.py" "$update" "$work/boot2.img"
clang++ -std=c++11 -O2 -DNO_TRANSLATION -ffunction-sections -fdata-sections \
    -Wl,--gc-sections -I"$firebird" "$probe/make-cx-flash.cpp" \
    "$firebird/core/flash.cpp" "$firebird/core/fieldparser.cpp" -o "$work/make-cx-flash"
"$work/make-cx-flash" "$work/boot2.img" "$update" "$work/flash.img"
```

The 4.5.5.79 update contains a compound boot image. The extractor selects the signed BOOT2 component and retains its attached certificate and signature fields. The builder reads both partitions back from the generated NAND buffer and compares their data bytes against the inputs. Existing output paths are protected from replacement.

## Run the interpreter

Build upstream’s `headless` target in a separate source checkout per ABI. For the server Android build, set `tool` to the NDK LLVM bin directory.

```sh
env CFLAGS=-D_DEFAULT_SOURCE make -C "$firebird/headless" -j2 CC=clang CXX=clang++ TRANSLATION_ENABLED=FALSE
# In the Android checkout on the build server
make -C "$android_firebird/headless" -j2 CC="$tool/aarch64-linux-android29-clang" \
    CXX="$tool/aarch64-linux-android29-clang++" TRANSLATION_ENABLED=FALSE \
    LFLAGS="-static-libstdc++ -Wl,-z,max-page-size=16384"
```

Run `firebird-headless --boot1 /path/to/boot1.img --flash /path/to/flash.img` with a matching device ROM. For an independent CPU and serial check, assemble the included diagnostic:

```sh
clang --target=arm-none-eabi -c "$probe/uart-check.S" -o "$work/uart.o"
llvm-objcopy -O binary --only-section=.text "$work/uart.o" "$work/uart-check.bin"
```

Pass the diagnostic as the Boot1 input for this check. It prints `AbyssME TI-Nspire CX UART OK` and idles. The genuine calculator OS and game checks require the real Boot1. [Device and fixture results](../../../docs/checks/2026-12-04-nspire.md)
