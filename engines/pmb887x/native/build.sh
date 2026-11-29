#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Run in the cross container, with the repository at /src and its build cache at /work.
set -eu
cd /work
mkdir -p home
export HOME=/work/home
fetch() {
    dir=$1
    archive="$dir.tgz"
    if ! test -f "$archive"; then
        curl -fLsS --retry 3 "https://codeload.github.com/$2/tar.gz/$3" -o "$archive.new"
        mv "$archive.new" "$archive"
    fi
    echo "$4  $archive" | sha256sum -c -
    if ! test -f "$dir/.source-$3"; then
        mkdir -p "$dir"
        tar -xzf "$archive" -C "$dir" --strip-components=1
        touch "$dir/.source-$3"
    fi
}
fetch qemu Azq2/qemu-pmb887x 96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9 d2c90bd5ed145b3acf43a8924edbf9f11b508a39bce4e626c5512517ddf6b2fb
fetch bsp Azq2/pmb887x-dev e0a593722cf0a4e7a6e138fba308e26de0742f2a dadf34ddd6b873a82592064193defa17d43b72b5186510d479dcf656e8fc9be7
fetch launcher siemens-mobile-hacks/pmb887x-emu ef7555cf19859990fdd2eb4aef6e3124c6ace974 38b7144243a840b773b99ba45859a803216ca93be23246f041a97701322521f1
printf '%s\n' CONFIG_PMB887X=y > qemu/configs/devices/arm-softmmu/abyssme.mak
mkdir -p out
cd out
export PKG_CONFIG_LIBDIR=/usr/lib/aarch64-linux-gnu/pkgconfig:/usr/share/pkgconfig
if ! test -s build.ninja; then
    ../qemu/configure --target-list=arm-softmmu --cross-prefix=aarch64-linux-gnu- \
        --cc=aarch64-linux-gnu-gcc --cxx=aarch64-linux-gnu-g++ --host-cc=gcc \
        --disable-werror --disable-docs --with-devices-arm=abyssme --without-default-features \
        --enable-tcg --enable-vnc --enable-pixman --enable-fdt=system --audio-drv-list= \
        --disable-tools -Doptimization=1
fi
ninja -j1 qemu-system-arm
cd /work
python3 /src/engines/pmb887x/stage_runtime.py out/qemu-system-arm /usr/lib/aarch64-linux-gnu bsp/lib/data/board stage
aarch64-linux-gnu-gcc -O2 -static -s /src/engines/gp2x/launch.c -o stage/jniLibs/arm64-v8a/libpmb_parent.so
cp qemu/pc-bios/keymaps/en-us stage/assets/pmb887x/
mkdir -p stage/assets/licenses/pmb887x
cp qemu/LICENSE qemu/COPYING stage/assets/licenses/pmb887x/
cp bsp/LICENSE stage/assets/licenses/pmb887x/board-MIT
g++ -std=c++17 -O1 -Ilauncher/src/siemens /src/engines/pmb887x/native/reference.cpp launcher/src/siemens/otp.cpp -o reference-profile
# These constants describe the upstream virtual phone. No handset dump is read by the builder.
sed -nE 's/^static constexpr char DEFAULT_(ESN|IMEI)\[\] = "([^"]+)";/\1 \2/p' launcher/src/main.cpp |
    ./reference-profile > stage/assets/pmb887x/reference.properties
