#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run in a scratch workspace with Einstein/, SDL/, cDCL/ and the clean Drivers/Einstein.rex.
set -euo pipefail
here=$(dirname "$(realpath "$0")")
ndk=${ANDROID_NDK_HOME:?Set Android NDK r28c}
root=$(pwd)
# Use the pinned SDL source instead of the Android Studio prefab. Keep the
# optional NE2000 installer out of our library; the Android host never calls it.
sed -i 's@find_package(SDL3 REQUIRED CONFIG)@add_subdirectory("${CMAKE_SOURCE_DIR}/../SDL" "${CMAKE_BINARY_DIR}/sdl")@' Einstein/CMakeLists.txt
printf '\0' > Einstein/_Data_/NE2K.pkg
test -s Einstein/Drivers/Einstein.rex
cp Einstein/Drivers/Einstein.rex Einstein/_Data_/Einstein.rex
if ! (cd Einstein && git apply --reverse --check "$here/network-stop.patch") 2>/dev/null; then
    (cd Einstein && git apply "$here/network-stop.patch")
fi
cmake -S Einstein -B public-android -G Ninja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_shared \
  -DFETCHCONTENT_SOURCE_DIR_CDCL="$here/android-support" -DEINSTEIN_SDL3_FRONTEND=ON \
  -DSDL_TEST_LIBRARY=OFF -DSDL_TESTS=OFF -DCDCL_BUILD_TOOLS=OFF -DCDCL_BUILD_TESTS=OFF -DCMAKE_BUILD_TYPE=Release
cmake --build public-android --target einstein --parallel "${JOBS:-4}"
libs="$root/out/jni/arm64-v8a"
mkdir -p "$libs"
cp public-android/libeinstein.so "$libs/"
cp "$(find public-android/sdl -type f -name 'libSDL3.so*' | head -1)" "$libs/libSDL3.so"
export CXX="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang++"
export CPLUS_INCLUDE_PATH="$here/android-support"
sh "$here/build.sh" "$root/Einstein" "$root/public-android/_deps/cdcl-build/include" "$libs" "$root/adapter-out"
cp "$root/adapter-out/libabyssnewton.so" "$libs/"
