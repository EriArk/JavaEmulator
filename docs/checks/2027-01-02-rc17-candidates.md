# AbyssME 1.0.0 RC 17 on ARM64, 2 January 2027

## Builder

Both editions use [3d862e4e](https://github.com/EriArk/JavaEmulator/tree/3d862e4e95bff0ba905451e79d19c25c7f928fcd),
Android version code 360, minimum API 29. The isolated ARM64 builds
ran one at a time with one CPU, 4 GiB of memory, one Gradle worker and
no network. The signing steps ran separately. See the [build procedure](2027-01-01-rc14-candidates.md#builder)
and [signing identities](2026-12-31-signing.md).

| Edition | Package | Platforms | Bytes | SHA-256 |
|---|---|---:|---:|---|
| Public | `io.github.eriark.abyssme.app` | 89 | 175985078 | `f7a6c3f4c80cc7d94738d2445eabea3aa859da5d2478f1af1fca3a24fc4b5a28` |
| Tester | `io.github.eriark.abyssme.app.dingoocheck.debug` | 90 | 217607405 | `cd29602c973233eca90bf3d04815209b57168383c77f142d6696f391cc21eb36` |

## Corresponding sources

The offline iPhone OS rebuild used snapshot
`162d6ee289d13338c063f86e84b3a7d1fb14a2a457343405cc6050c765a09e2e`.
The source check compared the exported build files with the frozen commit.
The selector verified five source notices, two locked crates and 247
OpenGL commands. The intermediate platform archives contained 2,489
inputs and 1,926 source entries.

| Intermediate file | SHA-256 |
|---|---|
| Platform inputs | `7a9b9c13328944c8de6eaefead989eef6202877e895acc837a850d7b752921c8` |
| Platform sources before the portable components | `f3d77e78dd676d26a299a43eae5ac1705c020b223bffb6d2beea79eaf7bf8e5f` |
| Packaged libtouchHLE.so | `df7df25eb624e54330009dd79fbbc42425de3f63ce4951740ef25409344f017d` |
| Packaged libSDL2.so | `d019dee76f7ae1a932133083d3ad4d3f23d88533fb82c0c2f57be62495ba089b` |

The [release checksums](../releases/v1.0.0-rc.17/SHA256SUMS) cover
the actual Public APK and four corresponding source archives.

The server completed 2,443 Gradle tasks for Public. The workstation
lost the build log stream during R8. We recovered the completed server
log and transferred the verified APK from that same run. Both signed
APKs match their RC 16 channel identities. Both have ARM64 libraries
only. Repeating the NDK strip step on the two iPhone OS libraries
produced the exact bytes in both APKs. Their load segments use at
least 16 KiB alignment.

The signed APKs retain all 89 Public platform IDs. Only Tester adds
Siemens, with 63 verified files and 19 additional notices. The 357
shared notices match and both sets match their RC 16 counterparts.
Only Tester contains the private feed reference. Neither APK contains
the game IPA or the test saves.

The application source ZIP identifies the build commit. The 125
dependency files and 5,253 peer sources matched the RC 12 inventory.
The Symbian source archive is unchanged. To repeat the final source
packaging step use [the exporter at d2ecc54c](https://github.com/EriArk/JavaEmulator/blob/d2ecc54c2e39f8b3d11b200bd1da4a8bfb48705f/tools/portable-distribution/joint_sources.py)
with the two RC 17 hashes above. The exporter in the build commit
still pins the previous pair. The exporter change affects no app or
engine code. All 17 exporter tests passed. A separate verification
matched 3,562 entries in the combined archive.

## Android checks

**Public.** In the same temporary Retroid user, we installed the signed
APK over Public RC 16 with ADB. The package UID stayed the same and
the installed file matched the release SHA-256. The primary user's
AbyssME packages were unchanged. Continue playing reopened the existing
Infinity Blade 1.4.3 game at the bridge. The information button showed
the level 1 Horned Guardian and 540/540 health. Exiting through the
player menu returned to the library with the card and icon intact.

**Tester.** We installed the signed RC 17 APK over the existing signed
RC 16 test installation in a temporary Android 14 user on a Retroid
Pocket Classic. The Android UID stayed the same. The installed APK
matched the signed file. The primary user's AbyssME package list
remained unchanged. The SHA-256 values of the iPhone card IDs,
preferences and last cached Tester envelope matched after first start.
The previous Infinity Blade 1.4.3 card opened from Continue playing.
The Show FPS overlay was still enabled. Tapping the information button
showed the Marrow Fiend, 70/540 health, 163 gold and one potion. We
exited through the game menu and returned to the library.

On the same signed Tester we imported three original test IPAs in one
selection. The library reported three completed and zero errors. AV
Delayed, AV Finish and Detach each displayed PASS. D-pad Right and
Center opened AV Finish. This checks callback and thread behavior,
including the two earlier failures on the diagnostic build. We did
not measure latency or listen to the silent test clips.

**Separate Android tests.** A standalone command-line process lacked
the Android font initialization required by TouchDeck. We ran the
unmodified test methods in a temporary instrumentation APK using the
34 app DEX files from the prepared Tester, JUnit 4 and a local
instrumentation registry adapter. Both methods in
`IphoneTouchToggleTest` passed with Android MotionEvent input.
`GameFolderIndexerTest.looseIpaKeepsBundlePreviewAcrossDatabaseReopen`
passed with iPhone OS enabled. Six synthetic records covered preview
fallbacks and artwork. The indexed entry retained its title, icon
path and zero play count after the Room database reopened. We removed
the instrumentation APK. This separate test used a fixture provider.

See also the development reports for [gestures](2027-01-02-iphone-gestures.md),
[playback and saved characters](2027-01-02-iphone-player.md),
[touch switches](2027-01-02-touch-switches.md) and
[folder previews](2027-01-02-ipa-previews.md). These tests used ADB
input. They do not establish full game compatibility, sound quality,
physical control behavior or Siemens firmware boot.
