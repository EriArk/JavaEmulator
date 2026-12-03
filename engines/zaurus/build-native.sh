#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set the NDK path}" "${FROND_SOURCE:?Frond v0.21.0 checkout}" "${FROND_APK:?Official Frond v0.21.0 APK}"
src=$(realpath "$FROND_SOURCE/core/src")
root=$(cd "$(dirname "$0")/../.." && pwd)
out="$root/build/zaurus/jniLibs/arm64-v8a"
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
echo "c6d88e9e12981a3eab9e2543e7e769873806d3e8e7b40e2d07efcea84fc2c986  $FROND_APK" | sha256sum -c -
for lib in main SDL2 SDL2_image c++_shared; do
    unzip -p "$FROND_APK" "lib/arm64-v8a/lib$lib.so" > "$tmp/lib$lib.so"
done
tool="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang++"
includes=(-I"$src/uarm/uarm" -I"$src/uarm/native" -I"$src/uarm" -I"$src/common")
for dir in "$src/common/"*/ "$src/uarm/uarm/"*/; do includes+=("-iquote$dir"); done
"$tool" -std=c++20 -O2 "${includes[@]}" "$root/engines/zaurus/runner.cpp" -L"$tmp" -Wl,-rpath-link,"$tmp" -lmain -lc++_shared -o "$tmp/libzaurus_run.so"
for lib in main SDL2 SDL2_image c++_shared; do
    mv "$tmp/lib$lib.so" "$tmp/libzaurus_$lib.so"
    patchelf --set-soname "libzaurus_$lib.so" "$tmp/libzaurus_$lib.so"
done
for file in "$tmp/"*.so; do
    for lib in main SDL2 SDL2_image c++_shared; do
        patchelf --replace-needed "lib$lib.so" "libzaurus_$lib.so" "$file"
    done
    patchelf --set-rpath '$ORIGIN' "$file"
    install -m 755 "$file" "$out/"
done
notices="$root/build/zaurus/assets/licenses/zaurus"
mkdir -p "$notices"
cp "$FROND_SOURCE/LICENSE" "$notices/"
cp -R "$FROND_SOURCE/licences" "$notices/"
