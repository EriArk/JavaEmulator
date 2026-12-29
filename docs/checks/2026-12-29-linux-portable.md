# Sharp Zaurus and LeapFrog Didj source candidates, 2026-12-29

Local work on `main` for issue #161. Both selections are opt-in debug modules.
Only Linux host tests ran. No APK, release or Android runner was produced.
The earlier [Zaurus](2026-12-04-zaurus.md) and [Didj](2026-12-04-didj.md)
device results belong to the private configurations.

## Inputs and separation

| Shelf | Default private recipe | Candidate and retained player inputs |
| --- | --- | --- |
| 78 Sharp Zaurus SL-C3000 | [Frond APK and headers](../../engines/zaurus/build-native.sh), `zaurusCore=frond` | `-PzaurusProbe=true -PzaurusCore=portable` selects the source-built Spitz interpreter. Players still import the NAND, HDD1 seed and Qtopia IPKs. The game keeps its own `machine` directory, disk and checkpoint. |
| 79 LeapFrog Didj | [didjemu and Unicorn](../../engines/didj/build-native.sh), `didjCore=unicorn` | `-PdidjProbe=true -PdidjCore=portable` selects didjemu with the shared SkyEmu CPU. Players still import LF1000 system files and software. The writable overlay remains in the game's `userdata` directory. |

