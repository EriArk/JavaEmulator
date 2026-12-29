# Local library backups for Psion, Newton and Zodiac, 30 December 2026

Linux host work on the shared main checkout for [#185](https://github.com/EriArk/JavaEmulator/issues/185).
The [resource audit](2026-12-30-resource-audit.md) found three installers
outside the shared system directory. The inspected backup sources started
at main revision `6a0459b0` and include the [phone save work](2026-12-30-phone-saves.md)
from `b13c4065`. The changes here are local and unreleased.

## Installed files and choices

| Shelf | Accepted file below the active library | Choice and saved data |
| --- | --- | --- |
| [Psion 47](../../engines/psion/host/io/github/eriark/abyssme/psion/EpocActivity.java) | `psion/firmware/<sha256>.rom`, exactly 16 MiB, byte 3 is `EA` | Only [EPOC32](../../engines/psion/host/io/github/eriark/abyssme/psion/PsionLibrary.java) uses firmware. The `psion-epoc` preferences store `rom-7`, `rom-5mx` and `game-<id>`. Models `5mx` and `5mx-gray16` share the same image. Each model keeps its own `session-v1` under `psion/data/<id>/<model>-<sha256>.rom/`. |
| [Newton 48](../../engines/newton/host/io/github/eriark/abyssme/newton/NewtonLibrary.java) | `newton/firmware/<sha256>.rom`, exactly 8 MiB, byte 0 is `EA` | The `newton` preference `rom` selects the image. With no usable preference the player accepts a single installed image. [Flash and session](../../engines/newton/native/guest.cpp) stay in `newton/data/<id>/<sha256>.rom/`. |
| [Legacy Zodiac 49](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacLibrary.java) | `zodiac/firmware/zodiac.rom`, 65,536 to 8,384,512 bytes inclusive | [Raw PalmCard](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ZodiacMedia.java) signature `EF BE ED FE` at offset 8 and `PalmCard` at offset 16. No updater, picker choice or skip flag. [Legacy and portable data](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacLaunch.java) remain separate. The portable player does not need the image. |

The hashes in filenames are 64 lowercase hexadecimal SHA-256 digits.
There is no additional firmware sidecar file. The ordinary data backup
already carries the model-specific journals, flash, RAM and card files.

## Transfer rules

- [LibraryArchive](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryArchive.java)
  writes version 3 only when at least one installed firmware set accompanies
  a matching card. Earlier readers cannot open that ZIP. Versions 1 and 2
  remain usable without firmware. Older system entries keep their original
  paths. New exports skip the unused system directories of these three
  engines. J2ME Loader imports cannot install these images.
- Only use a private destination and an authorized backup. ZIPs are
  unencrypted. The file map covers each image once. The card ID must
  match the SHA-256 of `source`, `game.pkg`, `game.prc` or `game.zip` as appropriate.
  Card metadata on these three shelves is limited to 1 MiB. The archive
  limits remain 2 GiB expanded, 50,000 entries and a 16 MiB manifest.
  Header and hash checks establish shape and consistency. They cannot
  authenticate a sender, establish rights or identify a Psion model.
- Only supported model and ROM keys referencing included files travel
  in the manifest. The active library supplies preferences. Preview does
  not change them. [The importer](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImporter.java)
  passes the same unpacked directory to the selected cards. Keep that
  object through preview and retry so verified hashes and choices stay
  attached. Plain directory copies have no preference transfer.
- [HandheldBackup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
  checks the selected package and images again. It accepts an identical
  local set or publishes a complete directory into absent or empty storage
  by atomic rename. A different or partial set stops that card before
  its saves and package are copied. Existing choices win. A missing image
  in an older backup leaves local firmware intact. Without a usable
  binding, select the original ROM again in the player.
- This operation assumes closed players and serialized storage changes.
  Keep the original library until recovery has been checked. The firmware
  directory, preferences, game and saves are separate writes. The importer
  can copy profiles and configuration before checking firmware. A later
  failure can leave completed dependencies in place. Concurrent directory
  swaps, power loss and provider write failure were outside the check.

## Reproduction

From the checkout root on the maintainer workstation run

~~~bash
bash tools/firmware-backup-probe/check.sh
~~~

The [driver](../../tools/firmware-backup-probe/check.sh) sources the local
`build/continuation-1229/environment`. Each CPU command uses the `job` wrapper,
shared `cpu.lock`, nice 18, a start threshold below 68,000 millidegrees
and pauses at 77,000. Ubuntu OpenJDK 17.0.21.1 ran with one CPU and
160 MiB maximum heap. Compilation used `--release 11` and warnings as errors
with serial warnings disabled. The script checks the local Android stub
jar, Gson 2.9.0, JUnit 4.13.2 and Hamcrest Core 1.3 against the recorded
SHA-256 values. It writes only to a new ignored `build/firmware-backup-185`
run directory apart from the shared wrapper's lock and heat log.

All 24 cases passed in `build/firmware-backup-185/run-iQpzGw76/results`.
The 13 firmware cases cover selective restore, re-export, existing choices
and saves, missing images, partial and different sets, installer signatures,
links, forged paths and selectors, recalculated hashes, preview changes,
cancellation, provider protection and older formats. All 11
[GamePark and phone cases](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/GameParkBackupTest.java)
passed with the production archive class. The same 11 also passed alone
in `build/firmware-backup-185/regression-GfjXyIg4/results`. For that check,
use the cleanup stub from `build/continuation-1229/phone-backup.sh` in a
fresh output directory, compile only that stub, `SourceIdentity`,
`HandheldBackup` and `GameParkBackupTest` with the same wrapper, JDK,
Android, JUnit and Hamcrest jars, then run that single JUnit class.

The [fixtures](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/FirmwareBackupTest.java)
use generated marker bytes, zero-filled files with installer signatures
and synthetic preferences. No real firmware, game or private backup was
read or downloaded. The archive writer, reader, extracted-card restore,
checksums and Zodiac raw parser are production code. Android preferences,
application context, unrelated catalogue and shared-profile services have
stand-ins. No Android build, UI, live provider, device, game launch,
physical controls, FPS, upgrade or release state was checked. Verify
Android link counts, directory rename, actual preference persistence
and a cold launch with the owner's files separately.

### Integration review

[Library transfer](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImportActivity.java)
displays an unencrypted ZIP warning below the backup button in the scrollable
list. The hint uses an ordinary non-interactive TextView. The backup and
restore actions and their order are unchanged. The local
`build/continuation-1229/render-note.py` read all eight transfer resources,
checked wrapping in 320, 460 and 740 dp wide approximations with Roboto and
Noto Sans CJK at 1.0, 1.3 and 1.15 font scale and rendered the affected rows.
Nominal secondary text to background ratios were 6.49 and 10.29.
The host previews use placeholder icons. No Android rendering, actual
controller focus, touch, provider or hardware confirmation is implied.
