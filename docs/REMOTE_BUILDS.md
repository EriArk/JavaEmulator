# Remote Android Builds

Manual SSH builds use a dedicated Docker environment. They do not enable GitHub
Actions, publish a release, replace a device installation or move signing keys.
The current public Beta 5 used an explicitly authorized local Linux build and
host signing. The server remains the default for subsequent maintainer builds.
See [release evidence](releases/v0.7.0-beta.5-checks.md).
This is now the default maintainer APK build path. Keep the local contributor
workflow available, but do not silently fall back to a heavy Windows build when
the server is unavailable; report the problem and preserve the local disk space.

## Layout and Limits

The build account owns `~/abyssme-build`: a public Git checkout, pinned Symbian
sources, Gradle caches, temporary files and dated output folders. No service data,
Docker socket, SSH keys, local games, firmware or production signing configuration
is mounted inside the compilation container. It has no exposed port, runs as the
host account UID with dropped capabilities and a read-only root filesystem.

Only one build may hold the account's lock. Compilation is limited to two CPUs,
4 GiB RAM with no additional swap, one Gradle worker and one native compile job.
A private joint preview uses one CPU and lower scheduling weight.
The launcher waits up to ten minutes for 4.5 GiB available host RAM before
starting and checks again after setup. Live services take priority. The initial
SDK image installation is separate from compilation.
No existing image, volume, service or Windows cache is automatically deleted.
Output and cache retention is explicit, not an unattended cleanup job.

On the Linux maintainer workstation, the SSH alias for this host is `abyssdeck-server`. The Windows alias is `books-server`. The private Windows Phone .NET build used the existing builder image and the same account-wide build lock. [WP7 build inputs](../engines/winphone/README.md)

## Linux workstation test APKs

Run the full local packaging command with the disk-backed launcher. SDK and
Gradle compilation still use the server. For a prepared combined tester APK,
the following command aligns it and calls the isolated signing service.
Set `ABYSSME_TEST_SIGNER` to the absolute path of the trusted executable
that accepts the aligned input and the output path. Only the APK travels
between the workstation and signer. The replacement tester uses
`io.github.eriark.abyssme.app.dingoocheck.debug`. The client checks
the package ID, ARM64 ABI, certificate, catalogue and alignment. Before signing,
the [tester check](../tools/remote-build/verify_tester.py) reads the app's
compiled DEX flags, compares the enabled shelves with the full tester
inventory (currently 90, including Siemens) and checks that each external
installer is defined once. Review `tester-platforms.tsv` in the evidence
directory. Before and after signing, the packager also checks all 48
Symbian runtime files and the [native board payloads](../engines/boards/runtime.py)
for ESPboy and Thumby Color, including their notices and shared scripts.
These checks do not establish device compatibility or a right to distribute
the package.

```bash
bash tools/remote-build/package-tester.sh /path/to/prepared-tester.apk
```

For a combined tester distribution, mount a private directory containing
only `tester-feed.txt` read-only outside the checkout. It contains the
reviewed HTTPS address of the signed **catalogue**, separate from the
tester APK download. Use `-PtesterFeedAssets=/tester-feed` with
`-PportableCandidate=tester` only. Keep the private job, its cache and
output separate from the public checkout and source archives. Every tester
recipient can read this address. Never include credentials or secrets.
Local builds may omit the directory for manual setup.

Set `ABYSSME_TEST_FEED_FILE` to the absolute local path of the reviewed
address file when running the tester packager. It compares the exact
asset before and after signing. The joint check rejects the asset in
public and preview packages. Verify the resulting signed catalogue and
the live offer independently as described in [RELEASING](RELEASING.md).

For other build, download or repack recipes, pass the command and its arguments
directly. Resolve input paths before invoking the launcher. For example, a
server transfer can verify the expected digest before promoting the APK.

```bash
python3 tools/remote-build/test-build.py -- bash -ec '
    scp "$1" candidate.apk
    printf "%s  candidate.apk\n" "$2" | sha256sum -c -
    mv candidate.apk "$ABYSSME_ARTIFACTS/AbyssME-debug.apk"
' bash "$remote_apk" "$expected_sha256"
```

