#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Called only inside the fresh portable debug container after restoring portable-kit.zip.
set -euo pipefail
inputs="$PWD/build/portable"
export ABYSSME_BOARD_SOURCES="$inputs/picosystem"
export ABYSSME_POCKET_SOURCES="$inputs/gameking"
export ABYSSME_SKYEMU_SOURCES="$inputs/gp32"
export ABYSSME_GP2X_SOURCES="$inputs/gp2x"
export ABYSSME_MRE_SOURCES="$inputs/mre"
export OSP_HLE_SOURCES="$inputs/bada/hle"
export BUILD_JOBS=1
export ABYSSME_NDK_REPORTS="$PWD/build/ndk-links"
mkdir "$ABYSSME_NDK_REPORTS"
python3 -B tools/wince-probe/fonts/verify.py "$inputs/gizmondo"
for core in picosystem gameking gp32 mre gp2x; do
    bash "engines/$core/portable/build.sh" android
done
bash engines/gp2x/mobile/build.sh android
bash engines/gp2x/motorola-portable/build.sh android
ABYSSME_SKYEMU_SOURCES="$inputs/zodiac" bash engines/zodiac/portable/build.sh android
bash engines/nokiageos/portable/build.sh "$inputs/nokiageos"
bash engines/samd21/build.sh android
bash engines/exen/portable/build-android.sh
for core in zaurus didj; do
    bash tools/linux-guest-probe/build.sh "$core" "$inputs/$core"
done
bash engines/bada/osp/build.sh android "$inputs/bada/symbian"
python3 -B engines/wince-portable/build.py android pc \
    "$inputs/pocketpc" build/wince-work-pc build/pocketpc-portable
python3 -B engines/wince-portable/build.py android giz \
    "$inputs/gizmondo" build/wince-work-giz build/gizmondo-portable
python3 -B tools/wince-probe/fonts/verify.py "$inputs/gizmondo" \
    --notice build/gizmondo-portable/assets/licenses/gizmondo-portable.txt
python3 -B tools/portable_cores.py verify --staged
