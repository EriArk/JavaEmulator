#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline, single-job native build for a clean Linux server workspace.
set -euo pipefail
export LC_ALL=C SOURCE_DATE_EPOCH=946684800
unset CPATH C_INCLUDE_PATH CPLUS_INCLUDE_PATH LIBRARY_PATH
here=$(dirname "$(realpath "$0")")
repo=$(realpath "$here/../../..")
sources=$(realpath "${1:?Pass the selected source directory}")
out=$(realpath -m "${2:-$repo/build/nokiageos-portable}")
target=${3:-android}
if [[ -e $out || -L $out ]]; then
    echo "Use a new output directory. Found $out" >&2
    exit 1
fi
case "$target" in
    android)
        : "${ANDROID_NDK_HOME:?Select the Linux NDK r28c installation}"
        grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*28\.2\.13676358[[:space:]]*$' "$ANDROID_NDK_HOME/source.properties"
        bin=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin
        cc=$bin/aarch64-linux-android29-clang
        cxx=$bin/aarch64-linux-android29-clang++
        libs=(-static-libstdc++ -laaudio -llog -ldl -lm -Wl,-z,max-page-size=16384)
        runner=jniLibs/arm64-v8a/libnokiageos_run.so
        ;;
    host)
        [[ $(uname -m) == x86_64 ]]
        cc=gcc
        cxx=g++
        libs=(-lm -pthread)
        runner=host-runner
        ;;
    *) echo "Supported targets are android and host" >&2; exit 1 ;;
esac
mkdir -p "$(dirname "$out")"
work=$(mktemp -d "$(dirname "$out")/.nokiageos-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
python3 -B "$here/prepare.py" prepare "$sources" "$work/src"
cd "$work"
mkdir -p stage/assets/{nokiageos,licenses} "stage/$(dirname "$runner")"
as --32 "$here/boot16.S" -o boot.o
objcopy -O binary --only-section=.text boot.o stage/assets/nokiageos/boot16.bin
cp src/nokiageos-portable.txt stage/assets/licenses/
# Consume the same unit list, include order and feature switches checked by plan.py.
mapfile -t defines < src/defines.list
flags=(-O2 -fPIE -fno-strict-aliasing -ffunction-sections -fdata-sections "${defines[@]}"
       -include retro_endianness.h
       "-ffile-prefix-map=$repo=." "-ffile-prefix-map=$work=.")
while IFS= read -r directory; do
    if [[ $directory == local/* ]]; then directory=$here/${directory#local/}; fi
    flags+=("-I$directory")
done < src/includes.list
if [[ $target == host ]]; then flags+=(-DGEOS_HOST); fi
objects=()
compile_unit() {
    local file=$1 object="unit-${#objects[@]}.o"
    if [[ $file == *.cpp ]]; then
        "$cxx" -std=gnu++14 "${flags[@]}" -c "$file" -o "$object"
    else
        "$cc" -std=gnu11 "${flags[@]}" -c "$file" -o "$object"
    fi
    objects+=("$object")
}
while IFS= read -r path; do
    if [[ $path == local/* ]]; then path=$here/${path#local/}; fi
    compile_unit "$path"
done < "src/$target.list"
linker=("$cxx")
if [[ $target == android ]]; then linker=(python3 -B "$repo/tools/portable-distribution/ndk.py" "$cxx"); fi
"${linker[@]}" -pie -Wl,--no-undefined,--gc-sections,-z,text,-z,relro,-z,now,-z,noexecstack,--build-id=sha1 \
    -Wl,--export-dynamic-symbol=abyssme_nokiageos_portable_v1 \
    "${objects[@]}" "${libs[@]}" -o "stage/$runner"
if [[ $target == android ]]; then
    python3 -B "$repo/tools/nokiageos-probe/check.py" stage --readelf "$bin/llvm-readelf"
fi
mv -T stage "$out"
