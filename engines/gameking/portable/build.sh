#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
port=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$port/../../.." && pwd)
dest="$root/build/gameking-portable"
mkdir -p "$dest"
work=$(mktemp -d "$dest/work-XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
case "${1:-}" in
    host)
        cc=${CC:-cc}
        cxx=${CXX:-c++}
        ;;
    android)
        bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
        cc="$bin/aarch64-linux-android29-clang"
        cxx="$cc++"
        ;;
    *) echo "Usage: bash engines/gameking/portable/build.sh host|android" >&2; exit 2 ;;
esac
src="$dest/sources"
python3 "$port/prepare.py" "$src" --build "$work" --notice "$work/gameking-portable.txt"
flags=(-O3 -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden)
luna="$work/lunasvg"
svg=(-DLUNASVG_BUILD_STATIC -DPLUTOVG_BUILD_STATIC -DLUNASVG_DISABLE_LOAD_SYSTEM_FONTS
     -DPLUTOVG_DISABLE_FONT_FACE_CACHE_LOAD -I"$luna/include" -I"$luna/plutovg/include")
cxxflags=("${flags[@]}" -std=c++17 -I"$work" -I"$src/maestro/src")
for path in "$luna"/plutovg/source/*.c; do
    "$cc" "${flags[@]}" -std=gnu11 "${svg[@]}" -c "$path" -o "$work/${path##*/}.o"
done
for path in "$luna"/source/*.cpp "$port/segments.cpp"; do
    "$cxx" "${cxxflags[@]}" "${svg[@]}" -c "$path" -o "$work/${path##*/}.o"
done
for unit in upd7810 upd7810_opcodes upd7810_table; do
    "$cxx" "${cxxflags[@]}" -c "$src/maestro/src/cpu/$unit.cpp" -o "$work/maestro-$unit.o"
    "$cxx" "${cxxflags[@]}" -c "$work/epoch/$unit.cpp" -o "$work/epoch-$unit.o"
done
"$cxx" "${cxxflags[@]}" -c "$src/maestro/src/machine.cpp" -o "$work/maestro-machine.o"
"$cc" "${flags[@]}" -std=gnu11 -I"$work/st2204" -c "$port/core65.c" -o "$work/core65.o"
for unit in sm8521 audio; do
    "$cc" "${flags[@]}" -std=gnu11 -c "$src/cub/src/$unit.c" -o "$work/gamecom-$unit.o"
done
"$cxx" "${cxxflags[@]}" -I"$src/cub/src" -c "$port/gamecom.cpp" -o "$work/gamecom.o"
for unit in epoch hartung timetop microvision brick sharp; do
    "$cxx" "${cxxflags[@]}" -c "$port/$unit.cpp" -o "$work/$unit.o"
done
for unit in audio cpu io video vsmile; do
    "$cxx" "${cxxflags[@]}" -c "$port/vsmile/$unit.cpp" -o "$work/vsmile-$unit.o"
done
for unit in audio cpu flash io leapster storage; do
    "$cxx" "${cxxflags[@]}" -c "$port/leapster/$unit.cpp" -o "$work/leapster-$unit.o"
done
name=libabyssgameking_portable.so
link=(-shared -Wl,--gc-sections,-z,defs,-soname,"$name")
if [[ $1 == host ]]; then
    "$cxx" "${cxxflags[@]}" -fvisibility=default -c "$port/machine.cpp" -o "$work/machine.o"
    "$cxx" "${link[@]}" "$work"/*.o -lz -lm -o "$work/$name"
    # Exercise each LCD core in isolation, then use the real renderer through the shared API.
    for test in microvision brick sharp segments; do
        objects=("$work/$test.o")
        if [[ $test == segments ]]; then objects=("$work"/*.cpp.o "$work"/*.c.o); fi
        "$cxx" "${cxxflags[@]}" -I"$port" "$root/tools/gameking-probe/test-$test.cpp" \
            "${objects[@]}" -lm -o "$work/test-$test"
        "$work/test-$test"
    done
    python3 -B "$root/tools/gameking-probe/test.py" --lib "$work/$name"
    python3 -B "$root/tools/gameking-probe/test_gamecom.py" --lib "$work/$name"
    "$cxx" "${cxxflags[@]}" -I"$port" "$root/tools/gameking-probe/test-vsmile.cpp" \
        -L"$work" -labyssgameking_portable -Wl,-rpath,"$work" -o "$work/test-vsmile"
    "$work/test-vsmile" create "$work/vsmile"
    "$work/test-vsmile" restore "$work/vsmile"
    "$cxx" "${cxxflags[@]}" -I"$port" "$root/tools/leapster-probe/dispatch.cpp" \
        -L"$work" -labyssgameking_portable -Wl,-rpath,"$work" -lz -o "$work/test-leapster"
    "$work/test-leapster" create "$work/leapster"
    "$work/test-leapster" restore "$work/leapster"
    mv "$work/$name" "$dest/$name"
    mv "$work/gameking-portable.txt" "$dest/"
else
    "$cxx" "${cxxflags[@]}" -c "$port/machine.cpp" -o "$work/machine.o"
    "$cc" "${flags[@]}" -c "$port/frontend.c" -o "$work/frontend.o"
    python3 -B "$root/tools/portable-distribution/ndk.py" \
        "$cxx" "${link[@]}" -static-libstdc++ -Wl,-z,max-page-size=16384 "$work"/*.o \
            -laaudio -llog -lz -lm -o "$work/$name"
    mkdir -p "$dest/jniLibs/arm64-v8a" "$dest/assets/licenses"
    mv "$work/gameking-portable.txt" "$dest/assets/licenses/"
    mv "$work/$name" "$dest/jniLibs/arm64-v8a/$name"
fi
