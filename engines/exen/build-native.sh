#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
module=$(cd "$(dirname "$0")" && pwd)
src=$(realpath "${1:?Pass the pinned Handyplay repository}")
root=$(cd "$module/../.." && pwd)
out="${2:-$root/build/exen}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
zig=${ZIG:-zig}
ndk=${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}
tc="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
test "$(git -c safe.directory='*' -C "$src" rev-parse HEAD)" = 460b149302e9a52523bc314a37efabbee9f3d666
test "$("$zig" version)" = 0.15.2
git -c safe.directory='*' -C "$src" archive HEAD exen-core | tar -x -C "$work"
patch -s --batch --fuzz=0 -d "$work" -p1 < "$module/native/android.patch"
patch -s --batch --fuzz=0 -d "$work" -p1 < "$module/native/image.patch"
patch -s --batch --fuzz=0 -d "$work" -p1 < "$module/native/sms.patch"
cp "$module/native/SpriteList.zig" "$work/exen-core/natives/exen/"
cat >"$work/libc.txt" <<LIBC
include_dir=$tc/sysroot/usr/include
sys_include_dir=$tc/sysroot/usr/include/aarch64-linux-android
crt_dir=$tc/sysroot/usr/lib/aarch64-linux-android/29
msvc_lib_dir=
kernel32_lib_dir=
gcc_dir=
LIBC
mkdir -p "$out/jniLibs/arm64-v8a" "$out/assets/licenses/exen"
"$zig" build-obj -O ReleaseSafe -target aarch64-linux-android -fPIC -lc --libc "$work/libc.txt" \
    --dep core --dep natives -Mroot="$module/native/session.zig" -Mcore="$work/exen-core/core/exen.zig" \
    --dep core -Mnatives="$work/exen-core/natives/mod.zig" -femit-bin="$work/session.o"
so="$out/jniLibs/arm64-v8a/libabyssexen.so"
"$tc/bin/aarch64-linux-android29-clang" -O2 -std=gnu11 -shared -fPIC "$module/native/frontend.c" "$work/session.o" \
    -laaudio -llog -lz -lm -Wl,-z,defs,-z,max-page-size=16384 -o "$so"
"$tc/bin/llvm-strip" --strip-unneeded "$so"
cp "$src/LICENSE" "$out/assets/licenses/exen/Handyplay-AGPL-3.0.txt"
