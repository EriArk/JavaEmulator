# Offline WinCE ARM64 replacement check (#161)

This private experiment rebuilds the two JNI libraries from source with warm
Cargo targets. It does not patch a stripped ELF in place. The two inputs are
the individual stage checks, before APK packaging. The probe has no network,
signing, Gradle, installation or publication step.

## Inputs

Use an empty writable /work in the offline Linux builder with Python 3.11+,
Git, GNU cp, Rust and Cargo 1.91.1, Rust's aarch64-linux-android target and
NDK 28.2.13676358. Keep the original work directories read-only. Each must
contain hle/, target/, native/libwince_sky.a and its stripped library at the
top level. Pocket PC also needs native/libxmp-lite.a. Use trusted caches
from the matching builds, since Cargo can run cached host tools.

| Mount | Original library | Required SHA-256 |
| --- | --- | --- |
| /prev/pc | libabysspocketpc_portable.so | 83bc5074fe46b82e071c81f757d4373b826c3e39dc0238335b057bcbbd322c20 |
| /prev/giz | libabyssgizmondo_portable.so | 33a4e0b21e7ae942bb655fd5a9d7082cf868b176704969031ada2d13979dee35 |

Use the matching repository files from 87eddba6 and the new probe. To
populate a fresh staging directory on the workstation, set STAGE to its
absolute path and run from the repository root.

```bash
set -euo pipefail
git archive 87eddba6 LICENSE engines/{wince-portable,arm/sky/prepare.py} \
  engines/{pocketpc,gizmondo}/bridge/src/main/assets/licenses \
  engines/pocketpc/{session-clock.patch,fmod.rs,host/com/pockethle/app/NativeBridge.java} \
  engines/gizmondo/{host.patch,host/io/github/eriark/abyssme/pocketpc/GizmondoBridge.java} \
  | tar -x -C "${STAGE:?}"
install -Dm600 tools/wince-probe/relink.py "$STAGE/tools/wince-probe/relink.py"
```

## Run inside the container

Mount the staged files as /work and the [reviewed kit](../../docs/checks/2026-12-30-wince-fonts.md)
as /sources/portable-kit.zip read-only. Disable networking. Use the same
absolute /work/build paths as the original jobs for Cargo cache reuse.
Run this block once, or use the equivalent private container wrapper.

```bash
set -euo pipefail
umask 077
cd /work
export HOME=/tmp ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
export BUILD_JOBS=1 CARGO_NET_OFFLINE=true RAYON_NUM_THREADS=1
kit=/sources/portable-kit.zip
echo "477c0615c75e845c18d27afb8e9e03b5d239efc09155f44b6c9586b162b18b88  $kit" | sha256sum -c -
mkdir build
unzip -q "$kit" 'portable/pocketpc/*' 'portable/gizmondo/*' -d build
python3 -Bu tools/wince-probe/relink.py build/portable /prev/pc /prev/giz build
```

## What a pass means

The probe checks the originals, restores the pinned source and notice
inventory, compares generated files with the cached workspace and reuses
their timestamps. It copies the native archives and Cargo targets, then
removes the old shared objects from those copies. It changes only disposable
sources and locks. No source pin or registry checksum is relaxed.

* Both builds use a local copy of newtua-common 0.1.2. Pocket PC also uses
  a local copy of registry newtua-nsis 0.1.1. Gizmondo retains Reborn's
  modified vendored NSIS. Each replacement defines a distinct marker
  function. A temporary call through pocket-library in the existing
  nativeIsRunning JNI entry keeps both reachable under ThinLTO.
* Gizmondo substitutes the kit's unmodified Liberation Sans Regular and Bold
  for Wine Tahoma Regular and Bold. Liberation is already embedded elsewhere.
  The probe checks both copied inputs, recompilation of pocket-kernel,
  disappearance of both complete Wine faces and retention of both substitutes.
* Cargo runs frozen with the Sky feature, API 29 and one job. Its JSON
  records must show actual target compilation of the selected manifests.
  Both stripped results must differ from the pinned inputs, contain both
  respective markers and pass the normal AArch64, SONAME, dependency, JNI
  and 16 KiB LOAD alignment checks. The originals are hashed again.

Require exit zero and `PASS both Android ARM64 replacement builds`.
Keep the output log and build/wince-work-{pc,giz}/cargo.jsonl. The probe/
subdirectories contain instrumented test libraries. Use fresh directories
for retries. These files are unsuitable for packaging. The restored notices
describe the baseline. This does not test rendering, installer behavior,
device compatibility or distribution readiness.

## 2026-12-31 result

Both offline ARM64 substitutions passed with the inputs above. The modified
Pocket PC result was `c72b5460ef611717b1d17fb358f83f54b4254d15ca7d9d50012aabf7b1fc1564`
and Gizmondo was `545a38db2d060feb26671987e93b377cda9da8f82255757147453ad671a10102`.
The instrumented outputs remain separate from the APK inputs.
