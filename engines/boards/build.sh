#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run in emscripten/emsdk:4.0.21 with the prepared core checkout in $1.
set -eu
src=$(realpath "$1")
out=$(realpath "$2")
board=$3
port=$(cd "$(dirname "$0")" && pwd)
cd "$src"
flags=(-O3 -flto -I"$port" -sMODULARIZE=1 -sEXPORT_NAME=BoardModule
       -sENVIRONMENT=worker,node -sALLOW_MEMORY_GROWTH=1 -sMAXIMUM_MEMORY=134217728
       -sINITIAL_MEMORY=67108864 -sSTACK_SIZE=1048576 '-sEXPORTED_RUNTIME_METHODS=["HEAPU8","HEAPU32"]'
       '-sEXPORTED_FUNCTIONS=["_malloc","_free","_board_open","_board_step","_board_pixels","_board_generation","_board_keys","_board_flash","_board_audio","_board_audio_take","_board_time_ms"]')
case "$board" in
  pico)
    sources=(picoemu_wasm fuse_mount_wasm wasm_net cpu instructions thumb32 membus uf2 elf
        gpio timer uart spi i2c pwm adc dma pio nvic clocks usb rtc rom gdb storage sdcard emmc
        fatfs w5500 w6300 bme280 cyw43 devtools vnet sdd sdd_thermo sdd_eeprom sdd_jsmirror
        i2c_bitbang sdd_spimirror rp2350_rv/rv_cpu rp2350_rv/rv_clint rp2350_rv/rv_membus
        rp2350_rv/rv_bootrom rp2350_rv/rp2350_periph rp2350_rv/picobin rp2350_arm/m33_cpu)
    sources=("${sources[@]/#/src/}")
    emcc "${flags[@]}" -Iinclude -Iinclude/rp2350_rv -Iinclude/rp2350_arm \
        "${sources[@]/%/.c}" "$port/rp2350.c" "$port/panel.c" -o "$out/pico.js"
    ;;
  esp)
    core=$(make -s --no-print-directory -f Makefile -f - list <<'MAKE'
list:
	@echo $(ESP_CORE_SRC)
MAKE
)
    sources=(common crypto_prims netstack wifipeer wpa2 wpa2_ccmp wpa2_tkip wpa2_supplicant json beken/beken_crypto)
    sources=("${sources[@]/#/src/}")
    emcc -O3 -flto -c "$port/panel.c" -o "$out/panel.o"
    em++ "${flags[@]}" -std=c++11 -DFE_INEXACT=0 -DFE_UNDERFLOW=0 -DFE_OVERFLOW=0 -DFE_DIVBYZERO=0 -DFE_INVALID=0 -Isrc \
        $core "${sources[@]/%/.cpp}" "$port/esp8266.cpp" "$out/panel.o" -o "$out/esp.js"
    ;;
  *) exit 2 ;;
esac
