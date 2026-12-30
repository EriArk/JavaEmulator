#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
out=${1:?Supply a fixture output directory}
mkdir -p "$out"
tmp=$(mktemp -d "$out/make-XXXXXXXX")
trap 'rm -r -- "$tmp"' EXIT
build_fixture() {
    local name=$1 abi=$2
    shift 2
    "${ARM_CLANG:-clang}" --target=armv7-none-eabi -std=c11 -O1 -mthumb -mfpu=vfpv3 \
        -mfloat-abi="$abi" -ffreestanding -fPIC "$@" -c "$here/fixture.c" -o "$tmp/$name.o"
    "${ARM_LLD:-ld.lld}" -m armelf -shared --hash-style=sysv -o "$out/$name.exe" "$tmp/$name.o"
}
build_fixture softfp softfp
build_fixture hard hard
build_fixture keyboard hard -DPROBE_KEYBOARD
build_fixture input hard -DPROBE_INPUT
