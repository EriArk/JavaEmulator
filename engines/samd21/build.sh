#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../.." && pwd)
build="$root/build"
case "${1:-}" in
    host) cxx=${CXX:-c++}; build=${SAMD21_HOST_DIR:-$build} ;;
    android)
        bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cxx="$bin/aarch64-linux-android29-clang++"
        cc="$bin/aarch64-linux-android29-clang" ;;
    *) echo "Usage: bash engines/samd21/build.sh host|android [gamebuinometa|tinyarcade]" >&2; exit 2 ;;
esac
case "${2:-}" in
    '') cores=(gamebuinometa tinyarcade) ;;
    gamebuinometa|tinyarcade) cores=("$2") ;;
    *) exit 2 ;;
esac
mkdir -p "$build"
work=$(mktemp -d "$build/samd21-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
flags=(-O2 -fPIC -Wall -Wextra -Werror -ffunction-sections -fdata-sections)
if [[ "$1" == android ]]; then flags+=(-fvisibility=hidden); fi
"$cxx" -std=c++17 "${flags[@]}" -c "$port/card.cpp" -o "$work/card.o"
for core in "${cores[@]}"; do
    stage="$build/$core-portable"
    mkdir -p "$stage"
    name="libabyss${core}_portable.so"
    board=()
    if [[ "$core" == tinyarcade ]]; then board+=(-DABYSS_TINY_ARCADE); fi
    "$cxx" -std=c++17 "${flags[@]}" "${board[@]}" -c "$port/machine.cpp" -o "$work/machine.o"
    link=(-shared -Wl,--gc-sections,-z,defs,-soname,"$name" "$work/card.o" "$work/machine.o")
    if [[ "$1" == host ]]; then
        "$cxx" "${link[@]}" -o "$work/$name"
        mv "$work/$name" "$stage/"
        cp "$port/$core.txt" "$stage/$core-portable.txt"
    else
        "$cc" -std=gnu11 -O2 -fPIC -fvisibility=hidden "${board[@]}" \
            -c "$port/../gamebuinometa/native/frontend.c" -o "$work/frontend.o"
        python3 -B "$root/tools/portable-distribution/ndk.py" \
            "$cxx" "${link[@]}" -Wl,-z,max-page-size=16384,--exclude-libs,ALL -static-libstdc++ \
                "$work/frontend.o" -laaudio -llog -o "$work/$name"
        mkdir -p "$stage/jniLibs/arm64-v8a" "$stage/assets/licenses"
        cp "$port/$core.txt" "$stage/assets/licenses/$core-portable.txt"
        mv "$work/$name" "$stage/jniLibs/arm64-v8a/"
    fi
done
