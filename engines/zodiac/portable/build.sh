#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
sky="$root/engines/arm/sky"
stage=${ZODIAC_STAGE:-"$root/build/zodiac-portable"}
case "${1:-}" in
    host) cc=${CC:-cc}; flags=(-O2 -fPIE); dest=host ;;
    android)
        bin="${ANDROID_NDK_HOME:?}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        flags=(-O2 -fPIE)
        dest=jniLibs/arm64-v8a
        ;;
    *) echo "Usage: bash engines/zodiac/portable/build.sh host|android" >&2; exit 2 ;;
esac
mkdir -p "$stage/$dest"
work=$(mktemp -d "$stage/work-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
python3 "$sky/prepare.py" "$stage/sources"
flags+=(-std=gnu11 -fwrapv -fno-strict-aliasing -I"$sky")
"$cc" "${flags[@]}" -isystem "$stage/sources/src" -c "$sky/arm.c" -o "$work/arm.o"
for unit in runner services storage host graphics windows audio; do
    "$cc" "${flags[@]}" -Wall -Wextra -Werror -c "$port/$unit.c" -o "$work/$unit.o"
done
name=libzodiac_portable.so
linker=("$cc")
if [[ $1 == android ]]; then linker=(python3 -B "$root/tools/portable-distribution/ndk.py" "$cc"); fi
"${linker[@]}" -pie -Wl,-z,defs,-z,max-page-size=16384 \
    -Wl,--export-dynamic-symbol=abyssme_zodiac_portable_v1 "$work"/*.o -lz -o "$work/$name"
{ cat "$port/NOTICE.txt"; echo; cat "$stage/sources/LICENSE"; } > "$work/zodiac-portable.txt"
if [[ $1 == android ]]; then
    mkdir -p "$stage/assets/licenses"
    mv "$work/zodiac-portable.txt" "$stage/assets/licenses/"
else
    mv "$work/zodiac-portable.txt" "$stage/$dest/"
fi
mv "$work/$name" "$stage/$dest/"
