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
  The activity, final resources, channel change and notifications still
  require integration checks with the changed APK.

Local evidence is in the private 1 January guest run. No link or tester
credential is part of this report. #183 remains open.
