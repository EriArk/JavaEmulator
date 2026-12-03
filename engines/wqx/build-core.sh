#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
upstream=${1:?Pass a WQXEmu git checkout}
out=${2:?Pass an output directory}
revision=285211bb4fe1e9a23e16c49d06151012c7de7628
here=$(cd "$(dirname "$0")" && pwd)
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
git -C "$upstream" archive "$revision" -- Cargo.toml crates | tar -xf - -C "$stage"
git -C "$stage" apply "$here/flash-content.patch"
git -C "$stage" apply "$here/nc1020-banks.patch"
cp "$here/dependencies.lock" "$stage/Cargo.lock"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="${ANDROID_NDK_HOME:?Set the server NDK path}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-"$stage/target"}
cargo build --manifest-path "$stage/Cargo.toml" --release --locked --target aarch64-linux-android -p wqxemu-libretro
mkdir -p "$out"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libwqxemu.so" "$out/"
python3 "$here/../lavax/collect-notices.py" "$stage/Cargo.toml" "$out/crate-notices.txt" wqxemu-libretro
