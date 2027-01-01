# App update channels on Retroid, 1 January 2027

## Reproduction on the signed RC 13 packages

Used the two [published ARM64 artifacts](2026-12-31-rc13-candidates.md#publication-and-download-verification)
from revision `3118bf03`, version code 356. Verified their hashes before
installation. Both ran in a temporary guest on a Retroid Pocket Classic
with Android 14. Interaction was through ADB. The owner account retained
the older tester (350). No patch, download of another APK or installer
session was part of these checks.

1. From Home, open Archive → menu → App updates → Check now. The Public
   app reached the catalogue, showed a refresh confirmation and recorded
   a time. Choose Tester in that app. Check now gave a current-catalogue
   toast and no checked time for Tester. The old branch refreshed the
   public catalogue even with Tester selected. Switched back to Public.
2. From the Tester app, choose Check now with no address. Enter the
   authorized private address and confirm. The address was stored but
   there was no check or time. A second press refreshed the tester feed.
   Its cached signed envelope matched the distributed revision 22
   byte-for-byte. Public was checked through the app and its visible
   status. The Public app's private cache was not read.
3. Both screens said there was no compatible update. The build was
   already at the offered version. No stronger upgrade claim follows
   from these checks. In particular they do not test a future release.

## Working tree changes

[Routing](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveUpdates.java)
distinguishes ordinary Archive refresh from the App updates screen.
The two APKs have separate package IDs. The selector stays explicit.
An incompatible selection explains the required channel and disables
Check now. App updates cannot silently send a Tester check to Public.
Editing a feed can be done without querying it. When Check now prompts
for a URL it continues the pending check immediately on confirmation.

Only a matching signed offer at the installed version earns the installed
message after a successful check. Package, signer, ABI, SDK and version
checks remain. Direct install and download also require the installed
edition's channel. A different tester address clears only its check time,
preserves the signed revision floor and hides old offers until verified.
A late completion for the previous address cannot set that time.
The [daily job](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveSyncJob.java)
uses the same routing. Museum downloads can still refresh Public independently.

## Focused checks

* Four [JVM cases](../../app/src/test/java/ru/playsoftware/j2meloader/applist/ArchiveUpdateCheckTest.java)
  passed with Java 17 and JUnit 4.13.2, including the missing address,
  opposite channels, ordinary refresh and both correct editions.
* AAPT2 compiled all eight Archive resource sets. The job, routing,
  notification, catalogue and
  [instrumented cases](../../app/src/androidTest/java/ru/playsoftware/j2meloader/applist/UpdateNotificationTest.java)
  compiled against the Android 34 API and the previous dependency set.

## Changed APK on Retroid

Used the [private ARM64 debug build](2027-01-01-arm64-matrix.md)
at `172ef2b6` on the same handheld in the guest. The debug certificate
differs from both production certificates. The system notification
permission was granted in the guest before this run.

1. Opened App updates in the dark theme. A fresh install selected Tester.
   Public disabled Check now and explained which edition to choose. The
   explicit selection and explanation survived a process stop and restart.
   [Opposite channel](../../screenshots/development/2027-01-01-archive/wrong-edition.png).
2. Switched back to Tester. Check now opened the empty feed prompt with
   **Check now** as its confirmation. Entered the maintainer's feed address
   and confirmed once. After the network response, the cache matched
   revision 22 byte-for-byte, Last checked appeared and the daily option
   became available. [Completed check](../../screenshots/development/2027-01-01-archive/first-check.png).
   The production offer was correctly unavailable to this debug build.
3. Opted in. Android JobScheduler reported a persisted daily ArchiveSyncJob
   with the unmetered constraint. Invoked the registered job through
   `cmd jobscheduler run` in this guest. The tester timestamp advanced
   and a public timestamp was absent. Selected Public with daily checks
   still on. Running the job again left the tester timestamp unchanged and
   still created no public timestamp. Turning off daily checks removed
   the job. Returned to Tester. This tests dispatch directly, without
   simulating a day of elapsed time.
4. Three notification and two related catalogue tests passed on-device.
   The compatible higher-version offer was generated in the test. It
   produced one notification, with no repeat after cancellation. No real
   update was downloaded, tapped or installed.

Local evidence is in the private 1 January guest run. No link or tester
credential is part of this report. #183 remains open.

## Initial tester address

The distributed RC 13 tester has no initial address. A fresh installation
cannot find its offer until a tester supplies it. The optional
[tester-only input](../REMOTE_BUILDS.md#linux-workstation-test-apks) now
provides that initial setting to the ordinary Archive screen and scheduled
job. Both use the existing HTTPS download and signature checks. A manual
address wins, including an explicit clear. Opt-in remains separate.

The joint APK checker refuses the private asset on any other selection.
The tester packager can require a byte match to the reviewed input before
and after signing. Seven tester checks, eleven joint checks and four JVM
route tests passed. AAPT2 compiled the eight Archive string sets. Both
live RC 13 catalogue envelopes matched the retained signatures and
revisions 28 (Public) and 22 (Tester). These local checks did not
exercise the new asset on Android or publish a release.

### Retroid address check

The private ARM64 debug build at `9b02de2c` passed the packaging comparison
against the configured Tester address. Three on-device tests in
`UpdateNotificationTest` passed on Android 14 using separate preferences.
They exercised the actual asset as an initial default, eligibility,
manual overrides and clearing, unchanged opt-in and a late result after
an address change. They did not download a newer APK. The existing
guest settings were left intact.
