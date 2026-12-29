#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Use the same verified subset for a fresh build and an offline source rebuild.
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../.." && pwd)
[[ $(emcc -dumpversion) =~ ^4\.0\.21(-git)?$ ]] || { echo 'Use Emscripten 4.0.21' >&2; exit 1; }
mkdir -p "$root/build"
work=$(mktemp -d "$root/build/boards-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
mkdir "$work/out"
if (( $# == 0 )); then set -- pico esp; fi
for board in "$@"; do
    tree="$work/$board"
    python3 "$port/runtime.py" sources "$board" "$tree"
    git -C "$tree" apply "$port/$board.patch"
    bash "$port/build.sh" "$tree" "$work/out" "$board"
    python3 "$port/runtime.py" stage "$board" "$work/out"
done
