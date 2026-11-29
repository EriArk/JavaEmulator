#!/bin/sh
# Build from the pinned Psion Web Emulator checkout with both Psion compatibility patches applied.
set -eu
core=$1/core
out=$2
: "${CXX:?set CXX to the Android NDK clang++ for the target ABI}"
mkdir -p "$out/obj"
objs=""
for unit in arm710 wasm_emit arm_jit arm_jit_runtime rtc_seed emubase etna eiger eiger_classifier vcfcard clps7111 clps7111_serial_bridge clps7110 clps7600 windermere windermere_cpu series5 audio_codec sa1100 sa1100_cpu virtnet netpad_mmc inflate bridge; do
    src="$core/$unit.cpp"
    if [ "$unit" = bridge ]; then src="$(dirname "$0")/bridge.cpp"; fi
    "$CXX" -std=c++17 -O2 -include cstdlib -Wno-multichar -fPIC -ffunction-sections -fdata-sections -I"$core" -c "$src" -o "$out/obj/$unit.o"
    objs="$objs $unit.o"
done
(cd "$out/obj" && "$CXX" -shared -static-libstdc++ -Wl,--gc-sections,-z,max-page-size=16384 $objs -llog -o ../libpsionepoc.so)