Each invocation prints its unique `build/test-runs/` directory on Data.
The working directory, native temporary directories and Java temporary directory
belong to that run. Tools can use `ABYSSME_REPO` for project inputs. Write
screenshots and reports directly into `ABYSSME_EVIDENCE`. The launcher keeps
them and the combined output log on every exit. It promotes the staged
`artifacts/` directory on success. Failure, Ctrl+C, HUP and TERM discard the
run’s scratch files and partial APKs. A different on-disk root can be selected
with `ABYSSME_BUILD_RUNS`. A RAM-backed destination is rejected.

## Run from Windows

Use the project's existing verified SSH alias. The default is `books-server`;
the launcher does not change host keys or enable password/key forwarding.

```powershell
# Commit/push first. No uncommitted/private files are copied to the server.
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision HEAD -Mode unsigned
# Optional isolated debug APK instead:
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision HEAD -Mode debug
# Java/Mophun-only ARMv7 target (no Symbian source restoration):
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision HEAD -Mode unsigned -Target armv7
```

The server fetches the exact full Git SHA from the public origin. Dirty remote
checkouts are rejected rather than reset. Cached native sources are restored from
the hash-pinned published source bundle, never from a phone/game collection.
On Linux, restoration retains ZIP executable bits and normalizes CRLF in UTF-8
text inputs, including C headers scanned by FFmpeg's configure script. Binary
files are unchanged. Existing inputs must match the archive or its normalized
equivalent; modified files are not silently replaced. The original source
archives remain byte-identical and hash-verified.
Combined runs check source restoration and signing/mode/resource validation,
build all three engines and run app/converter JVM tests. ARMv7 runs skip Symbian
restoration, check incompatible modes/flavors, build Java/Mophun with 32-bit peer
and audio dependencies, and run the same JVM tasks. The default target remains
`combined`; artifact names, run directories and provenance record the selected
target. This target extension has local validation only; a fresh server round trip
is still required. Unsigned
Release also runs the production-payload guard. It exports the APK, checksum,
test XML, guard logs, build log and `BUILD-INFO.json`; unsigned Release also
retains the R8 crash-deobfuscation mapping. Downloads are verified locally under
`build/remote-artifacts`, on the project drive rather than a temporary C: folder.

## Public ARM64 platform target

Use `-Target platform` to exercise the existing 59-platform selection, including
ESPboy and both Thumby runtimes. The default `combined` target omits these boards.
This opt-in target adds `-PplatformRelease=true` to `-PsymbianRelease=true` and
`-PsymbianSourceDir=/sources/symbian`. It supports `unsigned` and `debug`.

The builder must already have reviewed regular files named `platform-inputs.zip`
and `platform-sources.zip` in `~/abyssme-build/sources/platform/<full-git-sha>/`.
Use both **whole ZIP** SHA-256 values from the review for that revision.
The launcher neither uploads nor downloads these archives.

```powershell
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision $revision -Mode unsigned -Target platform `
    -PlatformInputsSha256 $inputsSha256 -PlatformSourcesSha256 $sourcesSha256
```

### Preparing the platform pair

Use [the preparation record](checks/2026-12-26-platform-restoration.md)
to identify the 14 public layers and [the board recipe](../engines/boards/README.md#complete-runtime-kit)
to reproduce the current board kit. Use the original basenames in
[the archive lock](../tools/remote-build/platform-archives.sha256).
The first argument can be repeated for separate archive directories.
Keep the reviewed input and source ZIP hashes with the selected revision.

```bash
python3 -B tools/remote-build/prepare_platform.py \
    --archives "$HISTORY" --boards "$BOARD_KIT" "$PAIR"
