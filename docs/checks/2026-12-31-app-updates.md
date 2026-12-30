# In-app delivery check, 31 December 2026

Fetched the [public catalogue](https://abyssme-archive.abysstail.art/v1/packages/catalogue)
over HTTPS. Its 405,251 bytes matched the tracked envelope. Verified the
key ID and RSA/SHA-256 signature with the public key shipped in the signed
RC 12 APK. The installed RC 7 tester APK had the same catalogue key. The
embedded catalogues verified at revisions 26 and 20 respectively.

The live revision was 26 with 45 games and two RC 11 offers, build 354
for ARM64 and ARMv7. Both target the original package and certificate.
The [RC 12 release](2026-12-30-rc12-signed.md) uses a new package, a new
certificate and build 355. No matching offer exists.

Both the manual screen and scheduled notification use
[`ArchiveUpdates.available`](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveUpdates.java).
They check the channel, increasing build number, package, certificate,
SDK and process ABI. The installer checks the downloaded APK again.
Retain both legacy entries in the public catalogue when adding an update
for the new application. See [delivery steps](../RELEASING.md#in-app-delivery).

Four [offline tests](../../tools/archive/test_sign_catalogue.py) passed
for coexistence, channel separation, application certificates, private
content rules and rejection of an unrelated catalogue key before writing.
No private signing material was needed. Availability of the original
offline catalogue signing key remains unconfirmed.

## Live tester update on Retroid Pocket Classic

In the installed RC 7 tester (350), opened Archive → App updates in the
dark Modern interface. The old cache offered nothing. Check now fetched
the configured tester feed and displayed RC 11 for ARM64. Verified the
refreshed envelope independently with the pinned public key. Revision 21
contains one tester offer for build 354 and no games.

A standalone workstation request for the APK returned HTTP 403. The
normal **Download and verify** flow on Retroid completed and reached
Android's install permission screen. Pulled only the downloaded APK from
the app's update directory for package checks. Its 418,446,684 bytes
matched the signed offer's SHA-256. Android build tools verified the
expected tester package, build and signing certificate. The
[tester check](2026-12-30-tester-inventory.md) reported 90 IDs including
Siemens, 81 installer classes and 48 verified Symbian assets.

Evidence stays private in run `20261231-001608-43kmjkrm` and the device
captures under `joint89/updates`. RC 7 remains installed and the
installation permission remains off. No new build, upgrade, gameplay,
feed publication or Nextcloud write was tested here.
