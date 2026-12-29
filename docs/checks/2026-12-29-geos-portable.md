# Nokia Communicator standalone candidate, 29 December 2026

Local work on `main` for [#161](https://github.com/EriArk/JavaEmulator/issues/161)
and [shelf 62](https://github.com/EriArk/JavaEmulator/issues/103). Linux host
checks only. Source review continued on 30 December local time. The
[November device results](2026-11-30-communicator.md) belong
to the private runtime. No public selection, package or release changed here.

## Integration

Select `-PnokiageosProbe=true -PgeosCore=portable`. The existing debug app
loads the host and extracts executables from its native library directory.
The [bridge](../../engines/nokiageos/bridge/build.gradle) selects one stage,
generates the host's mode flag and rejects unknown modes, the public platform
preset and ARMv7 for this candidate. Omitting `geosCore` keeps the private
setup. No edits were made to the shared builder, inventory or APK checks.

Use the [manual selection and offline build](../../engines/nokiageos/README.md#standalone-debug-candidate).
The verified source directory in this checkout is
`build/continuation-geos/verified/`. Transfer only this subdirectory as
the external input. The older `sources/`, `input-review/`, `checked/`,
prepared copies and original archives are excluded. All are local to
ignored storage. Preserve paths and bytes including original line endings.

| Manifest in `engines/nokiageos/portable/` | Entries | SHA-256 of manifest |
| --- | ---: | --- |
| [sources.sha256](../../engines/nokiageos/portable/sources.sha256) | 166 selected files | `f13886e9c1f025e81084d39a8fabe8bbe3e7baa2d900bce260fcb53f135dfb6c` |
| [upstream.sha256](../../engines/nokiageos/portable/upstream.sha256) | 16 originals before filtering and 3 audit inputs | `f6acbf301b4c3b1812a81c870add4b62ef5db90934a90131ed78f73ba20d5a60` |

The [build script](../../engines/nokiageos/portable/build.sh) takes this
selection and a fresh output path. It needs the server's Linux x86-64
NDK r28c toolchain for the ARM64 target.

| Required path below `build/nokiageos-portable/` | Check |
| --- | --- |
| `jniLibs/arm64-v8a/libnokiageos_run.so` | Single stripped Android PIE, exported `abyssme_nokiageos_portable_v1`, at least 16 KiB LOAD alignment, system dependencies including AAudio. No binary built here. |
| `assets/nokiageos/boot16.bin` | Original 108-byte program assembled from [boot16.S](../../engines/nokiageos/portable/boot16.S), SHA-256 `935ac9bd7069919616792ab8e0756ab1b0d7536b1c7c4dd93f87be63de9c668a` |
| `assets/licenses/nokiageos-portable.txt` | Expanded UTF-8 file, 131,852 bytes, SHA-256 `7534003f8e84eff8618068df968b478b59ab4b93142e58c498666a15967a117f` |

The [source credits](../../engines/nokiageos/portable/NOTICE.txt) are
`engines/nokiageos/portable/NOTICE.txt`, 3,194 bytes, SHA-256
`fcf6a0ac8905ec0d6e03546943678786928e8ccd8f5b353b9ce8d422cd39f4ad`.
The expanded file for inspection is
`build/continuation-geos/report/nokiageos-portable.txt`. The builder
regenerates it. In order it contains these credits,
DOSBox AUTHORS, THANKS and COPYING, the six individual libretro-common
headers or grants, four LLVM runtime license files and the repository
GPLv3 text. The combined runner uses GPLv3. The device sticker is separate.
The bridge copies `design-concepts/platform-stickers/n9000.webp` (SHA-256
`c99aaec12cd8ddcf2a3ae6c19ad33f1db458098296ae33e3914d26a817d288b8`)
to `drawable-nodpi/sticker_nokiageos.webp`.

For the shared build, retain the stripped PIE unchanged and compare the APK's
`lib/arm64-v8a/libnokiageos_run.so` and the two assets against this stage.
The [checker](../../tools/nokiageos-probe/check.py) verifies the stage and
the tracked sticker. Reject `assets/licenses/nokiageos.txt`, `boot.fdpack`, `libretro.so`,
`libgeosrunner.so` and `libgeomtools.so` in an isolated candidate.
Keep the verified source tree with the engine, host, recipe, tests and root
license in corresponding source. No server or APK comparison was performed.

## Source and rights review

The [origin check](../../engines/nokiageos/portable/origin.py) reconstructs
both unsigned commit objects from the Git API records, including parent
IDs, message, identities and timestamps. The UTC offsets come from the
[DOSBox patch header](https://github.com/libretro/dosbox-svn/commit/cde336e86fb71a036a560912f6fa19aa6aa3ac41.patch)
and the [common patch header](https://github.com/libretro/libretro-common/commit/fa8a1b572a444fcb552007019f8caf68281108aa.patch).
It reconstructs each directory from the recursive tree record, checks
modes and the gitlink, then checks Git blob IDs and SHA-256 for 165 source
archive entries. Three entries are audit inputs only. The pins identify
content. Neither commit has an authenticated author signature.

| Project | Commit | Reconstructed root tree | Recursive entries |
| --- | --- | --- | ---: |
| [libretro/dosbox-svn](https://github.com/libretro/dosbox-svn/commit/cde336e86fb71a036a560912f6fa19aa6aa3ac41) | `cde336e86fb71a036a560912f6fa19aa6aa3ac41` | `4f7aba4aa450734070d594f20ce2ec4ab651d300` | 395 |
| [libretro/libretro-common](https://github.com/libretro/libretro-common/commit/fa8a1b572a444fcb552007019f8caf68281108aa) | `fa8a1b572a444fcb552007019f8caf68281108aa` | `a2310a3b2ded15953a93995c25545dd3056114b0` | 784 |

The three audit inputs are [.gitmodules](https://raw.githubusercontent.com/libretro/dosbox-svn/cde336e86fb71a036a560912f6fa19aa6aa3ac41/.gitmodules),
[libretro/svn](https://raw.githubusercontent.com/libretro/dosbox-svn/cde336e86fb71a036a560912f6fa19aa6aa3ac41/libretro/svn)
and [Makefile.common](https://raw.githubusercontent.com/libretro/dosbox-svn/cde336e86fb71a036a560912f6fa19aa6aa3ac41/libretro/Makefile.common).
The parent points to the second commit at `libretro/deps/common`, mode
160000. The fork records SVN r4494. I also compared three original files
byte for byte against the [official DOSBox SVN](https://www.dosbox.com/wiki/SVN_Builds)
at revision 4494. These matches concern the original inputs before filtering.
All selected upstream blobs were checked against Git. The SVN server returned HTTP 403
for a recursive metadata request, so independent SVN coverage is limited
to these three files.

| SVN r4494 original | SHA-256 |
| --- | --- |
| [src/cpu/flags.cpp](https://svn.code.sf.net/p/dosbox/code-0/!svn/rvr/4494/dosbox/trunk/src/cpu/flags.cpp) | `6a389abd9a1498e5c4958fc6ba7bb743ebdb94819c056b5af41c3cdc7f1af0e1` |
| [src/ints/bios_keyboard.cpp](https://svn.code.sf.net/p/dosbox/code-0/!svn/rvr/4494/dosbox/trunk/src/ints/bios_keyboard.cpp) | `eb4a03fd8c1090a467c56071473378cb578f54723237ce4ba6d57138395846fc` |
| [src/ints/int10_memory.cpp](https://svn.code.sf.net/p/dosbox/code-0/!svn/rvr/4494/dosbox/trunk/src/ints/int10_memory.cpp) | `33dcc23b1d163aa6a42109e160a87fda7bd6288eda7dc2c24f95af38adabfa76` |

For an independent repeat, compare the three linked files with their paths
under `dosbox-svn/` in the two manifests. Use the upstream digest when
present. Keep original sources outside the verified subset.

* `dosbox-svn/` contains 87 C++ units and 66 headers, plus AUTHORS, THANKS
  and COPYING. Each of the 153 code files passed a per-file check for
  DOSBox Team attribution and the GPL version 2 or later grant, including
  the [libretro frontend](https://raw.githubusercontent.com/libretro/dosbox-svn/cde336e86fb71a036a560912f6fa19aa6aa3ac41/libretro/libretro.cpp).
  Changes carry a dated marker. The selection omits unmarked frontend
  helpers, external option strings, virtual keyboard and third-party codecs.
* `libretro-common/` contains only five individually MIT-licensed headers
  (`libco.h`, [libretro.h](https://raw.githubusercontent.com/libretro/libretro-common/fa8a1b572a444fcb552007019f8caf68281108aa/include/libretro.h),
  `retro_common_api.h`, `retro_endianness.h`, `retro_inline.h`) and
  [libco/aarch64.c](https://raw.githubusercontent.com/libretro/libretro-common/fa8a1b572a444fcb552007019f8caf68281108aa/libco/aarch64.c),
  marked public domain by webgeek1234. The Android copy preserves d8–d15.
  Linux uses local `host-co.c` and system ucontext. No executable byte
  array, writable executable trampoline or common VFS implementation is needed.
* `llvm/` holds only the [four license files](https://android.googlesource.com/toolchain/llvm-project/+/97a699bf4812a18fb657c2779f5296a4ab2694d2/)
  for compiler-rt, libc++, libc++abi and libunwind. The
  [NDK r28c toolchain declaration](https://android.googlesource.com/platform/ndk/+/refs/tags/ndk-r28c/ndk/toolchains.py)
  selects clang-r530567e. Its [source record](https://android.googlesource.com/platform/prebuilts/clang/host/linux-x86/+/refs/tags/ndk-r28c/clang-r530567e/clang_source_info.md)
  names [LLVM base 3b5e7c83](https://github.com/llvm/llvm-project/tree/3b5e7c83a6e226d5bd7ed2e9b67449b64812074c).
  All four texts matched the corresponding base files byte for byte.
  Review the actual toolchain notices, link contents and corresponding
  source before distributing binaries. The sticker adapts
  [textlad's CC BY 2.0 photo](https://commons.wikimedia.org/wiki/File:Nokia_Communicator_9000_Opened_01.jpg).
* The phone target, compatible DOS drivers and games belong to the player.
  Built-in DOS prefers OS2.GEO when available, based on the
  [PC/GEOS SDK guidance](https://github.com/bluewaysw/pcgeos/issues/124).
  MS4.GEO is the fallback and required for the optional external DOS path.
  That path uses three additional player files under `DOS/` next to NET.INI.
  The boot code follows the [FreeDOS kernel entry convention](https://raw.githubusercontent.com/FDOS/kernel/master/kernel/kernel.asm)
  for segment 0060 and drive 80h. No DOS binary, system image, firmware,
  Nokia target or game was obtained or bundled for these checks.

## Selection and static checks

[selection.py](../../engines/nokiageos/portable/selection.py) accounts for
all 127 distinct upstream compilation paths across Makefile branches.
87 C++ paths remain. The 29 excluded C++ paths cover the old graphics,
mapper and virtual keyboard, dynamic CPU cores, CD media and Windows
backends, keyboard layouts, direct serial and networking, extra sound
cards, MAME and the video parameter table. The 11 excluded C paths
cover compatibility, file, string, time, VFS and coroutine dispatch code.
Both targets use the same 87 C++ units, five local C++ units, the C
runner and one target-specific coroutine unit. The recipe reads the lists
directly and requests no unresolved link symbols.

* [int10_memory.cpp](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/ints/int10_memory.cpp#L328)
  loses all five font arrays. The local stroke renderer supplies 8, 14 and
  16 row text with limited CP437, simplified box drawing and empty
  alternates. [video.cpp](../../engines/nokiageos/portable/video.cpp)
  derives the active VGA record from emulated registers. Other modes have
  geometry only. Static parameter images, palette tables, a
  [VGABIOS-derived grayscale expression](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/ints/int10_pal.cpp#L214),
  composite CGA computation, the [Tandy identity block](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/ints/int10.cpp#L703-L726)
  and LOADROM are excluded. The new DAC approximates indexed colours.
  CGA composite and original font fidelity are outside this candidate.
* Local code generates the cursor and US AT key words in place of the
  [credited Bochs table](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/ints/bios_keyboard.cpp#L41-L138).
  Reference points were [scan codes](https://stanislavs.org/helppc/scan_codes.html)
  and [INT 16h](https://fd.lod.bz/rbil/interrup/bios/1600.html).
  [strings.cpp](../../engines/nokiageos/portable/strings.cpp) replaces
  the [FreeDOS-credited helper block](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/misc/support.cpp#L60-L182)
  and DOS case table. Local instruction macros replace [AAD and the double shifts](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/cpu/instructions.h#L573).
  See [AAD](https://www.felixcloutier.com/x86/aad), [SHLD](https://www.felixcloutier.com/x86/shld)
  and [SHRD](https://www.felixcloutier.com/x86/shrd). Undefined 16-bit
  counts above 16 repeat source bits. The DOSBox flag implementation
  mentions a similar design in Bochs. It retains its GPL header.
* The checker rejects NULs, known removed symbols and long numeric
  initializers (12 hexadecimal or 20 decimal values with separators).
  Reviewed exceptions are zero-filled invalid ModR/M slots and AT
  repeat timings. DOSBox retains its mode geometry, flag parity logic,
  device identification strings, CP437 messages and short commented
  x86 callback sequences including the internal program stub in
  [programs.cpp](https://github.com/libretro/dosbox-svn/blob/cde336e86fb71a036a560912f6fa19aa6aa3ac41/src/misc/programs.cpp).
  No external BIOS, font, system disk, DOS executable, Syslinux, mtools
  or private library enters the selection. Text and attribution checks
  cannot establish the history of every constant or resolve all rights.
* [prepare.py](../../engines/nokiageos/portable/prepare.py) makes two
  additional changes in a fresh copy. It bounds and flushes disk I/O
  and preserves ARM64 d8–d15. The local
  timer, display and key adapters replace upstream SDL support.
  The frontend disables its automatic overlay and external file service.
  The disk, US keyboard and PC speaker remain. CD, optional sound cards,
  modem and direct serial devices have no active backend.

[plan.py](../../engines/nokiageos/portable/plan.py) checked 94 unique
units and 78 reachable headers on each target. A comparison with removed
definitions exposed the unconditional registration of `CDROM_Image_Init`.
[devices.cpp](../../engines/nokiageos/portable/devices.cpp) now supplies
the inactive handler. The checker found exactly one source definition for
each of 38 registered section callbacks including the conditional PCI
handler and excluding the disabled debug and IPX registrations.
It follows literal includes with the build search order and known
inactive branches. Unknown conditions can contribute both branches.
This is a source inventory check. It cannot establish preprocessor,
compiler, ABI, linker or runtime compatibility.

| Generated file | SHA-256 of the ordered lines | Result |
| --- | --- | --- |
| `android.list` | `28fea34498064844d88314918e5de2f7e707f460cf7464d75339d37cefff70cf` | ARM64 libco, 41 system imports, 25 inactive |
| `host.list` | `efbce490a84dbbda39df8f34741fa40016c4b2e127e23167974dc70d379b7f8b` | Linux ucontext, 40 system imports, 26 inactive |
| `defines.list` | `cf83f531e8ca9e9fa94fb9e9a66d8ff13435e2890cd817e378b0593581dd5ec6` | Interpreter, clock_gettime, libretro and local SDL names, reduced scalers |
| `includes.list` | `6f5a3f353c3305a461e7bc4eae80ca4ec31ab1d77e45ba338b3d59c335d395a6` | Local adapters, DOSBox source, common API and DOSBox includes |

## Reproduce the focused checks

Run from the repository root with the shared workstation environment.
Each CPU phase starts below 68 °C under the common lock at nice 18.
Use one job and fresh work directories. The
[input procedure](../../engines/nokiageos/README.md#prepare-only-the-selected-sources)
lists the ten upstream inputs. The optional last argument to the stage
test repeats selection and the commit and tree tamper checks. Omit it
for an offline check with just the verified tree.

```bash
source build/continuation-1229/environment
base=build/continuation-geos
recipe=engines/nokiageos/portable
src=$base/verified
probe=tools/nokiageos-probe
work=$base/another-run
cold_job python3 -B "$recipe/prepare.py" verify "$src"
cold_job python3 -B "$recipe/prepare.py" prepare "$src" "$base/another-review"
cold_job python3 -B "$probe/test_stage.py" "$src" "$base" "$base"
cold_job bash -c 'unset CPATH C_INCLUDE_PATH CPLUS_INCLUDE_PATH LIBRARY_PATH
    python3 -B "$1/host.py" adapters "$2" "$3"' check "$probe" "$work" "$src"
```

Source, plan and staging tests cover changed and missing files, links,
extra private files, missing headers, duplicate handlers and reintroduced
byte arrays. The ELF reports are synthetic. GNU as and objcopy regenerated
the boot asset. The [replacement checks](../../tools/nokiageos-probe/adapters.cpp)
used selected DOSBox register types and generated data for AAD, word and
doubleword shifts, keys, commands, cursor, glyph scaling and DAC bounds.
Focused host syntax checks during this review covered the frontend, display,
devices, text, video, mode setting, BIOS keyboard, support and mouse units
as edited. Only the last three checks used the final `verified/` selection.
To repeat these three checks with the generated definitions, use the
prepared copy from the commands above.

```bash
cold_job bash -c 'set -eu
    unset CPATH C_INCLUDE_PATH CPLUS_INCLUDE_PATH LIBRARY_PATH
    mapfile -t flags < "$1/defines.list"
    db="$1/dosbox-svn"
    g++ -std=gnu++14 -DGEOS_HOST -fsyntax-only "${flags[@]}" \
        -I"$2/include" -I"$db/src" -I"$1/libretro-common/include" -I"$db/include" \
        -include retro_endianness.h "$db/src/ints/bios_keyboard.cpp" \
        "$db/src/misc/support.cpp" "$db/src/ints/mouse.cpp"' check "$base/another-review" "$recipe"
```

No complete preprocessing, compilation or link was attempted in this review.

## Earlier host results

These seven phases passed on the initial 227-file selection. They were
not repeated after the source reduction. The JVM used one active processor
and a 160 MiB heap. For a future repeat with a fresh work directory use
the same variables as above.

```bash
for phase in fixtures sectors compile exercise inspect reopen private
do
    cold_job python3 -B "$probe/host.py" "$phase" "$work" "$src" || break
done
```

* Both copies of the FAT and all allocated chains matched on two generated
  33,546,240-byte disks. Checked both driver choices, driver reuse, title
  replacement, installer help, standalone GEO and single-GEO ZIP. Rejected
  multiple applications, ambiguous targets, duplicate and escaping paths,
  long DOS names, incomplete DOS sets and a truncated existing disk. Failed
  replacements left the previous system intact.
* A focused link of DOSBox's patched `bios_disk.cpp` read 157 sectors of an
  80,001-byte generated pattern using cylinder, head and sector addressing.
  It rejected a write beyond the disk and changed one document byte from
  0 to 9 on the first disk. A separate reader saw the flushed write. A fresh
  JVM recomputed the same package ID and reopened the disk with the system
  snapshot removed. Independent reads showed 9 and 0. The private path
  selected its original marker disk. No existing user data was used.
* The actual Java importer and session ran with small Android and library
  stand-ins. The production C runner used a [test endpoint](../../tools/nokiageos-probe/test-core.c)
  in place of DOSBox for video and input. Two delivered buffers, including
  one identical frame, counted twice. Null submissions counted zero. Checked
  the 640 × 200 crop, Up with Enter, release on pause, suppression while
  paused, resume, F1 and clean shutdown. The shared FPS hook counts complete
  display records. No Android HUD rate, interpolation or speed measurement.
* Source and stage tests rejected changed, missing, linked and extra inputs.
  ELF parser cases used synthetic reports. Dependency preprocessing covered
  the selected host units. Focused syntax checks passed for the device
  adapter, runner, modified libretro frontend, MIDI and Linux common code.
  Checked `src/ints/bios.cpp` and `src/misc/programs.cpp` with the initial
  build flags, `g++ -std=gnu++14 -DGEOS_HOST -fsyntax-only` and the prepared
  sources. The recipe selects `clock_gettime` and libc `vsnprintf` together
  to avoid both the legacy `sys/timeb.h` and the extra formatting library.
  GNU as produced both the MBR code and the 160-byte diagnostic MZ without
  relocations. Shell syntax, Python parsing and scoped whitespace checks passed.

## Pending checks

The full interpreter link exceeds this pass's CPU scope. For a future
Linux server check, build the optional host runner and use the generated
test directory from the preceding steps. The [diagnostic](../../tools/nokiageos-probe/diagnostic.S)
is designed to show one dot, save on Enter and show two dots on cold start.

```bash
bash engines/nokiageos/portable/build.sh "$src" "$base/linked-host" host
python3 -B "$probe/linked.py" "$base/linked-host/host-runner" "$work"
```

Neither the diagnostic nor the 16-bit loader ran in a linked emulator here.
The optional DOS files were inert generated data. No real Nokia launch,
gameplay, game save, audio, Android build, rendered UI, in-app backup,
controller remap, device update or release verification. The portable
installer accepts DOS 8.3 names and creates a distinct system snapshot and
disk per card. Existing private saves stay on their original disks without
automatic migration. Test the two real targets and compare both sets of
cards, documents and settings across backup, restore and an in-place update.