(cd "$PAIR" && sha256sum -c SHA256SUMS)
```

The [preparation helper](../tools/remote-build/prepare_platform.py) uses the
public RC 11 APK only as a source for the pinned ExEn library. It replaces all
board roots, keeps independent source supplements and writes into a new
directory. The [restore helper](../tools/remote-build/restore_platform.py)
checks both pins and the board inputs and sources before restoring the
allowed public stage paths. Pass the resulting pair to the platform target.
Neither the board kit alone nor the two original RC 11 supplement ZIPs are
sufficient for a clean checkout.

Each run uses a temporary checkout and a new Symbian source tree. The
separate RC 11 Symbian archive cache is checked against its published
hash and the dependency lock in the requested revision. The normal host
limits and account lock apply. The temporary checkout is removed on exit.
Both modes run [the package comparison](../tools/remote-build/verify_platform.py)
before export and record both pins in `BUILD-INFO.json`. Unsigned builds
also run `:app:verifyProductionApks`. Repeat the [release checks](RELEASING.md)
on the signed artifact.

## Isolated portable debug build

The separate `portable` target requires `debug` mode. Use a prepared Linux
host stage for the five [original module selections](checks/2026-12-26-portable-packaging.md).
The [two SAMD21 additions](checks/2026-12-29-samd21-portable.md) build from
the checkout and use no external kit entries. The [independent ExEn player](checks/2026-12-29-exen-runtime.md)
also builds from this checkout. It replaces the engine on an existing shelf
and uses separate saves. The [Zaurus and Didj runners](checks/2026-12-29-linux-portable.md) use 322 and 280
pinned upstream files respectively. Prepare them in fresh directories with
the following commands. For local input trees, append the matching
`--inputs /path/to/components` to each command.

```bash
python3 -B tools/linux-guest-probe/prepare.py fetch zaurus build/portable-upstreams/zaurus
python3 -B tools/linux-guest-probe/prepare.py fetch didj build/portable-upstreams/didj
```

For the [GamePark handhelds](checks/2026-12-29-gamepark-portable.md),
stage the five pinned files and their combined notice first.

```bash
python3 -B engines/gp2x/portable/prepare.py build/gp2x-portable/sources \
    build/gp2x-portable/assets/licenses/gp2x-portable.txt
python3 -B tools/portable_matrix.py
```

The matrix compares source selections to the published ARM64 inventory
and tester catalogue. Pass `--config PATH` to also compare the complete
portable debug BuildConfig.java after Gradle. Additional shelves stay
separate from replacements for already public engines.

The [WinCE hosts](checks/2026-12-29-wince-portable.md) add two frozen
workspaces. Use Python 3.11+ and Cargo 1.91.1. With a fresh cache, run
the following to collect 268 and 464 files respectively. The [Gizmondo font review](checks/2026-12-30-wince-fonts.md)
adds Wine's LICENSE and fonts/genttf.ff under `src/wine` in the cache.
Check the pinned font selection before building and the complete notice
after staging, as in `build-portable.sh`. For offline
reuse omit `--fetch`, retain the registry cache and set
`ABYSSME_SKYEMU_SOURCES` to the verified SkyEmu directory.

```bash
python3 -B engines/wince-portable/wince_sources.py collect pc "$WINCE_CACHE" \
    build/pocketpc-portable/sources --fetch
python3 -B engines/wince-portable/wince_sources.py collect giz "$WINCE_CACHE" \
    build/gizmondo-portable/sources --fetch
```

[Tapwave Zodiac](checks/2026-12-29-zodiac-portable.md) uses a separate
copy of the two verified SkyEmu inputs. Stage them on the preparation
host with `python3 -B engines/arm/sky/prepare.py build/zodiac-portable/sources`.

For the [Nokia Communicator](checks/2026-12-30-geos-integration.md), prepare
the [166 selected files](../engines/nokiageos/README.md#prepare-only-the-selected-sources)
in `build/portable-upstreams/nokiageos`. From an existing verified input tree,
copy it to that new location and check the result.

```bash
test ! -e build/portable-upstreams/nokiageos && \
    cp -a build/continuation-geos/verified build/portable-upstreams/nokiageos
