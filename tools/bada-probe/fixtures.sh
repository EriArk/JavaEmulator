#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
out=${1:?Supply a fixture output directory}
mkdir -p "$out"
tmp=$(mktemp -d "$out/make-XXXXXXXX")
trap 'rm -r -- "$tmp"' EXIT
build_fixture() {
    local name=$1 abi=$2 source=$3
    shift 3
    "${ARM_CLANG:-clang}" --target=armv7-none-eabi -std=c11 -O1 -mthumb -mfpu=vfpv3 \
        -mfloat-abi="$abi" -ffreestanding -fPIC "$@" -c "$here/$source" -o "$tmp/$name.o"
    "${ARM_LLD:-ld.lld}" -m armelf -shared --hash-style=sysv -o "$out/$name.exe" "$tmp/$name.o"
}
build_fixture softfp softfp fixture.c
build_fixture hard hard fixture.c
build_fixture keyboard hard fixture.c -DPROBE_KEYBOARD
build_fixture input hard fixture.c -DPROBE_INPUT
build_fixture draw hard draw.c
build_fixture storage hard storage.c
build_fixture indexed hard indexed.c
