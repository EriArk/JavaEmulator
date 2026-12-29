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
mapfile -t sources < "$port/$board.sources"
case "$board" in
  pico)
    emcc "${flags[@]}" -Iinclude -Iinclude/rp2350_rv -Iinclude/rp2350_arm \
        "${sources[@]}" "$port/rp2350.c" "$port/panel.c" -o "$out/pico.js"
    ;;
  esp)
    emcc -O3 -flto -c "$port/panel.c" -o "$out/panel.o"
    em++ "${flags[@]}" -std=c++11 -DFE_INEXACT=0 -DFE_UNDERFLOW=0 -DFE_OVERFLOW=0 -DFE_DIVBYZERO=0 -DFE_INVALID=0 -Isrc \
        "${sources[@]}" "$port/esp8266.cpp" "$out/panel.o" -o "$out/esp.js"
    ;;
  *) exit 2 ;;
esac
