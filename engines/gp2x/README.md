# GamePark handhelds

## Standalone ARM host

For the optional debug variant select `-Pgp2xProbe=true -Pgp2xCore=portable`.
This selects GP2X F100, GP2X Wiz and Caanoo. Each shelf retains its own
importer, controls, artwork, game directory and save location. Use the
matching handheld edition of a game. ZIPs can contain a GPE or a launcher
with one relative ARM program. Launcher commands never run on the host.
See the [Linux checks and limitations](../../docs/checks/2026-12-29-gamepark-portable.md).

The [input manifest](portable/prepare.py) verifies the interpreter, image
and audio sources and their notices. Use a fresh staging directory. For an
offline build, point `ABYSSME_GP2X_SOURCES` at the five verified files under
`build/portable/gp2x/`. Without it, preparation downloads pinned source files.
The Android build belongs on the [remote builder](../../docs/REMOTE_BUILDS.md).
The Linux host can run the original diagnostic program independently.

```sh
bash engines/gp2x/portable/build.sh host
python3 -B tools/gp2x-probe/check.py build/gp2x-portable/host/libabyssgp2x_portable.so
```

The portable player stores files in `gph.files` and a manual checkpoint in
`slot.gphstate`. A supported `sd.qcow2` can supply in-game files once.
The player keeps the original card intact and records its digest in
`gph.legacy`. Keep those files together when backing up. Later card
changes or conflicting saves stop the launch.

On first open the standalone GamePark player can [recover a supported
ext4 journal](../../docs/checks/2027-01-01-gamepark-recovery.md) on a
private copy in memory. If no in-game files are present, **Back to library**
leaves the save set alone. **Start a new game** starts a separate portable
save after checking the original again. Only the original engine can
resume a QEMU checkpoint. The [transfer limits and offline procedure](../../docs/checks/2026-12-30-gamepark-saves.md)
still apply to unsupported cards. Never attempt a repair on the original.

For **Xump v1.00 on Wiz**, confirm **EXIT** in the game's own menu after
entering a high score or changing options. The game writes its files at
that point. **CONTINUE** starts the saved level with a fresh score and lives.
Use a manual checkpoint to resume a move. See the [Wiz progress check](../../docs/checks/2026-12-30-gamepark-progress.md)
and the [Caanoo comparison](../../docs/checks/2026-12-30-caanoo-level.md).

## Standalone phone players

Use `-Pgp2xProbe=true -Pgp2xCore=portable` on ARM64 debug builds.
Select `-PnokiaCore=portable` and/or `-PmotoCore=portable`. The shared host
retains the shelf IDs, control profiles, library cards and data directories.
Each switch selects its own Java adapter, native library, notices and
device artwork. The standalone route never starts a private Linux guest.
The [phone importer](../../docs/checks/2026-12-30-phone-saves.md) can
transfer supported in-game files from the original virtual disk. Keep
`sd.qcow2`, `phone.legacy` and the standalone files together in backups.
Changes to the original disk or conflicting saves stop startup. QEMU
checkpoints still need the original engine.

After preparing the GamePark sources, build the chosen players offline.

```sh
bash engines/gp2x/mobile/build.sh android
bash engines/gp2x/motorola-portable/build.sh android
python3 -B tools/portable_cores.py verify --staged --core gp2x --core nokia --core moto
```

The example verifies both. Omit the unselected player from the check when
testing only one. Both scripts accept `ABYSSME_GP2X_SOURCES` and default
to `build/gp2x-portable/sources`. Supported applications, input limits and
host checks are documented for [Maemo and MeeGo](../../docs/checks/2026-12-29-nokia-linux.md)
and [MotoEZX and MotoMAGX](../../docs/checks/2026-12-29-moto-portable.md).

## Original GP2X F100 private host

The optional ARM64 development target uses `-Pgp2xProbe=true`. It boots an ARM Linux guest in QEMU, imports the game archive into its initial ramdisk and gives each game a separate writable SD image. GP2X processes and their launcher scripts run inside the guest. The host exposes the virtual disk and two virtio serial ports. Video, buttons and PCM pass over those ports. The Linux guest supplies the original ARM syscall ABI and LinuxThreads semantics used by statically linked GP2X games. The runtime has no firmware picker requirement.

