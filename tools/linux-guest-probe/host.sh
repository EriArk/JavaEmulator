#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# One short step per invocation, so the caller can share a CPU lock.
set -euo pipefail
if [[ $# != 4 || ( $1 != zaurus && $1 != didj ) ]]; then
    echo 'Usage: bash host.sh PLATFORM PREPARED OUT STEP' >&2
    exit 2
fi
probe=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$probe/../.." && pwd)
engine="$root/engines/$1"
src=$(cd "$2/sources" && pwd)
mkdir -p "$3"
out=$(cd "$3" && pwd)
step=$4
export TMPDIR="$out"
cd "$out"
identity="abyssme_${1}_portable_v1"
verify_identity() {
    LC_ALL=C readelf -W --dyn-syms "$1" | grep -E "OBJECT +GLOBAL +DEFAULT +[0-9]+ +$identity$"
}
if [[ $1 == zaurus ]]; then
    core="$src/frond/core/src"
    flags=(-std=c++20 -O0 -DABYSSME_ZAURUS_PORTABLE -D_FILE_OFFSET_BITS=64
           -iquote"$core/uarm/uarm" -iquote"$core/uarm" -iquote"$core/uarm/native"
           -iquote"$core/common" -iquote"$core/common/zip" -iquote"$engine")
    case "$step" in
        miniz) cc -std=gnu11 -O0 -c "$core/common/zip/miniz.c" -o miniz.o ;;
        TarStream|Ext3Writer|Fat32Writer|ZaurusCf)
            c++ "${flags[@]}" -c "$core/common/storage/$step.cpp" -o "$step.o" ;;
        disk)
            c++ "${flags[@]}" "$probe/zaurus.cpp" miniz.o TarStream.o Ext3Writer.o Fat32Writer.o ZaurusCf.o -o disk-test
            python3 -B "$probe/disk.py" ./disk-test "$out" ;;
        Chunk|ChunkProbe) c++ "${flags[@]}" -c "$core/common/savestate/$step.cpp" -o "$step.o" ;;
        Logging) c++ "${flags[@]}" -c "$core/common/Logging.cpp" -o Logging.o ;;
        offline) c++ "${flags[@]}" -c "$engine/portable/offline.cpp" -o offline.o ;;
        nand)
            c++ "${flags[@]}" -ffunction-sections -fdata-sections -Wl,--gc-sections \
                "$probe/nand.cpp" "$core/uarm/uarm/spitz_nand.cpp" -o nand-test
            ./nand-test ;;
        checkpoint)
            c++ "${flags[@]}" "$probe/checkpoint.cpp" Chunk.o ChunkProbe.o Logging.o offline.o \
                "-Wl,--export-dynamic-symbol=$identity" -o checkpoint-test
            verify_identity checkpoint-test
            ./checkpoint-test ;;
        runner) c++ "${flags[@]}" -fsyntax-only "$engine/runner.cpp" ;;
        soc) c++ "${flags[@]}" -fsyntax-only "$core/uarm/uarm/soc_PXA.cpp" ;;
        *) echo "Unknown Zaurus step $step" >&2; exit 2 ;;
    esac
else
    sky="$root/engines/arm/sky"
    guest="$src/didjemu/src"
    flags=(-std=c++17 -O0 -DABYSSME_DIDJ_PORTABLE -include algorithm -include cstring -include cstdlib
           -I"$guest" -I"$sky" -I"$src/ogg/include" -I"$src/vorbis/include" -I"$src/theora/include"
           -I"$src/gl4es/include" -DEGL_NO_X11)
    case "$step" in
        sky) cc -std=gnu11 -O0 -I"$src/sky/src" -c "$sky/arm.c" -o sky.o ;;
        cpu) c++ "${flags[@]}" -c "$engine/portable/cpu.cpp" -o cpu.o ;;
        emu|threads|linux|loader) c++ "${flags[@]}" -c "$guest/$step.cpp" -o "$step.o" ;;
        host) c++ "${flags[@]}" -fsyntax-only "$engine/native/host.cpp" ;;
        main|hle_audio|hle_video|hle_gles|hle_ldso) c++ "${flags[@]}" -fsyntax-only "$guest/$step.cpp" ;;
        run)
            c++ "${flags[@]}" "$probe/didj.cpp" cpu.o emu.o linux.o loader.o sky.o threads.o \
                "-Wl,--export-dynamic-symbol=$identity" -o didj-test
            verify_identity didj-test
            dir=$(mktemp -d "$out/test.XXXXXXXX")
            trap 'rm -rf "$dir"' EXIT
            mkdir "$dir/overlay"
            python3 -B "$probe/guest.py" "$dir/app"
            timeout 10 ./didj-test "$dir/app" "$dir/overlay" write
            timeout 10 ./didj-test "$dir/app" "$dir/overlay" restore ;;
        *) echo "Unknown Didj step $step" >&2; exit 2 ;;
    esac
fi
