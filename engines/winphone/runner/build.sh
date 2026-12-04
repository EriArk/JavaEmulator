#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail

# Run on the maintainer build host. The checkout and build products stay in scratch.
if [[ $# != 2 ]]; then
    echo "Usage: bash build.sh NEW_WORK_DIRECTORY OUTPUT_APK" >&2
    exit 2
fi
: "${ANDROID_HOME:?Set ANDROID_HOME to the API 34 SDK}"
: "${JAVA_HOME:?Set JAVA_HOME to a JDK 17 installation}"
src=$(cd "$(dirname "$0")" && pwd)
output=$(realpath -m "$2")
mkdir "$1"
cd "$1"
work=$PWD
git init -q wpr
git -C wpr fetch --depth 1 https://github.com/mediaexplorer74/WPR f3dd506d2c1242768b0ebe260be8f4a2997206cf
git -C wpr checkout -q --detach FETCH_HEAD
git -C wpr apply --ignore-space-change "$src/wpr.patch"
mkdir runner
cp "$src"/{Probe.csproj,Launch.cs,AndroidManifest.xml} runner/
dotnet_root=$(dirname "$(readlink -f "$(command -v dotnet)")")
core_ref=$(find "$dotnet_root/packs/Microsoft.NETCore.App.Ref" -path '*/ref/net8.0/mscorlib.dll' | sort -V | tail -1)
test -f "$core_ref"
dotnet publish runner/Probe.csproj -c Release -r android-arm64 -m:1 \
    -p:CoreReferenceDir="$(dirname "$core_ref")" -p:SolutionDir="$work/wpr/Src/" -p:RuntimeIdentifiers=android-arm64 \
    -p:AndroidSdkDirectory="$ANDROID_HOME" -p:JavaSdkDirectory="$JAVA_HOME" \
    -p:RestoreSources=https://api.nuget.org/v3/index.json
mkdir -p "$(dirname "$output")"
"$ANDROID_HOME/build-tools/34.0.0/zipalign" -f 4 \
    runner/bin/Release/net8.0-android34.0/android-arm64/io.github.eriark.abyssme.wp7.runtime.apk "$output"
"$ANDROID_HOME/build-tools/34.0.0/zipalign" -c 4 "$output"
