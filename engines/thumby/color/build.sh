#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Build the WebAssembly port from a checkout or the exported source subset.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
[[ $(emcc -dumpversion) =~ ^3\.1\.68(-git)?$ ]] || { echo 'Use Emscripten 3.1.68' >&2; exit 1; }
source_dir=${1:-"$root/build/thumby-color/micropython"}
out=${2:-"$root/build/thumby-color/assets"}
rev=28cfbc90d4122f4e900c82ff14ff6c7ebd211711
if [[ ! -e "$source_dir" || -d "$source_dir" && -z $(ls -A -- "$source_dir") ]]; then
    mkdir -p "$source_dir"
    git -C "$source_dir" init -q
    git -C "$source_dir" fetch --depth 1 https://github.com/TinyCircuits/micropython "$rev"
    git -C "$source_dir" checkout --detach FETCH_HEAD
fi
if [[ -e "$source_dir/.git" ]]; then
    [[ $(git -C "$source_dir" rev-parse HEAD) == "$rev" ]]
    git -C "$source_dir" submodule update --init TinyCircuits-Tiny-Game-Engine lib/micropython-lib
    git -C "$source_dir/TinyCircuits-Tiny-Game-Engine" submodule update --init lib/cglm lib/FastNoiseLite lib/bm8563
fi

mp=$(mktemp -d)
trap 'rm -r -- "$mp"' EXIT
python3 -B "$here/../../boards/support.py" color "$source_dir" "$mp"
engine="$mp/TinyCircuits-Tiny-Game-Engine"
git -C "$mp" init -q
git -C "$engine" init -q
for target in micropython engine wasm-sleep; do
    tree="$mp"
    [[ "$target" != engine ]] || tree="$engine"
    git -C "$tree" apply --unidiff-zero --ignore-space-change "$here/native/$target.patch"
done
cp "$here/native/mixer.inc" "$engine/src/audio/abyss_color_mixer.inc"

# Pin the port version and date to the patched, shallow upstream snapshot.
export SOURCE_DATE_EPOCH=1791992432 MICROPY_GIT_TAG=28cfbc9-dirty MICROPY_GIT_HASH=28cfbc9
make -C "$mp/mpy-cross" -j"${JOBS:-4}" CC="${HOST_CC:-cc} -Wno-unterminated-string-initialization"
make -C "$mp/ports/webassembly" -j"${JOBS:-4}" USER_C_MODULES=../../TinyCircuits-Tiny-Game-Engine
python3 -B "$here/stage.py" "$mp" "$out"