The [Zaurus list](../../engines/zaurus/portable/sources.sha256) pins Frond
[v0.21.0](https://github.com/roge-rm/frond/tree/9aa862dc8c48d24b7de183b258a1b8086b96e397)
with its GPL text, README licence section, component index, zip/miniz and
ymfm notices. Frond credits CloudpilotEmu and uARM. The selected
`common/md5.cpp` identifies the [card identity implementation](https://github.com/Zunawe/md5-c/blob/f3529b666b7ae8b80b0a9fa88ac2a91b389909c7/README.md#L9).
Its permission record is pinned separately. The recipe omits the prebuilt
Frond libraries, SDL, Dynarmic, Palm UAE, the Palm injection path and
the host network stack. Shared PXA peripheral code remains. The
[offline adapter](../../engines/zaurus/portable/offline.cpp) serializes the
inactive PACE and network chunks and rejects active state. Disk preparation
now requires an existing empty output file and refuses symbolic links.
The Android importer supplies a temporary file.

The [Didj list](../../engines/didj/portable/sources.sha256) keeps the private
recipe's revisions of didjemu, gl4es, Ogg, Vorbis and Theora. The exact
SkyEmu ARM header and MIT licence match the [shared pins](../../engines/arm/sky/prepare.py).
The existing Android patch precedes the [CPU and loader changes](../../engines/didj/portable/sky.patch).
The [adapter](../../engines/didj/portable/cpu.cpp) handles ARM and Thumb,
Linux calls, return gates, nested calls and cooperative thread state through
[arm.c](../../engines/arm/sky/arm.c). No Unicorn, QEMU or other shelf's guest
image is required. gl4es stays static in the recipe. Generated notices
include didjemu, SkyEmu and gl4es MIT texts, the selected component header
credits, the SPDX SGI-B-2.0 template, Xiph copying terms, Vorbis LPC
credit and the Theora licence statement.

Only upstream source and notice files were collected. The revision and file
digests in the two lists are the reproducible input records. Source trees,
compiled host probes, generated data and previews stayed in ignored
`build/continuation-linux/`. No proprietary game, firmware, BIOS, ROM,
upstream APK or precompiled engine was used. Each portable Android resource
set uses its own original vector sticker. The private sets retain their
existing WebP tasks. The private profiles remain the default. The standalone server integration is described below.

## Reproduce on a Linux host

Use Bash, Python 3, GNU patch, binutils, a C11 and C++20 compiler, EGL
headers for the optional graphics syntax checks, and a sparse-file capable
filesystem. Run from the checkout root. The input root below contains
the upstream component directories named in the lists. A clean machine can
populate each separate root with `python3 -B tools/linux-guest-probe/prepare.py fetch PLATFORM NEW_ROOT`.
Only this explicit fetch mode accesses upstream. To copy a local checkout
selection instead, append `--inputs INPUT_ROOT`. Both modes verify each
file. The run here used local inputs and offline preparation.

```bash
set -euo pipefail
probe=tools/linux-guest-probe
base=build/continuation-linux
mkdir -p "$base" build/continuation-1229
work=$(mktemp -d "$base/recheck.XXXXXXXX")
inputs="$base/src"
short_step() {
    nice -n 18 flock build/continuation-1229/cpu.lock bash -c '
        if [ -r /sys/class/thermal/thermal_zone0/temp ] &&
           [ "$(cat /sys/class/thermal/thermal_zone0/temp)" -ge 75000 ]
        then
            exit 75
        fi
        exec "$@"
    ' bash "$@"
}
bash -n "$probe/build.sh"
bash -n "$probe/host.sh"
for p in zaurus didj
do
    short_step python3 -B "$probe/prepare.py" prepare "$p" "$work/$p" --inputs "$inputs"
    short_step python3 -B "$probe/test_prepare.py" "$p" "$inputs" "$work"
done
for step in miniz TarStream Ext3Writer Fat32Writer ZaurusCf disk Logging Chunk ChunkProbe offline checkpoint nand runner soc
do
    short_step bash "$probe/host.sh" zaurus "$work/zaurus" "$work/z" "$step"
done
for step in sky cpu emu threads linux loader run main hle_ldso host hle_audio hle_video hle_gles
do
    short_step bash "$probe/host.sh" didj "$work/didj" "$work/d" "$step"
done
```

Each step is independent of the lock after it exits. On exit 75, allow
cooling and repeat that step with the same work directory. The actual
run split these invocations across cool intervals.

## Results and boundaries

* Offline preparation passed for 322 Zaurus files and 280 Didj inputs plus
  one generated Ogg type header. Both patch sequences applied with zero
  fuzz. A separate `fetch --inputs` and `prepare` pass reproduced the
  tested source trees and notices byte for byte (`diff -qr`).
  Notice SHA-256 values matched [check.py](../../tools/linux-guest-probe/check.py).
  Missing, linked and modified inputs failed. An unlisted input stayed out.
  Missing, empty, extra and linked stage files and a changed notice failed.
  The ARM64 ELF validation cases used **synthetic readelf reports**.
  Both actual Linux test executables exported their own expected identity
  in the dynamic symbol table.
* Zaurus built a sparse disk from generated gzip/USTAR seeds using
  the runner's [disk helper](../../engines/zaurus/disk.h) and Frond writers.
  The 4,095,737,856-byte image used less than 64 MiB of allocated space.
  MBR partition boundaries, two ext3 magic values and the FAT32 signature
  matched. A nonempty output stayed intact. Linked inputs and outputs,
  a missing seed and a traversal path failed. Generated backup records
  exercised the real DBK importer and boot payload extractor across two
  noncontiguous blocks. Truncation, a bad
  tag, a missing block and a duplicate block failed. The payload contained
  only inert markers. Frond's chunk writer and loader round-tripped the
  inactive state and rejected truncation, active Palm state and active
  networking. The runner and patched PXA translation units passed host
  syntax checks.
* Didj ran a generated 512-byte ELF32 ARM shared object through the patched
  loader. The test checked a relative relocation, ARM addition, Thumb
  `gettid`, a nested five-argument call, TLS and child thread execution.
  Guest calls wrote four bytes, then a second process reopened and verified
  them. Truncation, wrong ELF class, missing dynamic terminator, a dependency
  path, a symlink and a parent path were refused before the valid module
  mapped at `0x40000000`. An invalid service slot and an unmapped fetch
  stopped execution. Host syntax checks passed for main, dynamic loading,
  display host, audio, video and GLES code.
* Both vector XML files parsed. Local SVG previews of their paths were
  visually inspected at 480 × 444 and 480 × 246. Android screens, focus,
  controller and touch interactions were outside this run.

## Isolated server recipe and remaining checks

On the Linux server, in a fresh build area with NDK 28.2.13676358 in
`ANDROID_NDK_HOME`, CMake, Python 3, GNU patch and readelf, run
`bash tools/linux-guest-probe/build.sh PLATFORM INPUT_ROOT` once per platform.
The recipe refuses an existing destination. It prepares offline and
checks the two-file stage before moving it to `build/PLATFORM-portable`.
The expected files are `jniLibs/arm64-v8a/libPLATFORM_run.so` and
`assets/licenses/PLATFORM-portable.txt`. Substitute `zaurus` or `didj` for
`PLATFORM`. The module pre-build check repeats the inventory, notice and
ELF checks. The marker distinguishes accidental runner substitutions.
It provides no cryptographic build attestation.

The [isolated debug recipe](../REMOTE_BUILDS.md#isolated-portable-debug-build)
selects both runners, uses the existing Java activities and requests extracted
native libraries to let Android run each child process. The kit pins all
602 inputs before restoring the two source trees. The shared checker
distinguishes the runners from JNI libraries, validates staging and compares
the merged bytes. It also rejects legacy libraries, extra stickers and
system images. The source-only two-platform ZIP exported and verified as
`ad2a95636e71b827d69eddd94493d473c82e5035416b09a6a828a69f543c170f`.
Both `python3 -B tools/test_portable_cores.py -k linux` cases passed with
synthetic ELF reports and package files. Both portable-kit exchange tests
passed. The combined check still needed the parallel V.Smile artwork update
at this point. No actual ELF was cross-compiled in the integration step.
The current app dependencies are debug-only. Review the final linked
components, static C++ runtime notices, corresponding source, artwork and
package contents before distribution. No Gradle, SDK, Android link, APK,
private rebuild, device run or live release-state check took place.
Real firmware boot, title compatibility, interpreter speed, audio and
rendering, Show FPS, pause/resume, checkpoint interoperability, game/save
visibility after update and the full Retroid lifecycle remain open.
