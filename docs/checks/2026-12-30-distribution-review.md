# Portable source distribution review, 30 December 2026

**Local source export check for [#161](https://github.com/EriArk/JavaEmulator/issues/161).**
The corrected 18-module preview exported 31/31 selected shelf images and
159/159 sampled build, license and catalogue files. Its Git tree was
`60d164ac7fc8b13008b382795e891e04a155e794` on top of `55453b12`. The
[archive check](../../tools/portable-distribution/review.py) read a real
Git tar archive of named paths from an isolated index. It screened 895
tracked names, including the three [MIT grants](../../engines/patch-licenses/)
which also matched the pinned source bytes. No payload name matched
the selected pattern. The preview preceded the separate Siemens step.
This is a static sample. The distribution hold remains for unverified
component rights, source completeness, clean binary builds and device work.

The [separate Siemens integration](2026-12-30-pmb-integration.md)
subsequently extended the source check to 19 modules, 32 selected images
and 172 sampled inputs. All were present. The 31 additions span two
independent build targets. Earlier observations below refer to their
respective commits. A final archive check at `50b58d53` confirmed
32/32 images, 172/172 sampled inputs and zero payload name matches
among 923 tracked paths.

## Clean sample follow-up

The [export check](../../tools/portable-distribution/review.py) now accepts
`--sample <new-directory>` for isolated follow-up checks. It selects
tracked files from the named tree, checks contents and archive paths,
and refuses to overlay an existing destination. It does not run scripts
from that tree. Only use trusted code for the following manual tests.

The initial host run from a fresh selection passed 29 of the 30 portable
core tests. The historical GameKing art credit, used to compare the
old and new text, was missing. The corrected selection includes both
credit texts without including the former artwork.

A temporary Git index based on `286e199f` with the joint preview changes
gave tree `dd67b2b103d4f2756d7cdbdc8fce16df64620ff7`. The selected
source, licence and recipe sample exported 582/582 files and 32/32
images. All 991 tracked names in scope passed the path screen.
The extracted directory had neither a Git directory nor local build
outputs. Four archive tests and the previously failing check passed
using only the fresh sample on Linux.

```sh
python3 -B tools/portable-distribution/review.py HEAD --sample "$fresh"
cd "$fresh"
python3 -E -s -B tools/portable-distribution/test_review.py
python3 -E -s -B tools/test_portable_cores.py -k release_and_private_art_credits
```

A second targeted sample based on `58907881` included the four new
[Android checker](../../tools/remote-build/joint_apk.py) and
[Linux transport](../../tools/remote-build/joint_linux.py) files and
their tests. Git tree `a61cb9d642eac4f60c4da115cb3e9c9a8a486188`
exported 586/586 sampled files and 32/32 images. All 995 names in scope
passed the screen. The isolated Python imports of both clients and both
receipt tests passed with no local Git or build directory.

These counts refer to those exact trees. This is a static sample and an
isolated Python check. No APK, full dependency closure, automatic rights
clearance, emulator, game or device result is implied.

## Original findings

After GEOS integration, the checkout contains all 31 selected shelf
images. The Git archive omits 15 of them. The isolated
builder uses a [checkout](../../tools/remote-build/run.sh), so a successful
server run would miss this difference.

The baseline is local main at `b13c40653a79b9dcf959d5fa828d73f7dac46f43`.
Its [matrix](../../tools/portable_matrix.py) declares 17 modules covering
29 additional shelves and one replacement, ExEn 73. The comparison uses
the [recorded RC 11 inventory](../catalogue/published.json) of 59 ARM64
shelves. A second check at `55453b12a465c9d455bc011cce9732d8d14b0964`
includes GEOS 62 and brings the total to 18 modules and 30 additions.
PMB 61 was still local work outside that commit's matrix.
This is a host review of distribution inputs, with no release decision.

## Missing artwork in the original archive

[Git archive](https://git-scm.com/docs/git-archive#_attributes) honors the
committed [attributes](../../.gitattributes). The default rule for
`design-concepts/platform-stickers/*` excludes these tracked files.
The corrected preview adds individual `-export-ignore`
exceptions like `gp32.webp` and retains the default exclusion for other art.

| Shelf IDs | Missing WebP files | Attribution to keep with the source |
| --- | --- | --- |
| 22, 23, 49 | `pocketpc.webp`, `gizmondo.webp`, `zodiac.webp` | [HP iPAQ](../../engines/pocketpc/bridge/src/main/assets/licenses/pocketpc-art.txt) CC0, [Gizmondo](../../engines/gizmondo/bridge/src/main/assets/licenses/gizmondo-art.txt) and [Zodiac](../../engines/zodiac/portable/NOTICE.txt) public domain |
| 42, 43, 52, 53 | `rzone.webp`, `gamecom.webp`, `vsmile.webp`, `leapster.webp` | [Portable art credits](../../engines/gameking/bridge/src/portable/assets/licenses/gameking-art.txt) give Evan-Amos public domain credits and the two CC BY-SA 4.0 adaptations |
| 56–58, 87–88 | `gp2x.webp`, `wiz.webp`, `caanoo.webp`, `motoezx.webp`, `motomagx.webp` | [GP2X, Wiz, Caanoo and E6](../../engines/gp2x/bridge/src/main/assets/licenses/) and [Z6](../../engines/gp2x/motorola-portable/NOTICE.txt). Preserve BY-SA 3.0, public domain, BY-SA 3.0, 4.0 and 2.5 respectively |
| 66, 82, 83 | `wp7.webp`, `gamebuinometa.webp`, `tinyarcade.webp` | [Lumia 800](../../engines/winphone/bridge/src/portable/assets/licenses/wp7-portable.txt) CC BY 4.0, [META](../../engines/samd21/gamebuinometa.txt) MIT grant and [Tiny Arcade](../../engines/samd21/tinyarcade.txt) project art |
| 61, pending | `pmb.webp` | Afrank99, Siemens S65, CC BY-SA 2.5 in `engines/pmb887x/portable/NOTICE.txt`. GEOS uses the already exported `n9000.webp`, textlad, CC BY 2.0 |

The [GameKing bridge](../../engines/gameking/bridge/build.gradle) reads
all nine selected raster files before assembly. One missing file affects
the ten-shelf module. The [WP7 bridge](../../engines/winphone/bridge/build.gradle)
also reads its source image directly. Other copies can be absent until
the [final resource checks](../../tools/portable_cores.py). Preserve the
four project vectors for Tiger LCD, PicoSystem, Zaurus and Didj. Avoid a
wildcard export of the reserve photographs or contact sheet.

## Carry the notices with the patches

The root `LICENSE` and `app/src/main/assets/licenses/GPL-3.0.txt` have
the same Git blob ID `f288702d2fa16d3cdf0035b15a9fcbc552cd88e7`.
[Project terms](../LICENSING.md#current-source) preserve component grants.
These tracked diffs include upstream context and removed code. In the
reviewed directories the full MIT texts come from the external inputs.
The [patch directory](../../engines/patch-licenses/) now carries these exact
grants in the source export even when the recipient skips native preparation. This
avoids relying on an assessment of how much upstream code a diff contains.

| Tracked files under `engines/` | Text to retain and where the recipe gets it |
| --- | --- |
| `picosystem/portable/pico.patch`, `boards/pico.patch` | [pico-emulator b83786f8](https://raw.githubusercontent.com/danish9661/pico-emulator/b83786f856eafee9158300234145747169643dec/LICENSE), both copyright lines. `boards/runtime.py` selects `LICENSE` and `picosystem/portable/build.sh` copies it |
| `didj/native/android.patch`, `didj/portable/sky.patch` | [didjemu cbc47ea9](https://raw.githubusercontent.com/vs-sr-dev/didjemu/cbc47ea9d3e99a0610e1849ef0bd9f85bbf30565/LICENSE), Samuele Voltan. `didj/portable/sources.sha256` pins `didjemu/LICENSE` |
| `pocketpc/session-clock.patch`, `gizmondo/host.patch` | [PocketHLE 25d13039](https://raw.githubusercontent.com/j92580498-max/PocketHLE/25d13039d8f0ad3755b441215745a53e382edb1b/LICENSE-MIT) and [Reborn d243f1da](https://raw.githubusercontent.com/guizmox/PocketHLE/d243f1da20c5e4b382b2b2cc84af5d832f9b60ba/LICENSE-MIT). `wince-portable/inputs.sha256` pins the same `LICENSE-MIT` digest for both |

Keep the source grants separate from byte-pinned generated notices or
update the affected hashes together. For reproducible checkouts set
`text eol=lf` on the byte-checked V.Smile and Leapster CRC lists, Tiger
vector, WP7 notice, `samd21/*.txt` and `exen/portable/notice.txt`.
Their `eol` attribute was unspecified. [Git checkout conversion](https://git-scm.com/docs/gitattributes#_checking_out_and_checking_in)
can change those bytes. No Windows checkout was tested.

## What to retain for each recipe

The Git tree supplies the adapters and recipes. The [GEOS integration
record](2026-12-30-geos-integration.md) brings the baseline of 1,468
external inputs to 1,634. The [exporter](../../tools/portable_cores.py)
omits the application source. WP7, ExEn and both SAMD21 modules contribute
no external entries. [Kit assembly](../../tools/remote-build/portable_kit.py)
adds two guest images and a source ZIP. Keep the kit private. Prepare a
separately reviewed supplement if distributing the dependency sources.

| Shelves | Recipe, license evidence and separation |
| --- | --- |
| 9, 17, 49 | [SkyEmu c40cef77](https://raw.githubusercontent.com/skylersaleh/SkyEmu/c40cef7797143a37ae57dc771cd32899e02191f9/LICENSE) MIT pair in `engines/arm/sky/prepare.py`. Retain [GP32 BSD credits](../../engines/gp32/portable/NOTICE.txt), [Zodiac references](../../engines/zodiac/portable/NOTICE.txt) and [MRE inputs](../../engines/mre/portable/prepare.py) including minimp3 `14282379` CC0, Unifont 16.0.04, `native/pack-font.py` and [OFL text](../../engines/mre/bridge/src/main/assets/licenses/mre-unifont.txt). [Unifont](https://unifoundry.com/unifont/index.html) offers OFL 1.1. Exclude GP32emu, Handyplay, Unicorn and Ecliptic payloads |
| 15, 28, 29, 37, 38, 41–43, 52, 53 | [GameKing preparation](../../engines/gameking/portable/prepare.py) uses 23 manifest entries plus Symbian lock archive 27, LunaSVG `51c65dc8` with PlutoVG, stb and FreeType notices. Retain vrEmu6502 `aae98cb1` MIT, GMaestro `c49773ac` GPL-2.0-or-later and BSD, [individual MAME files](https://raw.githubusercontent.com/libretro/mame/5f5a07748ce5c239c4118463ce8e6473743d4859/COPYING) and [Cub Spiele.Com](https://raw.githubusercontent.com/ONLYUSEmeFEET/cubspielecom-libretro/ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db/LICENSE) BSD credits. Keep all notice fragments including `vsmile/` and `leapster/` and the three CC0 catalogues. Exclude aggregate MAME, player artwork, cartridges and firmware |
| 22, 23 | [WinCE inventory](2026-12-29-wince-portable.md) covers 268 and 462 files. Retain both locks, registry lists, filtered indexes, crates, `notices.py`, PC libxmp-lite `5c63c2f7` and Reborn font sources and changes. Review nested licenses, option-ext MPL, [newtua LGPL](https://raw.githubusercontent.com/new-the-unarchiver/newtua-formats/9b257cf2087cd540f7008ee26a8f40d85ba1b167/LICENSE) relinking and Wine Tahoma terms before binary distribution. Historical Unicorn references in manifests do not establish inclusion of its code |
| 56–58, 63, 64, 87, 88 | [Five GamePark files](../../engines/gp2x/portable/prepare.py) include SkyEmu and stb `21866938` MIT. [Nokia](../../engines/gp2x/mobile/build.sh) takes the three stb files. [Motorola](../../engines/gp2x/motorola-portable/prepare.py) patches a copy of shared code and appends the E6 credit. Keep these paths together. Omit guest kernels, QEMU, SDK libraries and handset images |
| 66, 73, 82, 83 | Original WP7 Java subset, independent [ExEn](../../engines/exen/portable/notice.txt) and [SAMD21](../../engines/samd21/build.sh) adapters. Keep `gamebuinometa/native/frontend.c` and `tinyarcade/native/tiny-board.h`. Exclude WPR, nested APKs, simulator, EEPROM, Handyplay and gm0 inputs |
| 67 | [OSP only](../../engines/bada/osp/NOTICE.txt). GPLv3 bada-hle `0b3fafa4`, 0BSD Dynarmic `2375a96d` and Boost `717900f9`. [Selector](../../engines/bada/osp/sources.py) reduces Symbian archive 11 to digest `23bd6119…98ff` and keeps archive 12. Retain supporting licenses. Exclude the mixed Marmalade stage |
| 69 | MIT pico-emulator and the [separate guest recipe](../../engines/rp2040-boot/README.md). Keep `guest.S`, `math.S`, linker inputs, BSD notices and GPLv2 text with the guest sources. Bootrom `ef22cd8e`, SDK `26653ea8`, Qfplib-M0-full 20240105. Omit DERP, device-restricted math files and player UF2s |
| 78, 79 | [Runner preparation](../../tools/linux-guest-probe/prepare.py) selects Frond `9aa862dc` with 322 inputs and didjemu with 280. Retain [Frond terms](../../engines/zaurus/portable/NOTICE.txt), md5-c README, ymfm and miniz notices, [Didj terms](../../engines/didj/portable/NOTICE.txt), gl4es `8b1a3da5`, SGI and Xiph credits. Preserve `zaurus/runner.cpp` and `didj/native/host.cpp`. Exclude Frond APK, Unicorn, NAND and disks |

## GEOS integration and pending PMB source

**GEOS 62.** Keep `engines/nokiageos/portable/` together with
`GeosFat16.java`, `GeosPortable.java` and `tools/nokiageos-probe/check.py`.
The [selection record](2026-12-29-geos-portable.md) lists 166 selected
sources and notices. `upstream.sha256` separately covers 16 originals
and three audit inputs. `prepare.py` checks [DOSBox-SVN cde336e8](https://raw.githubusercontent.com/libretro/dosbox-svn/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/dos/dos.cpp)
for GPL-2.0-or-later headers and combines AUTHORS, THANKS, COPYING,
libretro-common `fa8a1b57` MIT and public domain credits, four LLVM
license files and the project GPL. Retain `boot16.S`. Keep the generated
loader, private `boot.fdpack`, upstream archives, Nokia SDK targets and
player DOS files outside the Git source export. The [integrated recipe](../REMOTE_BUILDS.md#isolated-portable-debug-build)
reads `build/portable-upstreams/nokiageos`. The Java files, probe,
source manifests and builder are tracked together at `55453b12`.

**PMB 61.** Keep `engines/pmb887x/portable/`, `PmbImages.java`,
`engines/gp2x/launch.c` and `tools/pmb887x-probe/{configure,check}.py`.
The local `2026-12-29-pmb-portable.md` records 62 checked interface and
support files out of 6,949 planned entries. Preserve the four manifest
locks in `sources.py`. The [QEMU fork 96ef1208](https://raw.githubusercontent.com/Azq2/qemu-pmb887x/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/LICENSE)
distinguishes GPLv2 QEMU, individual grants and separate firmware.
Retain board `e0a59372` and tomlc17 `aa4ca1bc` MIT texts, keycodemapdb
`f5772a62` alternatives and the en-us keymap. `assets.sha256` covers
41 static assets. It cannot establish the contents of the full build.

* `sources.py` excludes `gen/brom.c`, `gen/brom_data.h` and `gen/dsp_rom.c`.
  The script removes the serial diagnostic from `board.c` after copying it. Keep the
  raw cache, two Python wheels, private `native/build.sh` outputs,
  `reference.properties`, flash, boot and DSP data out of a source-only
  export. Review the filtered result separately from the four input lists.
* For a modified QEMU source supplement, address [GPLv2 section 2(a)](https://raw.githubusercontent.com/Azq2/qemu-pmb887x/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/COPYING).
  The integration pass kept the `board.c` stamp and added dated comments to
  `meson.build`, `ui/meson.build`, `util/meson.build` and
  `hw/arm/pmb887x/meson.build`. These generated edits are absent
  from the baseline Git archive.
* For a later binary review preserve package versions, Debian copyright
  files and matching sources, link commands and `parent.o`. The checker
  records Debian owners for allowed shared libraries. Its static parent
  and QEMU rows use placeholders. Review the static link separately.
  Likewise inventory the NDK static runtimes across C++ targets such as
  GameKing, SAMD21 and ExEn. GEOS has its own LLVM notice assembly.

## Reproduction and limits

From the repository root on the review host run the [read-only check](../../tools/portable-distribution/review.py)
through the local gate. Omit the revision to check the integrated HEAD.

```bash
source build/continuation-1229/environment
build/continuation-1229/job python3 -B tools/portable-distribution/review.py b13c40653a79b9dcf959d5fa828d73f7dac46f43
build/continuation-1229/job python3 -B tools/portable-distribution/review.py 55453b12a465c9d455bc011cce9732d8d14b0964
```

The local wrapper takes `build/continuation-1229/cpu.lock`, waits for
thermal headroom and uses nice 18. The script needs only Python, Git and
the local commit. It parses the literal matrix without importing the
builders, reads tree names and streams a path-limited Git tar into memory.
Both runs returned **1** for the same 15 missing images. The script reports
the GEOS and PMB images separately until their IDs appear in the matrix.

| Commit | Nonempty recipe, notice and catalogue files exported | Selected images exported | Paths screened by name | Payload name matches |
| --- | ---: | ---: | ---: | ---: |
| `b13c4065` | 145/145 | 15/30 | 854 | 0 |
| `55453b12` | 155/155 | 16/31 | 890 | 0 |

The filename filter covers the listed engine, tooling, art and shared
input locations. The script samples paths and checks archive membership.
It cannot detect renamed data, embedded bytes, nested archive contents
or establish redistribution rights. A full project archive also has
independent licensed content such as `archive/games/ink-tide/InkTide.uf2`
and the [Sudoku fixture](../../test-games/sudoku-j2me/README.md).
Separate those explicitly if offering a game-free source download.
Historical `test-builds/` is export-ignored. A recursive working copy
would also collect private inputs under `build/` and must be avoided.

I inspected the cited recipes, local evidence and selected upstream
license passages. I did not fetch source archives, verify the external
trees or kits, audit all artwork or transitive licenses, compile code,
run Gradle, inspect an APK, check a device or query live release state.
Recheck the intended commit and extract the actual public archive for a
separate clean rebuild before describing it as reproducible.
