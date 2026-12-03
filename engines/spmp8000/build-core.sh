#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the server Android NDK}"
upstream=${1:?Pass the SPMP8000Emu Git checkout}
out=${2:?Pass an output directory}
revision=cca775bd98e820a42d8d917cd062414d79a58b76
patch_dir=$(cd "$(dirname "$0")" && pwd)
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT

git -C "$upstream" archive "$revision" -- Cargo.lock Cargo.toml crates \
    ':!crates/spmp8000emu-core/assets/tonelib.bin' | tar -x -C "$stage"
git -C "$stage" apply "$patch_dir/optional-system-tones.patch"
git -C "$stage" apply "$patch_dir/arm-indirect-calls.patch"
git -C "$stage" apply "$patch_dir/guest-files.patch"
git -C "$stage" apply "$patch_dir/libgame-firmware.patch"
git -C "$stage" apply "$patch_dir/libgame-display-directory.patch"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-"$stage/target"}
cargo build --manifest-path "$stage/Cargo.toml" --locked --release \
    --target aarch64-linux-android -p spmp8000emu-libretro
mkdir -p "$out"
install -m 755 "$CARGO_TARGET_DIR/aarch64-linux-android/release/libspmp8000emu.so" \
    "$out/spmp8000emu_libretro_android.so"
