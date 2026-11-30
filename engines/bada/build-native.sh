#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
src=${1:?bada source directory}
inc=${2:?directory containing miniaudio.h, archive headers and unarr.h}
out=${3:?output directory}
: "${ANDROID_NDK_HOME:?}"
tools="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
mkdir -p "$out"
cc="$tools/aarch64-linux-android28-clang"
"$cc" -shared -fPIC -O2 -I"$inc" "$src/audio.c" -lm -ldl -o "$out/audio.so"
"$cc" -shared -fPIC -O2 -I"$inc" -DJava_io_github_eriark_abyssme_brew_BrewLibrary_convertRar=Java_ru_playsoftware_j2meloader_catalog_BadaPackage_convertRar \
    "$src/../brew/native/rar.c" "$src/rar_index.c" "$inc/libarchive.a" "$inc/libunarr.a" -lz -o "$out/libabyssbadarar.so"
"$tools/clang" --target=armv7-none-eabi -c "$src/file_getc.S" -o "$out/getc.o"
"$tools/llvm-objcopy" -O binary -j .text "$out/getc.o" "$out/getc.bin"
