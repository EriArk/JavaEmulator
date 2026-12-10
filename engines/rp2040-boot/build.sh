#!/usr/bin/env bash
# SPDX-License-Identifier: BSD-3-Clause
# Input is the staged source tree, including its two upstream licenses.
set -eu
src=$(cd "$1" && pwd)
mkdir -p "$2"; out=$(cd "$2" && pwd)
cd "$out"
mkdir -p pico
touch pico/version.h pico/config_autogen.h
echo '#define GIT_REV 0xef22cd8e' > git_info.h
b="$src/bootrom"
incs=(-I. -I"$b")
for path in "$src"/pico_sdk/src/{common,rp2040,rp2_common}/*/include; do
    if [[ -d "$path" ]]; then incs+=(-I"$path"); fi
done
# Both halves of the ROM table refer to one position-independent math library.
sed -e 's/mufp_lib_double_start/qfp_lib_start/g;s/mufp_lib_start/qfp_lib_start/g' \
    -e 's/mufp_lib_double_end/guest_math_end/g;s/mufp_lib_end/guest_math_end/g' \
    -e 's/mufp_dsincos/guest_dsincos/g;s/mufp_fsincos/qfp_fsin/g' \
    -e 's/mufp_\([df]\)cmp_\(fast_flags\|combined\|fast\)/qfp_\1cmp/g;s/mufp_/qfp_/g' \
    "$b/bootrom_rt0.S" > vectors.S
flags=(-std=gnu11 -mcpu=cortex-m0plus -mthumb -Os -ffreestanding -ffunction-sections -fdata-sections
    -DNDEBUG -DPICO_ON_DEVICE=1 -DUSE_POPCOUNT32 -DUSE_CLZ32 -DUSE_CTZ32 -DUSE_REVERSE32)
for file in vectors.S "$b/bit_functions.S" "$b/bootrom_misc.S" "$b/program_flash_generic.c" "$src/guest.S" "$src/math.S"; do
    board_flags=()
    if [[ "$file" == vectors.S && "${3:-}" == thumby ]]; then
        board_flags=(-Dflash_range_program=thumby_program -Dflash_range_erase=thumby_erase)
    fi
    arm-none-eabi-gcc "${board_flags[@]}" "${flags[@]}" "${incs[@]}" -Wa,-I"$src" -MMD -c "$file" -o "$(basename "${file%.*}").o"
done
arm-none-eabi-ld --gc-sections -T "$b/bootrom.ld" -o guest.elf vectors.o bit_functions.o bootrom_misc.o program_flash_generic.o guest.o math.o
arm-none-eabi-objcopy -O binary guest.elf rp2040.rom
test "$(wc -c < rp2040.rom)" = 16384
