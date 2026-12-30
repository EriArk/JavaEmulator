# Verified joint ARM64 inputs, 30 December 2026

This local Linux result covers the [joint debug selection](2026-12-30-joint-preview.md)
for [#161](https://github.com/EriArk/JavaEmulator/issues/161). No remote
build, Android APK, installation or distribution resulted from this check.

## Reviewed input set

The [public assembler](../../tools/remote-build/prepare_platform.py) processed
the 14 [pinned public layers](../../tools/remote-build/platform-archives.sha256)
and the [reviewed board replacement](2026-12-30-board-followup.md). The
[portable kit](../../tools/remote-build/portable_kit.py) supplies the other
18 modules. The Siemens target remains separate.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `platform-inputs.zip` | 106826083 | `82a97f85649d8effee21eaf7e06287f01b1e01603a95cd3b31f00cdea40893e1` |
| `platform-sources.zip` | 421751095 | `fb5bcad91a9b56f749a8d4928dfadd37a11ce2da15458539e59a06096b95c546` |
| `portable-kit.zip` | 63930497 | `477c0615c75e845c18d27afb8e9e03b5d239efc09155f44b6c9586b162b18b88` |

I compared every uncompressed public member with the 26 December
[restored pair](2026-12-26-platform-restoration.md). All 2,484 input
paths were present. Only `build/thumby-color/assets/boards/pico/core.wasm`
changed. All 1,766 existing source members were identical and a single
`board-support/thumby-zero-timeout.txt` was added.

A fresh [public restore](../../tools/remote-build/restore_platform.py)
matched all 2,484 files byte for byte and validated 50 required paths.
The checks for a nonempty destination refused to overwrite it.

## Board complaint and the RC 11 boundary

The local [published RC 11 package](../releases/v1.0.0-rc.11/SHA256SUMS)
lacked both `core.js` and `core.wasm` under each of `assets/boards/esp/`
and `assets/boards/pico/`. This accounts for the native runtime error in
that package. The version on the reporter's device is unknown. Supplying
an ESP8266 ROM cannot add a missing engine to an APK. No ROM was needed
to make this comparison.

Against the new pair the package matched 101 of 119 board assets. Thirteen
entries were missing and five differed, including the earlier Thumby
libraries and notices. All 2,314 other staged assets matched. The public
comparator found six byte-identical libraries and 35 with matching ELF
load images after stripping.

A separately generated **layout ZIP** included the staged components and
necessary checked-in assets without compiling an Android application.
It matched all 41 staged native libraries, 119 board assets and 2,314 other
assets. The strict 16 KiB check failed only for `libSDL2.so`, which still
has 4 KiB alignment. This ZIP does not test Gradle merging, actual
packaging, startup, WebView, sound, persistence or gameplay.

## Fresh joint stage and source transfer

The [joint stager](../../tools/remote-build/joint.py) checked all three
input digests in fresh directories. The real inputs retained 2,482 public
files and added 1,636 portable source files. The three shared RP2040
files matched byte for byte. The old ExEn library and its notice alone
were removed from scratch storage. A streamed comparison found exactly
4,118 files under 38 top-level build directories, with no extra path or
symbolic link. The second restore rejected the populated destination.
The public pair is unchanged and still includes the historical ExEn
source supplement. Keep these internal inputs separate from any proposed
public corresponding source.

A static audit at `93b47040` counted 65 selected project namespaces,
1,936 Java sources, 71 manifests and 465 asset paths. The audit did not
identify a definite Java or manifest collision. The two SDL Java classes
the iPhone host needs are present in the restored stage. External Android
dependencies, variant resolution and final manifest merging require AGP.

I rehearsed [Git source transfer](../../tools/remote-build/joint_linux.py)
locally at `5de289fbdd21acec1ed5066c906a58b234fb2658`. The published
prerequisite was `cffc2af0cf729be059627573061cf9721a28b9d8`. Git verified
the single HEAD bundle, 22,896,126 bytes with SHA-256
`d0ac71e364e704834d05043601547486e98654043c41812ec7d20a1e3780880d`.
The name screen found none of the selected private or binary patterns
among 1,389 added or changed blob versions. That check does not establish
the terms of every file. Recreate the bundle for any later revision.

Three focused [Linux checks](../../tools/remote-build/test_joint_linux.py)
used generated receipt and ZIP fixtures. The client now requires the
14 direct link products, three separate CMake or Rust selections, four
pinned LLVM grants and three tool digests. Before promoting a download
it also checks the receipt again and hashes the 14 libraries from the
archive. The simulated receipt replacement and changed Didj digest were
rejected. No live APK or NDK output was used.

## BlackBerry RAR importer

The [joint restorer](../../tools/remote-build/joint.py) checks the raw
public importer before unpacking the portable kit and again when reading
the retained public inputs. The packaged pin stays separate. Three focused
tests covered staging, the retained view and the absence or substitution
of the importer. The original archive and the restored stage both contained
the [reviewed input](2026-12-30-blackberry-rar.md) of 2,322,656 bytes,
SHA-256 `b6457607f56fef775e0337ab2ab8024754cc4306068f3edca5bb4fea4a04d991`.
The 456,024-byte stripped output in RC 11 matched its [own pin](../../tools/remote-build/joint-public.sha256)
and was rejected as an input. The local log is `logs/joint-rar`. This
check does not exercise archive import in the Android player.

## Local reproduction

The ignored evidence root on this workstation is `build/continuation-1229`.
The files are `platform/verified` and `verified-inputs-18-fonts/portable-kit.zip`.
The logs are `logs/pack59-slow`, `logs/pair-{compare,restore,public,fixture}`,
`logs/joint-real`, `logs/linux-product` and `delta-fITV52/check.log`.
The source audit is in `build/continuation-joint-java/notes.md`. Use
the [builder instructions](../REMOTE_BUILDS.md#joint-arm64-integration-preview)
for new input sets. Run checks only in fresh scratch space.

```bash
d=build/continuation-1229
source "$d/environment"
# Individual comparison steps take one of compare, restore, public or fixture.
python3 -B "$d/archives.py" python3 -B "$d/verify_59.py" compare
stage=$(mktemp -d "$d/stage-XXXXXX")
python3 -B "$d/archives.py" python3 -B "$d/check_joint_restore.py" "$stage"
```

The existing 59-shelf public package remains separate. The 89-shelf
debug projection still needs a real builder and full APK verification.
No public or private application was replaced. No live release recheck
was performed for this staging run.
