# In-app delivery check, 31 December 2026

Fetched the [public catalogue](https://abyssme-archive.abysstail.art/v1/packages/catalogue)
over HTTPS. Its 405,251 bytes matched the tracked envelope. Verified the
key ID and RSA/SHA-256 signature with the public key shipped in the signed
RC 12 APK. The installed RC 7 tester APK had the same catalogue key. The
embedded catalogues verified at revisions 26 and 20 respectively.

The live revision was 26 with 45 games and two RC 11 offers, build 354
for ARM64 and ARMv7. Both target the original package and certificate.
The [RC 12 release](2026-12-30-rc12-signed.md) uses a new package, a new
certificate and build 355. No matching offer exists. The private feed is
selected separately in the tester. Its live revision was not checked.

Both the manual screen and scheduled notification use
[`ArchiveUpdates.available`](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveUpdates.java).
They check the channel, increasing build number, package, certificate,
SDK and process ABI. The installer checks the downloaded APK again.
Retain both legacy entries in the public catalogue when adding an update
for the new application. See [delivery steps](../RELEASING.md#in-app-delivery).

Four [offline tests](../../tools/archive/test_sign_catalogue.py) passed
for coexistence, channel separation, application certificates, private
content rules and rejection of an unrelated catalogue key before writing.
No private signing material was needed. No feed, website or installed app
was changed. This check does not establish availability of the original
offline catalogue signing key or an in-app installation of a new build.
