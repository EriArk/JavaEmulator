#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
module=$(cd "$(dirname "$0")" && pwd)
check=0
if [[ ${1:-} == --check-sources ]]; then
    check=1
    shift
fi
if (( $# < 1 || $# > 2 || (check && $# != 1) )); then
    echo "Usage: $0 <Handyplay checkout | exen-vm.tar.gz> [output directory]" >&2
    echo "       $0 --check-sources <Handyplay checkout | exen-vm.tar.gz>" >&2
    exit 2
fi
root=$(cd "$module/../.." && pwd)
out="${2:-$root/build/exen}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
vm="$work/Handyplay"
python3 "$module/prepare_sources.py" "$1" "$vm"
if (( check )); then
    exit 0
fi
zig=${ZIG:-zig}
ndk=${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}
tc="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
test "$("$zig" version)" = 0.15.2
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
    --dep core --dep natives -Mroot="$module/native/session.zig" -Mcore="$vm/exen-core/core/exen.zig" \
    --dep core -Mnatives="$vm/exen-core/natives/mod.zig" -femit-bin="$work/session.o"
so="$out/jniLibs/arm64-v8a/libabyssexen.so"
"$tc/bin/aarch64-linux-android29-clang" -O2 -std=gnu11 -shared -fPIC "$module/native/frontend.c" "$work/session.o" \
    -laaudio -llog -lz -lm -Wl,-z,defs,-z,max-page-size=16384 -o "$so"
"$tc/bin/llvm-strip" --strip-unneeded "$so"
cp "$vm/LICENSE" "$out/assets/licenses/exen/Handyplay-AGPL-3.0.txt"
