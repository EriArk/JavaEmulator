#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
engine=$(cd "$(dirname "$0")" && pwd)
source_tree=$(realpath "${1:?Pass the pinned CoolbarEmu Git checkout}")
out=$(realpath -m "${2:-$engine/../../build/coolbar/jniLibs/arm64-v8a}")
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
git -C "$source_tree" archive 88e90440daab0bdc7bc141728b51841e0c730528 Cargo.toml crates | tar -x -C "$stage"
cp "$engine/Cargo.lock" "$stage/"
cc="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$cc"
target=$(realpath -m "${CARGO_TARGET_DIR:-$stage/target}")
cargo build --manifest-path "$stage/Cargo.toml" --target-dir "$target" --locked --release --target aarch64-linux-android -p coolbaremu-libretro
mkdir -p "$out"
cp "$target/aarch64-linux-android/release/libcoolbaremu.so" "$out/"
"$cc" -O2 -std=c11 -fPIC -shared "$engine/native/frontend.c" -L"$out" -lcoolbaremu -laaudio -llog \
    -Wl,-z,defs,-z,max-page-size=16384 -o "$out/libabysscoolbar.so"
