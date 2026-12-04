#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
engine=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$engine/../.." && pwd)
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK directory}"
work=${BREW_BUILD_DIR:-$root/build/brew-work}
mkdir -p "$work"
work=$(cd "$work" && pwd)
core="$work/brew2droid"
revision=802895bc841fb133a6aaa7f5ab688f837053f361
if [[ ! -e "$core/.git" ]]; then
    git init --quiet "$core"
    git -C "$core" fetch --depth=1 https://github.com/samsixx6/Brew2Droid.git "$revision"
    git -C "$core" checkout --quiet --detach FETCH_HEAD
fi
[[ $(git -C "$core" rev-parse HEAD) == "$revision" ]]
for patch in "$engine/patches/compatible-bitmaps.patch" "$engine/patches/handset-bitmap-start.patch" "$engine/patches/rush-marine-manifest.patch" "$engine/patches/handset-manner-mode.patch" "$engine/patches/installed-handset-extensions.patch"; do
    if ! git -C "$core" apply --reverse --check "$patch" 2>/dev/null; then
        git -C "$core" apply "$patch"
    fi
done
toolchain="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
export CC_aarch64_linux_android="$toolchain/bin/aarch64-linux-android29-clang"
export CXX_aarch64_linux_android="$toolchain/bin/aarch64-linux-android29-clang++"
export AR_aarch64_linux_android="$toolchain/bin/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC_aarch64_linux_android"
export CMAKE_TOOLCHAIN_FILE="$core/frontends/android/ndk-toolchain.cmake"
export ZEEBX_ANDROID_ABI=arm64-v8a ZEEBX_ANDROID_PLATFORM=android-29
export CARGO_TARGET_DIR="${CARGO_TARGET_DIR:-$work/target}"
mkdir -p "$work/host/src"
cp "$engine/native/"{Cargo.toml,Cargo.lock} "$work/host/"
cp "$engine/native/src/lib.rs" "$work/host/src/"
cargo +1.99.1 build --lib --locked --manifest-path "$work/host/Cargo.toml" --release --target aarch64-linux-android

archive="$work/libarchive-3.8.11"
if [[ ! -d "$archive" ]]; then
    curl -fLsS https://www.libarchive.org/downloads/libarchive-3.8.11.tar.xz -o "$work/libarchive.tar.xz"
    echo "a3dc0872b1b39da34dc18ef1b944f0f11ffd37425d70ae04be679279f1cf43d2  $work/libarchive.tar.xz" | sha256sum -c -
    tar -xf "$work/libarchive.tar.xz" -C "$work"
fi
cmake -G Ninja -S "$archive" -B "$work/archive" \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release \
    -DENABLE_TEST=OFF -DENABLE_OPENSSL=OFF -DENABLE_LIBXML2=OFF -DENABLE_EXPAT=OFF \
    -DENABLE_ICONV=OFF -DENABLE_WERROR=OFF -DCMAKE_POSITION_INDEPENDENT_CODE=ON
cmake --build "$work/archive" --target archive_static
unarr="$work/unarr"
unarr_revision=704ea083dd384b52ee375d5a786155d9b2642986
if [[ ! -e "$unarr/.git" ]]; then
    git init --quiet "$unarr"
    git -C "$unarr" fetch --depth=1 https://github.com/selmf/unarr.git "$unarr_revision"
    git -C "$unarr" checkout --quiet --detach FETCH_HEAD
fi
[[ $(git -C "$unarr" rev-parse HEAD) == "$unarr_revision" ]]
cmake -G Ninja -S "$unarr" -B "$work/unarr-build" \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release \
    -DBUILD_SHARED_LIBS=OFF -DENABLE_7Z=OFF -DUSE_SYSTEM_BZ2=OFF -DUSE_SYSTEM_LZMA=OFF \
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON
cmake --build "$work/unarr-build" --target unarr
out="$root/build/brew/jniLibs/arm64-v8a"
notices="$root/build/brew/assets/licenses/brew"
mkdir -p "$out" "$notices"
"$CC_aarch64_linux_android" -shared -fPIC -O2 -Wl,--no-undefined,-z,max-page-size=16384 \
    -I"$archive/libarchive" -I"$work/unarr-build" "$engine/native/rar.c" "$work/archive/libarchive/libarchive.a" \
    "$work/unarr-build/libunarr.a" -lz -o "$out/libabyssbrewrar.so"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libabyssbrew.so" "$out/"
cp "$toolchain/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$out/"
cp "$core/"{LICENSE,LICENSE-GPL3,THIRD-PARTY-NOTICES.txt} "$core/assets/licenses/"* "$notices/"
cp "$archive/COPYING" "$notices/libarchive-COPYING"
cp "$unarr/COPYING" "$notices/unarr-COPYING"
cp "$unarr/AUTHORS" "$notices/unarr-AUTHORS"
