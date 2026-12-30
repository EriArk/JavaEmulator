# Library, remembered folders and installation on Android

30 December 2026. Local changes for [#196](https://github.com/EriArk/JavaEmulator/issues/196).
These APKs were private workflow probes on Waydroid x86_64, Android 13
(API 33). No release, remote build, production APK or user library was involved.

## What changed

- Library menu → Add folder starts the document picker on the first use.
  With remembered sources the same row becomes Game folders. The settings
  preference opens that list even when empty. The plus button still opens
  a single game. Both folder entry points use [FolderScanDialog](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderScanDialog.java)
  and the existing GameMenuDialog, palette, action icons and focus treatment.
- The list shows the source label, readable location and availability.
  Install games refreshes a remembered tree and offers the same choices as
  a scan. Rescan refreshes previews. Keep in library only needs no second
  confirmation. One removal confirmation shows how many uninstalled games
  will disappear, with Cancel initially focused. Loss of access does not
  block removal. See [membership and migration](2026-12-30-folder-catalog.md).
- [The queue](../../app/src/main/java/ru/playsoftware/j2meloader/applist/FolderBatch.java)
  classifies scan results. The user can install all compatible games,
  select individual titles or review reasons. Stop completes the current
  item. Retry starts with failed and unfinished items. Selected titles
  persist across pages of 24 in the same job. Results focus Done after
  success. A new process asks for a fresh scan after interrupted work.
- [Java](2026-12-30-folder-install.md), [optional Mophun](2026-12-30-folder-mophun.md)
  and [managed game providers](2026-12-30-folder-platforms.md) retain their
  own package validation. Cases needing user input stay in review.
  The reviewed native routes all need installation. The queue does not
  assign a directly playable status to an unverified package type.

## Test scope

The isolated test host used the app's MainActivity library, AppsListFragment,
adapter, appearance and menu code, actual indexer, Room 2.5.2, AppInstaller
and dx. A test provider returned Android document URIs. The host supplied
the picker result and test data. Bindings and unrelated destinations, the
interactive installer dialog, import recovery, storage guard, game engines
and settings activity were substituted in this run. The test host did not
compose its own library or menu. Full-screen MenuLayout was applied in the
second APK as in the application.

All paths below are private directories under `build/test-runs` on the
workstation. Each run retains evidence and input hashes. The package used
an isolated test ID and was removed after testing.

| Run | Result |
| --- | --- |
| `20261230-084906-16qdrkib` | [Original indexer](2026-12-30-folder-preview.md) reproduced six missing icons without opening a file and two identities for shared documents. |
| `20261230-092333-c9_e5rxr` | 36 passed, 0 failed. Five migrations, two catalog tests, ten preview tests, fourteen indexer tests and five Java installer tests. Initial UI removal and simulated offline tests are described in the catalog record. |
| `20261230-093554-lr2cm7yi` | Two catalog tests rechecked after title handling changes. One new queue test passed. Five UI sessions finished with the nine original documents unchanged and zero plays. |
| `20261230-095505-zsd9zm5x` | One additional scenario ran across a real Android process boundary. The parent stayed unavailable throughout the second phase. See below. |

[FolderBatchTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/applist/FolderBatchTest.java)
uses the existing [MIT Sudoku sample](../../test-games/sudoku-j2me/README.md)
with separate test names. The first case stops a two-game batch after one
conversion. The second file becomes unreadable and its retry fails. Restoring
access completes only the unfinished game. The first game's artwork survives.
A corrupt JAR and a multi-game ZIP remain in review.

### Surviving grant after restart

The second case is `installViaRemainingTreeAfterRestartWithoutRescanning`.
Its ordinary test path closes and reopens the library. For the local
two-process run the test host invoked its preparation and verification
methods separately. It saved only the private directory name, prior process
ID, card IDs, expected installation path and DEX digest. It did not pass a
document URI to the next process.

1. `evidence/overlap-start.log`, PID 19855. Scan B, then A, so that the
   last scan actually selects A. Install one game, write the user icon and
   save markers and assert the other card uses A. Forget A and close Room.
2. `evidence/overlap-finish.log`, PID 19904. Reopen with a provider that
   rejects lookups and reads via A. Only B is remembered. Read the same
   uninstalled card by ID. Pass its saved URI directly to FolderInstaller
   without a scan or re-adding A. The recorded open was
   `content://fixture.batch/tree/pack/document/34`.
3. The second card became ready in its own directory with a nonempty DEX.
   Exactly two rows remained. The first game's ID, path, DEX hash, custom
   icon path and bytes, and test save bytes matched. Both play counts and
   timestamps stayed zero. The test fails on any activity launch.

APK SHA-256 for this case was
`711adb37b592ac335873cbafd7caf3db6c90b7300ac01422b36be315499ff1dc`.
The save is a byte marker. No running game loaded an RMS database.

## Screens and input

`20261230-093554-lr2cm7yi/evidence/ui/index.html` groups 20 original
captures with hashes and links to session logs. The APK hash was
`dbac0c093dc24322e7e271cc30663d447e78608d049ad759b23b2f627a9239d9`.
The test data contained a JAD and JAR pair with MIDlet-Icon, a jar with
MIDlet-1 artwork, one without an icon, corrupt input, two archives and the
original Sudoku J2ME pair. This gave seven candidates.

| Shape | Captures and observations |
| --- | --- |
| 540 × 960, 240 dpi, Modern AMOLED | `phone-list-before` and `phone-after` show the empty library and the reopened index before conversion. `phone-sources`, `phone-A`, `phone-scan`, `phone-choice` and `phone-result` show the overlapping trees, actions and D-pad selection of Cedar Spring and Sudoku J2ME. Both installed. Focus returned to Done. |
| 640 × 640, 200 dpi, Classic | `square-before`, `square-scan`, `square-after` and `square-scan-icons` show the first scan and cached icons before installing. On return `square-sources`, `square-install`, `square-result` and `square-review` show two sources, three installed, two skipped and two decisions left to the user. |
| 960 × 540, 240 dpi, Modern AMOLED | `landscape-ready`, `landscape-sources`, `landscape-A` and `landscape-install` show the right-hand menu. D-pad scrolling reached Game folders. The scan found five installed games and two review items. |

Inspected the list against the [reference list](../../screenshots/releases/v0.7.0-beta.1-r1/list.png),
[earlier menu](../../screenshots/releases/v0.6.0-beta.1/03-library-menu.png)
and the owner-reviewed `square-first-count.png` in the initial run.
The square menu retained Classic separators, amber focus and the existing
confirmation style. Portrait used a bottom panel, landscape the side panel.
Touch, injected D-pad, A, B and Back navigated the menus. All eight resource
sets contain the same 37 names, types and format placeholders with nonempty
plural forms. Screens were inspected in English.

## Entering from Settings and reopening a source

Waydroid, same private app and simulated picker. The test screen hosts
the app's Settings activity and folder manager with test dependencies.
The first harness matched the launcher as well as the picker. Its UI
attempt was discarded. Limiting the monitor to the document tree action
and starting Settings explicitly fixed the harness. The corrected runner
used the existing app classes in `20261230-104605-_o0_1y6q`.

Run `20261230-105011-bn9ik2or` saved 14 screens in `evidence/ui/index.html`,
the original PNGs and view trees, action log, session logs and hashes.

* On the phone (540 × 960, 240 dpi), touch opened Settings → Library →
  Game folders. A opened Add folder. After one picker selection the app
  offered five new games and two for review. D-pad and A chose Keep in
  library only. The summary changed to one folder. Seven links, zero plays.
* After leaving and restarting in Classic (640 × 640, 200 dpi), the
  summary still showed one folder. Opening its actions with D-pad and A
  showed the same installation counts without invoking the picker.
  B returned to the folder list. Remove from library described the seven
  affected entries with Cancel focused. After confirmation both screens
  showed no selected folder. All seven rows were detached, without a
  single play. Both runs compared all nine original files byte for byte.
* The temporary package was removed. The separate A/B test above was
  not repeated.

## Optional Mophun installer

In `20261230-104257-8q2cdl7v/evidence/junit.log`, all 10 cases of
[MophunFolderInstallTest](../../engines/mophun/tests/ru/playsoftware/j2meloader/mophun/MophunFolderInstallTest.java)
passed on Android with no ignored tests. These used Room, test content
URIs for eligible documents and small generated MPN, ZIP and 7z examples.
Cases include retries, changes to source bytes and selection, existing
card identity and preservation of installed files. The harness used the
store, executable validation methods and a stub importer lock. It did
not start the engine or exercise provider registration in a combined APK.

## System picker, read access and an offline source

The private Android 13 x86-64 test package in
`build/test-runs/20261230-113135-v0p9os3l` reused the compiled settings
and library subset of `20261230-103313-z_otqg8i`. A new instrumentation
entry point used the system DocumentsUI picker and Android external storage
provider. The original synthetic picker was disabled and the runner checked
for zero intercepted picks. App storage and three source documents in a
unique Download subdirectory belonged to this test. The runner released
only its own read grant for that exact tree. It did not simulate ejecting
a physical SD card.

`20261230-113849-by1trmdb/evidence` records six processes.
The ten-screen local gallery is `ui/index.html`.

1. `modern-pick.log` on 540 × 960 at 240 dpi began with no persisted
   grant. In Settings → Library → Game folders, Add folder opened Android's
   picker. The original [MIT Sudoku pair](../../test-games/sudoku-j2me/README.md)
   and a generated Park Walk JAR gave two new games. Keep in library only
   left two source links, no installed DEX and one persisted read-only grant.
2. `indexed.log` verified the same grant. The gallery displayed the Sudoku
   icon and Park Walk initials before installation.
3. `classic-pick.log` on 640 × 640 at 200 dpi reopened the remembered
   folder without a picker. D-pad and A selected only Sudoku. Results
   showed one installation, zero skips, zero failures and one remaining
   game. Done had focus. No plays were recorded.
4. `released.log` checked the installed card, released the tree permission
   through ContentResolver and verified that no persisted grants remained.
5. `unavailable.log` reopened Settings on the phone. The source retained
   its name and path. Remove from library counted one uninstalled entry.
   Cancel had initial focus. Confirming removal left no source or links.
6. `post-loss.log` reopened the Classic gallery with only Sudoku visible.
   Card 1 was detached. Card 2 stayed ready with its icon, zero plays and
   unchanged DEX SHA-256
   `026e169cde86e6629bab517a84352c2a3d2b8bf37614b16b01859ca9e7656bb8`.
   All three source file hashes matched before the test files, their
   empty directory and the temporary package were removed.

Input included touch and injected controller keys. The source was a
single folder on emulated internal storage. This did not repeat the
overlap check or start Sudoku. The selected package predates the separate
GP32 work.

## Open checks

The [same-folder follow-up](2026-12-30-folder-recovery.md) covers lost
access, picker process recreation, GP32 and a save created by Sudoku itself.
Check removable media, larger collections, the remaining engine providers,
an interactive MIDlet move and resume, the ARM64 app, an in-place Retroid
upgrade and physical controls. No issue was closed or build distributed.
