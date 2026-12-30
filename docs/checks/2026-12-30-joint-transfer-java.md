# Backup export in the combined Java check, 30 December 2026

Local Linux x86-64, unreleased. The transfer group at `0d040d46` failed to compile
[LibraryImportModel](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImportModel.java)
at line 247. With the local AndroidX Lifecycle ViewModel 2.5.1 library, the
generic `getApplication()` expression matched both
[LibraryArchive](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryArchive.java)
constructors taking `AtomicBoolean` plus either `Context` or `FirmwarePreferences`.
This does not date the error to a particular change or determine which dependency
version a clean build would resolve.

The exporter now holds the application in a typed `Application` local throughout
the worker. The GP32 reservation, MIDlet process check, migration order, archive
format, destination and cancellation logic remain in place.

## Targeted check

- Retained the original diagnostic at `build/continuation-1229/host-delta/check/transfer/log`
  and tested an isolated candidate before editing the app.
- Compiled the final `LibraryImportModel`, `LibraryImporter` and `HandheldBackup`
  with javac, Java 8 source/target, Android API 34, the same cached dependencies
  and adjacent classes, no processors or implicit sources. Exit 0, 13 class files.
  The model references `(Ljava/util/concurrent/atomic/AtomicBoolean;Landroid/content/Context;)V`.
  Compared all four source hashes including `LibraryArchive` against the active tree.
  The `integrated` pointer under `host-delta` locates the private input list,
  classpath, checksums, compiler log and outputs.
- Separately, the `0d040d46` selector recorded 59 public shelf IDs with 50
  provider names and 89 combined with 80 provider names including portable GP32,
  excluding the separate Siemens experiment. All 80 names resolved to class files.
  Of 318 selected host/public/Symbian source paths, 304 had unchanged cached
  classes and 13 had incremental output. `SymbianImportDialog` and its generated
  binding were outside that check. These overlapping caches are unsuitable for
  packaging. See `host-delta/status.md` for projections and exclusions.

No end-to-end backup exercise, clean Gradle build, native link, APK or device
acceptance in this check. No change to platform availability.

## Remaining Symbian dialog

A separate narrow check produced four Java 8 class files from the exact
[SymbianImportDialog](../../engines/symbian/app/io/github/eriark/abyssme/symbian/SymbianImportDialog.java)
source. A search in the available local caches found no generated
`DialogInstallerBinding`. The check mapped all 12 layout IDs, used a stand-in
based on the seven fields and root in
[dialog_installer.xml](../../app/src/main/res/layout/dialog_installer.xml)
and checked 11 referenced declarations. Two `getParcelable` deprecation
warnings remained. See `build/continuation-1229/symbian-binding/status.md`
for hashes, classpath and the XML map. Count this as one conditional
compile beside the earlier 317 paths. Real binding generation and binary
compatibility still need the authorized builder.
