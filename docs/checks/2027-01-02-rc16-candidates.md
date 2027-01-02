# AbyssME 1.0.0 RC 16 on ARM64, 2 January 2027

## Packages and sources

Android 10 or newer, ARM64, version code 359. Both packages retain
their [RC 13 signing identities](2026-12-31-signing.md).

| Edition | Package | Platforms | Bytes | SHA-256 |
|---|---|---:|---:|---|
| Public | `io.github.eriark.abyssme.app` | 89 | 175985078 | `aeda422aa1d1a6f076738554699b460d9822fe1bcaa0545a2da78daae54ce912` |
| Tester | `io.github.eriark.abyssme.app.dingoocheck.debug` | 90 | 217599213 | `7ce8c2ee8f01a4aa1744ffaf994a0654a2388e36d8da2b5699dfc3c3c7c5523d` |

* The isolated builder produced Tester first from [519bd8ae](https://github.com/EriArk/JavaEmulator/tree/519bd8aebcd7c388f7aaeb0fc1219c74da586359).
  Public used [8f216e72](https://github.com/EriArk/JavaEmulator/tree/8f216e72c695cf507b3e8a25c6096f2a21edb9ab).
  The only differences were source archive checks in the joint exporter
  and its tests, the display report, changelog and project status. The app
  and engine sources were identical. The [previous builder procedure](2027-01-01-rc14-candidates.md#builder)
  ran one offline job at a time with one worker, one CPU and 4 GiB.
* Each package passed v3 signing, identity and payload checks. The
  prepared artifacts passed strict 16 KiB platform checks, the native
  board runtime checks and all 48 Symbian asset checks. No claim of
  testing on a 16 KiB Android device.
* All 89 public platform IDs and labels matched Tester. Only Tester
  included the Siemens / BenQ-Siemens runtime, its 63 pinned inputs,
  19 additional notices and the private update address. All 357 shared
  license files matched the previous release. The museum baseline stayed
  at revision 27. The game used below, its saves and test captures are
  excluded from distribution. The first coverage check found that the
  repository report still named RC 14. Regenerating it for the then
  published RC 15 changed only the reference, with identical coverage.
  Both signed APKs passed the repeat check.
* The app source archive passed revision and CRC checks over 9,545
  entries. The export review sampled 674 files and 32 shelf images and
  screened 1,164 tracked paths by name. Staging and independently reading
  the platform archive covered 1,925 platform entries, 1,636
  portable entries and one correction. The dependency inventory matched
  125 resolved binaries and 5,253 peer files. The Symbian source
  archive retained its [previous digest](2026-12-30-joint-sources.md#separate-symbian-source-check).
  The entire APK was not independently rebuilt from the downloads.

## iPhone libraries

The two unstripped ARM64 inputs matched the [clean build](2027-01-01-iphone-display.md#clean-arm64-rebuild).
Running NDK 22.1.7171670 `llvm-strip --strip-unneeded` independently
reproduced the packaged libraries. Both signed APKs used the same pair.
All their load segments had alignment of at least 16 KiB.

| Library | SHA-256 in both APKs |
|---|---|
| `libSDL2.so` | `ced35f2ce168dafeb25d5a8362950aeddac763f95c0dcfbf4869ca75980e482e` |
| `libtouchHLE.so` | `6aa45be754d1b922a3e47c51deeaeb46723ec4d91f7d01f051a2320432d6c37b` |

See the [same-device frame rate comparison](2027-01-01-iphone-display.md#device-and-method)
and [audio queue checks](2027-01-01-iphone-audio.md). The frame rate
comparison used alternating paths in one diagnostic game process. CPU
frequency and temperature varied. Sound quality was not evaluated.

## In-place installation on Retroid Pocket Classic

A temporary Android 14 user held two independent RC 15 libraries.
Each contained an existing card and save from a licensed private
Infinity Blade 1.4.3 IPA. We installed each signed APK with ADB, checked
the package UID before and after, compared the installed APK against
the tested digest and checked that the primary user's package list
stayed unchanged. Input was sent over ADB.

* **Tester.** The hashes for the iPhone card IDs, preferences and
  cached update data were unchanged. The existing game resumed facing
  the Marrow Fiend with 70/540 health, 163 gold and one potion. After
  exiting through the menu, the player process ended. Reopening the same
  card restored those values again. The FPS overlay showed 35 in one
  capture. This is an observation at a checkpoint.
* **Public.** The existing card reopened at the bridge with the
  Horned Guardian and 540/540 health. We switched on **Display → Show
  FPS**, saved it for this game and resumed with an A button event.
  After exiting to the library and launching a new iPhone process, the
  bridge, health and overlay returned. One bridge capture showed 35 FPS.
  See `rc16-public-fps-game` and `rc16-public-new-process-restored`.
* **Scheduled refresh.** On the signed Tester APK, we forced the
  existing Android job while the App updates page was open. The last
  check advanced from 11:07 AM to 5:13 PM without leaving the page.
  The server still offered RC 13. The page correctly had no newer
  compatible update. In Public the time advanced from 2:46 PM to
  5:33 PM, with **Check daily and notify me** focused both before and
  after. The view hierarchy confirmed the focus. All times here are
  the device clock. See the earlier [controller and layout checks](2027-01-01-live-archive.md).
  These job checks were forced with Android's scheduler. They do not
  measure the interval between automatic runs.

## Survival on the private development build

In a separate copy of the game on the same handheld, the development
build with the display and audio changes entered Survival, completed
round one and reached round two with Bronze Armor. The arena showed
1,000 gold left after the purchase. **Quit Arena** returned to the
story character at level 5 with 17 attack and 844 gold. We compared the
values on screen. The save files were not byte-identical.

A new player process resumed in the story with 844 gold. A U-shaped
gesture cast Heal during the level 4 Brute fight. The finishing bonus
and victory screens appeared. The reward of 567 gold brought the total
to 1,411. Local evidence includes `dev40-b2-heal2`, `dev40-b2-final`
and `dev40-b2-earned`. See also
[Bloodline 2](2027-01-01-iphone-display.md#second-bloodline-on-the-uninstrumented-core).

Local evidence includes `rc16-tt-before.sha`, `rc16-tt-after.sha`,
`rc16-tester-after-restart`, `rc16-tester-after-daily`,
`dev40-survival-armor`, `dev40-arena-second` and `dev40-arena-returned`.
The tests do not cover the whole campaign, multiplayer, physical input,
other handsets or every listed platform.

## Public delivery

GitHub published [the RC 16 prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.16)
at 22:40:05 UTC on 1 January (2 January in Israel). We matched the tag
to the Public build commit and checked all six filenames, sizes and
SHA-256 digests in the draft and the published release. A complete
independent download of the APK matched the tested file. At 22:40:40
UTC, signed revision 31 replaced 30, preserving the 45 catalogue entries.
The served envelope matched the signed bytes and passed verification
against the bundled key. We checked the ARM64 and ARMv7 links in all
ten website languages. They resolved to the RC 16 and RC 11 assets
respectively. The site change replaced only the web container.

For the separate delivery test we restored the test game's earlier
library export including saves in Public RC 15 in the temporary user.

1. We enabled daily notifications, granted notification permission and
   asked Android to run the scheduled job. It produced one notification.
   The old RC 15 page still required re-entry to show the new offer.
   We selected the [RC 16 offer](../../screenshots/development/2027-01-02-rc16/public-offer.png)
   in **Archive → App updates**. We did not check opening a notification
   from the system shade.
2. D-pad events selected [Download and verify](../../screenshots/development/2027-01-02-rc16/public-focus.png).
   The A button started the download. After allowing the app as an
   installation source in the test user, we confirmed **Update** in
   Android's installer.
3. The UID stayed the same and the installed APK matched the signed
   Public digest. The game opened from **Continue playing** and returned
   to the Horned Guardian on the bridge with 540/540 health. We exited
   through the menu. [App updates](../../screenshots/development/2027-01-02-rc16/public-current.png)
   recognized the installed version. The primary user's package list
   remained unchanged.

## Tester delivery

The signed RC 16 Tester with revision 25 was staged separately.
At 22:46 UTC on 1 January, the existing online Tester feed still
served revision 22 for RC 13. The RC 16 Tester checks above were direct
installations. The Public download never provides the Tester package.

On 2 January at 02:04 UTC, both online envelopes matched the signed
records byte for byte. The catalogue public key verified both signatures.
Public revision 31 offered RC 16 (359) with 45 catalogue games. Tester
revision 22 offered RC 13 (356) from the original private link. Each
offer matched its own package, signing certificate and ARM64 ABI.
This rechecked the feeds only. Neither APK was downloaded again.
