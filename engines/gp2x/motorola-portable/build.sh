#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline build. The caller supplies the same five pinned source files as GamePark.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
sky="$root/engines/arm/sky"
stage=${MOTO_STAGE:-"$root/build/moto-portable"}
name=libabyssmoto_portable.so
export ABYSSME_GP2X_SOURCES=${ABYSSME_GP2X_SOURCES:-"$root/build/gp2x-portable/sources"}
case "${1:-}" in
    host|host-jni)
        cc=${CC:-cc}
        cxx=${CXX:-c++}
        out="$stage/host"
        ;;
    android)
        bin="${ANDROID_NDK_HOME:?Supply the Android NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        cxx="$bin/aarch64-linux-android29-clang++"
        out="$stage/jniLibs/arm64-v8a"
        ;;
    *) echo 'Usage: bash engines/gp2x/motorola-portable/build.sh host|host-jni|android' >&2; exit 2 ;;
esac
mkdir -p "$out"
work=$(mktemp -d "$stage/compile-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
src="$work/src"
python3 -B "$here/prepare.py" "$src" "$work/moto-portable.txt"
flags=(-O1 -DNDEBUG -fPIC -fvisibility=hidden -fdata-sections -ffunction-sections
       -I"$here" -I"$src" -I"$sky" -isystem "$src/sky/src" -isystem "$src/stb" -include "$here/exports.h")
libs=(-Wl,--gc-sections,-z,defs,-soname,"$name",-z,max-page-size=16384 -lz -lm)
"$cc" "${flags[@]}" -std=gnu11 -fwrapv -fno-strict-aliasing -c "$here/armv6.c" -o "$work/arm.o"
"$cc" "${flags[@]}" -std=gnu11 -c "$src/codecs.c" -o "$work/codecs.o"
for file in "$src"/*.cpp "$here"/*.cpp; do
    "$cxx" "${flags[@]}" -std=c++17 -c "$file" -o "$work/$(basename "$file" .cpp).o"
done
if [[ $1 != host ]]; then
    if [[ $1 == host-jni ]]; then
        flags+=(-I"${JAVA_HOME:?Supply a host JDK}/include" -I"$JAVA_HOME/include/linux"
                -I"$root/tools/moto-linux-probe/include" -I"$root/tools/gp2x-probe/include")
        libs+=(-pthread)
    else
        libs+=(-static-libstdc++ -laaudio -llog)
    fi
    "$cc" "${flags[@]}" -std=gnu11 -c "$here/frontend.c" -o "$work/frontend.o"
fi
linker=("$cxx")
if [[ $1 == android ]]; then linker=(python3 -B "$root/tools/portable-distribution/ndk.py" "$cxx"); fi
"${linker[@]}" -shared "$work"/*.o "${libs[@]}" -o "$work/$name"
mkdir -p "$stage/assets/licenses"
mv "$work/moto-portable.txt" "$stage/assets/licenses/"
mv "$work/$name" "$out/$name"
