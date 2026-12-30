#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
sky="$root/engines/arm/sky"
dest="$root/build/mre-portable"
mkdir -p "$dest"
work=$(mktemp -d "$dest/work-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
case "${1:-}" in
    host) cc=${CC:-cc} ;;
    android)
        bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        ;;
    *) echo 'Usage: bash engines/mre/portable/build.sh host|android' >&2; exit 2 ;;
esac

src="$dest/sources"
if [[ -n ${ABYSSME_MRE_SOURCES:-} ]]; then
    export ABYSSME_SKYEMU_SOURCES="$ABYSSME_MRE_SOURCES/sky"
fi
python3 "$sky/prepare.py" "$src/sky"
python3 "$port/prepare.py" "$src"
python3 "$port/../native/pack-font.py" "$src/unifont-16.0.04.hex.gz" "$work/bmp.bin"
echo "c1533a8b1ed00b95c8f2d303ed974ee5df7e9e2ce4def9a761d3fd3c515887e3  $work/bmp.bin" | sha256sum -c -
notices="$port/../bridge/src/main/assets/licenses"
for part in "$port/NOTICE.txt" "$src/sky/LICENSE" "$src/minimp3/LICENSE" \
        "$notices/mre-art.txt" "$notices/mre-unifont.txt"; do
    cat "$part"
    echo
done > "$work/mre-portable.txt"

name=libabyssmre_portable.so
flags=(-std=gnu11 -O3 -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden)
"$cc" "${flags[@]}" -fwrapv -fno-strict-aliasing -isystem "$src/sky/src" \
    -c "$sky/arm.c" -o "$work/arm.o"
(cd "$work" && "$cc" -fPIC -c "$port/font.S" -o font.o)
if [[ $1 == host ]]; then flags+=(-fvisibility=default); fi
for unit in machine loader standard storage graphics resources sound; do
    "$cc" "${flags[@]}" -Wall -Wextra -Werror -isystem "$src/minimp3" \
        -c "$port/$unit.c" -o "$work/$unit.o"
done
link=(-shared -Wl,--gc-sections,-z,defs,-soname,"$name")
if [[ $1 == host ]]; then
    "$cc" "${link[@]}" "$work"/*.o -lm -lz -o "$work/$name"
    mv "$work/$name" "$work/mre-portable.txt" "$dest/"
else
    "$cc" "${flags[@]}" -c "$port/frontend.c" -o "$work/frontend.o"
    python3 -B "$root/tools/portable-distribution/ndk.py" \
        "$cc" "${link[@]}" -Wl,-z,max-page-size=16384 "$work"/*.o -laaudio -llog -lm -lz -o "$work/$name"
    mkdir -p "$dest/jniLibs/arm64-v8a" "$dest/assets/licenses"
    mv "$work/mre-portable.txt" "$dest/assets/licenses/"
    mv "$work/$name" "$dest/jniLibs/arm64-v8a/"
fi
