#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Server only. Mount /src and /inputs read-only, and a fresh volume at /work.
set -eu
export LC_ALL=C TZ=UTC SOURCE_DATE_EPOCH=1797552000 PYTHONDONTWRITEBYTECODE=1
# decodetree.py emits independent assignments in Python set iteration order.
export PYTHONHASHSEED=0
export PIP_NO_INDEX=1 PIP_DISABLE_PIP_VERSION_CHECK=1 GIT_TERMINAL_PROMPT=0 GIT_ALLOW_PROTOCOL=
export HOME=/work/home
umask 022
cd /work
mkdir home out
src=/src/engines/pmb887x/portable
echo '81d993dcc2d1dc11eeca10f673fc1f1281c8ac374ae32fafe30b0ca46a3115f8  /src/engines/gp2x/launch.c' | sha256sum -c -
if [ "$#" = 2 ]; then
    python3 -B /src/tools/pmb887x-probe/kit.py restore "$1" "$2" /work/inputs
    inputs=/work/inputs
elif [ "$#" = 0 ]; then
    inputs=/inputs
else
    echo 'Expected a source ZIP and SHA-256 or a read-only /inputs directory' >&2
    exit 2
fi
python3 -B "$src/sources.py" prepare "$inputs" /work/clean
dpkg-query -W -f='${binary:Package}\t${Version}\t${source:Package}\t${source:Version}\n' > packages.tsv
cd out
# configure otherwise infers a prefixed pkg-config from --cross-prefix.
export PKG_CONFIG=pkg-config PKG_CONFIG_PATH=
export PKG_CONFIG_LIBDIR=/usr/lib/aarch64-linux-gnu/pkgconfig:/usr/share/pkgconfig
for compiler in aarch64-linux-gnu-gcc aarch64-linux-gnu-g++; do
    if [ "$("$compiler" -dumpmachine)" != aarch64-linux-gnu ]; then
        echo "Expected an AArch64 Linux target for $compiler" >&2
        exit 1
    fi
done
for package in glib-2.0 pixman-1 zlib; do
    if [ "$(pkg-config --variable=libdir "$package")" != /usr/lib/aarch64-linux-gnu ]; then
        echo "Missing ARM64 pkg-config metadata for $package" >&2
        exit 1
    fi
done
python3 -B /src/tools/pmb887x-probe/configure.py ../clean/qemu
ninja -t commands qemu-system-arm > pmb-commands.txt
ninja -t inputs qemu-system-arm > pmb-inputs.txt
ninja -j1 qemu-system-arm
aarch64-linux-gnu-gcc -O2 -c /src/engines/gp2x/launch.c -o parent.o
aarch64-linux-gnu-gcc -static -Wl,-z,max-page-size=65536 parent.o -o parent
python3 -B /src/tools/pmb887x-probe/check.py /work/clean/stage --pack qemu-system-arm parent
