#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
out="$root/build/bada-osp"
mkdir -p "$out"
work=$(mktemp -d "$out/build-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
python3 "$here/prepare.py" "$out/sources/hle" "$work/generated"

case "${1:-}" in
    host)
        # Lightweight desktop check against an installed Dynarmic development package.
        "${CXX:-c++}" -std=c++20 -O2 -Wall -Wextra -Werror -I"$here" \
            -I"$out/sources/hle/src" -I"$work/generated" \
            "$here"/{cpu,phone,program,runtime,format,drive,surface}.cpp \
            "$root/tools/bada-probe/main.cpp" -ldynarmic -lEGL -lGLESv2 -lz -o "$work/probe"
        mv "$work/probe" "$out/"
        exit 0 ;;
    android|configure|host-pinned) ;;
    *) echo "Usage: bash engines/bada/osp/build.sh host|configure|host-pinned|android [Symbian sources]" >&2; exit 2 ;;
esac

sources=${2:?Supply the directory with the locked Symbian component ZIPs}
python3 "$here/sources.py" "$sources" "$work"
echo "18430180e1c1f7fd7976ab3f0cb897bf931aa9fbaa4a52c41336b6cbefda6487  $work/bada-osp.txt" | sha256sum -c -
cp -R "$out/sources/hle" "$work/hle"
args=(-G Ninja -DOSP_INPUTS="$work" -DCMAKE_BUILD_TYPE=Release)
targets=(abyssbada_osp)
if [[ $1 == android ]]; then
    ndk=${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}
    args+=(-DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake"
           -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static)
    if [[ -n ${ABYSSME_NDK_REPORTS:-} ]]; then
        reporter="$root/tools/portable-distribution/indirect.py"
        args+=(-DABYSSME_OSP_LINK_REPORTER="$reporter")
    fi
elif [[ $1 == host-pinned && -n ${OSP_HOST_JDK:-} ]]; then
    args+=(-DOSP_HOST_JDK="$OSP_HOST_JDK")
    targets+=(osp_host_jni)
fi
cmake -S "$here" -B "$work/build" "${args[@]}"
cp "$work/build/compile_commands.json" "$out/$1-commands.json"
if [[ $1 == configure ]]; then exit 0; fi
cmake --build "$work/build" --target "${targets[@]}" --parallel "${BUILD_JOBS:-2}"
if [[ $1 == android ]]; then
    tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
    name=libabyssbada_osp.so
    product="$work/build/$name"
    if [[ -n ${ABYSSME_NDK_REPORTS:-} ]]; then
        mkdir "$work/build/stripped"
        product="$work/build/stripped/$name"
        "$tools/llvm-strip" --strip-unneeded -o "$product" "$work/build/$name"
        python3 -B "$reporter" finish "$work/build" "$work/build/$name" "$product"
    else
        "$tools/llvm-strip" --strip-unneeded "$product"
    fi
    mkdir -p "$out/jniLibs/arm64-v8a" "$out/assets/licenses"
    mv "$work/bada-osp.txt" "$out/assets/licenses/"
    mv "$product" "$out/jniLibs/arm64-v8a/"
else
    mv "$work/build/abyssbada_osp" "$out/probe"
    if [[ -n ${OSP_HOST_JDK:-} ]]; then
        mkdir -p "$out/host-jni"
        mv "$work/build/libabyssbada_osp.so" "$out/host-jni/"
    fi
fi
