#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
sky="$root/engines/arm/sky"
stage="$root/build/gp32-portable"
mkdir -p "$stage"
work=$(mktemp -d "$stage/work-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
case "${1:-}" in
    host) cc=${CC:-cc} ;;
    android)
        bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        ;;
    *) echo 'Usage: bash engines/gp32/portable/build.sh host|android' >&2; exit 2 ;;
esac

python3 "$sky/prepare.py" "$stage/sources"
name=libabyssgp32_portable.so
flags=(-std=gnu11 -O3 -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden)
"$cc" "${flags[@]}" -fwrapv -fno-strict-aliasing -isystem "$stage/sources/src" \
    -c "$sky/arm.c" -o "$work/arm.o"
if [[ $1 == host ]]; then flags+=(-fvisibility=default); fi
for unit in machine board card; do
    "$cc" "${flags[@]}" -Wall -Wextra -Werror -c "$port/$unit.c" -o "$work/$unit.o"
done
{
    cat "$port/NOTICE.txt"
    echo
    cat "$stage/sources/LICENSE"
    echo
    cat "$port/../bridge/src/main/assets/licenses/GP32-device-art.txt"
} > "$work/gp32-portable.txt"
link=(-shared -Wl,--gc-sections,-z,defs,-soname,"$name")
if [[ $1 == host ]]; then
    "$cc" "${link[@]}" "$work"/*.o -lz -o "$work/$name"
    mv "$work/$name" "$work/gp32-portable.txt" "$stage/"
else
    "$cc" "${flags[@]}" -c "$port/frontend.c" -o "$work/frontend.o"
    python3 -B "$root/tools/portable-distribution/ndk.py" \
        "$cc" "${link[@]}" -Wl,-z,max-page-size=16384 "$work"/*.o -laaudio -llog -lz -o "$work/$name"
    mkdir -p "$stage/jniLibs/arm64-v8a" "$stage/assets/licenses"
    mv "$work/gp32-portable.txt" "$stage/assets/licenses/"
    mv "$work/$name" "$stage/jniLibs/arm64-v8a/"
fi
