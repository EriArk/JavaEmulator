#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
dest="$root/build/picosystem-portable"
mkdir -p "$dest"
work=$(mktemp -d "$dest/work-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
case "${1:-}" in
    host)
        cc=${CC:-cc}
        cxx=${CXX:-c++}
        ;;
    android)
        bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        cxx="$cc++"
        ;;
    *) echo "Usage: bash engines/picosystem/portable/build.sh host|android" >&2; exit 2 ;;
esac
python3 "$root/engines/boards/runtime.py" sources pico "$work/src"
cd "$work/src"
git apply "$port/pico.patch"
flags=(-O3 -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden)
includes=(-Iinclude -Iinclude/rp2350_rv -Iinclude/rp2350_arm)
# Only the RP2040 interpreter and peripherals. The CPU and memory bus
# refer to a few common routines in the two RP2350 translation units.
units=(cpu instructions thumb32 membus gpio timer uart spi i2c pwm adc dma
       pio nvic clocks usb rtc devtools rp2350_arm/m33_cpu rp2350_rv/rp2350_periph)
for unit in "${units[@]}"; do
    "$cc" "${flags[@]}" "${includes[@]}" -c "src/$unit.c" -o "$work/${unit##*/}.o"
done
for unit in board offline; do
    "$cc" "${flags[@]}" "${includes[@]}" -c "$port/$unit.c" -o "$work/$unit.o"
done
"$cxx" "${flags[@]}" -std=c++17 -c "$port/machine.cpp" -o "$work/machine.o"
link=(-Wl,--gc-sections,-z,defs)
if [[ $1 == host ]]; then
    "$cxx" "${flags[@]}" -std=c++17 "${link[@]}" "$root/tools/picosystem-probe/portable.cpp" \
        "$work"/*.o -lm -o "$work/probe"
    mv "$work/probe" "$dest/probe"
else
    name=libabysspicosystem_portable.so
    "$cc" "${flags[@]}" -c "$port/../native/frontend.c" -o "$work/frontend.o"
    python3 -B "$root/tools/portable-distribution/ndk.py" \
        "$cxx" -shared -static-libstdc++ "${link[@]}" -Wl,-z,max-page-size=16384,-soname,"$name" \
            "$work"/*.o -laaudio -llog -lm -o "$work/$name"
    mkdir -p "$dest/jniLibs/arm64-v8a" "$dest/assets/licenses"
    cp LICENSE "$dest/assets/licenses/picosystem-pico-emulator.txt"
    cp "$port/NOTICE.txt" "$dest/assets/licenses/picosystem.txt"
    mv "$work/$name" "$dest/jniLibs/arm64-v8a/$name"
fi
