#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}"
core=${1:?Pass the patched Android ARM64 libbbkemu.so}
root=$(cd "$(dirname "$0")/../.." && pwd)
out=${2:-"$root/build/bbk/jniLibs"}/arm64-v8a
mkdir -p "$out"
cp "$core" "$out/libbbkemu.so"
cc="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
"$cc" -std=gnu11 -O2 -shared -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$root/engines/bbk/native/frontend.c" -L"$out" -lbbkemu -laaudio -llog -o "$out/libabyssbbk.so"
notices="$root/build/bbk/assets/licenses/bbk"
mkdir -p "$notices"
cp "$(dirname "$core")/crate-notices.txt" "$notices/"
