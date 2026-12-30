#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Manual ARM64 server step. No network, Gradle, signing or publication.
set -euo pipefail
if [[ $# != 2 || ( $1 != zaurus && $1 != didj ) ]]; then
    echo 'Usage: bash tools/linux-guest-probe/build.sh {zaurus|didj} INPUTS' >&2
    exit 2
fi
: "${ANDROID_NDK_HOME:?Set NDK 28.2.13676358 on the builder}"
grep -Eq '^Pkg.Revision *= *28\.2\.13676358[[:space:]]*$' "$ANDROID_NDK_HOME/source.properties" || {
    echo 'Expected NDK 28.2.13676358' >&2
    exit 1
}
probe=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$probe/../.." && pwd)
platform=$1
engine="$root/engines/$platform"
out="$root/build/$platform-portable"
if [[ -e "$out" || -L "$out" ]]; then
    echo "Use a clean build directory. Refusing to overwrite $out" >&2
    exit 1
fi
mkdir -p "$root/build"
work=$(mktemp -d "$root/build/.$platform-portable.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
python3 -B "$probe/prepare.py" prepare "$platform" "$work/prepared" --inputs "$2"
src="$work/prepared/sources"
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
cc="$bin/aarch64-linux-android29-clang"
cxx="$bin/aarch64-linux-android29-clang++"
flags=(-O2 -fPIE -ffunction-sections -fdata-sections -D_FILE_OFFSET_BITS=64)
objects=()
libs=()
compile() {
    local source=$1 obj="$work/${#objects[@]}.o"
    if [[ "$source" == *.c ]]; then
        "$cc" -std=gnu11 "${flags[@]}" -c "$source" -o "$obj"
    else
        "$cxx" "${cpp[@]}" "${flags[@]}" -c "$source" -o "$obj"
    fi
    objects+=("$obj")
}
if [[ "$platform" == zaurus ]]; then
    core="$src/frond/core/src"
    # Quoted includes keep Frond's guest syscall.h out of the host system headers.
    flags+=(-DABYSSME_ZAURUS_PORTABLE -iquote"$core/uarm/uarm" -iquote"$core/uarm"
            -iquote"$core/uarm/native" -iquote"$core/common" -iquote"$core/common/zip")
    cpp=(-std=c++20)
    while read -r hash file; do
        # SonyMa2Fm.cpp includes the ymfm implementations directly.
        case "$file" in
            */ymfm/*) ;;
            *.cpp|*.c) compile "$src/$file" ;;
        esac
    done < "$engine/portable/sources.sha256"
    compile "$engine/portable/offline.cpp"
    compile "$engine/runner.cpp"
else
    cmake -S "$src/gl4es" -B "$work/gl" \
        -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release \
        -DSTATICLIB=ON -DNOX11=ON -DNO_INIT_CONSTRUCTOR=ON -DUSE_ANDROID_LOG=ON
    cmake --build "$work/gl" --target GL -j 1
    sky="$root/engines/arm/sky"
    flags+=(-DABYSSME_DIDJ_PORTABLE -I"$src/ogg/include" -I"$src/theora/include"
            -I"$src/vorbis/include" -I"$src/vorbis/lib")
    cpp=(-std=c++17 -include algorithm -include cstring -include cstdlib)
    while read -r hash file; do
        case "$file" in
            ogg/src/*.c|vorbis/lib/*.c|theora/lib/*.c) compile "$src/$file" ;;
        esac
    done < "$engine/portable/sources.sha256"
    flags+=(-I"$sky" -I"$src/sky/src" -I"$src/didjemu/src" -I"$src/gl4es/include")
    compile "$sky/arm.c"
    for source in "$src/didjemu/src/"*.cpp; do compile "$source"; done
    compile "$engine/portable/cpu.cpp"
    compile "$engine/native/host.cpp"
    libs+=("$src/gl4es/lib/libGL.a" -lEGL)
fi
stage="$work/stage"
mkdir -p "$stage/jniLibs/arm64-v8a"
mv "$work/prepared/assets" "$stage/"
runner="$stage/jniLibs/arm64-v8a/lib${platform}_run.so"
python3 -B "$root/tools/portable-distribution/ndk.py" \
    "$cxx" -pie -static-libstdc++ -Wl,--gc-sections,-z,max-page-size=16384 -Wl,--no-undefined \
        "-Wl,--export-dynamic-symbol=abyssme_${platform}_portable_v1" \
        "${objects[@]}" "${libs[@]}" -landroid -llog -ldl -lm -o "$runner"
python3 -B "$probe/check.py" "$platform" "$stage" --readelf "$bin/llvm-readelf"
mv -T "$stage" "$out"