python3 -B engines/nokiageos/portable/prepare.py verify build/portable-upstreams/nokiageos
```

The debug selection uses `-PnokiageosProbe=true -PgeosCore=portable`.
The offline server script assembles the loader with GNU binutils. The
source and builder archives contain no system snapshot, disk or game for
this platform.

The Nokia and Motorola modules reuse the GamePark source kit. The
[Maemo and MeeGo](checks/2026-12-29-nokia-linux.md) interpreter uses its
three stb files. [MotoEZX and MotoMAGX](checks/2026-12-29-moto-portable.md)
use all five and patch a temporary copy of the GamePark code. No new
phone archives, images, Java test stubs or player data belong in the kit.
The debug task sets `-PnokiaCore=portable -PmotoCore=portable` in addition
to the GamePark selection. Each library and notice has its own stage.

The [WP7 player](checks/2026-12-29-wp7-portable.md) is Java-only. Include
`-Pwp7Probe=true -Pwp7Core=portable`. No source ZIP entry, staged APK or
native library is needed. The verifier checks the source notice and the
final debug APK's [DEX class definitions](../tools/portable_dex.py) for
WP7, the Communicator and either selected Linux handset player. This check targets the
unminified debug variant. It does not certify gameplay.

Select all eighteen modules by default. The [Game.com addition](checks/2026-12-29-gamecom-portable.md)
requires six more pinned files after the [Tiger LCD and R-Zone work](checks/2026-12-29-tiger-portable.md).
Export 1,636 upstream files and three RP2040 companions. Earlier 1,634-file
archives lack the Wine files and must be regenerated. Rebuild the ten-shelf handheld library including [Leapster](checks/2026-12-29-leapster-portable.md)
and its notice together.
Supply the two locked Symbian ZIPs for OSP in `SYMBIAN_BUNDLE`. The GameKing
stage also needs the LunaSVG ZIP at preparation time. Retain the verified
RP2040 guest images and their source archive under `build/rp2040-boot/assets`.

```bash
python3 -B tools/portable_cores.py export "$OUT/portable-sources.zip" --symbian "$SYMBIAN_BUNDLE"
python3 -B tools/portable_cores.py verify --sources "$OUT/portable-sources.zip"
python3 -B tools/remote-build/portable_kit.py export \
    "$OUT/portable-sources.zip" "$OUT/portable-kit.zip"
```

Review the complete kit hash and provision that single file at
`~/abyssme-build/sources/portable/<full-git-sha>/portable-kit.zip` on the server.
As with the platform pair, the launcher leaves provisioning to the maintainer.
It does not transfer a working tree. Use the usual Linux packaging wrapper for
any APK preparation or transfer.

```powershell
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision $revision -Mode debug -Target portable `
    -PortableKitSha256 $kitSha256
```

The [restorer](../tools/remote-build/portable_kit.py) validates the kit
and creates a new stage. The [builder](../tools/remote-build/build-portable.sh)
runs the ARM64 builds serially with NDK r28c using the supplied inputs.
Only this target extends the base Android image with the [pinned Rust
toolchain](../tools/remote-build/portable-rust.sha256) for frozen builds.
Gradle assembles F-Droid debug and compiles its instrumentation sources.
The generated debug BuildConfig must agree with the portable matrix.
A separate check compares the packaged libraries, notices and guest assets.
The portable builder records the input pin and 17 Android library links
in `NDK-LINKS.json`. Review the [14 direct links](checks/2026-12-30-ndk-links.md)
and [three CMake and rustc links](checks/2026-12-30-ndk-indirect.md).
It checks the stripped libraries against the APK and the four NDK grants
against the source pins and GEOS notice. Keep the report with
`BUILD-INFO.json` and the image ID. The report has no device results.
The isolated package is for testing away from the Retroid installation.
Use the existing combined application ID and signing key for an in-place
Retroid update. Neither new server path has completed a real remote build.

## Joint ARM64 integration preview

This optional builder target is for an offline integration check. It combines
the 59 public shelves with 30 additions from the portable target and switches
the existing ExEn shelf to its independent player. Siemens stays separate.
The target accepts only F-Droid debug on ARM64. The application ID is
`io.github.eriark.abyssme.jointcheck.debug`. Do not install this package on
the Retroid in place of the existing combined tester.