The peripheral companion models the MMSP2 timer, the 320 × 240 RGB565 layer, a subset of blitter copy/fill operations, the directional and face buttons and OSS audio. Dynamically linked games that require additional GP2X system libraries, indexed-colour scanout, ARM940 code and F200 touch need further work. Wiz and Caanoo have a different SoC.

## Staging the private build

Use an ARM64 build of Alpine 3.22 QEMU System ARM (tested with 10.0.0-r1), its musl loader and runtime libraries in `$GP2X_WORK/machine/`, with their SONAME links. Supply Linux 6.1.193 sources in `$GP2X_WORK/linux-6.1.193/` and the armel static BusyBox in `$GP2X_WORK/guest-tools/bin/busybox` (tested with Debian 1.35.0-4+deb12u1+b1). Run `build-guest.sh` with the Android NDK, LLVM, GNU make, bison, flex, an ARMv5 soft-float static Linux C toolchain, e2fsprogs and qemu-img. Build the private combined APK with the other existing platform flags. Package no games with the app. The internal snapshot and SD changes share the game's QCOW2 image, which is included in the usual library backup.

[Linux sources](https://www.kernel.org/) · [QEMU sources](https://www.qemu.org/download/) · [Alpine package](https://pkgs.alpinelinux.org/package/v3.22/community/aarch64/qemu-system-arm) · [BusyBox](https://busybox.net/) · [MMSP2 developer references](https://www.gp2x.dev/) · [Game fixture](https://www.retroguru.com/xump/)

## GP2X Wiz

The same private ARM64 host can add the Wiz as a separate platform. Its boot overlay contains the original ARM Linux loader and shared libraries for SDL, image loading, music and touchscreen input. The console uses fbdev with page panning, the Pollux timer and vertical blank, the guest OSS mixer and the Wiz GPIO layout. The touchscreen is a Linux input device with the event protocol version expected by the original tslib. Android touch zones and per-game profiles operate through the shared handheld screen.

To stage the Wiz overlay, set `WIZ_SDK` to the unpacked `GPH_SDK` directory of the GPH 10.02 Linux SDK and `WIZ_FIRMWARE_LIB` to the extracted Wiz 1.2.6 root filesystem’s `lib` directory before running the guest build. Only the library dependencies selected by `wiz-libs.py` and the raw tslib input module are copied. The tested SDK archive has SHA-256 `c0945d5a0ebe1ac75fe0046c1bc80e15be7286cd8ac3accf3f89c6c816d45988`. The firmware archive has SHA-256 `28bd17f356b2f4ec7c4e0710e2320591c03192c3d18d961ad30fc916e0d69574`. The private APK exposes Wiz when its separate boot overlay has been staged. [SDK and firmware mirror](https://github.com/steward-fu/website/releases/tag/wiz) · [Game checks](../../docs/checks/2026-11-29-wiz.md)

## Caanoo

Set `CAANOO_ROOTFS` to the unpacked Caanoo firmware root when building the private guest. The overlay stages the EABI loader and the selected libraries from version 1.6.1. The firmware ZIP used in testing has SHA-256 `ce4a07ce9a4ad05c3bc9ca31a7f7d117a9cebf2cabc776410db343f85e9ed31a`. The Caanoo uses the shared framebuffer, touchscreen and sound devices, plus a Linux joystick with analog X/Y axes. The Android D-pad supplies full axis deflection for handhelds without sticks. Mapped stick directions and touch zones take precedence over native analog input. See the [device checks](../../docs/checks/2026-11-29-caanoo.md).

## Maemo 5 and MeeGo Harmattan

The optional ARMv7 Linux guest shares the Android QEMU transport with GP2X. Each handset has a separate library and profile. [Build, supported APIs and checks](linuxphones/README.md)

## Sailfish OS

The private Sailfish guest uses a separate ARM hard-float userland and the Linux virtual console. The same shelf also opens bundled HTML games declared by a SilicaWebView launcher. [Build and runtime coverage](sailfish/README.md)
