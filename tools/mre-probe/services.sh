#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
lib=${MRE_LIB:-"$root/build/mre-portable/libabyssmre_portable.so"}
build=$(cd "$(dirname "$lib")" && pwd)
tmp=$(mktemp -d "${TMPDIR:-$build}/check-XXXXXXXX")
trap 'rm -r -- "$tmp"' EXIT
mkdir -p "$tmp/test/fs/"{c,e} "$tmp/outside"
echo original > "$tmp/outside/file"
ln -s "$tmp/outside/file" "$tmp/test/fs/c/link"
ln -s "$tmp/outside" "$tmp/test/fs/e/link"
"${CC:-cc}" -std=gnu11 -O2 -Wall -Wextra -Werror -I"$root/engines/mre/portable" \
    "$root/tools/mre-probe/test-services.c" -Wl,-rpath,"$build" "$build/$(basename "$lib")" -o "$tmp/check"
"$tmp/check" "$tmp/test"
test "$(cat "$tmp/outside/file")" = original