Use a reviewed, remotely available full revision, a builder with its matching
`run.sh` and a new directory `sources/joint/<revision>/` under the build root.
Supply `platform-inputs.zip`, `platform-sources.zip` and `portable-kit.zip`
from the procedures above. Record each SHA-256 independently. The builder
also uses the locked Symbian bundle and the isolated Rust toolchain.

```powershell
.\tools\remote-build\Invoke-RemoteBuild.ps1 -Revision $revision -Mode debug -Target joint `
    -PlatformInputsSha256 $inputs -PlatformSourcesSha256 $sources -PortableKitSha256 $kit
```

The [stager](../tools/remote-build/joint.py) checks both inputs in separate
empty trees, compares the shared RP2040 files and removes only the exact two
prior ExEn outputs from scratch storage. Its package check combines the
public comparison, the portable exclusions, explicit public component hashes
and a derived set of 89 IDs. Never use `--mixed` to bypass a conflict. Retain
the NDK receipt and all three input hashes with the debug report.
[Local evidence and remaining checks](checks/2026-12-30-joint-preview.md)
distinguish these guards from a successful remote build. The input archives
are internal staging material. A public source distribution still needs
its own review, including the replacement of the earlier ExEn sources.

### Committed preview from Linux

For the reviewed joint sources use the [offline source supplement](checks/2026-12-30-joint-sources.md).
It consumes two source archives, retains historical notices and omits the
superseded ExEn VM. It must accompany the selected Git sources and the
separate locked Symbian source set for a complete review. Do not substitute
a builder input archive for any of these.

The [Linux client](../tools/remote-build/joint_linux.py) also supports a
private test before the selected commits are pushed. Review the whole
commit range first. Start in the checkout root on the existing Linux
builder account. Supply the full public ancestor and three independently
reviewed lowercase SHA-256 values. Use absolute paths to the verified
public pair directory and the portable ZIP.

```bash
python3 tools/remote-build/test-build.py -- \
    python3 -B "$PWD/tools/remote-build/joint_linux.py" --host abyssdeck-server \
    --base "$public_revision" --revision "$(git rev-parse HEAD)" \
    --pair "$pair_dir" --kit "$portable_zip" \
    --pins "$inputs_sha" "$sources_sha" "$kit_sha"
```

The client sends three pinned archives and a Git bundle with one HEAD
relative to the public ancestor. Untracked files and worktree edits stay
local. Use the authorized builder alias for this workstation. The builder
must have a trusted host key and working batch SSH. The client disables
agent, X11 and port forwarding. It never supplies a login secret.

If the operator has already opened a dedicated OpenSSH master for the
builder, set `ABYSSME_BUILD_CONTROL` for that command to
`builder-alias=/absolute/path/to/socket`, using the same alias as
`--host`. Use a private directory owned by the local user. Open the master
with host verification enabled and all forwarding disabled. The operator
must verify the destination when opening it. The client checks the master
before preparing the inputs. A closed socket stops the transfer without a
new login attempt. The same option works for `--resume` after reconnecting.
Leave the variable unset for ordinary batch SSH.

On a shared host first check free disk space, memory, builder availability
and whether the two Android images are already prepared. Image installation
and Git checkout run outside the compilation container's CPU and RAM limits.
Use a dedicated build root owned by the build account, separate from all
service directories. Keep its caches, temporary space, lock, inputs and
outputs there, without symlinks to other locations. The private runner uses
`umask 077` and runs the compilation container with `--cpus=1 --cpu-shares=128`.
This does not change permissions on existing files.

For a host serving live games, append `--require-warm-images "$warm_record"`
to the Linux build command above. Use an absolute path to a trusted local
record from preparation of the two Linux amd64 images. Keep it outside
the source bundle. Its first three lines are the output of
`sha256sum Dockerfile Dockerfile.portable portable-rust.sha256` in the
reviewed builder directory. The next two lines contain each tag, one
space and its full image ID from the same build or staging record.

```text
abyssme-builder:android34-jdk21-v1 sha256:<64 lowercase hex digits>
abyssme-builder:android34-jdk21-portable-rust1911 sha256:<64 lowercase hex digits>
```

The client checks the three files in the selected commit. Under one
`build.lock`, the runner checks both local IDs before requesting any
archive or bundle, verifies the checked-out files and checks both IDs
again before running the portable ID with `--pull=never`. A mismatch or
missing image stops the job. This option skips both Docker builds.
Without it the usual image builds still run. Git fetch, Symbian source
restoration and dependency access remain possible. Use `--resume` alone
with the saved transfer record to retry downloads. See the
[host checks and trust limits](checks/2026-12-30-joint-warm.md).

The upload and download respect the build account's `ABYSSME_BUILD_ROOT`.
Each input becomes visible only after its digest matches. A conflicting
file under the same revision stops the run. The selected revision's
runner executes over SSH without replacing the shared script or public
checkout. The temporary checkout fetches the public base, verifies the
bundle and checks out the requested descendant. The build still uses
the server lock and memory and CPU limits.

After a successful private joint build the Linux client saves
`evidence/JOINT-TRANSFER.json` before downloading any reports. If a download
fails, keep the original evidence and start a fresh local run with its
absolute transfer file path and the same builder alias.

```bash
python3 tools/remote-build/test-build.py -- \
    python3 -B "$PWD/tools/remote-build/joint_linux.py" --host abyssdeck-server \
    --resume "$original_evidence/JOINT-TRANSFER.json"
