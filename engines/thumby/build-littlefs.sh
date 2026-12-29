#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
set -o pipefail
src=${1:?Pass the littlefs source checkout}
out=${2:?Pass the generated Thumby assets directory}
here=$(cd "$(dirname "$0")" && pwd)
temp=$(mktemp -d)
trap 'rm -r -- "$temp"' EXIT
python3 -B "$here/../boards/support.py" littlefs "$src" "$temp" --wasm-notices "$temp/emscripten.txt"
# LittleFS uses __FILE__ in diagnostics. Keep random temporary names and
# workstation paths out of the shipped Wasm and its checksum.
cp "$here/littlefs.c" "$temp/"
(cd "$temp" && emcc -O2 -I. lfs.c lfs_util.c littlefs.c \
    -sMODULARIZE -sEXPORT_ES6 -sENVIRONMENT=web -sALLOW_TABLE_GROWTH \
    -sEXPORTED_FUNCTIONS=_start_disk,_make_directory,_finish_disk,_store_file,_malloc,_free \
    -sEXPORTED_RUNTIME_METHODS=addFunction,cwrap,HEAPU8 -o littlefs.js)
mkdir -p "$out/thumby" "$out/licenses"
cp "$temp"/littlefs.{js,wasm} "$out/thumby/"
cp "$temp/LICENSE.md" "$out/licenses/thumby-littlefs.txt"
cp "$temp/emscripten.txt" "$out/licenses/thumby-wasm.txt"
