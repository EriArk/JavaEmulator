#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
upstream=${1:?Pass a BBKEmu git checkout}
out=${2:?Pass an output directory}
revision=f478c3d829059ef6d3c27c812da4abf5826abe1b
here=$(cd "$(dirname "$0")" && pwd)
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
git -C "$upstream" archive "$revision" -- Cargo.toml crates | tar -xf - -C "$stage"
git -C "$stage" apply "$here/libretro-options.patch"
cp "$here/dependencies.lock" "$stage/Cargo.lock"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="${ANDROID_NDK_HOME:?Set the server NDK path}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-"$stage/target"}
cargo build --manifest-path "$stage/Cargo.toml" --release --locked --target aarch64-linux-android -p bbkemu-libretro
mkdir -p "$out"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libbbkemu.so" "$out/"
python3 "$here/../lavax/collect-notices.py" "$stage/Cargo.toml" "$out/crate-notices.txt" bbkemu-libretro
