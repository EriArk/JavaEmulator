#!/bin/sh
# Set CC to the Android ARM64 NDK clang wrapper, and run after configuring mtools.
set -eu
: "${CC:?Set CC to aarch64-linux-android29-clang}"
: "${MTOOLS_SRC:?Path to configured mtools 4.0.49 sources}"
: "${LIBRETRO_INCLUDE:?Directory containing libretro.h}"
out=$(realpath "$1")
here=$(dirname "$(realpath "$0")")
# Android extracts executables under lib*.so names. Accept that name for tool dispatch.
if ! grep -q 'libgeomtools.so' "$MTOOLS_SRC/mtools.c"; then
    sed -i 's/!strcasecmp(name, "mtools"))/(!strcasecmp(name, "mtools") || !strcasecmp(name, "libgeomtools.so")))/' "$MTOOLS_SRC/mtools.c"
fi
# Android iconv lacks OEM 850. Use mtools' built-in DOS code page tables.
sed -i 's/^#define HAVE_ICONV_H 1$/\/\* #undef HAVE_ICONV_H \*\//' "$MTOOLS_SRC/config.h"
make -C "$MTOOLS_SRC" -W charsetConv.c -W codepages.c -j2 mtools
cp "$MTOOLS_SRC/mtools" "$out/libgeomtools.so"
"$CC" -O2 -I"$LIBRETRO_INCLUDE" "$here/runner.c" -L"$out" -l:libretro.so -laaudio -Wl,-rpath,'$ORIGIN' -o "$out/libgeosrunner.so"
