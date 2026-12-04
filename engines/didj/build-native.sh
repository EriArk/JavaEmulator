#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set the Android NDK path}" "${DIDJ_SOURCES:?Path to the pinned source checkouts}"
engine=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$engine/../.." && pwd)
out="$root/build/didj/jniLibs/arm64-v8a"
notices="$root/build/didj/assets/licenses/didj"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
for pin in \
    didjemu:cbc47ea9d3e99a0610e1849ef0bd9f85bbf30565 \
    unicorn:8028ec436f2d9376525352dd38ed9ed6b9f6be10 \
    gl4es:8b1a3da5d2331d0f88b70be25963182d46eed857 \
    ogg:e1774cd77f471443541596e09078e78fdc342e4f \
    vorbis:0657aee69dec8508a0011f47f3b69d7538e9d262 \
    theora:8e4808736e9c181b971306cc3f05df9e61354004; do
    name=${pin%:*}
    mkdir "$name"
    git -C "$DIDJ_SOURCES/$name" archive "${pin#*:}" | tar -x -C "$name"
done
patch -d didjemu -p1 < "$engine/native/android.patch"
tool="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
cc="$tool/aarch64-linux-android29-clang"
cxx="$tool/aarch64-linux-android29-clang++"
flags=(-DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake"
       -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release
       -DCMAKE_INSTALL_PREFIX="$work/prefix" -DBUILD_TESTING=OFF)
jobs=${JOBS:-2}
cmake -S unicorn -B objs/unicorn "${flags[@]}" -DUNICORN_ARCH=arm -DUNICORN_BUILD_TESTS=OFF -DBUILD_SHARED_LIBS=ON
cmake --build objs/unicorn --target unicorn -j "$jobs"
cmake -S ogg -B objs/ogg "${flags[@]}" -DBUILD_SHARED_LIBS=OFF
cmake --build objs/ogg --target install -j "$jobs"
cmake -S vorbis -B objs/vorbis "${flags[@]}" -DBUILD_SHARED_LIBS=OFF \
    -DOGG_INCLUDE_DIR="$work/prefix/include" -DOGG_LIBRARY="$work/prefix/lib/libogg.a"
cmake --build objs/vorbis --target install -j "$jobs"
mkdir -p objs/theora objs/host "$out" "$notices"
for src in apiwrapper bitpack decapiwrapper decinfo decode dequant fragment huffdec idct info internal quant state; do
    "$cc" -O2 -fPIC -Itheora/include -Iprefix/include -c "theora/lib/$src.c" -o "objs/theora/$src.o"
done
"$tool/llvm-ar" rcs prefix/lib/libtheoradec.a objs/theora/*.o
cmake -S gl4es -B objs/gl4es "${flags[@]}" -DSTATICLIB=ON -DNOX11=ON -DNO_INIT_CONSTRUCTOR=ON -DUSE_ANDROID_LOG=ON
cmake --build objs/gl4es -j "$jobs"
for src in didjemu/src/*.cpp "$engine/native/host.cpp"; do
    [[ $src != didjemu/src/host.cpp ]] || continue
    "$cxx" -include algorithm -include cstring -include cstdlib -std=c++17 -O2 -Ididjemu/src \
        -Iunicorn/include -Itheora/include -Iprefix/include -Igl4es/include -c "$src" -o "objs/host/$(basename "$src").o"
done
gl=$(find gl4es objs/gl4es -name libGL.a -print -quit)
"$cxx" -static-libstdc++ objs/host/*.o "$gl" -Lprefix/lib -ltheoradec -lvorbisfile -lvorbis -logg \
    -Lobjs/unicorn -lunicorn -lEGL -landroid -llog -ldl -lm '-Wl,-rpath,$ORIGIN' -o "$out/libdidj_run.so"
cp objs/unicorn/libunicorn.so "$out/libdidj_unicorn.so"
"$tool/llvm-strip" --strip-unneeded "$out/"*.so
patchelf --replace-needed libunicorn.so libdidj_unicorn.so "$out/libdidj_run.so"
patchelf --set-soname libdidj_unicorn.so "$out/libdidj_unicorn.so"
cp didjemu/LICENSE "$notices/didjemu.txt"
cp gl4es/LICENSE "$notices/gl4es.txt"
cp unicorn/COPYING* "$notices/"
for lib in ogg vorbis theora; do cp "$lib/COPYING" "$notices/$lib.txt"; done
