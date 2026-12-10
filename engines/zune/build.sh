#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run on the build server with .NET SDK 8 and its wasm-tools workload.
set -euo pipefail
src=$(cd "$(dirname "$0")" && pwd)
repo=$(cd "$src/../.." && pwd)
work=${1:?Supply a scratch directory for the pinned checkout and compiler files}
mkdir -p "$work"
work=$(cd "$work" && pwd)
if [[ ! -d "$work/dorado/.git" ]]; then
    git init -q "$work/dorado"
    git -C "$work/dorado" fetch -q --depth=1 https://github.com/project-dorado/dorado-emu 8b1fee63b15e7e22c302bf0db0335b36c0efd4c8
    git -C "$work/dorado" checkout -q --detach FETCH_HEAD
fi
git -C "$work/dorado" rev-parse HEAD | grep -qx 8b1fee63b15e7e22c302bf0db0335b36c0efd4c8
if ! git -C "$work/dorado" apply --reverse --check "$src/runner/dorado.patch" 2>/dev/null; then
    git -C "$work/dorado" apply "$src/runner/dorado.patch"
fi
if ! git -C "$work/dorado" apply --reverse --check "$src/runner/xna-compat.patch" 2>/dev/null; then
    git -C "$work/dorado" apply "$src/runner/xna-compat.patch"
fi
mkdir -p "$work/runner"
cp "$src"/runner/{GameHost.csproj,Program.cs,worker.mjs,blit.mjs} "$work/runner/"
dotnet publish "$work/runner/GameHost.csproj" -c Release -p:WasmBuildNative=false -m:2
assets="$repo/build/zune/assets"
mkdir -p "$assets/zune" "$assets/licenses"
rsync -a --delete --exclude '*.br' --exclude '*.gz' --exclude '*.pdb' \
    "$work/runner/bin/Release/net8.0/publish/wwwroot/_framework/" "$assets/zune/framework/"
cp "$src"/runner/{worker,blit}.mjs "$assets/zune/"
pack="$(dirname "$(realpath "$(command -v dotnet)")")/packs/Microsoft.NETCore.App.Runtime.Mono.browser-wasm"
version=$(basename "$(find "$assets/zune/framework" -name 'dotnet.runtime.*.js')" | cut -d. -f3-5)
cp "$pack/$version/THIRD-PARTY-NOTICES.TXT" "$assets/licenses/zune-dotnet-notices.txt"
