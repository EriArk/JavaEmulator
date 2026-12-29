# Nokia Communicator

The optional ARM64 host runs 16-bit GEOS applications with their handset software under DOSBox-SVN. The shared library supports original installation ZIPs with INS descriptors, standalone application geodes and single-application ZIPs. Each card gets a writable disk with its own copy of the phone software. A system replacement supplies the base for newly created game disks. Existing saves and phone settings stay with the card.

## Set up a phone

1. From your Nokia Communicator GEOS SDK, ZIP the contents of one non-checking target's SERVER directory, including NET.INI, LOADER.EXE, SYSTEM, USERDATA and WORLD. Add local PRIVDATA or DOCUMENT files if present. The Nokia 9000i SDK v2 target includes the MS4.GEO, RDKBD.GEO and VGA.GEO DOS drivers. For a 9110 target with only Windows drivers, install the 9000i target first. The importer keeps its DOS drivers when replacing the target. Alternatively supply the drivers under SYSTEM/FS, SYSTEM/KBD and SYSTEM/VIDEO. The handset display driver is configured for VGA grayscale during import.
2. On the Nokia Communicator shelf choose **Install system files** and select the ZIP. Add the game's original installer ZIP or GEO using **Add games**. An installer ZIP also imports the help files and resources listed in its INS descriptor.
3. Open the game card. The initial boot creates its disk. Use the D-pad and Enter to play, F1 through F4 for the four labels beside the LCD, and Extras to reach the phone's application list. The in-game menu also provides text entry. The shared display settings, Show FPS, physical controller profiles, and the normal AbyssME backup apply.

## Standalone debug candidate

Select `-PnokiageosProbe=true -PgeosCore=portable` for shelf 62. This option
requires ARM64 and excludes the public platform release preset. The existing
debug host sources, menu, backup paths, controls and sticker are reused.
The [source checks](../../docs/checks/2026-12-29-geos-portable.md),
[Linux link and generated boot checks](../../docs/checks/2026-12-30-geos-link.md)
and [builder kit verification](../../docs/checks/2026-12-30-geos-integration.md) do not
establish Nokia compatibility or Android execution.

Install a target as described above, using DOS 8.3 names inside the target
and installer destinations. The standalone option uses its own system files.
It mounts a new writable FAT16 disk in DOSBox's built-in DOS and starts
`C:\PHONE\LOADER.EXE`. Supply `SYSTEM/FS/OS2.GEO` for this mode if available.
Otherwise it uses `MS4.GEO`. An installed system can supply missing keyboard,
video and file system drivers when switching to another target.

For a target that requires FreeDOS, include your own matching
`DOS/KERNEL.SYS` (up to 256 KiB), `DOS/COMMAND.COM` and `DOS/HIMEMX.EXE`
next to `NET.INI` in the same ZIP. Include them again for a replacement
target. This path uses `MS4.GEO`. The installer generates the startup files
and allocates the kernel first. The [boot program](portable/boot16.S) loads
that contiguous file directly. Moving the kernel or defragmenting the
resulting disk outside the app can prevent startup.

The system snapshot is `nokiageos/system/portable.zip`. Each game reopens
`nokiageos/data/<card-id>/portable.img` even after a system replacement.
The previous `base.img` and `phone.img` remain available to the private core.
There is no automatic transfer of documents between these formats. Keep
the entire shelf in backups. This is disk persistence without a CPU snapshot.

### Prepare only the selected sources

Run from the repository root on Linux in a fresh ignored input directory.
The optional manual retrieval uses two pinned source archives, a Git commit
and recursive tree record for each and four LLVM license texts. Keep those
ten files separate from the selected sources. Skip retrieval and selection
when a verified copy is already present.

```sh
recipe=engines/nokiageos/portable
inputs=build/continuation-geos
mkdir -p "$inputs"
python3 -B "$recipe/prepare.py" urls | while read -r name url
do
    test ! -e "$inputs/$name" && curl -fsSL "$url" -o "$inputs/$name" || exit 1
done
python3 -B "$recipe/prepare.py" select "$inputs" "$inputs/verified"
python3 -B "$recipe/prepare.py" verify "$inputs/verified"
```

