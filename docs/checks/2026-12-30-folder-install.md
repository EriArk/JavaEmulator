# Folder installation of Java games on the worker

30 December 2026. Local changes for #196 on `main`. The worker checks started at
`672d0006`. The shared checkout reached `7df02126` during the consent follow-up.
The installer changes remained local. The Android follow-up below is separate from the Linux host assertions.

## Contract

Call `FolderInstaller.install(application, repository, source, pairedJad)` off the main thread, once
per selected Java document. Pass the indexed JAR URI first and its optional local JAD second.
The caller owns platform selection, cancellation between items, progress, retry and review.

- `INSTALLED` returns the saved card. Promotion retains the pending ID, path, favorite, custom
  title and play counters. The JAR remains the source. A single archive entry retains the
  outer URI and uses the existing `URI#entry` key. Generated artwork is refreshed and user
  artwork wins. No activity, launch or history update is requested.
- `SKIPPED` returns a verified existing game or an already confirmed matching alias.
- `REVIEW` supplies a reason without a card. Multiple games, unknown duplicates, changed
  descriptors or versions, broken installations and unresolved dependencies need a decision.
  MPN is left to its own installer. Standalone JAM needs interaction. A JAM-only archive
  has no eligible entry in `GameArchive` and returns `INVALID`. A disabled KJX route returns
  `UNSUPPORTED`. File access, conversion and write errors can propagate to the queue.

The worker stages only local `content` or `file` inputs in its own cache. The JAD target must
be a relative leaf matching the supplied JAR. Name, vendor, version, byte count and entry
class are checked before conversion. The caps are 512 MiB per source and 1 MiB each for a
loose JAD and JAR manifest. Existing archive extraction limits apply. The shared conversion
uses a fresh output directory outside `converted`. Before publication the worker rechecks
the card under the indexing lock. A failed catalog write rolls back the file move.

## Separate copy after review

After `REVIEW / DUPLICATE`, ask about this item only. On explicit consent call
`FolderInstaller.installSeparately(application, repository, source, pairedJad, card.getId())`
on the worker with the same repository and documents. The ordinary installer can go
straight to conversion for an indexed JAR. Keep duplicate consent in the folder worker.
For other manual decisions use `AdditionalGames.install(context, manager, uri, false,
false, platform)` and pass the JAD URI when resolving a pair.

The worker retains a one-use review in memory for each eligible source. It stores no
permission or staged file. A retry opens fresh streams and compares the JAR fingerprint,
effective descriptor, outer package bytes and optional JAD bytes. It requires the same
indexed ID, source key, URI and path, plus the reviewed ready game by ID and path.
Another reviewed item can be installed first. A matching alias alone, a conflicting
descriptor, an occupied destination or a missing review cannot authorize promotion.
Repeat the ordinary check after a failed attempt or a process or repository restart.
The worker rechecks both cards and the installed bytes under the indexing lock after
conversion. It neither records a launch nor creates an alias.

Source review of the working tree found that `AppItemDao.get(name, vendor)` orders
ready rows first. `FolderCatalog.index` compares the single archive entry with the
installed key. The batch promotes the outer pending ID in place. A multi-game archive
has no single preview entry. A manual installation uses its entry key and the next
folder scan can refresh the outer pending card with the same ID. The older
`AppRepository.indexGames` also compares the entire source URI and cannot make that
distinction on its own. These are code observations. The host doubles do not exercise
the Room queries or a manual archive picker followed by a folder rescan.

## Host evidence

The [MIT Sudoku J2ME 0.1 fixture](../../test-games/sudoku-j2me/README.md) is already in the
repository. The JAD and license matched the [pinned checksums](../../test-games/sudoku-j2me/SHA256SUMS).
The JAR matched
`642458b610215810cbf30df5403364129f456ea8074c9cd9128b811bacc0337e`. Other inputs were
generated locally, including edited JAD text, small ZIP and 7z containers, bad files and
marker bytes. No external games or system files were needed.

- Focused `javac -proc:none` checks passed for both installer classes and
  [FolderInstallerTest](../../app/src/androidTest/java/ru/woesss/j2me/installer/FolderInstallerTest.java).
