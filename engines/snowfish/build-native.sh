#!/usr/bin/env bash
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK}"
src=$(realpath "${1:?Pass a clean SnowFishEmu checkout}")
out=$(realpath -m "${2:-build/snowfish/jniLibs/arm64-v8a}")
module=$(cd "$(dirname "$0")" && pwd)
test "$(git -C "$src" rev-parse HEAD)" = 5c6a3c8948d5687fd217300320e125909866059d
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
git -C "$src" archive HEAD | tar -x -C "$tmp"
cp "$module/Cargo.lock" "$tmp/Cargo.lock"
(cd "$tmp" && patch --silent -p1 < "$module/native/interworking.patch")
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CC_aarch64_linux_android="$bin/aarch64-linux-android29-clang"
export AR_aarch64_linux_android="$bin/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC_aarch64_linux_android"
export CARGO_TARGET_DIR="${CARGO_TARGET_DIR:-$tmp/target}"
(cd "$tmp" && cargo build --locked --release --target aarch64-linux-android -p snowfishemu-libretro)
mkdir -p "$out"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libsnowfishemu.so" "$out/"
"$CC_aarch64_linux_android" -std=c11 -O2 -fPIC -shared "$module/native/frontend.c" -L"$out" -lsnowfishemu -laaudio -llog -Wl,-z,defs,-z,max-page-size=16384 -o "$out/libabysssnowfish.so"