[Origin checks](portable/origin.py) reproduce both Git commit IDs, their
trees, the common submodule revision and the selected blob IDs. The
[upstream manifest](portable/upstream.sha256) pins the original versions
of the 16 filtered files and three audit inputs. All other source digests
and the complete 166-file result are in [sources.sha256](portable/sources.sha256).
[Selection](portable/selection.py) reconciles the upstream build list and
removes unwanted code and tables before writing the selected tree.
Verification rejects missing, changed, extra and linked files.

For a static review without compiling, run the following command with a
fresh destination. [Preparation](portable/prepare.py) verifies the selection,
applies disk and ARM64 changes to a copy, checks both [build plans](portable/plan.py)
and produces the expanded UTF-8 notice. The prepared copy is disposable.
Supply the original verified tree to the builder. The interpreter needs
no external SDL, mtools, Syslinux, FreeDOS distribution or prebuilt core.
See the [credits](portable/NOTICE.txt) and [evidence and limits](../../docs/checks/2026-12-29-geos-portable.md).

```sh
python3 -B "$recipe/prepare.py" prepare "$inputs/verified" "$inputs/review"
```

### Server integration

Use a fresh output path on the Linux x86-64 builder with GNU binutils,
Python 3 and `ANDROID_NDK_HOME` pointing to NDK r28c. The server recipe
builds a single API 29 PIE, assembles the 16-bit loader from source and
expands the component notice. The builder operates offline and sequentially.

```sh
bash engines/nokiageos/portable/build.sh build/continuation-geos/verified build/nokiageos-portable
python3 -B tools/nokiageos-probe/check.py build/nokiageos-portable
```

Keep native extraction enabled and preserve the stripped runner in the app.
The stage contains exactly `jniLibs/arm64-v8a/libnokiageos_run.so`,
`assets/nokiageos/boot16.bin` and `assets/licenses/nokiageos-portable.txt`.
The bridge also copies the tracked `design-concepts/platform-stickers/n9000.webp`.
Include the verified source tree, root license, this engine directory,
probe tools and build instructions with corresponding source. The alternate
`host` third argument builds a Linux x86-64 test runner without AAudio in a
separate output directory. Keep it outside Android staging.

## Private staging

Enable `-PnokiageosProbe=true` for the combined debug variant. The build reads ignored artifacts under `build/nokiageos`. No Nokia SDK target, game, or prepared device image belongs in Git or in the APK.

* Put the ARM64 DOSBox-SVN libretro core in `jniLibs/arm64-v8a/libretro.so`. The tested Libretro build had SHA-256 `02508333ec74d253b0346171705a2daf74d0a1bd5ca9c410b203f2d2fd7c1b49`. Its SONAME is libretro.so. See the [upstream source](https://github.com/libretro/dosbox-svn/tree/libretro).
* Configure [GNU mtools 4.0.49](https://ftp.gnu.org/gnu/mtools/) for aarch64-linux-android with an NDK API 29 compiler, `--without-x --disable-floppyd`. In a scratch source tree, run `native/compile.sh <jni directory>` with CC, MTOOLS_SRC and LIBRETRO_INCLUDE set. It builds the display/input runner and the FAT disk installer. The runner starts its core in a dedicated process and uses Android AAudio for guest PCM.
* Run `python3 native/boot_template.py FD13-LiteUSB.zip mbr_f.bin build/nokiageos/assets/nokiageos/boot.fdpack` with host mcopy on PATH. Inputs are the [FreeDOS 1.3 LiteUSB distribution](https://www.ibiblio.org/pub/micro/pc-stuff/freedos/files/distributions/1.3/official/) (SHA-256 `64a934585087ccd91a18c55e20ee01f5f6762be712eeaa5f456be543778f9f7e`) and Syslinux's force-first-hard-disk MBR. The template includes the FAT16 boot sector, kernel, FreeCOM and HIMEMX. The force-first-disk MBR accommodates the core's DOS boot command passing a floppy drive number.
* Before public binary distribution, pin a reproducible build of the exact core and prepare the corresponding sources and individual DOS component notices. The private runtime and DOS components are separate from the project's original Android adapter. [Artwork attribution](../../design-concepts/platform-stickers/README.md)

[Retroid checks and screenshots](../../docs/checks/2026-11-30-communicator.md)
