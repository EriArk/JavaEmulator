# iPhone OS folder previews, 2 January 2027

Local source after RC 16 for [#196](https://github.com/EriArk/JavaEmulator/issues/196).
The initial symptom was a renamed IPA showing its file stem and no
artwork in a newly indexed folder. The interactive installer already read
the application title. Neither the game nor its icon is distributed here.

## What the reader does

After the detector selects iPhone OS (24), the [folder reader](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/FolderPreviewReader.java)
opens a loose IPA read-only. It seeks to the ZIP directory and reads just
one application manifest and the selected image. The [iPhone provider](../../engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneLibrary.java)
shares the installer's identity, executable, title and version rules.
It also checks primary icon lists, the original single-file key and
Retina file names. The normal thumbnail cache owns the resulting PNG.
No phone runtime, installation or history update is needed to read it.

A descriptor must cover the whole file and support seeking. The [channel](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/FolderPreviewChannel.java)
limits the ZIP reader to 2 MiB of reads and 32,768 read calls, including
the directory. The [existing archive checks](2026-12-30-folder-preview.md#bounds-and-limits)
limit the index to 4,096 entries and 1 GiB of declared expanded data.
Descriptor and icon reads check size and CRC, with limits of 64 KiB and
512 KiB respectively. Unknown streams, two direct bundles or a nested
IPA fall back to the file name. A valid title survives a bad image.
Some Apple-specific images may require the installed artwork decoder.
A preview alone never authorizes a batch installation.

## Results and limits

- A host JVM probe exercised GameFolderIndexer with a document provider
  substitute, dd-plist 1.28 and Commons Compress 1.26.2. Before the fix
  the generated XML package gave `download 01` and a renamed, privately
  supplied Infinity Blade IPA gave `private check`. Neither had a thumbnail.
  All 14 inputs matched expectations with the change. These included a
  binary plist, an icon list with a missing candidate, a missing executable,
  duplicate or invalid paths and damaged or oversized entries.
- The authorized 610,558,492-byte IPA had 645 entries. The host read
  **Infinity Blade**, version **1.4.3** and cached a thumbnail.
  Its graphics adapter used Java ImageIO. There was no launch.
- On a Retroid Pocket Classic, Android 14, an isolated DEX probe ran under
  the temporary diagnostic app in the QA user. It used the changed reader,
  provider and cache with Android file descriptors and ImageDecoder.
  Six generated files covered a plain icon, a Retina icon, a damaged PNG,
  two applications, no executable and a 17,829,433-byte IPA. Valid images
  produced the expected 64 by 64 pixels and shared one cache path.
  A bad image preserved the title. The missing executable produced the
  expected reader error. The first harness missed that expected error.
  Correcting the harness completed all six cases and checked cancellation
  and the byte ceiling. The temporary probe and fixtures were removed.
- [GameFolderIndexerTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/catalog/GameFolderIndexerTest.java)
  compiled against the Android API and local test dependencies. Its
  document-provider and Room reopen test still needs instrumentation.
  The isolated Retroid check skipped the UI, provider dispatch and Room.
  It did not index the commercial IPA on the device or update an APK.
