#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Optional Linux builder step, run from the touchHLE checkout before build-core.sh.
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the server NDK r28c}"
frontend=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
revision=$(cd "$frontend" && python3 -B -c 'import prepare; print(prepare.SDL_REVISION)')
out="$PWD/android-sdl"
mkdir -p "$out"
work=$(mktemp -d "$out/build.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
src="$work/touchHLE/vendor/SDL"

case $# in
    0)
        # Build from the commit. sdl-host.patch changes Java only.
        if [ "$(git -C vendor/SDL rev-parse HEAD)" != "$revision" ]; then
            echo "Expected touchHLE vendor/SDL at $revision" >&2
            exit 1
        fi
        mkdir -p "$src"
        git -C vendor/SDL archive -o "$work/SDL.tar" "$revision"
        tar -xf "$work/SDL.tar" -C "$src"
        ;;
    1)
        lock="$frontend/../../tools/remote-build/platform-archives.sha256"
        expected=$(awk '$2=="AbyssME-0.8.0-beta.1-platform-sources.zip" {print $1}' "$lock")
        actual=$(sha256sum < "$1")
        if [ "${actual%% *}" != "$expected" ]; then
            echo 'Expected the pinned 0.8.0 Beta 1 platform source ZIP' >&2
            exit 1
        fi
        unzip -q "$1" 'touchHLE/vendor/SDL/*' -d "$work"
        # The supplement omits this RPM-only template. CMake configures it
        # unconditionally, even when packaging and installation are disabled.
        : > "$src/SDL2.spec.in"
        ;;
    *) echo "Usage: sh $0 [platform-source-zip]" >&2; exit 2 ;;
esac

# The pinned NDK no longer declares ALooper_pollAll for new builds. SDL polls
# once per update without blocking. A wake or callback simply defers the
# queue until the next update. Patch only this pinned disposable copy.
python3 -B - "$src/src/sensor/android/SDL_androidsensor.c" <<'PY'
import hashlib
from pathlib import Path
import sys

sensor = Path(sys.argv[1])
data = sensor.read_bytes()
old = b'ALooper_pollAll(0, NULL, &events, (void**)&source)'
if (hashlib.sha256(data).hexdigest() != 'a38304c6567eb3ee8fe1efa94f87cf4ebad99e276345b6f0235ce22469b854f2'
        or data.count(old) != 1):
    raise SystemExit('Unexpected SDL Android sensor source')
sensor.write_bytes(data.replace(old, old.replace(b'pollAll', b'pollOnce')))
PY

# Preserve SDL_GetRevision() when building outside Git. Build no other targets.
cmake -S "$src" -B "$work/obj" -G Ninja -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static \
    -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 \
    -DSDL_SOURCE_VERSION="2.26.4-g$revision" -DSDL_HIDAPI=ON \
    -DSDL_SHARED=ON -DSDL_STATIC=OFF -DSDL_TEST=OFF -DSDL2_DISABLE_SDL2MAIN=ON -DSDL2_DISABLE_INSTALL=ON
cmake --build "$work/obj" --target SDL2 --parallel "${JOBS:-2}"
cp -L "$work/obj/libSDL2.so" "$work/libSDL2.so"
(cd "$frontend" && python3 -B -c 'import prepare, sys; prepare.check_sdl(sys.argv[1])' "$work/libSDL2.so")
mv "$work/libSDL2.so" "$out/libSDL2.so"
