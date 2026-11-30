#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
: "${ANDROID_NDK_HOME:?Set the Android NDK directory}"
apk=$(realpath "${1:?Pass the SkyEngine v1.2.2 arm64-v8a APK}")
header=$(realpath "${2:?Pass the upstream include/skyengine.h}")
out=$(realpath -m "${3:-build/mythroad}")
module=$(cd "$(dirname "$0")" && pwd)
echo "688311542dc362596220b80f6e8516d8644811932f7d26f4890146b8a694a957  $apk" | sha256sum -c -
dir="$out/jniLibs/arm64-v8a"
mkdir -p "$dir" "$out/assets/mythroad"
unzip -p "$apk" lib/arm64-v8a/libskyengine.so >"$dir/libskyengine.so"
tmp=$(mktemp)
trap 'rm -f "$tmp"' EXIT
unzip -p "$apk" assets/mythroad_system.zip >"$tmp"
for file in gb12.uc2 gb16.uc2; do unzip -p "$tmp" "system/$file" >"$out/assets/mythroad/$file"; done
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" \
    -std=c11 -O2 -fPIC -shared "$module/native/frontend.c" -I"$(dirname "$header")" -L"$dir" \
    -lskyengine -laaudio -llog -Wl,-z,defs,-z,max-page-size=16384 -o "$dir/libabyssmythroad.so"
