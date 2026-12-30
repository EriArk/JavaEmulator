# Folder metadata before installation, issue #196

30 December 2026. Local changes on `main` with `672d00068f` as the observed
checkout. Host checks only. No release, APK, Android runtime or device check
was performed in this scope.

## Contract

`GameFolderIndexer.scan(context, tree)` still returns `Result.games` with
`indexed` cards and the existing `pending_` IDs. The optional third argument
receives `onProgress(visited, found, displayName)` on the worker thread at
each card and every 64 provider rows. The traversal counts all rows, including
unsupported ones, and retains the eight-level and 10,000-document limits.
An interrupted scan throws `InterruptedIOException`.

Look up `result.previews.get(item.getSourceKey())` using the original key.
`FolderPreview` keeps the provider display name, primary URI, platform, kind,
review reason and optional companion or archive information. A loose pair
uses the JAR for `uri`, `jarUri`, the source key and the pending ID. A unique
local JAD supplies `jadUri`. A declared local filename can also match a
different stem in the same directory. No URL is fetched. Duplicates, conflicts,
missing packages, unreadable or corrupt inputs, limits and unsupported
archives require review. A single archive candidate has an `archiveEntry`
hint and retains the archive URI. Revalidate sources in the installer.

The scan reads title, vendor, version and declared artwork. Invalid artwork
leaves the ordinary card fallback available. A successful preview sets a
relative `imagePath` under `Config.getAppDir() + ".folder-previews/"`.
Content-addressed PNGs use same-directory temporary files. A different file
at an existing target is left untouched. The indexer creates new card objects
only. Merging existing records and user artwork belongs to the catalog.

## Bounds and limits

- A package and a selected nested JAR each have a 16 MiB staging limit.
  Copies check interruption in 16 KiB blocks. Staging uses the context cache.
  Detection can reuse the staged file. Existing native detection may still
  inspect the original URI beyond the preview limit.
- The reader accepts up to 4,096 entries per container and 1,024 characters
  per outer entry name. ZIP listings allow up to 1 GiB of declared contents.
  7z previews cap declared expansion and decoder memory at 16 MiB each.
  ZIP and 7z count JAR, KJX and MPN candidates before reading a selected game.
  ZIP can use a same-directory, same-stem JAD. A 7z preview uses the selected
  package alone. MPN and native payloads retain their existing platform routes.
- JAD and manifest reads are capped at 64 KiB. Labels allow 256 characters.
  Icon names allow 512 characters and an icon can contain up to 512 KiB.
  Source dimensions are limited to 1,024 pixels per side. Output fits within
  192 by 192 pixels and keeps the aspect ratio. The preview directory stops
  accepting new files at 4,096 entries or 32 MiB. No automatic eviction.
- These probes inspect selected metadata and artwork. They do not validate
  executable classes, every archive member, native payloads or playability.
  The indexer performs no installation, launch or history update.

## Recorded host results

- All 10 `FolderPreviewTest` methods passed. They covered folded attributes,
  both icon declarations, bad, absent and excessive artwork, cache reuse and
  collision handling, single and mixed ZIPs, a ZIP companion, 7z with the
  COPY method, KJX, interrupted staging and malformed or oversized input.
- Eleven `GameFolderIndexerTest` methods passed, including the six existing
  traversal checks. The five additions cover pair identity in either cursor
  order, local and nonlocal targets, conflicts and ambiguity, isolated
  unreadable or corrupt sources, and interruption on the last progress event.
  Three Room tests were excluded.
- The maintainer's generated `FolderDocuments` layout produced six cards,
  three previews, a single JAR/JAD card, a corrupt JAR and an ambiguous ZIP.
  The nested scan matched two normalized document keys. Ten provider opens
  covered the two scans. Two distinct PNGs served three cards. Paths, sizes,
  inodes and modification times were unchanged across separate host JVM runs.
- A second probe injected six platform decisions to check JAM precedence,
  Hiptop, KJX, MPN, a remembered shelf and a mixed ZIP. Pending IDs and
  original document URIs survived. Temporary staging files were removed.

## Reproduction

The tracked tests generate their own descriptors, images and archives in
isolated temporary directories. The local host projection uses JDK 17,
`javac --release 11 -proc:none`, JUnit 4.13.2 and one 160 MiB JVM at a time.
It uses the real `AppItem`, `SourceIdentity` and preview sources. Android,
provider calls, platform decisions and database setup use local test doubles.
ImageIO stands in for the Android decoder. The six-card fixture uses dummy
class bytes. No proprietary game, firmware, download or network is needed.
The existing Commons Compress 1.26.2, XZ 1.9, Commons IO 2.16.1,
Lang 3.14.0 and Codec 1.17.0 jars matched their local checksum files.

On the same workstation the following commands use the ignored projection
and shared read-only dependencies. Run each compiler or test invocation
separately from the repository root.

```bash
d=build/continuation-1229
source "$d/environment"
source build/continuation-folder-metadata/host-env
python3 -B "$d/gentle.py" javac "${jargs[@]}" "$s"/src/*.java "$d"/catalog/src/{Entity,PrimaryKey,Index}.java "$p"/applist/AppItem.java "$p"/catalog/SourceIdentity.java
python3 -B "$d/gentle.py" javac "${jargs[@]}" "$p"/catalog/{GameFolderIndexer,FolderPreview*}.java
python3 -B "$d/gentle.py" javac "${jargs[@]}" "$t"/catalog/FolderPreviewTest.java
python3 -B "$d/gentle.py" javac "${jargs[@]}" "$s"/support/*.java "$t"/catalog/GameFolderIndexerTest.java "$s"/probes/IndexTests.java
python3 -B "$d/gentle.py" javac "${jargs[@]}" "$d"/folder196/src/FolderDocuments.java "$s"/probes/{SixCards,RouteChecks}.java
package=ru.playsoftware.j2meloader.catalog
python3 -B "$d/gentle.py" java "${runargs[@]}" org.junit.runner.JUnitCore "$package.FolderPreviewTest"
python3 -B "$d/gentle.py" java "${runargs[@]}" "$package.IndexTests"
python3 -B "$d/gentle.py" java "${runargs[@]}" -DnativeProbe=true "$package.SixCards"
python3 -B "$d/gentle.py" java "${runargs[@]}" -Ddoja=true -Dezplus=true -DnativeProbe=true "$package.RouteChecks"
```

Real SAF and image decoding, database upgrade and merge, batch installation,
cancellation and retry during installation, rendering after app restart,
removal and re-addition, inaccessible storage, saves and actual engine routing
remain outside these host results.
## Baseline and startup integration

The previous production indexer from `9a1ef839` ran in a separate Android
13 x86_64 Waydroid package. An app-owned test documents provider served two
overlapping SAF trees and generated JAR, JAD and ZIP files. It recorded six
filename-only cards, zero opens, no icons and two different pairs of source
keys for the same documents. All six play counts were zero. Native routing
and unrelated collaborators were isolated. The old UI, Room, physical media
and gameplay were outside that reproduction. Local evidence is in
`build/test-runs/20261230-084906-16qdrkib/evidence/baseline.log`.

The startup and lookup sweeps now keep the preview directory and pending
card directories when no converted DEX exists. A failed directory listing
no longer purges installed rows. The [later Android checks](2026-12-30-folder-manager.md)
covered preview reuse in the library and preservation of a user icon across
restart. The host reader tests do not exercise startup.
