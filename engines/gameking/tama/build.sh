#!/usr/bin/env bash
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}"
here=$(cd "$(dirname "$0")" && pwd)
libs="${1:-build/gameking/jniLibs/arm64-v8a}"
mkdir -p "$libs"
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" \
    -O2 -std=gnu11 -fPIC -shared -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$here/pet.c" "$here/vendor/hw.c" -o "$libs/libabysstama.so"
