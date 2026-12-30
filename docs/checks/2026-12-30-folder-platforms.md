# Folder imports on engine-owned shelves, 2026-12-30

Local source on `main` for #196. Linux host checks only.
For the subsequent 24th route in portable builds, see the [separate GP32 checks](2026-12-30-folder-gp32.md).

## Routing

[FolderPlatforms](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderPlatforms.java)
handles `Kind.NATIVE`. It compares `SourceIdentity.libraryKey` values while retaining
the original document URI for access. Inspection and removal each read only the
requested, enabled shelves. Dingoo and Gemei share one read, as do Flash Lite
and desktop Flash. A failed shelf does not stop the others. A batch refreshes
each selected shelf once before its first import and indexes the results.

The `engine` method lists 23 platform IDs eligible for specific file extensions.
Those providers validate the game and use the original file digest for the
package directory. A different URI with an occupied package ID goes to review,
including an incomplete directory. Automatic import skips generic archives,
remembered target choices, firmware selection, entry selection and packages
with uncertain identity. The other folder handlers own Java and Mophun.
No reviewed native route qualifies for `DIRECT`.

GNEX, ExEn and WQX check required files before import. ExEn images accepted
only by some builds require review. A returned card can still report
`MISSING`. The installed key set includes existing games that need setup so
folder removal can preserve them. Displaying these dependencies for existing
games in `FolderBatch` is a separate check.

## Guarding the second open

The first implementation checked the returned card after the provider could
already have changed an existing game. The folder path now calls only
[`PackageProvider.installNew`](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExternalLibrary.java).
The default implementation returns `null`, which sends the item to manual
review without invoking the interactive installer. All 23 allowed platform IDs use
[`ManagedGameLibrary`](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibrary.java)
directly or through a subclass.

The provider compares the SHA-256 of the second stream with the first read
immediately after copying. It checks the inspected ID and platform before
writing the staged card. It rechecks the document name, package root, storage
availability, required files and destination before publication. Folder imports
skip the interactive refresh and merge paths. An exclusive directory creation
rejects even a late empty directory. Staged files move without replacement,
with `card.properties` last. Only a matching returned card enters the batch index.

## Results

- [Eight routing tests](../../app/src/test/java/ru/playsoftware/j2meloader/applist/FolderPlatformsTest.java)
  passed. They cover Java-only removal, shelf grouping, format selection,
  excluded inputs, system file presence and size, package collisions, interruption
  and rejection of a provider that implements only interactive installation.
- [Four storage tests](../../app/src/test/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibraryTest.java)
  passed. Changed bytes stopped before inspection. A different inspected ID or
  shelf, a competing install during inspection and a stale document or storage
  root stopped before creating a card. The final directory claim refused empty
  and populated directories and preserved nested content on success.
- The local host driver used the repository's `ExternalLibrary`, `ManagedGameLibrary`,
  `CartridgeLibrary` and four provider classes. Supervision and Mega Duck imported
  generated 16 KiB bank data on separate shelves. Two tree grants for one document
  produced one canonical key. Another URI for the same bytes required review.
  The original card metadata and a save marker were byte-identical afterward.
  Play count and last-play time stayed zero. Invalid Supervision and MRE inputs
  failed without adding a card. WQX with no required ROM returned `MISSING`
  before opening the game. A disabled shelf and a missing provider returned
  `UNAVAILABLE`.
- A generated Dingoo provider exercised `EntrySelection`, a missing dependency
  after import, an install between scan and confirmation and an unreadable
  shelf. Among 1,004 placeholders the Dingoo and Gemei rows caused one shared
  read per removal pass. Another shelf's match survived the simulated failure.
  A name change during the digest read blocked the install. A different hash
  returned by the provider led to review and left the batch index empty.
  The default `installNew` also returned review without calling `install`.
