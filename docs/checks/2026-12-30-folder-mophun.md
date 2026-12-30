# Mophun folder installation on Linux, 2026-12-30

Local source for #196. This change adds an optional worker API. The folder
manager owns user confirmation, queueing, localization and review. This change
does not enable a new UI or change the interactive installer.

Call [AdditionalGames.installFolderGame](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/AdditionalGames.java)
on a worker with the original document URI and display name. Pass null for a
loose `.mpn`. For ZIP or 7z pass the exact `FolderPreview.archiveEntry`,
including any directory and original case. [MophunEngine](../../engines/mophun/java/ru/playsoftware/j2meloader/mophun/MophunEngine.java)
uses [MophunStore](../../engines/mophun/java/ru/playsoftware/j2meloader/mophun/MophunStore.java)
and its existing 16 MiB limit, executable validation and content-based identity.
The caller receives an `AppItem`. Catch `AdditionalGames.FolderReviewException`
before general I/O errors for unsupported inputs, unavailable engines or
conflicting records. Document access, invalid data and cancellation can
also raise I/O errors.

[FolderMophunArchive](../../app/src/main/java/ru/woesss/j2me/installer/FolderMophunArchive.java)
requires a `content` URI with an authority, a document path and no query or
fragment. The provider must still report the exact outer display name. The
worker reads one fresh snapshot of at most 16 MiB into private cache and checks
the container type. [GameArchive](../../app/src/main/java/ru/woesss/j2me/installer/GameArchive.java)
must list exactly one supported game across JAR, KJX and MPN. Non-game files
can coexist. Only the selected MPN is extracted into a second private file.
Both temporary names are generated locally. The shared reader retains its
10,000 entry, 1 GiB declared expansion and 128 MiB 7z decoder limits. The
preview has separate, tighter listing and 7z limits.

The MPN leaf supplies the model and game name. A title still matching the
recorded scan title can take the game name. An edited title survives. Promotion
requires the indexed archive card. A retry without that card requires both
the outer alias and `URI#entry` to identify the same installed bytes. The
manifest keeps the outer URI and exact entry. The preview supplies no digest
of the initial bytes. Before the first install the worker can verify the
current selection and executable, but cannot detect a valid replacement with
the same names unless the indexed card already carries a hash.

## Host results

The original four standalone checks passed before archive support. All ten
[MophunFolderInstallTest](../../engines/mophun/tests/ru/playsoftware/j2meloader/mophun/MophunFolderInstallTest.java)
methods passed in the extended host harness. The input was a 40-byte empty VMGP header
with no game code. One variant changed byte 4 and another had no signature.
Artwork and save files were byte markers. No external game or system files were used.

- Promoting the indexed card preserved its ID, edited title and favorite.
  The selected model matched the display name. Both custom images were copied
  into the installed directory. A retry retained the ID, edited title, image
  paths and bytes, play count, last-played time, save marker and source bytes.
- Changed bytes at the same URI required review. The old alias and installed
  bytes stayed intact. Invalid input left the indexed card available for retry.
  Both archive extensions required review for file URIs.
- ZIP and 7z with a nested MPN preserved the edited card, artwork, history
  and save marker across retry. The inner T230 name won over the outer T310
  hint. The extracted bytes, original name, archive entry and both aliases matched.
- Changed display names, changed selections including a case difference,
  multiple candidates, a mismatched container, an unsafe path, an invalid
  executable, a missing document or card and an existing entry alias were
  rejected. Changed bytes after installation left both aliases and the
  installed file intact.
- Extra host probes passed for an opaque content URI, reuse of identical bytes
  from a second URI, an edited duplicate that required review, staging cleanup,
  the main-thread guard, invalid schemes and missing or older engines.
  Opening a dialog, showing a toast or starting an activity would fail the
  probe. None occurred.
- A separate call through `AdditionalGames` used a generated ZIP with one MPN
  and a text entry. It opened the opaque provider stream once per attempt,
  replaced the unedited scan title, reused the same ID and cleaned up both
  stages. A pre-interrupted thread, query or fragment, absent selection and
  wrong game type failed before opening the stream.

## Reproduction and limits

From the checkout root use the existing ignored standalone harness classes
and `Run` runner. The `archive-196` subdirectory holds the extra host doubles
and `ArchiveProbe`. Run each short command serially with the shared thermal
guard, OpenJDK 17, one CPU, a 160 MiB Java heap and Serial GC.

```bash
w=build/continuation-folder-mpn
b="$w/archive-196"
j=build/continuation-moto/jars
cp="$b/classes:$w/classes:build/continuation-1229/folder196/deps/zip4j-2.10.0.jar:$j/commons-compress-1.26.2.jar:$j/xz-1.9.jar:$j/commons-io-2.16.1.jar:$j/commons-lang3-3.14.0.jar:$j/commons-codec-1.17.0.jar"
i=app/src/main/java/ru/woesss/j2me/installer
m=engines/mophun/java/ru/playsoftware/j2meloader/mophun
compile_mpn_check() {
    d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -J-Djava.io.tmpdir="$PWD/$b/tmp" -proc:none -implicit:none -sourcepath "$w/empty" -d "$b/classes" -classpath "$cp" "$@"
}
run_mpn_check() {
    d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.io.tmpdir="$PWD/$b/tmp" -Drun="$PWD/$b/run" -Droot="$PWD/$b/run" -cp "$cp" "$@"
}
compile_mpn_check "$b"/src/{Uri,Cursor,ContentResolver,AppItemDao,FileProvider}.java
compile_mpn_check app/src/main/java/ru/playsoftware/j2meloader/catalog/AdditionalGames.java
compile_mpn_check "$i"/{GameArchive,FolderMophunArchive}.java
compile_mpn_check "$m"/{MophunStore,MophunEngine}.java
compile_mpn_check engines/mophun/tests/ru/playsoftware/j2meloader/mophun/MophunFolderInstallTest.java
compile_mpn_check "$b/src/ArchiveProbe.java"
run_mpn_check Run active
run_mpn_check ArchiveProbe
run_mpn_check Run missing
run_mpn_check Run legacy
```

The harness compiled the changed classes and used the repository's GameArchive,
VMGP loader, validation methods and artwork helpers. ZIP extraction used
zip4j 2.10.0 and 7z used Commons Compress 1.26.2 with generated COPY entries.
Large limits and solid or encrypted archives were not exercised. Android, the document provider,
Room, JSON serialization and JUnit used host doubles. Filesystem operations
used temporary directories. The harness stays local. Real Room transactions,
provider permissions, restarts, image decoding, gameplay and the full batch
workflow remain unverified. No Gradle, Android build, emulator, device or
release check was run.
