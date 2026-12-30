# Joint debug selection on ARM64, 30 December 2026

Local engineering for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
This is an unbuilt debug target. The public selection and the separate
portable and Siemens targets remain available. See the
[builder instructions](../REMOTE_BUILDS.md#joint-arm64-integration-preview).
No build or distribution permissions follow from this check.

## Boundaries

- The public baseline has 59 shelf IDs. Adding 30 shared portable IDs
  gives 89. The independent ExEn player replaces the player for ID 73.
  Siemens ID 61 needs its own Linux build and stays outside this selection.
- [Settings](../../settings.gradle) requires the explicit replacement
  selectors. [The app](../../app/build.gradle) limits the preview to
  `fdroidDebug`. The [overlay](../../engines/handheld/preview.gradle)
  shares the Sailfish and ExEn hosts and keeps the old Ball classes out.
  Thumby provides one copy of the two shared RP2040 files and, only in
  this preview, the pinned PicoSystem guest.
- [Staging](../../tools/remote-build/joint.py) only joins two fresh
  verified trees on the same filesystem. The original files stay in
  the input archives. A changed old ExEn player or notice, a new ExEn
  path, an unexpected tree or a mismatch in shared guest data fails.
- The package guard checks public contents and portable exclusions
  together, including compiled classes, individual engine routes,
  the absence of MAME and the OSP-only bada flags. It requires a debug
  application ID separate from the release and the installed tester.

## Public overlaps

The [RC 11 APK](../releases/v1.0.0-rc.11/SHA256SUMS) was used for
component comparisons only. The [34 retained hashes](../../tools/remote-build/joint-public.sha256)
cover the BlackBerry RAR helper, Tamagotchi engine, five notices, eight Palm
assets and nineteen Symbian patches. Missing, changed or additional
unrecognised Palm and DLL paths are outside the exceptions. The ordinary
standalone checks do not supply these public components.

The public helper, Tamagotchi library and five notices matched the APK.
The local previous platform input ZIP had 2,484 files. Its filtered view
removed just two matching ExEn entries. This is a read-only comparison.
The [subsequent fresh restore](2026-12-30-joint-stage.md) checked the
new public pair and the joint stage with all three real input digests.

The existing isolated package exclusions also flagged Palm, Symbian and
the Tiger LCD exhibit in RC 11. The Palm player combines five supplied
runtime files with `host.js`, `index.html` and `tungsten-controls.png`
from [the checked-in bridge](../../engines/palm/bridge/src/main/assets/palm/).
All eight matched byte for byte. The museum compiler is shared by the
standalone and joint builds. The only exception for the exhibit requires
the full `assets/platform-history/tigerlcd.json` path and the RC 11 hash.
No artwork, firmware or player data was added. A future exhibit revision
needs its own hash review.

The local Symbian bundle supplied the 29,721,783-byte `00-eka2l1.zip`.
Its SHA-256, `8f29224a95a17264bb11f689ebd797243152a82ec23b761bd61248b7c5bc0655`,
matches the [source lock](../../engines/symbian/source-lock.json) for
`11f5b6cd141c0884a130ee45743f1f5e17bb1783`. The initial directory check
found no DLLs at the Gradle asset destination in the source archive.
That directory is populated by the native build. I compared the names
and SHA-256 values of all 17 other guest patches directly against
`src/patch/<module>/group/` in that archive. All matched the RC 11 APK.
The two [SCDV replacements](../../engines/symbian/scdv/README.md) in the
checkout matched the two remaining APK patches. The joint check uses
these original paths. Matching prebuilt patches does not establish
reproducible compilation or complete source licensing.

## Targeted checks

The [shell tests](../../tools/remote-build/test_joint_driver.py) exercise
both shell argument parsers and the report writer, using a temporary
metadata fixture and stub verifiers. All three passed, covering rejected
unsigned options, digest counts and syntax, both target selections and
receipt fields. Shell syntax passed. PowerShell is unavailable here.
The [board test](../../engines/boards/test_kit.py) accepted a synthetic
third RP2040 file with a test pin only when requested and the six existing public package
comparator tests passed.

Seven staging and selection tests in [test_joint.py](../../tools/remote-build/test_joint.py)
passed. After switching the patch locator to the original locked source paths,
the updated patch test and a direct run of the companion and patch checks
against the APK and locked source subset also passed. All 34 pinned
components matched. The earlier shell report check passed again with
the explicit Symbian source directory.

Eight focused portable-core tests passed for the Tiger, Zodiac, WP7,
ExEn and art exclusions. All nine source matrix tests passed. These use
small synthetic packages and generated flags, independently of Gradle.

The [Groovy projection](../../tools/portable-distribution/preview.groovy)
executed the actual selection blocks from settings, app and preview with
in-memory Gradle stand-ins. Both accepted configurations passed and all 41
invalid combinations were rejected. I then ran the public registry check
and the joint configuration checker against the emitted Java declarations.
The counts were 59 and 89. This does not exercise AGP or dependency resolution.

Four focused staging checks passed after an independent review of the
two allowed RP2040 inputs. A public kit with just the two Thumby files
takes the verified PicoSystem image from the portable kit. A kit already
containing that same image also works. Missing Thumby files, changed
guest data and unexpected staging contents still stop the merge before
anything is published to the build directory.

The [Linux transport tests](../../tools/remote-build/test_joint_linux.py)
used a temporary repository, a local shell and fake receipts. They exercised
a fresh detached checkout from a shallow public prerequisite and an
unpublished commit, rejected the wrong mode or digest and protected
existing inputs on failed uploads. Two targeted tests after the review
confirmed both default and alternate build roots, with spaces in the
directory name. No connection or upload is involved in these tests.

Six [Android output](../../tools/remote-build/test_joint_apk.py) and
receipt tests passed. These used stand-ins for zipalign, apksigner and
aapt. Wrong IDs, versions, native ABIs, SDK levels and signer counts
failed as expected. The archived output of a separate touch instrumentation
APK was also rejected because it had no native library declaration.
These parser checks do not confirm the signature or layout of a joint APK.

## Tamagotchi variant

The [app](../../app/build.gradle) requests the release variant only for
the public Tamagotchi bridge in the joint preview. The application itself
stays debug. The public and separate portable selections are unchanged.
The bridge and the TamaLIB source trees match [RC 11](2026-12-20-rc11.md)
at Git tree IDs `e1e55b07a5283668b1c6071fb35c1ccd6bc57d2c` and
`07380effa0a73a9e247306c0b34c8b7e97329cb7`. Both use NDK 22.1.7171670.
The dependency request uses [AGP BuildTypeAttr](https://developer.android.com/reference/tools/gradle-api/8.5/com/android/build/api/attributes/BuildTypeAttr)
and [Gradle dependency attributes](https://github.com/gradle/gradle/blob/v8.7.0/subprojects/core-api/src/main/java/org/gradle/api/artifacts/ModuleDependency.java#L166-L176).

The [Groovy projection](../../tools/portable-distribution/preview.groovy)
checked the sole variant request with stand-ins, rejected 41 invalid
selections and produced 59 and 89 IDs validated by the Python catalogue
checks. The local log is in the directory named by
`build/continuation-1229/preview-release-path`. This does not verify AGP
resolution. Confirm the selected variant, ndk-build options and final
`libabysstama.so` against the unchanged [packaged pin](../../tools/remote-build/joint-public.sha256)
during the server run.

## WP7 manifest and process check

The [APK inspector](../../tools/remote-build/joint_apk.py) now reads the
packaged manifest via `aapt dump xmltree`. It requires the WP7 application
component factory, the private launch activity and the private player
and close receiver in `:wp7`. Both download clients check the recorded
factory. No other target needs this factory.

I linked the [portable WP7 manifest](../../engines/winphone/bridge/src/portable/AndroidManifest.xml)
with a test package name using the cached Android 34 framework, `aapt2`
and `aapt`. Its binary resource manifest passed. The [RC 11 APK](../releases/v1.0.0-rc.11/SHA256SUMS)
correctly failed this preview check because it has the AndroidX factory.
Seven focused tests of Android outputs, the builder and the Linux client
passed. Their negative cases covered the wrong factory, deleted or misplaced
components, altered exports and changed processes. The PowerShell change
was inspected only. There was no merged application build, signature test
on a joint APK or runtime exercise. Ignored local evidence is in
`build/continuation-1229/logs/{joint-manifest,rc11-tree}` and the resource
directory named by `build/continuation-1229/wp7-tree-path`.

## Remaining evidence

A clean checkout on the authorized builder must still compile the full
application, instrumentation and native code, merge all manifests and
resources, then check actual APK contents and the link receipt. A debug
build may produce different native bytes, including the locally compiled
Tamagotchi library. Investigate any difference against the source and
toolchain before accepting another pin. The [source supplement](2026-12-30-joint-sources.md#full-local-export)
omits the superseded ExEn archive. Review the complete corresponding
source set separately. No APK
signing, device, real gameplay, upgrade or public acceptance in this check.
