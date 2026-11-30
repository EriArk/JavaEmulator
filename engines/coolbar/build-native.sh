#!/usr/bin/env bash
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK}"
core=${1:?Pass the upstream ARM64 libretro shared library}
out=${2:-build/coolbar/jniLibs}/arm64-v8a
printf '%s  %s\n' 00bffea23ff17c8aad21ccfeca664754009a7bc13b43622a9c2232f1d9261b3b "$core" | sha256sum -c -
mkdir -p "$out"
cp "$core" "$out/libcoolbaremu.so"
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" \
    -std=c11 -O2 -shared -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$(dirname "$0")/native/frontend.c" -L"$out" -lcoolbaremu -laaudio -llog -o "$out/libabysscoolbar.so"
