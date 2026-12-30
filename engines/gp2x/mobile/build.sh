#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline. Only the three reviewed stb files are used from the GamePark kit.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
shared="$root/engines/gp2x/portable"
src=${ABYSSME_GP2X_SOURCES:-"$root/build/gp2x-portable/sources"}
stage=${NOKIA_STAGE:-"$root/build/nokia-portable"}
name=libabyssnokia_portable.so
case "${1:-}" in
    android)
        bin="${ANDROID_NDK_HOME:?Supply the Android NDK}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        cxx="$bin/aarch64-linux-android29-clang++"
        out="$stage/jniLibs/arm64-v8a"
        ;;
    host-jni) cc=${CC:-cc}; cxx=${CXX:-c++}; out="$stage/host" ;;
    *) echo 'Usage: bash engines/gp2x/mobile/build.sh android|host-jni' >&2; exit 2 ;;
esac
mkdir -p "$out"
work=$(mktemp -d "$stage/compile-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
[[ ! -L "$src" && ! -L "$src/stb" ]]
mkdir "$work/stb"
for file in LICENSE stb_image.h stb_vorbis.c; do
    [[ -f "$src/stb/$file" && ! -L "$src/stb/$file" ]]
    cp "$src/stb/$file" "$work/stb/"
done
(cd "$work/stb" && sha256sum --strict -c "$here/stb.sha256")
cat "$here/NOTICE.txt" "$work/stb/LICENSE" > "$work/nokia-portable.txt"
flags=(-O1 -DNDEBUG -fPIC -fvisibility=hidden -fdata-sections -ffunction-sections
       -I"$shared" -I"$root/engines/arm/sky" -isystem "$work/stb")
libs=(-Wl,--gc-sections,-z,defs,-soname,"$name",-z,max-page-size=16384,--version-script="$here/exports.map" -lz -lm)
"$cc" "${flags[@]}" -std=gnu11 -c "$shared/codecs.c" -o "$work/codecs.o"
for file in "$shared"/{video,audio,files,machine,abi,devices,storage}.cpp "$here"/*.cpp; do
    "$cxx" "${flags[@]}" -std=c++17 -c "$file" -o "$work/$(basename "$file" .cpp).o"
done
if [[ $1 == android ]]; then
    libs+=(-static-libstdc++ -laaudio -llog)
else
    flags+=(-I"${JAVA_HOME:?Supply a host JDK}/include" -I"$JAVA_HOME/include/linux"
            -I"$root/tools/gp2x-probe/include"
            '-D__android_log_vprint(level,tag,fmt,args)=vfprintf(stderr,fmt,args)')
    libs+=(-pthread)
fi
"$cc" "${flags[@]}" -std=gnu11 -c "$here/frontend.c" -o "$work/frontend.o"
linker=("$cxx")
if [[ $1 == android ]]; then linker=(python3 -B "$root/tools/portable-distribution/ndk.py" "$cxx"); fi
"${linker[@]}" -shared "$work"/*.o "${libs[@]}" -o "$work/$name"
mkdir -p "$stage/assets/licenses"
mv "$work/nokia-portable.txt" "$stage/assets/licenses/"
mv "$work/$name" "$out/$name"
