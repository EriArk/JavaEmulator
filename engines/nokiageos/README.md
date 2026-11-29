# Nokia Communicator

The optional ARM64 host runs 16-bit GEOS applications with their handset software under DOSBox-SVN. The shared library supports original installation ZIPs with INS descriptors, standalone application geodes and single-application ZIPs. Each card gets a writable FreeDOS disk with its own copy of the phone software. A system replacement supplies the base for newly created game disks. Existing saves and phone settings stay with the card.

## Set up a phone

1. From your Nokia Communicator GEOS SDK, ZIP the contents of one non-checking target's SERVER directory, including NET.INI, LOADER.EXE, SYSTEM, USERDATA and WORLD. Add local PRIVDATA or DOCUMENT files if present. The Nokia 9000i SDK v2 target includes the MS4.GEO, RDKBD.GEO and VGA.GEO DOS drivers. For a 9110 target with only Windows drivers, install the 9000i target first. The importer keeps its DOS drivers when replacing the target. Alternatively supply the drivers under SYSTEM/FS, SYSTEM/KBD and SYSTEM/VIDEO. The handset display driver is configured for VGA grayscale during import.
2. On the Nokia Communicator shelf choose **Install system files** and select the ZIP. Add the game's original installer ZIP or GEO using **Add games**. An installer ZIP also imports the help files and resources listed in its INS descriptor.
3. Open the game card. The initial boot creates its disk. Use the D-pad and Enter to play, F1 through F4 for the four labels beside the LCD, and Extras to reach the phone's application list. The in-game menu also provides text entry. The shared display settings, Show FPS, physical controller profiles, and the normal AbyssME backup apply.

## Private staging

Enable `-PnokiageosProbe=true` for the combined debug variant. The build reads ignored artifacts under `build/nokiageos`. No Nokia SDK target, game, or prepared device image belongs in Git or in the APK.

* Put the ARM64 DOSBox-SVN libretro core in `jniLibs/arm64-v8a/libretro.so`. The tested Libretro build had SHA-256 `02508333ec74d253b0346171705a2daf74d0a1bd5ca9c410b203f2d2fd7c1b49`. Its SONAME is libretro.so. See the [upstream source](https://github.com/libretro/dosbox-svn/tree/libretro).
* Configure [GNU mtools 4.0.49](https://ftp.gnu.org/gnu/mtools/) for aarch64-linux-android with an NDK API 29 compiler, `--without-x --disable-floppyd`. In a scratch source tree, run `native/compile.sh <jni directory>` with CC, MTOOLS_SRC and LIBRETRO_INCLUDE set. It builds the display/input runner and the FAT disk installer. The runner starts its core in a dedicated process and uses Android AAudio for guest PCM.
* Run `python3 native/boot_template.py FD13-LiteUSB.zip mbr_f.bin build/nokiageos/assets/nokiageos/boot.fdpack` with host mcopy on PATH. Inputs are the [FreeDOS 1.3 LiteUSB distribution](https://www.ibiblio.org/pub/micro/pc-stuff/freedos/files/distributions/1.3/official/) (SHA-256 `64a934585087ccd91a18c55e20ee01f5f6762be712eeaa5f456be543778f9f7e`) and Syslinux's force-first-hard-disk MBR. The template includes the FAT16 boot sector, kernel, FreeCOM and HIMEMX. The force-first-disk MBR accommodates the core's DOS boot command passing a floppy drive number.
* Before public binary distribution, pin a reproducible build of the exact core and prepare the corresponding sources and individual DOS component notices. The private runtime and DOS components are separate from the project's original Android adapter. [Artwork attribution](../../design-concepts/platform-stickers/README.md)

[Retroid checks and screenshots](../../docs/checks/2026-11-30-communicator.md)
