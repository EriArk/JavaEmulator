# Manual release checklist

GitHub Actions is disabled. Releases are prepared by a maintainer and published
manually. The [remote builder](REMOTE_BUILDS.md#signing-boundary) produces
unsigned APKs. Keep signing isolated from compilation and apply all
artifact, source and runtime checks below.

## Artifact policy

- Preserve the APKs already tracked in `test-builds` as historical snapshots.
- Publish new APKs only as GitHub Release assets, not as Git blobs. Do not use
  `git add -f` to bypass the APK ignore rule or replace an archived binary.
- Commit release notes, checksums and test reports under `docs/releases`.
- Do not rewrite old Git history as part of routine release preparation.
- Keep game fixtures, signing keys, local settings and personal backups out of
  the APK/upload bundle.

## Prepare

Use the replacement M3G/tone build and preserve the component notices described
in [licensing](LICENSING.md). There is no EPL linking exception: the old code
was removed. Build from a clean source checkout or run `:app:clean` when changing
source sets; stale compiler outputs must not survive into a release.

1. Agree on the version and scope. Record the source commit and update the app
   version separately as part of the release work. Do not reuse a published tag
   for a different build.
2. Run the local checks in [CONTRIBUTING](../CONTRIBUTING.md) for touch and controller modes.
   Record exactly which checks ran and which device/frontend cases remain
   untested; do not turn an earlier report into a fresh verification claim.
3. Build the unified `fdroid` release variant. Starting with RC 12, use
   `io.github.eriark.abyssme.app` and the
   [replacement release signer](checks/2026-12-30-rc12-signed.md#build-and-signature).
   Reserve `io.github.eriark.abyssme` for the original signing identity
   through RC 11. The legacy `phone` flavor remains a migration/test target.
   Never publish a package signed with a contributor or debug key.
4. Inspect each APK's package ID, version, minimum Android and signing
   certificate. For RC 12, install beside an intact, populated RC 11 test
   installation. Verify [backup and restore](LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12)
   including a saved position and profiles, restart both apps and verify
   the source data. Keep RC 11 out of the new automatic update channel.
   For future releases check in-place upgrades against the new identity.
5. Create release notes identifying the unified APK, changes, migration limits and
   test results. Compute SHA-256 after the final build, using the exact asset
   filenames in the checksum list. Keep the APKs in local build output until
   uploading them; no copy into the Git tree is needed.
6. Run `:app:verifyProductionApks`. Prepare the matching app source archive and
   dependency source/notice bundle using `:app:releaseDependencyInventory` and
   the pinned additional native sources. Resolve missing-source entries; do not
   confuse a POM's declared license with a completed source inventory.

## ARM64 platform runtime checks

For ARM64, prepare the [complete board runtime kit](../engines/boards/README.md#complete-runtime-kit). Include both partial ZIPs in the respective platform distribution roots. Check the actual signed candidate and the two complete platform archives against the same checkout. The command checks ESPboy, original Thumby, Color, host files, guest hashes, notices and selected source trees. Signing, other platform contents and device checks are separate.

```sh
python3 -B engines/boards/kit.py verify --apk "$APK" --inputs "$INPUTS_ZIP" --sources "$SOURCES_ZIP"
python3 -B tools/remote-build/verify_platform.py --inputs "$INPUTS_ZIP" --inputs-sha256 "$INPUTS_SHA256" --apk "$APK"
```

Use the [complete preparation and restore procedure](REMOTE_BUILDS.md#preparing-the-platform-pair). Supply the reviewed input hash independently of the archive. The second check compares the staged ELF load images, assets and taxonomy. Review all warnings. The historical SDL2 input has 4 KiB alignment. Pass `--strict-16k` to require 16 KiB for every staged library and check Android package alignment separately. See the [rehearsal record](checks/2026-12-26-platform-restoration.md) for remaining limitations. The separate portable debug kit is outside these release inputs.

Rebuild from the extracted sources in an empty workspace. Check native BIN and UF2 launch, ESPboy's separate ROM prompt, LGE and Python routing, the restored Donut Clicker save, controller and touch input, audio, FPS and existing library data on the device. [RC 11 findings and outstanding checks](checks/2026-12-26-board-runtimes.md). The base and ARMv7 builds do not use this platform runtime set.

## README platform catalogue

Run the offline check from the repository root during release preparation:

```sh
python3 tools/platform_catalogue.py
python3 tools/test_platform_catalogue.py
```

The [published inventory](catalogue/published.json) records the two public editions at their verified source revision. The [tester gates](catalogue/tester.properties) come from the combined build. Shelf numbers index the launcher registry, starting at 1. Assign each enabled shelf a category and registry name in [shelves.tsv](catalogue/shelves.tsv). An optional third column preserves the showcase label. A new tester shelf requires a reviewed catalogue entry before it appears in the README.

Check the generated app `BuildConfig.java` files from the signed release builds and the combined tester. Keep the pinned public revision available in the local Git history. For Beta 5 the recorded revision is [19e93d54](https://github.com/EriArk/JavaEmulator/tree/19e93d54d904be007ab065448e3eda3b46b88485). Its public ARM64 build used `platformRelease` and `symbianRelease`; its ARMv7 build used `armv7`.

```sh
python3 tools/platform_catalogue.py --release-configs ARM64/BuildConfig.java ARMv7/BuildConfig.java --tester-config combined/BuildConfig.java
```

Keep the catalogue pointed at the live downloads during candidate testing. When a release is published, record its tag, source revision, display version and verified shelf IDs for each ABI. Run the check with its build configs, regenerate with `--write`, then review the diff. The generator edits only the release summary and catalogue markers. It flags an outdated authored download row or release-notes link for manual review. Keep tester access through Discord.

## Publish

Before tagging, compare the requested public selection with the generated
release flags and verified APK contents. Report missing targets and the
remaining checks before proceeding. The [source matrix](../tools/portable_matrix.py)
counts candidates. The [joint Android preview](REMOTE_BUILDS.md#joint-arm64-integration-preview)
is a separate debug package. Neither establishes public availability.

### In-app delivery

For ordinary ARM64 releases after RC 13 use the existing in-app updates
for both editions. Preserve the respective APK identities, signing
certificates and catalogue key. Advance the Android version code for
every new installable pair. Check both populated RC 13 installations
and verify each delivered update through its own channel. Keep the
private Tester feed out of Public, Git and public release assets.

The [RC 13 signing transition](checks/2026-12-31-signing.md) required
a **one-time manual download**. Older installations
cannot authenticate that catalogue key. Keep the RC 12 public package
and APK signer. Verify an Android installation over RC 12 with the
library and saves intact. The replacement tester uses a distinct package,
so keep the old installation until a transfer and its saved data have
been checked. Never suggest uninstalling it to fix a signature mismatch.

Follow the [catalogue procedure](../archive/packages/README.md#serving-a-catalogue).
Use the final downloaded APK for size, checksum, ABI, version, SDK and
certificate. Publish only after testing. Verify the served envelope and
the **Archive → App updates** screen from an installation with the new key.
The new baseline omits old offers. Advance the public and tester revisions
independently. Record skipped channels as well as successful deliveries.

For an approved tester release, preserve the Nextcloud APK and feed file
IDs as in [RC 11](checks/2026-12-20-rc11.md). Compare the original
download with the tested APK before updating the signed tester feed.
Keep tester material out of the public GitHub release and website.
Use the established Discord distribution channel for the tester link.

For combined builds, use `-PsymbianRelease=true` for every build, inventory
and APK verification command. Prepare `tools/prepare-release-sources.ps1 -Symbian`
and `tools/prepare-symbian-sources.py`; include both dependency bundles with the
matching app source. Test restoration of the exported engine source rather than
assuming an ignored local checkout is sufficient. See
[asset curation and source restoration](../engines/symbian/DISTRIBUTION.md).
The optional `-PsymbianReleaseCheck=true` rehearsal is debug-signed, uses isolated
IDs and retains test-runner APIs; it is not a substitute for inspecting and
installing the final signed APKs. Original upstream sound banks, ROMs, game
packages and private test inputs must not be shipped.

1. Push the reviewed source/docs and the corresponding version tag, then create
   a draft GitHub Release. Mark beta releases as prereleases.
2. Manually upload the unified signed APK and its checksum list. Never upload a
   keystore, `keystore.properties`, game collection or device backup.
3. Verify asset names and download hashes, review the release notes, then
   publish. Verify that the README download link leads to the intended release.
4. Update the current-beta pointer in `test-builds/README.md` and any versioned
   documentation links without adding or replacing archived APKs.

If a published APK is faulty, document the problem and ship a new version.
Do not silently overwrite a release asset under an existing version.
