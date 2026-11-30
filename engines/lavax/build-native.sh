#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
core=${1:?Pass the core produced by build-core.sh}
out=${2:-build/lavax/jniLibs}/arm64-v8a
mkdir -p "$out"
cp "$core" "$out/liblavax.so"
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" \
    -std=c11 -O2 -shared -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$(dirname "$0")/native/frontend.c" -L"$out" -llavax -laaudio -llog -o "$out/libabysslavax.so"
licenses=$(dirname "$(dirname "$out")")/assets/licenses/lavax
mkdir -p "$licenses"
cp "$(dirname "$core")/crate-notices.txt" "$licenses/"
