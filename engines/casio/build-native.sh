#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
src="$(realpath "${1:?emuCasioCalc checkout}")"
test "$(git -c safe.directory="$src" -C "$src" rev-parse HEAD)" = 63e325708e9eea53eb4769b9c057082614ebd919
out="${2:-build/casio/jniLibs/arm64-v8a}"
mkdir -p "$out"
s="$src/src"
"${ANDROID_NDK_HOME:?}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" \
    -std=gnu11 -O2 -fPIC -shared -Wl,-z,defs,-z,max-page-size=16384 \
    -I"$s/engine" -I"$s/engine/os" -I"$s/utils" -I"$s/views" \
    "$s"/engine/*.c "$s"/engine/os/*.c "$s/utils/keys.c" "$s/utils/g3a.c" \
    engines/casio/native/frontend.c -lm -laaudio -o "$out/libabysscasio.so"
