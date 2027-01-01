# AbyssME 1.0.0 RC 15 on ARM64, 1 January 2027

## Packages and sources

Both APKs came from [557347a7](https://github.com/EriArk/JavaEmulator/tree/557347a7f64eca721e7fc816252957999ac2a8f4).
Android 10 or newer, ARM64, version code 358. Both retain the
[RC 13 signing identities](2026-12-31-signing.md).

| Edition | Package | Platforms | Providers | Bytes | SHA-256 |
|---|---|---:|---:|---:|---|
| Public | `io.github.eriark.abyssme.app` | 89 | 80 | 175976886 | `a09a744d0f432d5933aeeec8deef8b45fa55b119d5850cf371b5bf68ea45d49f` |
| Tester | `io.github.eriark.abyssme.app.dingoocheck.debug` | 90 | 81 | 217591021 | `57da199c5d680e22f8f2d00f37022ed0ced268c097b1951ffee14e2378ab4336` |

* The [RC 14 build procedure](2027-01-01-rc14-candidates.md#builder)
  used separate offline checkouts and caches with one worker, one CPU
  and 4 GiB. Tester ran first. Public ran the release APK check and a
  separate dependency inventory. Neither compilation used a signing key.
  Each final APK passed v3 signature, manifest, DEX and payload checks.
* The [clean iPhone library pair](2027-01-01-iphone-gles20.md#clean-android-arm64-rebuild)
  replaced the previous pair, together with its options and notices.
  Both candidates passed the strict 16 KiB checks, all 48 Symbian asset
  checks and the native board runtime check. The device tests below
  do not test a 16 KiB Android system.
* All public shelf IDs and labels matched the tester. The extra shelf
  was Siemens / BenQ-Siemens. All 63 pinned Siemens files and the
  private update address were exclusive to Tester. Both packages
  retained the revision 27 museum baseline with no matching game
  packages. No new firmware, game, capture or player data is included.
* Public retained all previous notices and added five, for a total of
  357. Tester had the same 357 plus 19 Siemens notices. All eight
  iPhone files were present. On the handheld we opened **Settings →
  Support → About AbyssME → Licenses** in Tester. The accessibility
  text contained the SDL, OpenAL Soft, Khronos and both gl-rs headings.
  Scrolling to the last gl-rs entry showed the original comment lines.
* The app source export passed archive and revision checks on 9,533
  entries. Review covered 671 sampled files, 32 shelf images and 1,161
  tracked paths. Staging and independent readback of the joint export
  matched on 1,922 platform inputs, 1,636 portable inputs and one
  correction. The obsolete ExEn archive is absent. The 125 dependency
  records matched by coordinate, name and digest. All 5,253 peer source
  files matched and the [Symbian archive](2026-12-30-joint-sources.md#separate-symbian-source-check)
  kept its previous digest. No independent rebuild of the entire APK
  from the download set was performed.

## iPhone libraries in the APKs

Both merged inputs matched the [unstripped rebuild](2027-01-01-iphone-gles20.md#clean-android-arm64-rebuild).
The app packaging step removes debug symbols. Running NDK 22.1.7171670
`llvm-strip --strip-unneeded` on the two inputs independently reproduced
the stripped outputs byte for byte. Both signed APKs contained the same
two files with at least 16 KiB alignment for every load segment.

| ARM64 library | SHA-256 in the APK |
|---|---|
| `libSDL2.so` | `8d5b65dbeebaafc2346dff323a6cab2a1dbff586c53a28c3a054c1baae69a613` |
| `libtouchHLE.so` | `0b1ef3ac294f4bedbabd04f5e03ad2debfb3b245087b29962bb8d8e5ceed5ff0` |

## Retroid Pocket Classic

In a separate Android 14 guest, ADB installed both signed candidates
in place. The package manager reported the same UID before and after
each upgrade. We checked the installed APK hashes and confirmed the
primary user's app list was unchanged. These are direct installation
tests. The in-app delivery checks are recorded separately.

* The original licensed Infinity Blade 1.4.3 IPA had already been
  imported in each edition. It previously crashed at launch. The
  existing cards remained usable after the upgrades, with no reimport.
  Both Public RC 14 → RC 15 and Tester RC 13 → RC 15 reached the
  throne room and ran the tutorial. Holding the shield brought its
  counter from 23 to 20. The first swipe combination reduced the
  opponent's health from 500 to 456.
* In Public we began the first bloodline and reached the Horned Guardian
  on the bridge. Exit game returned to the library. A new iPhone process
  reopened on the bridge instead of repeating the opening scene. See
  `rc15-pu-first-stop` and `rc15-pu-bridge-return2`.
* Tester retained the hashes of the iPhone card IDs, preferences and
  cached tester feed. We dodged in both directions, defeated the Horned
  Guardian and received 163 gold. Exit game closed the iPhone process.
  Reopening from the shelf loaded the scene beyond the bridge with
  163 gold. A potion picked up immediately before leaving had reappeared.
  After picking it up again and moving to the gate, another full exit
  and relaunch restored the Marrow Fiend encounter with 70 of 540 health,
  163 gold and one potion. Wait for a checkpoint before exiting.
* Private evidence includes `rc15-te-block1`, `rc15-pu-strike1`,
  `rc15-te-loaded-char`, `rc15-te-gatereload-stats` and
  `rc15-te-lic2`. Two Android audio tracks were active in Tester
  with media muted. This does not establish audible playback.

The [longer run](2027-01-01-iphone-armv7.md#from-the-dungeon-to-the-tower)
used a diagnostic build. No full campaign, physical controller or
listening result is claimed. Issue #67 remains open.

## Public delivery and in-app upgrade

Published the [ARM64 prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.15)
on 1 January. All six GitHub asset lengths and digests matched.
The APK downloaded over HTTPS matched the installed APK by SHA-256.
See [the five file checksums](../releases/v1.0.0-rc.15/SHA256SUMS).
Signed public revision **30** offered only build 358 and retained the
45 catalogue games. The public response matched the signed envelope.
The download page passed 43 focused checks and ten isolated HTTP
requests before deployment. Ten production languages passed the
version, notes, download and metadata checks. The unified, phone and
handheld routes returned the ARM64 RC 15 APK. ARMv7 still pointed
to RC 11. We did not build or install an ARMv7 package in this pass.

For the delivery test, **Library transfer** exported one public game
with its saves and settings. We installed the verified public RC 13
in the temporary Android user and restored that backup. It reported
one imported game and no failures.

1. Enabled daily notifications in RC 13 and used ADB to run Android's
   registered job once. Android recorded the RC 15 notification. The
   already open updates screen in RC 13 showed its previous result.
   We reopened **Archive → App updates** to see the [176 MB offer](../../screenshots/development/2027-01-01-rc15/public-offer.png).
   A notification tap was not tested.
2. Selected [Download and verify](../../screenshots/development/2027-01-01-rc15/public-focus.png)
   with injected D-pad and A events. Allowed installation from this
   source in the test user and confirmed Android's update prompt.
   Build 358 replaced 356 with the same application UID. The installed
   APK digest matched the published RC 15 above.
3. Opened the restored library card from Home. The game resumed
   facing the Horned Guardian on the bridge with 540 health.
   The [updated screen](../../screenshots/development/2027-01-01-rc15/public-current.png)
   kept daily notifications and unmetered downloads enabled. No further
   update was offered.

## Tester delivery

The signed APK and signed revision 24 are staged for the existing
private channel. Distribution and the on-device channel check are pending.

## Development thread, 1 January at 21:26 UTC

The [Discord report](https://discord.com/channels/1479953345388089457/1557414047144738926/1588669710747041921)
links to the Public RC 15 and Tester RC 13 APKs. Before posting, both
downloads returned an APK header on an HTTP range request. The Public
feed offered RC 15 and the separate Tester feed still offered RC 13.
We checked the posted message in the development thread, including
the two download labels. The Bloodline 2 and frame rate observations
describe diagnostics. The rendering optimizations and audio fixes
were not in either download at the time.
