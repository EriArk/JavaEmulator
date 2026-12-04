#!/usr/bin/env bash
set -eu
src=$(realpath "${1:?Pass the pinned gw-libretro checkout}")
out=$(realpath -m "${2:-build/gamewatch}")
here=$(cd "$(dirname "$0")" && pwd)
cc="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
libs="$out/jniLibs/arm64-v8a"
mkdir -p "$libs"
if ! git -C "$src" apply --reverse --check "$here/android.patch" 2>/dev/null; then
    git -C "$src" apply "$here/android.patch"
fi
if ! git -C "$src" apply --reverse --check "$here/cabinet-touch.patch" 2>/dev/null; then
    git -C "$src" apply "$here/cabinet-touch.patch"
fi
if ! git -C "$src" apply --reverse --check "$here/session-cleanup.patch" 2>/dev/null; then
    git -C "$src" apply "$here/session-cleanup.patch"
fi
# The core embeds its Lua helpers as C headers. Regenerate only the two changed helpers.
python3 - "$src/gwlua/lua" <<'PYTHON'
from pathlib import Path
import sys
for name in ("compatinit", "system"):
    directory = Path(sys.argv[1])
    source = (directory / (name + ".lua")).read_bytes()
    symbol = "gwlua_lua_" + name + "_lua"
    rows = [", ".join(str(b) for b in source[i:i+24]) for i in range(0, len(source), 24)]
    header = f"const unsigned char {symbol}[] = {{\n" + ",\n".join(rows) + "\n};\n"
    header += f"const unsigned int {symbol}_len = {len(source)};\n"
    target = directory / (name + ".h")
    if target.read_text() != header:
        target.write_text(header)
        (directory.parent / "functions.o").unlink(missing_ok=True)
PYTHON
make -C "$src" -f Makefile.libretro -j"${JOBS:-4}" platform=unix CC="$cc" TARGET=libabyssgwcore.so \
    LDFLAGS="-Wl,-soname,libabyssgwcore.so -Wl,-z,max-page-size=16384" all
cp "$src/libabyssgwcore.so" "$libs/"
"$cc" -O2 -std=gnu11 -shared -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$here/native/frontend.c" -L"$libs" -labyssgwcore -laaudio -llog -o "$libs/libabyssgamewatch.so"
