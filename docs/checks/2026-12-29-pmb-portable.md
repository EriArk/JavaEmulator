# Siemens and BenQ-Siemens portable input checks, 2026-12-29

**Local work on main for [#161](https://github.com/EriArk/JavaEmulator/issues/161)
and [#81](https://github.com/EriArk/JavaEmulator/issues/81).** Shelf 61 has an
opt-in source recipe and Linux host checks. The complete QEMU executable has
yet to be built from this selection. No Android or release result is recorded.
The [later integration pass](2026-12-30-pmb-integration.md) supersedes
the original counts and handoff instructions below.
The [November CX70 run](2026-11-30-siemens.md) used the private engine.

## Boundary and provenance

The [private builder](../../engines/pmb887x/native/build.sh) uses whole source
archives, two generated ROM inputs and a virtual phone reference profile.
The [December audit](2026-12-01-public-platform-audit.md) identified the embedded
data as a distribution issue. The [portable builder](../../engines/pmb887x/portable/build.sh)
uses a fresh tree and a separate stage. The following entries identify the
selected inputs by revision and the files actually read by the focused test.

| Source | Planned files | Checked files | Scope |
| --- | ---: | ---: | --- |
| [QEMU PMB887x 96ef1208](https://github.com/Azq2/qemu-pmb887x/tree/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9) | 6,909 | 22 | Build definitions, interfaces, CPU and DSP layout, keymap and license files |
| [Board package e0a59372](https://github.com/Azq2/pmb887x-dev/tree/e0a593722cf0a4e7a6e138fba308e26de0742f2a/lib/data/board) | 31 | 31 | 26 Siemens models, four shared descriptions and [MIT notice](https://raw.githubusercontent.com/Azq2/pmb887x-dev/e0a593722cf0a4e7a6e138fba308e26de0742f2a/LICENSE) |
| [keycodemapdb f5772a62](https://raw.githubusercontent.com/qemu/keycodemapdb/f5772a62ec52591ff6870b7e8ef32482371f22c6/README) | 6 | 6 | Keymap generator, data, build definition and GPL-2.0-or-later or BSD-3-Clause terms |
| [tomlc17 aa4ca1bc](https://raw.githubusercontent.com/cktan/tomlc17/aa4ca1bc5fe6382ac631a8d1428077a9a084a64d/LICENSE) | 3 | 3 | MIT parser, header and terms |

The [selection and pins](../../engines/pmb887x/portable/sources.py) checked
metadata for 6,949 inputs against four SHA-256 manifest locks. Only the 62
interface inputs above were required for the host recipe. Each file passed
the size and Git blob ID checks. The complete selection includes two pinned
pure Python build wheels for pycotap and qemu.qmp. They stay on the builder.
No fork archive, handset image, ROM table, DSP dump, game, upstream launcher
or prebuilt phone emulator was fetched. Extra public source passages inspected
for this review are outside the 62-file test.

The [fork license](https://raw.githubusercontent.com/Azq2/qemu-pmb887x/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/LICENSE)
distinguishes GPLv2 QEMU, per-file terms and separate firmware. The [new
reader](../../engines/pmb887x/portable/rom.c) uses GPL-2.0-or-later in the
QEMU process. The GPL-3.0-only Android host and parent use the existing
process interface. The [notice](../../engines/pmb887x/portable/NOTICE.txt)
also credits [Afrank99's Siemens S65 photograph](https://commons.wikimedia.org/wiki/File:Siemens_S65_AF.jpg)
and its [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5/) adaptation.
The [server image](../../engines/pmb887x/portable/Dockerfile) pins a Debian
trixie-slim amd64 digest and [archive date](https://snapshot.debian.org/).
Runtime packages, versions, corresponding sources and relinking still require
review after the first successful link.

The selection excludes `gen/brom_data.h`, its compiled reader and
`gen/dsp_rom.c` from `hw/arm/pmb887x`. Preparation removes the optional
inline serial diagnostic and the PC BIOS targets. The ordinary guest reset
vector and DSP runtime consume user files via the existing entry points.
No firmware edits, identity generation or changes to protection checks are
part of this path. The [ZIP contract](../../engines/pmb887x/README.md#portable-debug-candidate)
accepts PMB8875 rev 5 with DSP 0602 and PMB8876 rev 16 with DSP 0801.
Boot sizes are input requirements. DSP lengths follow the [bank sizes](https://github.com/Azq2/qemu-pmb887x/blob/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/hw/arm/pmb887x/gen/dsp.h)
and [configuration](https://github.com/Azq2/qemu-pmb887x/blob/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/hw/arm/pmb887x/gen/cpu_modules.c).
The reader checks filenames, CPU revision, DSP version and lengths. It cannot
establish the contents or suitability of a same-sized file.

## Host reproduction

Use Linux, Python 3.11 or newer, a C compiler and JDK 17. Run from the root.
The shared workstation helper takes the CPU lock, checks for a start below
68 °C and runs one command at nice 18. The JVM used one CPU and a 160 MiB
heap cap. Omit the fetch command when reusing the local review cache.
For a new cache, use a fresh output directory. The commands do not invoke
Gradle, the SDK or the server build.

```bash
source build/continuation-1229/environment
base=build/continuation-pmb
mkdir -p "$base/tmp"
export TMPDIR="$PWD/$base/tmp"
export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Djava.io.tmpdir=$TMPDIR"
cold_job python3 -B engines/pmb887x/portable/sources.py interfaces "$base/review" "$base/preview" --fetch
cold_job python3 -B engines/pmb887x/portable/sources.py inventory "$base/review"
cold_job python3 -B tools/pmb887x-probe/test_stage.py "$base/review"
cold_job python3 -B tools/pmb887x-probe/test.py "$base/review"
sh -n engines/pmb887x/portable/build.sh
git diff --check -- engines/pmb887x tools/pmb887x-probe docs/checks/2026-12-29-pmb-portable.md
```

The local cache was populated from individual upstream files and tree metadata.
The offline `interfaces` pass produced the four TSV lists under
`build/continuation-pmb/interface-b`. The session output is in
`build/continuation-pmb/host-verification.log`. Both are ignored. The
[host test](../../tools/pmb887x-probe/test.py) generates its inputs in a
temporary directory and removes them on exit.

| Check | Observed result |
| --- | --- |
| C reader | Compiled the replacement against the pinned PMB headers and a small host stand-in for QEMU's OS header. Both profiles matched every byte of three generated sequences on first and repeated lookup. All 34 invalid launches failed, covering absent or relative directories, wrong revision, unsupported or mismatched DSP, missing, short, long and symlinked files. No guest instructions executed. |
| Board and key data | The compiled tomlc17 parser merged the actual board descriptions. All 26 CPU and DSP combinations matched the host profile map. The pinned generator produced the QEMU keycode-to-Linux map. All 41 static stage assets matched [their hashes](../../engines/pmb887x/portable/assets.sha256). |
| Import and reimport | The real model reader, package adapter and identity code recognized generated 8 MiB CX70 and BenQ-Siemens C1F0 headers. The latter selected EL71. A ZIP added ROM and CFI companions to the raw card without changing its ID. Duplicate, partial, wrong-family, truncated, ambiguous and empty-sidecar cases failed. A conflicting reimport preserved installed ROMs. |
| Session and persistence | The real Java session launched the host parent, a bounded [local socket fixture](../../tools/pmb887x-probe/phone.py) and the C reader. A separate JVM retained portable flash and CFI writes. The original BIN and private data stayed separate. A later private region stayed outside the portable copy. The private selection reopened the original data path with a synthetic profile. |
| Display and control | The fixture negotiated RFB, resized the screen, sent four PCM bytes and delivered two RGB565 updates. A second poll of each frame returned false. Overlapping direction and action events, releases, pause, resume and quit passed. Android classes and the library base were stand-ins. No physical input, audible playback, game FPS or rendered HUD was measured. |
| Package gate | [Generated reports](../../tools/pmb887x-probe/test_stage.py) exercised the dependency closure and rejected 25 invalid stage cases including private files, changed notices, links, unaligned loads and missing libraries. Modified source metadata, a changed source and a link were rejected separately. No actual AArch64 ELF file was examined in this test. |

## Integration still required

1. On the isolated builder run the [complete recipe](../../engines/pmb887x/README.md#server-preparation).
   Verify every selected file, offline configure and link, the resolved Debian
   closure, matching source and notices, and the resulting stage with GNU
   readelf. Compare two clean builds. The stage marker detects accidental
   substitution and cannot attest to independently supplied binaries.
2. The existing settings and app already register `:pmb887x-probe`, the debug
   source path, legacy native extraction and shelf 61. Select
   `-Ppmb887xProbe=true -PpmbCore=portable` with `build/pmb887x-portable`.
   The default stays private. The integrator still needs the shared
   `tools/portable_cores.py`, `engines/handheld/portable.gradle` and server
   selection for the different probe and property names, the multi-file
   process closure and the notice directory. Keep `libpmb_portable_*.so`
   intact and compare the final archive against the stage. Exclude private
   PMB libraries, profile and notice. No change was made to shared packaging.
3. Use authorized files for real boots and game checks. On Retroid check the
   existing library and saves before and after the in-place update, import,
   backup and restore, cold launch, touch, physical input, remapping, audio,
   pause and resume, and shared Show FPS against real delivered frames.
   LG, other revisions, real firmware compatibility and full-game acceptance
   remain open. No APK, device, GitHub change or live release check was made.
