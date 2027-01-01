# Keeping unfinished folder installs after an individual retry

1 January 2027 · [Issue #196](https://github.com/EriArk/JavaEmulator/issues/196) · Local source on `main` at `897c9de020a9` plus this change.

## Reproduction

The [earlier Android check](2026-12-30-folder-manager.md#test-scope)
retried the only unfinished game. With several outstanding games, the
[Review action](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderScanDialog.java)
passes just one game to the same worker that handles the full selection.
The worker cleared the entire retry list at the start of each attempt.
The other cards remained in the library, but **Retry remaining files**
could disappear or offer too few games.

The local probe called the original `FolderBatch.scan` and `install`
methods with synthetic cards and controlled results. All three assertions
about the remaining queue failed on the unchanged source.

| Actions in one folder session | Retry list before fix | Retry list after fix |
| --- | --- | --- |
| A and C fail, B succeeds, stop before D. Retry A successfully from Review. | Empty | C, D |
| Select D, B and C. Stop after D, then select only E and finish it. | Empty | B, C |
| C and A fail, B succeeds. Retry only A and fail again. | A | C, A |

## Change and checks

[FolderBatch](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderBatch.java)
runs only the current selection. It retains earlier unfinished items in
their original order, adds newly selected items once and keeps only
failed or unstarted games for retry. Each progress total covers the
current attempt. In the first case the final retry visited C and D in
that order. B ran once and the unselected E never ran.

- All three before/after probes passed after the fix.
- All three [JVM regression tests](../../app/src/test/java/ru/playsoftware/j2meloader/applist/FolderBatchRetryTest.java)
  passed. They also cover two games with the same title, stopping during
  a retry and removing already present or review-only items from the queue.
- A separate local loop passed 212 combinations of stop position, initial
  failures and a subsequent single choice that succeeded or failed.
  It checked the queue, attempt order, progress and final states.

The local JDK 17 checks used `javac --release 11 -proc:none -implicit:none`,
JUnit 4.13.2, nice 19, one JVM at a time, `-XX:ActiveProcessorCount=1`,
Serial GC and a 128 MiB heap cap. The host compiled the actual
`FolderBatch`, `AppItem` and `FolderPreview` sources. Android, the scanner,
repository, platform providers and installer were test doubles. The
installer double returned success or threw `FileNotFoundException`.
No game files or user data were used. Local harness sources and logs are
under `build/continue-0101/folder-retry/` in `src/`, `baseline-probe.log`,
`after-probe.log`, `after-junit.log` and `after-matrix.log`.

## Remaining verification

The queue lives in the current dialog. Process recreation still requires
a fresh scan. No Gradle, APK, Android UI, real conversion, Room or device
check ran here. No distribution change.

On Retroid, use a disposable batch with two recoverable failures and one
unstarted selection. Recover just the first failure via **Review → Retry**.
Check that **Retry remaining files (2)** offers the other two, that the
finished game stays installed once and that an unselected game stays
untouched. Confirm that no game launches or gains a play.
