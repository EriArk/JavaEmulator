#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Create a new, isolated Linux archive. No installed engine is used.
set -eu
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
out=${1:?Pass a new build directory}
shift
case "$*" in
    '') ;;
    --ubsan) set -- -fsanitize=undefined -fno-sanitize-recover=undefined ;;
    *) echo 'Expected a new build directory and optional --ubsan' >&2; exit 2 ;;
esac
mkdir "$out"
python3 -B "$here/../arm/sky/prepare.py" "$out/sky"
# arm7.h declares an unused static disassembler with no definition.
"${CC:-cc}" -std=c11 -fPIC -fwrapv -pthread -Wall -Wextra -Werror -Wno-unused-function \
    "$@" -isystem "$out/sky/src" -c "$here/sky.c" -o "$out/sky.o"
"${AR:-ar}" rcs "$out/libwince_sky.a" "$out/sky.o"
cp "$out/sky/LICENSE" "$out/SkyEmu-MIT.txt"
