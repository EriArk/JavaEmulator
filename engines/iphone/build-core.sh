#!/bin/sh
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}"
# An archived source tree nested in the app checkout has no Git revision
# of its own. Keep upstream's version probe from reporting the app commit.
if [ ! -e .git ]; then
    export GIT_CEILING_DIRECTORIES="$(dirname "$PWD")${GIT_CEILING_DIRECTORIES:+:$GIT_CEILING_DIRECTORIES}"
fi
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_NDK_SYSROOT_LIBS_PATH="$bin/../sysroot/usr/lib/aarch64-linux-android"
export CCACHE_DIR="${CCACHE_DIR:-$PWD/target/ccache}"
export ANDROID_NDK="$ANDROID_NDK_HOME" ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export ANDROID_ABI=arm64-v8a ANDROID_PLATFORM=android-29
export CXXFLAGS_aarch64_linux_android="-D_LIBCPP_ENABLE_CXX17_REMOVED_UNARY_BINARY_FUNCTION"
export CC_aarch64_linux_android="$bin/aarch64-linux-android29-clang" CXX_aarch64_linux_android="$bin/aarch64-linux-android29-clang++"
export AR_aarch64_linux_android="$bin/llvm-ar" CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$bin/aarch64-linux-android29-clang++"
export CMAKE_TOOLCHAIN_FILE_aarch64_linux_android="$PWD/abyss-toolchain.cmake"
cat > "$CMAKE_TOOLCHAIN_FILE_aarch64_linux_android" <<'EOF'
set(ANDROID_ABI arm64-v8a CACHE STRING "")
set(ANDROID_PLATFORM android-29 CACHE STRING "")
set(ANDROID_STL c++_shared CACHE STRING "")
set(ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES ON CACHE BOOL "")
include("$ENV{ANDROID_NDK_HOME}/build/cmake/android.toolchain.cmake")
EOF
# Use the platform JCA provider on Android. Name the JNI object by its
# source digest so Cargo also relinks when only the C bridge changed.
mkdir -p target
bridge_sha=$(sha256sum src/android_cipher.c)
bridge="$PWD/target/abyss-cipher-${bridge_sha%% *}.o"
"$CC_aarch64_linux_android" -std=c11 -fPIC -fvisibility=hidden -O2 -Wall -Wextra -Werror \
    -c src/android_cipher.c -o "$bridge"
# The final cdylib link is performed by Rust outside CMake. Keep the page
# size request on the target library, without changing host build scripts.
cargo rustc --locked --release --target aarch64-linux-android --lib \
    --no-default-features --features touchHLE_openal_soft_wrapper/static \
    -- -C "link-arg=$bridge" -C link-arg=-Wl,-z,max-page-size=16384
