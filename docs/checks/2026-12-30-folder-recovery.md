# Restore access to the same folder, 30 December 2026

Local #196 follow-up to the [folder manager](2026-12-30-folder-manager.md)
on Android 13 x86-64 Waydroid. The previous check actually released a grant.
Here the initial state was a remembered legacy folder with **no** persisted
grant and an empty test library. This run also released a fresh grant and
added the same source back. The nested-folder scenario was left untouched.

## Change

[FolderScanDialog](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderScanDialog.java)
offers **Restore access** for an unavailable source. A different tree gets a
hint on the existing page in all eight UI locales. Only **Add folder** can
add an unrelated source. The pending operation and original URI survive
activity and process recreation. [FolderJob](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderJob.java)
waits for the Android picker result before starting work, then reopens the
original entry on cancellation or mismatch, looking it up again if needed.
No layout panel, database migration or new confirmation was introduced.

## Test scope and inputs

- Private instrumentation APK built with `test-build.py` on top of `9bf60de2`
  with the working changes to the folder manager and [portable GP32](2026-12-30-folder-gp32.md).
  APK SHA-256 `91528cb8fbe6f80f34781a023f912a0fa06abb222002e2ea12a369108670d7f2`.
  The package used app settings, folder UI, Room, installer, GP32 Java
  provider, AppClassLoader and RMS with reused classes and selected resources.
  Test scaffolding included the application, ContextHolder subset, option
  flags, activity alias and instrumentation driver. No full native build.
- The real system DocumentsUI picker and external storage provider used
  two temporary siblings in Download. One was empty. The other held the
  [MIT Sudoku J2ME 0.1 JAR](../../test-games/sudoku-j2me/README.md),
  SHA-256 `642458b610215810cbf30df5403364129f456ea8074c9cd9128b811bacc0337e`,
  and a generated `Vector.GxB`. Neither was a user library file.
- On each of three picker boundaries the test recorded DocumentsUI in
  front, killed only the background test app via `am kill`, confirmed
  its process was absent, completed the picker and recorded a new PID.

## Results

1. On Modern AMOLED at 540 × 960, Back from the picker returned to the
   unavailable source. Choosing the empty sibling across process loss
   (1701 → 2361) kept the original path and showed the inline correction.
   The next process found one remembered source, zero links, zero games
   and no persisted grant. Reviewed the same text at 960 × 540, including
   D-pad scrolling to the fully visible removal action.
2. In Classic at 640 × 640, selecting the original path across process
   loss (2699 → 3128) yielded two new items. Controller A installed both,
   with no skips or failures. The next process found two source links and
   only the requested persistent read grant. Both play counts were zero.
3. After installation the driver loaded `Puzzle` from Sudoku's converted
   DEX in the app class loader, verified ownership and constructed
   `Puzzle(2, 7)`. All 81 cells matched the original intermediate puzzle.
   The game's own save path created RecordStore `Moves`. Opening it with
   creation disabled returned record 1, bytes `[7, 2, 0, 0]`. No saved
   bytes were supplied by the driver.
4. A new process reopened the record, confirmed zero installed games
   counted as losses, removed the only source via the catalog and released
   that exact grant programmatically. A further process found no folders,
   links or grant. Sudoku remained ready at the same ID. GP32's index
   placeholder detached while its provider retained the installed package.
5. **Add folder** selected the same path again after another process loss
   (3577 → 3834). The screen showed zero new items, two installed, zero
   requiring review. A fresh process verified the read grant, both links,
   both packages, zero plays and the same record, then detached the test source.
   Across all four storage observations the five SHA-256 values below matched.
   All six instrumentation phases finished successfully.

| Object | SHA-256 |
| --- | --- |
| Sudoku installed DEX | `026e169cde86e6629bab517a84352c2a3d2b8bf37614b16b01859ca9e7656bb8` |
| Sudoku artwork | `cf142c0599491e1c611698fec3b18b8b1bbec567e68344a28b1fca3e1654614a` |
| Moves.rsh | `7d04c5ca0bdf22ab5d8c3e5777bdc3ee46a214c52fc33c5ad8418a4838eb0f40` |
| Moves.1.rsr | `24a0945d57535da6738acd88fe742de6fc5c108d785c6f9f09ad2a2a4debe49e` |
| GP32 package metadata | `e95b82c94ff78cb04812bf3277247ac846985f238989d9d38abcdf792e6989e7` |

Private evidence is in `build/test-runs/20261230-142950-kmh4tox7/evidence`,
including `ui/index.html` with eight inspected screenshots, the UI trees,
picker process logs, checksums and storage phases. Both source hashes matched
before cleanup. Removed only the test documents, temporary folders and test
package. The isolated Android package list matched its starting state.

Injected touch and controller input, emulated storage, game-created initial
puzzle record. Physical media removal, Retroid, ARM64 and a complete APK remain separate checks.
No distribution or issue closure.

## One move in a separate MIDlet

Sudoku 0.1 saves the initial puzzle but cannot serve as the move-resume
fixture. In the [MIT release](../../test-games/sudoku-j2me/README.md),
`Puzzle.java` lines 138–152 and the shipped `saveMove` bytecode at offsets
17–37 request a four-byte record in a one-byte array at destination
offset two. The game catches the exception before it can append the move.
The upstream game and the app's RMS semantics remain unchanged.

One separate Linux JVM check used an original, headless `LastMove`
MIDlet, the app's MIDlet base and the same compiled RMS implementation
as the Android check. Only the Android display, activity, unrelated
services, logging and host file access were substituted. With an empty
directory, PID 54037 started an empty nine-cell board, played X in
zero-based cell 6, wrote the two-byte move to `Grid` and closed it.
PID 54234 started a fresh instance, read record 1 into a correctly
sized buffer and restored X at 6 with eight other cells empty.
`Grid.rsh` and `Grid.1.rsr` were byte-identical across the two processes.
The local source, driver, hashes and logs are in
`build/continuation-1229/move-rms/` under `check-bvddly` and its parent.
This exercised durable move storage once. It did not launch a MIDlet
activity on a device or repeat any folder check.
