# Library transfer

Available from **Settings > Library > Library transfer**, including the 0.3
beta releases. Keep the original installation and a
backup until you have checked your games and saves in the destination app.

## Moving from RC 11 to RC 12

**Keep RC 11 installed and do not clear its storage.** The original signing
key is unavailable. RC 12 installs alongside RC 11 under a new Android
package ID. The new library starts empty. Nothing moves automatically.

1. In **AbyssME** (RC 11), finish saving and exit all games. Prepare any
   folder-only entries you want to transfer. Open **Settings > Library >
   Library transfer > Back up library**. Save the ZIP outside either app's
   storage in a private location. The ZIP is unencrypted.
2. Back up each Symbian / N-Gage virtual phone separately through **Phone
   backups**. Keep your own firmware, original game files and any separate
   layout exports. Only data included by the source app can be restored.
3. In **AbyssME RC12**, open **Settings > Library > Library transfer >
   Restore backup**. Review and restore the ZIP before installing duplicates.
   Restore each phone through **Phone backups**. An existing game's saves
   take priority over a backup.
4. Check your games, open a saved position, and check per-game settings and
   [shared profiles](SHARED_PROFILES.md#backups-and-storage). Choose the
   desired default again if it arrived as a named profile. Grant folder
   access in the new app, review global preferences and recreate shortcuts.
   Keep the original app and backups until you have checked your own data.

See [backup limits](#between-abyssme-installations) before moving a large
library. RC 11 cannot export features introduced in later backup formats.

## Sharp Zaurus in local development builds

Close the player before backup or restore. Keep the ZIP private. It can
contain personal data and system files. Restore keeps an existing local
machine intact, even when only part of it is present. A fresh machine
gets its disk, writable NAND and checkpoint together. The compact disk
can be backed up again before Play. Opening it needs a compatible NAND
image. The original HDD1 seed is only needed to create a new disk.

See the [transfer checks and limits](checks/2026-12-30-zaurus-backup.md).

## From J2ME Loader

In J2ME Loader 1.9.1, export a ZIP from **Settings > Backup**. In AbyssME select **Import from J2ME Loader > Backup ZIP**, choose that file and review the games and saves before importing. **Restore backup** also recognizes this format.

For a folder, choose **Import from J2ME Loader > Whole library** and select an accessible library folder in Android's file
picker. Review the detected games, select the ones to copy, then import.

Some J2ME Loader document providers reject nested folders under a library-wide
permission. If prompted, choose **Allow folder access**, confirm the requested
folder in Android's picker, and the library scan resumes. The selected library
and earlier grants survive screen recreation and picker cancellation. Selecting
a different folder does not replace the source. A restrictive provider may need
several confirmations, including separate folders for saves and settings.
No Android storage restrictions are bypassed.

Alternatively, choose **Single game** and the game under `converted`, then open
**Transfer options > Add saves** for its matching folder under `data` and
**Add settings** for the matching folder under `configs`.
All selection happens in the app and Android file picker; root and manual copying
into AbyssME's private folders are not required. Import without saves requires
confirmation. Arbitrary private app storage is not accessible.

The source is read-only. Java resources are converted again; foreign compiled
code and the old catalog database are not copied. Compatible settings and RMS
saves are retained. Duplicate imports are skipped, and same-title variants are
not silently substituted. Optional shared filesystem import copies missing
files only and reports conflicts without replacing existing files.

A partially completed or canceled import retains its
remaining selection. **Retry** opens that selection for review; **Import** or
**Restore** starts the next attempt. Successfully transferred games are excluded,
including their newer destination saves. A failed shared-files step can be retried
on its own. This review survives Activity recreation; after process death the
source is rescanned, not imported automatically. Closing the transfer screen or
choosing a new source may require selecting the source again.

## From EKA2L1

Choose **Import from EKA2L1** in Library transfer, or in **Phone backups**.
Close EKA2L1 first and select its complete accessible folder or a ZIP snapshot.
The importer finds `devices.yml`, its sibling `roms/` and `drives/` folders,
including a `data/` folder inside an outer export directory. In Beta 3, select
one or more registered virtual phones, review the selection and confirm copying.

This copies a coherent phone instead of reinstalling each SIS or scanning only
`.app` files. It retains installed components, C/E drive files, saves, guest
Java data and the selected ROM/Z drive. Old shared C/E drives become isolated
drives for the selected phone. If several phones share those drives, their shared
contents travel together; this is not a game-by-game filter. Multiple selected
phones are processed through a retained queue. Standalone E-drive folders are not
enough for a complete migration.

Source files are read-only. A private staging copy is validated before atomic
addition to the system catalog. Existing phones are never merged or overwritten;
repeating the same snapshot reuses the previously imported phone without replacing
newer saves. A changed snapshot is a separate phone, not an update or merge.
Cancellation/failure before commit removes the pending copy. The retained
snapshot and queue let you review and retry unfinished copying or indexing after
interruption. Completed copies retain newer saves; no import starts silently.
See [queue verification and limits](checks/2026-11-10-phone-transfer-queue.md).

When the enclosing `config.yml` is available, portable identity/settings such
as IMEI and memory-card identity are retained. Host paths, networking and scripts
are not imported. Data-only exports use defaults for missing settings. External
memory-card mounts are not followed: include their data in the selected `drives`
tree before import. Android private-storage restrictions are not bypassed; an
exported folder/ZIP is required when the provider cannot expose the full tree.

Mophun loaders installed *inside* the Symbian phone remain guest applications;
this does not convert their games into native Mophun library entries. The transfer
does not promise compatibility for every game, nor provision missing firmware.
Limits: 4 GiB ZIP input, 8 GiB expanded data, 100,000 entries, 64-level depth.
Temporary free space is needed for the snapshot and the new phone together.

## Between AbyssME installations

1. Exit the running game, then choose **Back up library** in Library transfer.
2. Save the ZIP in a private location using the Android file picker. Transfer it
   only to another authorized device. The ZIP is unencrypted and can contain
   games, personal data, system files and firmware. Never publish it.
3. In the destination app choose **Restore backup**, select the ZIP, review and restore.

Backups contain installed resources, saves, compatible per-game settings,
library metadata and shared game files. Unprepared folder links must be launched
first; they cause an explicit backup error rather than being silently omitted.
Restoring does not overwrite an existing game's saves. Own-backup metadata such
as favorites is retained; global storage paths and external shader references
are not imported. An optional engine must be present to restore its games.

On unreleased main, a library with a matching Psion EPOC32, Newton or legacy
Zodiac game and installed firmware uses backup version 3. Older readers
cannot open this version. Without these images the previous versions 1 and 2
remain in use. Restore the matching game to recover its firmware. Existing
choices win. An incompatible local set stops the affected card before copying
its saves. Keep the original library and see the [transfer rules and tested
limits](checks/2026-12-30-firmware-backup.md) before moving a mixed collection.

Archive paths, declared sizes and SHA-256 hashes are checked before preview.
Malformed archives fail without installation. Limits: 2 GiB uncompressed,
50,000 files, 16 MiB metadata. Export is blocked while this installation has an
active Java game process. Third-party games should also be closed before import.

On unreleased `main`, export first builds a complete ZIP in local cache, then
opens the chosen document for writing. Source errors and cancellation during
preparation cannot truncate or delete that document. Temporary free space for
the ZIP is required. The app no longer deletes the chosen document on failure.
Android document providers do not offer a universal atomic replacement: a write,
close or cancellation failure during the final copy can still leave an incomplete
output. Use a new filename and retain an earlier backup until the new ZIP opens
successfully for restore preview.

## Verification and limits

On 2026-10-11, whole-library import was reproduced with genuine J2ME Loader
1.8.2-open on the Android emulator. The old nested-folder error was replaced by
seven explicit folder confirmations for this fixture, followed by a successful
Sudoku import with saves and settings. Both RMS files matched the originals by
SHA-256, and the source files were unchanged. The count of confirmations depends
on the source library and provider; Android may open its picker at the root,
in which case select the path shown in the access message.

Regression checks cover a direct-child-only provider with two games, stable
source identity across extra grants, nested saves, wrong-folder/authority
rejection, unrelated provider failures, and recovery UI recreation. These are
emulator and fixture checks, not acceptance on the reporter's Samsung phones.

The compact transfer screen separates the operation chooser, preview and result.
Preview keeps the game list central and Select all / Import at the bottom.
Shared-file options and single-game save/settings pickers live under the header's
Transfer options button. Back during a running operation requests safe cancellation;
Back from a preview returns to the chooser. Original-source and missing-save
warnings remain. Archive/import rules are unchanged.

Access-recovery and error messages wrap inside the scrollable operation chooser;
they are not truncated to two lines. Save subfolders are checked before preview,
so a nested-folder permission error does not silently omit that game's saves.

The 2026-10-09 UI checks use synthetic preview/result states for selection,
recreation, cancellation and retry, alongside the existing archive/import tests.
A real Phone menu backup of 11 games was saved through Android DocumentsUI and
reopened for preview without importing duplicates into the source installation.
These are emulator checks, not physical-device acceptance.

On 2026-10-08, an Android emulator running genuine J2ME Loader 1.8.2 was used to
import Sudoku through the single-folder UI, including separate save and settings
grants. Source and imported RMS file hashes matched, and the imported game opened
the saved board. A Phone backup was restored through the menu into Handheld;
existing installed entries were retained. Local tests cover rollback, duplicates,
malformed input, archive tampering and copy-only behavior.

This is not proof for every J2ME Loader version/document provider or physical
device. Shared-file conflicts are not automatically merged. Backups are not
encrypted and can contain personal game data; share them deliberately.

## Moving from AbyssME Phone

The unified 0.4 APK keeps the former Handheld package ID,
`io.github.eriark.abyssme`. A correctly signed update keeps that installation's
library, settings and saves. It cannot update the separate `.phone` package
in place. The two apps can coexist while transferring data.

1. In the old Phone app, open **Settings > Library > Library transfer** and export
   a Java / Mophun backup ZIP to a folder available in Android's file picker.
2. In the unified app, open **Library transfer > Move from AbyssME Phone** and
   choose **Restore Java / Mophun backup**. Review the games before restoring.
   Existing-game conflicts are not silently overwritten or merged.
3. For Symbian / N-Gage, export and restore each virtual phone through
   **Symbian / N-Gage phone backups**. These separate backups carry the phone,
   its installed games and saves. They are not part of the Java / Mophun ZIP.
4. Check the restored games and saves before uninstalling the old Phone app.

Game settings and mappings travel with supported backups; app-wide preferences
and external launcher shortcuts do not. Recreate old Phone launcher shortcuts
for the unified app. No file copying into Android system folders is needed.

This workflow targets 0.4 and later; the old beta.6 APKs remain separate apps.
