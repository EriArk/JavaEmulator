# Remembered sources and the Android library, 30 December 2026

Local changes for [#196](https://github.com/EriArk/JavaEmulator/issues/196) on `main`.
See also [indexing and previews](2026-12-30-folder-preview.md).

## Storage and access

[Schema v5](../../app/schemas/ru.playsoftware.j2meloader.appsdb.AppDatabase/5.json)
adds a link for each tree and canonical document, the URI usable with that
tree, and the title from the scan. A comparison key cannot open a document.
[FolderCatalog](../../app/src/main/java/ru/playsoftware/j2meloader/appsdb/FolderCatalog.java)
compares the stable identity and writes the surviving grant's URI and key to
a shared card. The query in [AppRepository](../../app/src/main/java/ru/playsoftware/j2meloader/appsdb/AppRepository.java)
omits detached cards. Their metadata, slot and artwork can still be recovered
when a folder returns. The installer's unique key becomes available again.

Removing a source previews the count of unique uninstalled documents and
checks it again in the write transaction. Source-only records become hidden.
The transaction leaves installations, aliases, profiles and files untouched.
Original documents are read-only. The app retains existing Android grants
because older records cannot establish their ownership. Removing a source
is a library action, not system permission management. Unavailable and
partial listings do not automatically purge the index.

The v4 migration leaves existing rows alone. Old scans can hold several
indexed rows for a document. The catalog reconstructs membership from
actual tree URIs, prefers a visible edited or starred row, and retains
the other rows outside the list. A previous provider identity that has
no corresponding URI or link cannot be inferred from a display name.

## Focused checks

- Room 2.5.2 generated the DAO and v5 schema. The machine-generated schema
  matches the checked-in JSON byte for byte. Both v4 tables match. The
  local log is `build/continuation-1229/folder196/room5-ready.log`.
- A private, isolated Android 13 x86_64 Waydroid test APK ran
  [five migration tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/appsdb/DatabaseMigrationTest.java)
  and [two folder catalog tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/appsdb/FolderCatalogTest.java).
  All passed. The first run is in `build/test-runs/20261230-092333-c9_e5rxr/evidence/junit.log`.
  The two catalog tests also passed after the final title handling change
  in `build/test-runs/20261230-093554-lr2cm7yi/evidence/junit.log`.
  Coverage includes upgrades from v1 through v4, failure on an unknown
  version, duplicate v4 previews, edited titles and artwork, aliases,
  favorite and history fields, a stale removal count, reopen and reconnect.
- The first UI run started with six candidates. Two were installed.
  With both parent and child linked, removing the parent reported three
  unique uninstalled games. The three survivors were the two installations
  and one uninstalled shared game. Removing the unavailable child reported
  one. Re-adding the parent recovered six cards, two already installed.
  The four installations at the end had zero plays. This run alone did
  not open the child document after removing the parent.

These checks used a local test provider and private data. See the separate
[manager workflow](2026-12-30-folder-manager.md) for the process restart and actual installation via the
surviving child. That report also covers a single persisted grant and its release in
Waydroid. Removable media and an in-place Retroid upgrade still need
device verification.
