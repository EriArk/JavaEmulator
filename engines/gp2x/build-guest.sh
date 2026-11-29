#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
set -eu
: "${GP2X_WORK:?Directory containing the Linux 6.1.193 source tree, BusyBox and Alpine QEMU dependencies}"
: "${ANDROID_NDK_HOME:?Android NDK root}"
engine=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
project=$(dirname "$(dirname "$engine")")
work=$(cd "$GP2X_WORK" && pwd)
kernel="$work/linux-6.1.193"
cp "$engine/guest/gp2x_devices.c" "$kernel/drivers/misc/"
if ! grep -qxF 'obj-y += gp2x_devices.o' "$kernel/drivers/misc/Makefile"; then
    printf '\nobj-y += gp2x_devices.o\n' >> "$kernel/drivers/misc/Makefile"
fi
if ! patch -R --dry-run -s -d "$kernel" -p1 < "$engine/guest/wiz-evdev.patch" >/dev/null 2>&1; then
    patch -d "$kernel" -p1 < "$engine/guest/wiz-evdev.patch"
fi
make -C "$kernel" ARCH=arm LLVM=1 versatile_defconfig
"$kernel/scripts/config" --file "$kernel/.config" -e AEABI -e OABI_COMPAT -e BLK_DEV_INITRD -e RD_GZIP \
    -e DEVTMPFS -e PROC_FS -e SYSFS -e TMPFS -e PCI -e PCI_VERSATILE -e VIRTIO_MENU -e VIRTIO_PCI \
    -e VIRTIO_PCI_LEGACY -e VIRTIO_BLK -e VIRTIO_CONSOLE -e EXT4_FS -e OVERLAY_FS \
    -e FB -e FB_VIRTUAL -e INPUT_JOYDEV -e INPUT_EVDEV -e INPUT_MISC -e INPUT_UINPUT -e VFP -e ARM_FPU_EMU -d MODULES -d DRM -d SOUND -d USB_SUPPORT -d DEBUG_INFO
make -C "$kernel" ARCH=arm LLVM=1 olddefconfig
make -C "$kernel" ARCH=arm LLVM=1 -j"${JOBS:-4}" zImage dtbs
"${GUEST_CC:-arm-linux-gnueabi-gcc}" -march=armv5te -mfloat-abi=soft -std=c11 -static -O2 \
    -Wall -Wextra -Werror "$engine/guest/display.c" -o "$work/display"
if [ ! -f "$work/card.qcow2" ]; then
    truncate -s 32M "$work/empty.ext4"
    mkfs.ext4 -q -F -O '^metadata_csum_seed,^orphan_file' "$work/empty.ext4"
    qemu-img convert -f raw -O qcow2 "$work/empty.ext4" "$work/card.qcow2"
fi
python3 "$engine/prepare.py" "$work"
if [ -n "${WIZ_SDK:-}" ] || [ -n "${WIZ_FIRMWARE_LIB:-}" ]; then
    python3 "$engine/wiz-libs.py" "${WIZ_SDK:?Directory containing the unpacked GPH SDK}" "$project/build/gp2x/assets/gp2x/wiz.img" "${WIZ_FIRMWARE_LIB:?Wiz firmware lib directory}"
fi
if [ -n "${CAANOO_ROOTFS:-}" ]; then
    python3 "$engine/wiz-libs.py" --caanoo "$project/build/gp2x/assets/gp2x/caanoo.img" "$CAANOO_ROOTFS"
fi
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang" -O2 \
    -Wall -Wextra -Werror "$engine/launch.c" -o "$project/build/gp2x/jniLibs/arm64-v8a/libgp2x_launch.so"