```

This repeats only the downloads and verification for that completed run.
The [transfer check](checks/2026-12-30-joint-transfer.md) compares all five
reports to the digest printed on completion before requesting the APK.
A failure before the runner confirms completion has no transfer file.
Review the builder log and current job state before deciding on a retry.

Retain the runner log, image ID, checkout receipt, test counts, APK hash,
Android verification and NDK report. Android Build Tools must confirm
the debug package name and flag, version, SDK levels and ARM64 ABI from
the APK, verify its signature and check regular ZIP alignment. Inspect
the [WP7 factory, receiver and activity registrations](checks/2026-12-30-joint-preview.md#wp7-manifest-and-process-check)
in the compiled manifest as part of this check. Verify the three board
processes and layout sharing and import registrations there too. Retain
the list of platform components from the manifest in the build report.
The joint verifier requires [one DEX definition per selected package provider
and registered platform class](checks/2026-12-30-joint-providers.md#compiled-manifest-to-dex).
The recorded certificate digest identifies this debug build only. The ZIP check cannot
certify 16 KiB ELF alignment. The Linux client also checks the exact
set of direct links and compares their downloaded bytes with the NDK
report before promoting the APK. See the [input and client checks](checks/2026-12-30-joint-stage.md).
An unsuccessful run has no promoted APK.

## Isolated Siemens debug build

The `pmb` target selects only the optional Siemens PMB887x shelf alongside
the base app. It runs separately from `portable`, which still checks its
18 modules together. It requires debug mode, the [pinned source ZIP](checks/2026-12-30-pmb-input-kit.md)
and a clean source revision available to the server. Never put a phone
dump or the private QEMU package in the builder inputs.

Use Python 3.11 or newer and a fresh reviewed [input cache](../engines/pmb887x/README.md#server-preparation).
The collector requests selected Git blobs after checking the source manifests.
A complete cache needs no further downloads.

```bash
python3 -B tools/pmb887x-probe/collect.py "$CACHE"
python3 -B tools/pmb887x-probe/kit.py export "$CACHE" "$OUT/pmb-sources.zip"
python3 -B tools/pmb887x-probe/kit.py verify "$OUT/pmb-sources.zip" "$PIN"
```

Use the printed lowercase SHA-256 for `PIN`. The server reads
`$ABYSSME_BUILD_ROOT/sources/pmb/<full-revision>/pmb-sources.zip`.
The PowerShell entry point accepts `-Mode debug -Target pmb -PmbSourcesSha256 <pin>`.
On the Linux workstation keep APK operations under `test-build.py`.
The server command is `bash run.sh <full-revision> debug pmb <pin>`.

The [launcher](../tools/remote-build/run.sh) validates the input digest
before building images. Under the same build lock the [Linux job](../tools/remote-build/build-pmb.sh)
uses one CPU, a 4 GiB limit, no runtime network, a read-only checkout and
an isolated disk directory. Image provisioning needs the pinned Debian
snapshot. Keep `pmb-work/<run>`, the exact source ZIP, both image IDs,
all build reports, `parent.o` and `PMB-BUILD.json`. The Android job takes
the stage read-only, verifies the record again, and compares every staged
library and asset with the generated debug APK. A failed build leaves
the separate Linux work directory available for inspection.

This [local implementation](checks/2026-12-30-pmb-integration.md) still
needs the first real cross-link, two clean comparisons, review of the
matching Debian sources, runtime license obligations and device checks.
Do not distribute this debug build.

## Signing Boundary

`-PunsignedRelease=true` is an explicit export mode, not a fallback when keys are
missing. It uses the production application ID with an `-unsigned.apk` filename,
no signing configuration, and remains non-installable until signed. Ordinary
Release still fails when signing credentials are missing. Rehearsal/debug modes
remain separate. Do not upload an unsigned artifact as a public release APK.

For the replacement identity starting with RC 12, the owner authorized
server-side signing in a separate, private environment. Keep the encrypted
keystore and its password outside the build tree, image, compiler mounts,
caches and logs. Allow the signing step to read only the verified unsigned
APK and required signing files. Disable network access for that step. Use
`zipalign` and `apksigner`, compare the signer with the recorded public
certificate and verify the final file again on the workstation. Keep the
encrypted recovery copy separate from its password. Follow [RELEASING](RELEASING.md)
before making any file public.

### Historical Windows workflow through RC 11

`SignApk.java` performs alignment, signing and certificate validation locally
using Java's Properties parser for the existing signing configuration. Passwords
are child-process environment values, not command-line arguments or log output.
It refuses an existing output and removes only its own failed output/temp file.

```powershell
& 'C:/Program Files/Android/Android Studio/jbr/bin/java.exe' `
  tools/remote-build/SignApk.java path/to/remote-release-unsigned.apk `
  path/to/new-signed.apk keystore.properties `
  "$env:LOCALAPPDATA/Android/Sdk/build-tools/34.0.0" `
  722b6f8e74090bd3895eb0bc76433333c637e881758fc10ac276dd214499c38f
