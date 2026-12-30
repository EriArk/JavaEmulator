#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
cd "$(dirname "$0")/../.."
ulimit -c 0
mkdir -p build
out=$(mktemp -d "$PWD/build/handheld-frame-probe.XXXXXX")
trap 'rm -rf -- "$out"' EXIT
flags=(-std=gnu11 -O1 -Wall -Werror -Wno-unused-function -Wno-sign-compare
       -ffunction-sections -fdata-sections -Wl,--gc-sections -pthread
       -I. -Itools/moto-linux-probe/include -Itools/gp2x-probe/include
       -I"${JAVA_HOME:?Set JAVA_HOME to a JDK}/include" -I"$JAVA_HOME/include/linux")
if ! (($#)); then
    set -- audio supervision/native megaduck/native gp32/portable mre/portable \
           dingoo/native coolbar/native lavax/native spmp8000/native
fi
result=0
for adapter in "$@"; do
    if [[ $adapter == audio ]]; then
        cc "${flags[@]}" tools/handheld-frame-probe/audio.c -o "$out/audio"
        "$out/audio" || result=1
        continue
    fi
    extra=()
    if [[ $adapter == mre/portable ]]; then extra+=(-DTEST_MRE); fi
    cc "${flags[@]}" "${extra[@]}" "-DADAPTER=\"engines/$adapter/frontend.c\"" \
        tools/handheld-frame-probe/check.c -o "$out/check"
    (cd "$out" && ./check) || result=1
done
exit "$result"
