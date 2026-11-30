#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
upstream=${1:?Pass the LavaXEmu checkout}
hex=${2:?Pass unifont-16.0.04.hex.gz}
bdf=${3:?Pass the 2026.11.10 Fusion Pixel 12px monospaced BDF ZIP}
out=${4:?Pass an output directory}
revision=14d4295101c68be1db6abd7188d4c9aa02b15885
assets=$(cd "$(dirname "$0")" && pwd)
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
git -C "$upstream" archive "$revision" -- Cargo.toml Cargo.lock crates ':!crates/lavaxemu-core/assets/LVM.bin' | tar -x -C "$stage"
git -C "$stage" apply "$assets/android-storage.patch"
printf '%s  %s\n' f9c8c7802453f47be02677176aeac2342ee96d354fad7a26cedcce48e68e1d9f "$hex" bbf8efa39f165dee5e52ed1c2ccc21f7d7d32dd6e536190cba55065220b2c0a5 "$bdf" | sha256sum -c -
python3 "$assets/build-font.py" "$hex" "$bdf" "$stage/crates/lavaxemu-core/assets/LVM.bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="${ANDROID_NDK_HOME:?Set the server Android NDK path}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-"$stage/target"}
cargo build --manifest-path "$stage/Cargo.toml" --release --locked -p lavaxemu-libretro --target aarch64-linux-android
mkdir -p "$out"
install -m 755 "$CARGO_TARGET_DIR/aarch64-linux-android/release/liblavaxemu.so" "$out/liblavaxemu.so"
python3 "$assets/collect-notices.py" "$stage/Cargo.toml" "$out/crate-notices.txt"
