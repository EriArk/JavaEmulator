#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Separate server-side input to the optional ARM64 debug probe.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
dest="$root/build/exen-portable"
tools="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
lib="$dest/jniLibs/arm64-v8a"
mkdir -p "$lib" "$dest/assets/licenses"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
"$tools/aarch64-linux-android29-clang++" -std=c++20 -O2 -fPIC -shared -fvisibility=hidden \
    -I"$here" "$here"/*.cpp "$here/jni/bridge.cpp" -static-libstdc++ -lz -laaudio -llog -lm \
    -Wl,-soname,libabyssexen_portable.so,-z,defs,-z,max-page-size=16384 -o "$tmp/libabyssexen_portable.so"
"$tools/llvm-strip" --strip-unneeded "$tmp/libabyssexen_portable.so"
install -m 644 "$here/notice.txt" "$dest/assets/licenses/exen-portable.txt"
install -m 755 "$tmp/libabyssexen_portable.so" "$lib/"
