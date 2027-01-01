# AbyssME 1.0.0 RC 14 on ARM64, 1 January 2027

## Builder

Signed from [`8debde73`](https://github.com/EriArk/JavaEmulator/tree/8debde73cde971fd5c702cd60258174ec17bf191),
version code **357**, Android 10+, ARM64 only. The two fresh checkouts
used the [RC 13 builder flags and pinned inputs](2026-12-31-rc13-candidates.md#builder)
and separate caches. One isolated offline worker at a time, one CPU and
4 GiB. The 32 engine options came from the joint recipe. The audited
native inputs were reused except for the rebuilt PicoSystem player and
its link record. No signing input entered either compilation.

* Public ran `:app:assembleFdroidRelease :app:verifyProductionApks` with
  `-PportableCandidate=public -PunsignedRelease=true`. A second invocation
  produced the dependency inventory and peer source export.
* Tester ran `:app:assembleFdroidDebug` with `-PportableCandidate=tester`,
  the verified portable Siemens stage and the isolated
  [tester address input](../REMOTE_BUILDS.md#linux-workstation-test-apks).
  The production tester signer replaced the temporary debug signature.
  The private address matched before and after signing. Public omitted it.
* Both used `-PsymbianRelease=true`. All 48 runtime assets, the board
  runtime check, native link receipts, compiled selection and reflective
  providers passed. The [signing identities](2026-12-31-signing.md) match
  RC 13. Verified APK v3, one signer per APK, ZIP alignment, manifest and
  payloads. The SDL2 ELF warning on 16 KiB page devices remains open.

| Signed APK | Package | Shelves / providers | Bytes | SHA-256 |
| --- | --- | ---: | ---: | --- |
| Public | `io.github.eriark.abyssme.app` | 89 / 80 | 175632379 | `01e2de5835e4bcceaf830f0138dcf5132924887117ab095a8f2282f0ab5dc781` |
| Private tester | `io.github.eriark.abyssme.app.dingoocheck.debug` | 90 / 81 | 217176882 | `5c1802d80e1d3ebf05b4b94895ee40ad4e1ea5f3e44c70b7d6b6f5fd266c7820` |

Public preserved all 89 RC 13 IDs. Only Tester includes Siemens (61).
The 352 shared and 19 additional notice files matched the corresponding
RC 13 APKs. All 63 Siemens inputs matched the previous
[stage and source record](2026-12-31-rc13-candidates.md#siemens-process-for-the-tester).
Museum checks found the retained baseline revision 27 and no matching
game packages in either APK. No new game or firmware is included.

## Corresponding sources

* [Export review](../../tools/portable-distribution/review.py) found
  658 of 658 sampled files and 32 of 32 shelf images, screened 1,147
  tracked paths and identified the same ExEn replacement. CRC and
  exclusions passed on the 9,513-member application ZIP from this commit.
* [Joint supplement](2026-12-30-joint-sources.md) staging and a second
  readback verified 1,766 platform files, 1,636 portable inputs and a
  revision note. The superseded ExEn archive is absent.
* All 125 dependency binaries matched by coordinate, filename and hash.
  All 5,253 peer source members matched. The locked dependency archive
  was reissued with a new revision note. The [restored Symbian sources](2026-12-30-joint-sources.md#separate-symbian-source-check)
  and their digest are unchanged. That restore was not repeated.
* [Public SHA-256 list](../releases/v1.0.0-rc.14/SHA256SUMS). These are
  maintainer build and source inventory checks. A complete independent
  build from the four published archives remains outstanding.

## Retroid Pocket Classic

Used the same Android 14 guest and the signed ARM64 APKs from RC 13.
Installed each RC 14 with `adb install -r` scoped to the guest. The package
UIDs remained unchanged and the installed base hashes matched the signed
APKs. Both installations had a restored favorite, Last Move at X7, and
two generated legacy cards. The [prior RC 13 restore issue](2026-12-31-rc13-candidates.md)
had already produced a duplicate touch profile. Existing definitions were
retained. The [separate fresh restore](2027-01-01-retroid-library.md#private-arm64-development-builds)
exercised the decimal fix in development.

* Public opened in the dark theme with history intact. Last Move showed
  [RESTORED X7](../../screenshots/development/2027-01-01-rc14/last-move.png)
  (RMS 12). The [editor](../../screenshots/development/2027-01-01-rc14/controls.png)
  retained the two adjusted keys. PilotRC13 remained the selected
  [default](../../screenshots/development/2027-01-01-rc14/default.png).
  Calculator loaded 5 + 3 = 8 at 30 FPS. Crazy Cobra loaded the moving
  snake, which turned with Down at 8–9 FPS.
* The [Caanoo diagnostic](2027-01-01-gamepark-recovery.md) read the
  committed marker on Public and after a cold restart. The [empty-card
  decision](../../screenshots/development/2027-01-01-rc14/empty.png)
  defaulted to returning to the library. The same generated journal card
  in Tester produced the [reported error in RC 13](../../screenshots/development/2027-01-01-rc14/legacy.png)
  and [green success marker in RC 14](../../screenshots/development/2027-01-01-rc14/marker.png).
  No player card was available.
* Tester retained X7, the daily job, the existing catalogue cache and
  the [two download preferences](../../screenshots/development/2027-01-01-rc14/updates.png).
  Added yAnl and Formula 1 via Add folder before updating. After updating,
  Gtris loaded its GP32 state with 270° rotation and Show FPS. Recent
  still used the old sideways PNG until the first run. After playing,
  the shelf and Continue playing both showed upright previews.
* Formula 1 started on RC 14 with 30 best, 0 current. The last completed
  RC 13 run had scored 30. The next unfinished race showed 70 before
  exiting. The [game saves at Game Over](2026-12-30-picosystem-session.md).
  Completed a race at 150 on RC 14. Stopped the process, reopened and
  started another race at 150 best, 0 current. A few samples showed
  2–5 FPS in motion. No controlled ARM64 speed comparison.

All input was injected with ADB. No physical controls, audible sound,
Symbian gameplay, full-game or entire-platform acceptance. The guest
limits installation from other apps. These in-place checks used ADB.
Local records are under `build/continue-0101/device/` and the private
`rc14/` run directory. The checks above precede catalogue publication.

## Public delivery and in-app update

Published the [ARM64 prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.14)
at the build commit. The downloaded APK matched the tested file byte
for byte by SHA-256. All six asset lengths and GitHub SHA-256 digests
matched. Signed public revision **29** contains the single build 357
offer, preserving all 45 baseline games. The HTTPS response matched the
locally verified envelope. The app keeps the offline revision 27.

The public site passed 43 focused tests and a separate HTTP preview in
ten languages. After deploying the web container, all ten HTTPS pages
passed download, notes and metadata checks. Unified, phone and handheld
routes redirected to the RC 14 ARM64 asset. ARMv7 still redirected to
RC 11. No new ARMv7 APK or installation test.

On the same Retroid, a fresh temporary Android 14 test user installed
the signed, hash-verified public RC 13. Enabled daily notifications and
unmetered downloads. Forced the registered JobScheduler job once through
ADB instead of waiting a day. Android recorded the notification for
1.0.0-rc.14. Opened **Archive → App updates** from the library.
The notification tap itself was not exercised.

1. [Selected the 176 MB offer](../../screenshots/development/2027-01-01-rc14/public-offer.png)
   and activated [Download and verify](../../screenshots/development/2027-01-01-rc14/public-focus.png)
   with injected D-pad and A events.
2. Allowed this app as an installation source inside the disposable user
   and [confirmed the Android update](../../screenshots/development/2027-01-01-rc14/public-consent.png).
   Android reported success. The UID did not change. The installed version
   was 357 and the base APK SHA-256 matched the public release.
3. Opened the app, forced the same scheduled check again and saw
   [already installed](../../screenshots/development/2027-01-01-rc14/public-current.png).
   Both preferences and the job remained enabled. No duplicate notification.
   The previous populated guest had been removed after its ADB upgrades.
   The owner's package, file list, sampled save and configuration hashes
   and night setting matched their starting records after that cleanup.
