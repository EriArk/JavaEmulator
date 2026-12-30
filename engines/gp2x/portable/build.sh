#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
sky="$root/engines/arm/sky"
stage="$root/build/gp2x-portable"
name=libabyssgp2x_portable.so
src="$stage/sources"
case "${1:-}" in
    host|host-jni) cc=${CC:-cc}; cxx=${CXX:-c++}; output="$stage/host" ;;
    android)
        bin="${ANDROID_NDK_HOME:?Supply the Android NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        cxx="$bin/aarch64-linux-android29-clang++"
        output="$stage/jniLibs/arm64-v8a"
        ;;
    *) echo 'Usage: bash engines/gp2x/portable/build.sh host|host-jni|android' >&2; exit 2 ;;
esac
mkdir -p "$output"
work=$(mktemp -d "$stage/compile-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
python3 -B "$port/prepare.py" "$src" "$stage/assets/licenses/gp2x-portable.txt"
flags=(-O2 -DNDEBUG -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden
       -I"$sky" -isystem "$src/sky/src" -isystem "$src/stb")
ld=(-Wl,--gc-sections,-z,defs,-soname,"$name",-z,max-page-size=16384 -lz -lm)
"$cc" "${flags[@]}" -fwrapv -fno-strict-aliasing -std=gnu11 -c "$sky/arm.c" -o "$work/arm.o"
"$cc" "${flags[@]}" -std=gnu11 -c "$port/codecs.c" -o "$work/codecs.o"
for file in "$port"/*.cpp; do
    "$cxx" "${flags[@]}" -std=c++17 -c "$file" -o "$work/$(basename "$file" .cpp).o"
done
if [[ $1 == android ]]; then
    "$cc" "${flags[@]}" -std=gnu11 -c "$port/frontend.c" -o "$work/frontend.o"
    ld+=(-static-libstdc++ -laaudio -llog)
elif [[ $1 == host-jni ]]; then
    "$cc" "${flags[@]}" -I"${JAVA_HOME:?Supply a JDK}/include" -I"$JAVA_HOME/include/linux" \
        -I"$root/tools/gp2x-probe/include" -std=gnu11 -c "$port/frontend.c" -o "$work/frontend.o"
    ld+=(-pthread)
fi
linker=("$cxx")
if [[ $1 == android ]]; then linker=(python3 -B "$root/tools/portable-distribution/ndk.py" "$cxx"); fi
"${linker[@]}" -shared "$work"/*.o "${ld[@]}" -o "$work/$name"
mv "$work/$name" "$output/$name"
