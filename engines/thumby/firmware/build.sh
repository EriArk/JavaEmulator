#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
src=$(realpath "${1:?dedicated TinyCircuits MicroPython checkout required}")
out=$(realpath -m "${2:?Thumby asset staging directory required}")
cd "$src"
rev=09f2b86450f430ce5c19815bcc624502ce3948ec
[[ $(git rev-parse HEAD) == "$rev" ]]
git diff --quiet
git diff --cached --quiet
git submodule update --init lib/pico-sdk lib/mbedtls lib/tinyusb
for dep in lib/{pico-sdk,mbedtls,tinyusb}; do
    git -C "$dep" diff --quiet HEAD
done
toolchain=$(dirname "$(dirname "$(realpath "$(command -v arm-none-eabi-gcc)")")")
license="$toolchain/share/doc/gcc-arm-none-eabi/license.txt"
test -s "$license"
git apply "$here/guest.patch"
trap 'git apply --reverse "$here/guest.patch"' EXIT
export SOURCE_DATE_EPOCH=$(git show -s --format=%ct HEAD)
make -j"${JOBS:-4}" -C mpy-cross CFLAGS_EXTRA=-Wno-error
make -j"${JOBS:-4}" -C ports/rp2 USER_C_MODULES="$src/examples/usercmodule/emulator/micropython.cmake"
build=ports/rp2/build-PICO
if grep -Eq '(float|double)_v1_rom_shim' "$build/firmware.elf.map"; then
    echo 'Unexpected Pico ROM shim in guest link' >&2
    exit 1
fi
python3 "$here/check-uf2.py" "$build/firmware.uf2"
mkdir -p "$out/thumby/firmware" "$out/licenses"
{
    cat LICENSE lib/pico-sdk/LICENSE.TXT lib/mbedtls/LICENSE lib/tinyusb/LICENSE
    for file in lib/littlefs/lfs2.c lib/oofatfs/ff.c lib/re1.5/compilecode.c lib/uzlib/tinflate.c; do
        printf '\n%s\n' "$file"
        sed '/^#include/,$d' "$file"
    done
    cat "$license"
} > "$out/licenses/thumby-firmware.txt"
install -m 644 "$build/firmware.uf2" "$out/thumby/firmware/micropython.uf2"
