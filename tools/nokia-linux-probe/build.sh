#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run from the project root. No downloads or edits to the shared source kit.
set -euo pipefail
if [[ -f build/continuation-1229/environment ]]; then
    source build/continuation-1229/environment
else
    cold_job() { nice -n 18 "$@"; }
fi
mobile=engines/gp2x/mobile
portable=engines/gp2x/portable
stb=${ABYSSME_NOKIA_STB:-"$PWD/build/gp2x-portable/sources/stb"}
out=build/continuation-nokia
mkdir -p "$out/obj" "$out/tmp"
export TMPDIR="$PWD/$out/tmp"
cold_job bash -ec 'cd "$1"; sha256sum -c "$2"' _ "$stb" "$PWD/$mobile/stb.sha256"
cat "$mobile/NOTICE.txt" "$stb/LICENSE" > "$out/nokia-notice.txt"
common=(-O1 -DNDEBUG -fPIC -fvisibility=hidden -ffunction-sections -fdata-sections
        -I"$portable" -Iengines/arm/sky -isystem "$stb")
objects=()
for file in "$portable"/{codecs.c,video.cpp,audio.cpp,files.cpp,machine.cpp,abi.cpp,devices.cpp,storage.cpp} "$mobile"/*.cpp; do
    [[ -f "$file" ]] || continue
    obj="$out/obj/${file##*/}.o"
    objects+=("$obj")
    deps=("$file" "$portable/guest.h" "$portable/runtime.h" engines/arm/sky/arm.h "$0")
    if [[ $file = "$mobile"/* ]]; then deps+=("$mobile"/*.h); fi
    if [[ $file = *.c ]]; then
        compiler=("${CC:-cc}" -std=gnu11 -O0)
        deps+=("$stb/stb_image.h" "$stb/stb_vorbis.c")
    else
        compiler=("${CXX:-c++}" -std=c++17 -Wall -Wextra -Werror)
    fi
    for dep in "${deps[@]}"; do
        if [[ ! -e $obj || $dep -nt $obj ]]; then
            echo "Compiling $file"
            cold_job "${compiler[0]}" "${common[@]}" "${compiler[@]:1}" -c "$file" -o "$obj.tmp"
            mv "$obj.tmp" "$obj"
            break
        fi
    done
done
if [[ ${1:-} == objects ]]; then exit 0; fi
cold_job "${CXX:-c++}" -shared -Wl,--gc-sections,-z,defs,--version-script="$mobile/exports.map" \
    "${objects[@]}" -lz -lm -o "$out/libnokia_linux.so"