- The local `Probe` passed all 106 assertions again with 12 simulated conversions and
  49 content reads. It covered paired and loose imports, mismatches,
  a missing JAD or class, invalid or absent artwork, one or multiple archive games, MPN
  deferral, alias decisions, repeated imports and changed metadata. It also checked a
  removed or detached card during conversion, a concurrent favorite and title change,
  injected conversion and database failures, preview restoration, cache isolation, cleanup
  and the ordinary local JAD and reinstall-by-ID paths.
- `ConsentProbe` called the four existing methods through `FixtureRunner` and the new
  paired consent test directly. All five passed. They cover missing or repeated consent,
  a wrong ID, a changed or omitted JAD, damage to the installed JAR, a renamed ZIP entry,
  separate saves and settings markers and two approvals in a different order from the scan.
- Another 45 assertions in `ConsentProbe` passed. These include a path change with the
  same ID before and during conversion, loss of the original, detachment, an alias, a
  missing source, both JARs changing together, a concurrent metadata edit and independent
  JAR and 7z approvals. The first run exposed a dependency on the order of the matching
  installations. The fix checks for the original ID and path anywhere in the verified list.

The real descriptor, source identity, fingerprint, artwork selection, AppItem, ZIP and
7z code ran. Android framework and image decoding, Room, Rx, carrier helpers and dx
were substituted. The fake converter writes a marker. No executable DEX was generated.

## Reproduction on this workstation

The ignored `build/continuation-folder-installer` directory holds the local test doubles,
compiled prerequisites and runners. The consent checks use a separate output directory.
From the repository root, use the shared read-only dependencies and run each short
command separately under the thermal guard. It serializes jobs at nice 18 with starts
below 73.5 °C. The local environment uses one JVM processor and a 160 MiB heap limit.

```bash
b=build/continuation-folder-installer
i=app/src/main/java/ru/woesss/j2me/installer
t=app/src/androidTest/java/ru/woesss/j2me/installer
j=build/continuation-moto/jars
out="$b/consent"
cp="$out:$b/classes:build/continuation-1229/folder196/deps/zip4j-2.10.0.jar:$j/commons-compress-1.26.2.jar:$j/xz-1.9.jar:$j/commons-io-2.16.1.jar:$j/commons-lang3-3.14.0.jar:$j/commons-codec-1.17.0.jar"
d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" sha256sum test-games/sudoku-j2me/{LICENSE,SudokuJ2ME-0.1.ja{d,r}}
d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -J-Djava.io.tmpdir="$PWD/$b/tmp" -proc:none -implicit:none -d "$out" -cp "$cp" "$i"/{AppInstaller,FolderInstaller}.java
d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -J-Djava.io.tmpdir="$PWD/$b/tmp" -proc:none -implicit:none -d "$out" -cp "$cp" "$t"/FolderInstallerTest.java "$out"/ConsentProbe.java
d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.io.tmpdir="$PWD/$b/tmp" -cp "$cp" ru.woesss.j2me.installer.Probe
d=build/continuation-1229;source "$d/environment"; python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.io.tmpdir="$PWD/$b/tmp" -cp "$cp" ru.woesss.j2me.installer.ConsentProbe
```

## Android follow-up

All five [FolderInstallerTest](../../app/src/androidTest/java/ru/woesss/j2me/installer/FolderInstallerTest.java)
cases passed on Waydroid Android 13 x86_64. The private test APK used an
isolated document provider, Room and the Java converter. The local log is
`build/test-runs/20261230-092333-c9_e5rxr/evidence/junit.log`. Both installer
sources and the test still matched those input hashes for the second APK.
This covers promotion with user artwork, bad and nonlocal descriptors, a
deliberate rename, separate-copy consent and ZIP entry selection. The
manager run then installed Sudoku J2ME from a paired JAD and JAR and a
generated single-entry ZIP in two separate UI selections. No game activity
or history entry was requested. This work leaves real picker permissions,
carrier variants, hardware input, gameplay and loading an existing save open.