```

The final argument is the historical RC 11 certificate fingerprint. Contributors
using their own keys must supply their own expected fingerprint; those APKs are
not official updates. Signing a server build does not authorize replacing an
existing public version/tag with different bytes.

## Toolchain

The Dockerfile pins the Temurin 21 base image digest and Google command-line-tools
archive SHA-256. SDK 34, Build Tools 34.0.0, CMake 3.22.1 and NDKs 22.1/28.2 match
the existing project. Headless installation accepts the SDK package licenses.
References: [SDK package installation](https://developer.android.com/tools/sdkmanager)
and [official command-line-tools checksums](https://developer.android.com/studio#command-line-tools-only).
This is a pinned SDK/native toolchain, not a bit-for-bit reproducibility promise
for Ubuntu package updates or all third-party prebuilts.

## Verification

The full combined build, production-payload guard, verified download and local
signing round trip passed on 2026-11-02. All 424 JVM tests, six Linux restoration
tests and three negative build-configuration checks pass. A second warm run
also passed without cleaning native caches. First full Gradle build: 32m 43s;
warm Gradle runs: 30s and 20s. These timings exclude setup/source/guard overhead
and are observations, not future performance guarantees.

Peer notice generation was repaired for incremental builds and separate
Debug/Release outputs. Signed-output preservation and wrong-certificate
rejection were tested. No server-built APK was installed or runtime-tested;
Retroid was reserved by its owner. The published Beta 2 was not replaced.
See the [dated verification record](checks/2026-11-02-remote-build.md).
