#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run with emcc 4.0.21 on PATH. Keep firmware and games outside this directory.
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../.." && pwd)
mkdir -p "$root/build"
work=$(mktemp -d "$root/build/boards-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
mkdir "$work/out"
for board in pico esp; do
    if [[ $board == pico ]]; then
        url=https://github.com/danish9661/pico-emulator.git
        revision=b83786f856eafee9158300234145747169643dec
        dest="$root/build/thumby-color/assets/boards/pico"
    else
        url=https://github.com/openshwprojects/BekenEmulator.git
        revision=29a723f002ef8646ab3a8916be56d1f2ee659fd9
        dest="$root/build/espboy/assets/boards/esp"
    fi
    tree="$work/$board"
    git init -q "$tree"
    git -C "$tree" fetch -q --depth 1 "$url" "$revision"
    git -C "$tree" checkout -q --detach "$revision"
    git -C "$tree" apply "$port/$board.patch"
    bash "$port/build.sh" "$tree" "$work/out" "$board"
    mkdir -p "$dest"
    install -m 644 "$work/out/$board.js" "$dest/core.js"
    install -m 644 "$work/out/$board.wasm" "$dest/core.wasm"
    install -m 644 "$tree/LICENSE" "$dest/LICENSE.txt"
done
