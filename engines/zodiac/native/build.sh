#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
root=$(cd "$(dirname "$0")/../../.." && pwd)
work=${ZODIAC_WORK:-"$root/build/zodiac/native"}
mkdir -p "$work"
work=$(cd "$work" && pwd)
out="$root/build/zodiac/jni/arm64-v8a"
mkdir -p "$out"
ndk=${ANDROID_NDK_HOME:-"${ANDROID_HOME:?}/ndk/28.2.13676358"}
tc="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
repo() {
    local name=$1 url=$2 rev=$3
    if [[ ! -d "$work/$name/.git" ]]; then
        git init -q "$work/$name"
        git -C "$work/$name" fetch -q --depth 1 "$url" "$rev"
        git -C "$work/$name" checkout -q --detach FETCH_HEAD
    fi
    [[ $(git -C "$work/$name" rev-parse HEAD) == "$rev" ]]
}
repo unicorn https://github.com/unicorn-engine/unicorn.git 8028ec436f2d9376525352dd38ed9ed6b9f6be10
repo SDL2 https://github.com/libsdl-org/SDL.git 5d249570393f7a37e037abf22cd6012a4cc56a71
repo SDL_image https://github.com/libsdl-org/SDL_image.git c1bf2245b0ba63a25afe2f8574d305feca25af77
repo ecliptic https://github.com/vs-sr-dev/ecliptic.git 5edb1a165ff5dc4e7fc1774f13c5fd8478691d28
buildlib() {
    local name=$1
    shift
    cmake -G Ninja -S "$work/$name" -B "$work/arm-$name" -DANDROID_ABI=arm64-v8a \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_PLATFORM=android-29 \
        -DCMAKE_BUILD_TYPE=Release -DCMAKE_INSTALL_PREFIX="$work/deps" "$@"
    cmake --build "$work/arm-$name" --parallel "${JOBS:-6}"
    cmake --install "$work/arm-$name"
}
buildlib unicorn '-DUNICORN_ARCH=arm;m68k' -DUNICORN_BUILD_TESTS=OFF -DBUILD_SHARED_LIBS=OFF
buildlib SDL2 -DSDL_STATIC=ON -DSDL_SHARED=OFF -DSDL_TEST=OFF
buildlib SDL_image -DSDL2_DIR="$work/deps/lib/cmake/SDL2" -DBUILD_SHARED_LIBS=OFF -DSDL2IMAGE_BACKEND_STB=ON \
    -DSDL2IMAGE_SAMPLES=OFF -DSDL2IMAGE_AVIF=OFF -DSDL2IMAGE_JXL=OFF -DSDL2IMAGE_TIF=OFF -DSDL2IMAGE_WEBP=OFF
mkdir -p "$work/port"
git -C "$work/ecliptic" archive HEAD src | tar -x -C "$work/port"
(cd "$work/port" && patch -p1 < "$root/engines/zodiac/native/android.patch")
"$tc/bin/aarch64-linux-android29-clang++" -std=c++17 -O2 -I"$work/deps/include" -I"$work/deps/include/SDL2" \
    -I"$root/engines/zodiac/native" -I"$work/port/src" -DSDL_MAIN_HANDLED -include strings.h \
    -D_stricmp=strcasecmp -D_strnicmp=strncasecmp -D_fseeki64=fseeko -D_ftelli64=ftello \
    "$work"/port/src/*.cpp "$root/engines/zodiac/native/android_host.cpp" -L"$work/deps/lib" \
    -static-libstdc++ -Wl,--start-group "$work/deps/lib/libunicorn.a" "$work/deps/lib/libSDL2_image.a" "$work/deps/lib/libSDL2.a" -Wl,--end-group \
    -lOpenSLES -lGLESv1_CM -lGLESv2 -landroid -llog -ldl -lz -o "$out/libzodiac_runner.so"
"$tc/bin/llvm-strip" "$out/libzodiac_runner.so"
