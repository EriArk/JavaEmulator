#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
checkout=$(realpath "${1:?TinyCircuits MicroPython checkout or exported firmware sources required}")
out=$(realpath -m "${2:?Thumby asset staging directory required}")
if [[ -e "$checkout/.git" ]]; then
    [[ $(git -C "$checkout" rev-parse HEAD) == 09f2b86450f430ce5c19815bcc624502ce3948ec ]]
    git -C "$checkout" submodule update --init lib/pico-sdk lib/mbedtls lib/tinyusb
fi
src=$(mktemp -d)
trap 'rm -r -- "$src"' EXIT
python3 -B "$here/../../boards/support.py" firmware "$checkout" "$src"
cd "$src"
git init -q
toolchain=$(dirname "$(dirname "$(realpath "$(command -v arm-none-eabi-gcc)")")")
license="$toolchain/share/doc/gcc-arm-none-eabi/license.txt"
test -s "$license"
git apply "$here/guest.patch"
# The MicroPython version string uses the upstream commit time.
export SOURCE_DATE_EPOCH=1658427362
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
    for file in lib/littlefs/lfs2.c lib/oofatfs/ff.c lib/re1.5/compilecode.c lib/uzlib/tinflate.c \
            lib/pico-sdk/src/rp2_common/pico_printf/printf.c lib/tinyusb/src/common/tusb_fifo.c; do
        printf '\n%s\n' "$file"
        sed '/^#include/,$d' "$file"
    done
    cat "$license"
} > "$out/licenses/thumby-firmware.txt"
install -m 644 "$build/firmware.uf2" "$out/thumby/firmware/micropython.uf2"
cp lib/mbedtls/apache-2.0.txt "$out/licenses/thumby-mbedtls-apache.txt"
