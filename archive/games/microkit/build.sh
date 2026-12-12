#!/bin/bash
# SPDX-License-Identifier: MIT
set -eu
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
for entry in 'sky-drop SkyDrop' 'step-tower StepTower' 'lamp-grid LampGrid' 'moon-vault MoonVault' 'prism-pass PrismPass' 'petal-pairs PetalPairs'; do
    read -r folder name <<< "$entry"
    dest="../$folder/$name"
    case "$folder" in
      prism-pass|petal-pairs)
        clang --target=arm-none-eabi -mcpu=cortex-m0plus -mthumb -Oz -nostdlib -ffreestanding -fuse-ld=lld -Wl,-T,cart.ld "../$folder/game.c" -o "$tmp/app"
        llvm-objcopy -O binary "$tmp/app" "$dest.bin" ;;
      *)
        chip=atmega328p
        if [[ "$folder" = sky-drop || "$folder" = step-tower ]]; then chip=atmega32u4; fi
        avr-gcc -Os -DF_CPU=16000000UL -mmcu="$chip" "../$folder/game.c" -o "$tmp/app"
        avr-objcopy -O ihex -R .eeprom "$tmp/app" "$dest.hex" ;;
    esac
done