- The Supervision driver forced eight changes after the first read. The second
  open supplied bytes matching an existing game or a new game, changed the
  name, switched roots, started a storage move, created a dangling link or
  installed a competing package. In the eighth case an empty directory appeared
  after the provider wrote its staged card. All eight returned `REVIEW`. The
  original game, metadata and save marker stayed byte-identical. No temporary
  import directories remained. Interactive reimport then changed the source
  URI and preserved the save marker.

## Reproduction on this workstation

The ignored `build/continuation-1229/folder-platforms` directory holds the
generated Android and storage stand-ins, driver and compiled host dependencies.
The local `catalog/classes` fixture supplies build flags and supporting classes.
The follow-up used the original host dependencies and generated updated
`Host` and `DingooLibrary` fixtures under `verified/src`. The commands below
use that prepared classpath with JDK 17. Run each compiler invocation separately.
The local JUnit 4.13.2 and Hamcrest Core 1.3 jars have SHA-1 identifiers
`8ac9e16d933b6fb43bc7f576336b8f4d7eb5ba12` and
`42a25dc3219429f0e5d060061f71acb49bf010a0`. No downloads were used.
Each JVM used one active processor, a 160 MiB heap limit and serial GC.
The local `gentle.py` wrapper used the common CPU lock and nice level 18.
It started or resumed below 73,500 millidegrees Celsius and paused the
short bursts at 77,000, with a four-second running-time budget per command.

```bash
d=build/continuation-1229
source "$d/environment"
o="$d/folder-platforms"
out="$o/verified"
mkdir -p "$out/classes"
cp="$out/classes:$o/classes:$d/catalog/classes:build/pocket-review/jni/junit-4.13.2.jar:build/pocket-review/jni/hamcrest-core-1.3.jar"
p=ru/playsoftware/j2meloader
a=app/src/main/java/$p
t=app/src/test/java/$p
compiler=(javac -J-XX:+UseSerialGC -proc:none --release 11 -encoding UTF-8 -cp "$cp" -d "$out/classes")
python3 -B "$d/gentle.py" "${compiler[@]}" "$a/catalog/ExternalLibrary.java" "$a/handheld/ManagedGameLibrary.java"
python3 -B "$d/gentle.py" "${compiler[@]}" "$a/applist/FolderPlatforms.java" "$t/applist/FolderPlatformsTest.java"
python3 -B "$d/gentle.py" "${compiler[@]}" "$t/handheld/ManagedGameLibraryTest.java"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$cp" org.junit.runner.JUnitCore \
  ru.playsoftware.j2meloader.applist.FolderPlatformsTest ru.playsoftware.j2meloader.handheld.ManagedGameLibraryTest
python3 -B "$d/gentle.py" "${compiler[@]}" "$a/handheld/CartridgeLibrary.java" \
  engines/supervision/host/io/github/eriark/abyssme/supervision/SupervisionLibrary.java \
  engines/megaduck/host/io/github/eriark/abyssme/megaduck/MegaDuckLibrary.java \
  engines/mre/host/io/github/eriark/abyssme/mre/MreLibrary.java engines/wqx/host/WqxLibrary.java
python3 -B "$d/gentle.py" "${compiler[@]}" "$out/src/DingooLibrary.java" "$out/src/Host.java"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$cp" \
  -DSUPERVISION_PROBE=true -DMEGADUCK_PROBE=true -DMRE_PROBE=true \
  -DWQX_PROBE=true -DDINGOO_PROBE=true -DWP7_PROBE=true \
  ru.playsoftware.j2meloader.applist.Host "$out"
```

## Limits

Only generated byte arrays, documents, sparse size markers and temporary cards
were used. No game or firmware was downloaded, launched or accepted. The
other routes rely on source inspection. Individual format coverage is partial.
Android document permissions, real providers on device, controller integration,
UI, the full build and release state were not tested. Normal provider reads
can populate artwork caches and stable card IDs.

The host injected changes at known steps. It did not exercise simultaneous
processes or a power loss. Only the directory claim is atomic. An I/O failure
after that claim can leave an incomplete directory for review. Cleanup removes
only the private staging directory. The importer never deletes a competing
package or retries through the interactive installer.
