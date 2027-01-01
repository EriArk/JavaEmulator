# ExEn titles before installation, 1 January 2027

Local source on `main` for [#196](https://github.com/EriArk/JavaEmulator/issues/196).
The baseline was `442d66fd873e`. The coordinator reported that signed RC 13
on Retroid showed **download1** and **System file required** in folder Review.
The [earlier Android import](2026-12-30-exen-android.md#procedure) recorded
**Crazy Cobra** on the installed card. These are separate observations.

## Cause and scope

[HandheldFormat](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldFormat.java)
checks the ExEn header and resource directory. Once it identified shelf 73,
[GameFolderIndexer](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/GameFolderIndexer.java)
treated both the loose document and the ZIP as native. The Java preview
reader skipped that kind, leaving the filename stem.

The [folder reader](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/FolderPreviewReader.java)
now shares a bounded temporary copy of a loose EXN with detection. ZIPs
already use this path. Only shelf 73 takes the title from
[ExenPackage.name](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExenPackage.java)
with the actual game length. The lowercase-to-uppercase spacing matches
[ExenLibrary.inspectImage](../../engines/exen/host/ExenLibrary.java).
The [pinned adapter](../../engines/exen/tests/test_sources.py) is unchanged.

The ZIP must contain exactly one non-directory EXN, counting names before
validation as in [CartridgeLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/CartridgeLibrary.java).
The folder listing rejects unsafe paths, duplicates and excess entries.
JAR, KJX and MPN candidates prevent an ExEn title. The selected entry must
match its declared length and CRC. The [existing preview limits](2026-12-30-folder-preview.md#bounds-and-limits)
apply to both staged files, each capped at 16 MiB. The title probe never
reopens the provider on staging failure. The separate native detector's
existing fallback to the original URI remains outside these preview limits.

## Host reproduction

The authorized local `flash/download1.exn` was 100,192 bytes. Its SHA-256
matched the [input ledger](2026-12-29-exen-runtime.md#inputs-and-scope)
before the probe used it directly and in a temporary ZIP. No simulator,
EEPROM, native player, artwork worker or game execution was needed.
The probe compiled the real indexer, reader, selector, EXN parser, source
identity and card classes with an Android provider double using opaque IDs.
Only the ExEn probe was enabled. Unrelated engine dependencies used stand-ins.

| Provider display name or contents | Baseline | Changed scan |
| --- | --- | --- |
| `download1.exn` | download1 | Crazy Cobra |
| `archive.ZIP` with a note and `dir/entry.EXN` | archive | Crazy Cobra |
| `another.EXN` with a generated `TestCard.Example` header | another | Test Card |
| Two EXNs, including a trial with one invalid header | Archive stem | Archive stem |
| EXN and JAR | Ambiguous | Ambiguous |

Both scans opened ten provider documents and produced nine cards. The
truncated loose EXN was skipped. The expected-title assertion failed on
the baseline and passed after the change. The two Crazy Cobra cards kept
their original URIs, source keys, `pending_73_` identities, native kind,
zero plays and absent preview art. No temporary preview files remained.

## Local checks

- 31 JUnit methods passed. The five [new tests](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/ExenFolderTitleTest.java)
  use generated headers and ZIPs. They cover installed spelling, invalid
  labels and directories, ambiguous and unsafe entries, size, CRC and
  cancellation. All five passed again after adding duplicate-name and
  declared-length checks. The other 26 comprised one EXN parser test,
  four format tests, ten preview tests and eleven indexer tests. Three
  Room methods were excluded. Android classes and image decoding used
  the [host substitutes](2026-12-30-folder-preview.md#reproduction).
- With ExEn disabled, the loose file was skipped and the ZIP retained
  its stem and unsupported status. With ExEn enabled, the actual
  [FolderPlatforms](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderPlatforms.java)
  helpers returned the ExEn route and `MISSING` for an empty system root.
  The ZIP still had no automatic installation route.
- Two rescans through [FolderCatalog.index](../../app/src/main/java/ru/playsoftware/j2meloader/appsdb/FolderCatalog.java)
  used generated files, simulated old stem labels and in-memory substitutes
  for preferences, transactions and the DAO. The untouched title refreshed.
  A custom ZIP title, icon and cover paths, favorite, play count, timestamp,
  IDs and source keys survived. Six provider opens covered all three scans.

The local JDK 17 projection used `javac --release 11 -proc:none -implicit:none`,
JUnit 4.13.2, nice 19, the shared CPU lock, starts below 75 °C, one CPU,
`-XX:ActiveProcessorCount=1`, Serial GC and `-Xmx128m`. Scratch under
`build/continue-0101/exen-folder-title/` contains the host sources and
`baseline-probe.log`, `after.log`, `test-final.log`, `more.log` and
`rescan.log`. No game or system data accompanies the tests or this report.

## Device follow-up

Rescan the original source in a build containing this change. Verify
**Crazy Cobra** in Review before installation and **System file required**
with the simulator absent. Check a ZIP with one nested EXN separately.
It should show the same title and retain manual review. A collection with
two EXNs should keep the archive stem. Verify a custom title and artwork
survive rescan and existing games, saves and play counts remain intact.
The [batch classification](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderBatch.java)
was reviewed in source. Native icon extraction remains installation work.
No Room, Android, physical device, installation, APK or release check ran here.

## Retroid baseline

A temporary Android 14 guest ran the published Public RC 13. A folder
containing three MRE apps and the original EXN produced three new items
and one in Review. The ExEn card showed `download1` with “System file
required”. The shelf also used the filename until the first open, when
the importer correctly showed Crazy Cobra and requested `gensimu.exe`.
This is the device reproduction. The new title still needs a fresh scan
with the changed code.
