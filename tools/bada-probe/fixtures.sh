#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
out=${1:?Supply a fixture output directory}
mkdir -p "$out"
tmp=$(mktemp -d "$out/make-XXXXXXXX")
trap 'rm -r -- "$tmp"' EXIT
for abi in softfp hard; do
    "${ARM_CLANG:-clang}" --target=armv7-none-eabi -std=c11 -O1 -mthumb -mfpu=vfpv3 \
        -mfloat-abi="$abi" -ffreestanding -fPIC -c "$here/fixture.c" -o "$tmp/$abi.o"
    "${ARM_LLD:-ld.lld}" -m armelf -shared --hash-style=sysv -o "$out/$abi.exe" "$tmp/$abi.o"
done
