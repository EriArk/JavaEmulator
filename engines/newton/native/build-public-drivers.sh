#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run in the unpacked source workspace. Requires host cmake, make, C++,
# arm-none-eabi GCC and binutils. NCT is used only for driver headers.
set -euo pipefail
root=$(pwd)
sed -i '/packages\/NewtTest11i.pkg/d; /packages\/NTHelp10.PKG/d' Einstein/Drivers/Einstein.rex.src
cmake -S cDCL -B host -DCDCL_BUILD_TOOLS=ON -DCDCL_BUILD_TESTS=OFF -DCMAKE_BUILD_TYPE=Release
cmake --build host --parallel "${JOBS:-4}" --target Rex ELFtoPKG
cmake -S Einstein/Drivers/target -B driver \
  -DCMAKE_TOOLCHAIN_FILE="$root/Einstein/Drivers/cmake/newton-cross.cmake" \
  -DREX_TOOL="$(find "$root/host" -type f -name Rex)" \
  -DELFTOPKG_TOOL="$(find "$root/host" -type f -name ELFtoPKG)" \
  -DNCT_PROJECTS="$root/NCT" -DEINSTEIN_ROOT="$root/Einstein"
cmake --build driver --target Einstein --parallel "${JOBS:-4}"
