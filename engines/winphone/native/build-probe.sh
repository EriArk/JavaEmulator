#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail

if [[ $# != 1 || -e $1 ]]; then
    echo "Usage: build-probe.sh NEW_WORK_DIRECTORY" >&2
    exit 2
fi
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$1"
cd "$1"
git init -q
git remote add origin https://github.com/Hcode91/WPR-droid.git
git sparse-checkout init --cone
git sparse-checkout set Src/Engine/WPR.Engine.Wp8Native Src/Engine/WPR.Engine.XboxLive Tools/Wp8/Wp8Probe
git -c protocol.version=2 fetch --depth=1 --filter=blob:none origin 4846306b7d056069f80064dd55fbfd5fae587ff9
git checkout -q --detach FETCH_HEAD
git apply "$here/wpr-wp8.patch"
# The full upstream solution pins .NET 10. The independent Linux probe targets .NET 8.
cd Tools/Wp8/Wp8Probe
printf '%s\n' '{"sdk":{"version":"8.0.100","rollForward":"latestFeature"}}' > global.json
dotnet build WPR.Wp8Probe.csproj -c Release
