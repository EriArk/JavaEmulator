#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
src=$(realpath "${1:?Path to SkyEngine d91245b4 sources}")
out=$(realpath -m "${2:?Output directory}")
here=$(dirname "$(realpath "$0")")
ndk=${ANDROID_NDK_HOME:?Set Android NDK r28c}
clang=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$clang"
cd "$src"
fix="$here/handset-compat.patch"
if ! patch --batch -p1 -R --dry-run -f < "$fix" >/dev/null 2>&1; then
    patch --batch -p1 --dry-run -f < "$fix"
    patch --batch -p1 -f < "$fix"
fi
cargo build --locked --release --target aarch64-linux-android -p skyengine-ffi
libs=$out/jniLibs/arm64-v8a
mkdir -p "$libs"
cp target/aarch64-linux-android/release/libskyengine.so "$libs/"
"$clang" -std=c11 -O2 -fPIC -shared "$here/native/frontend.c" -Iinclude -L"$libs" \
    -lskyengine -laaudio -llog -Wl,-z,defs,-z,max-page-size=16384 -o "$libs/libabyssmythroad.so"
cargo tree --locked -p skyengine-ffi --target aarch64-linux-android -e normal,build --prefix none --format '{p}|{l}' > "$out/dependencies.txt"
