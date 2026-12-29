# Linux phone save transfer, 30 December 2026

Local Java and Linux JNI checks, with generated cards. The two optional
players call the importer before native startup. The earlier
[Nokia](2026-12-29-nokia-linux.md), [Motorola](2026-12-29-moto-portable.md)
and [GamePark](2026-12-30-gamepark-saves.md) results cover separate work.

## What the importer reads

[GuestBoot](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/GuestBoot.java)
supplies the package and launcher. [Gp2xSession](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xSession.java)
creates `sd.qcow2` through `sd.new`. Its temporary `sd` link lives in the
run directory. The importer reads the regular card directly. It does not
follow that link, mount a filesystem, replay a journal, extract guest names
to host paths or convert VM state. A QEMU checkpoint needs the original build.

[The transfer](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPhoneSaves.java)
uses the [GamePark card and ext4 checks](2026-12-30-gamepark-saves.md#what-transfers)
on the active 32 MiB disk. The same restrictions on QCOW2, journal state,
checksums, extents, links, special files, overlay attributes and traversal
apply. The native [GSF1 file format](../../engines/gp2x/portable/storage.cpp)
allows 64 files, 2 MiB each, 8 MiB combined and 1,024 UTF-8 bytes per name.
Empty directories do not become save files. A card without a supported
file stops the transfer.

[Package checks](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPhoneProgram.java)
require the matching `<machine>/packages/<id>` and `<machine>/data/<id>`
layout. The installed `card.properties` must fit in 1 MiB and agree with
the launcher's entry and archive digest. The card contains no game identifier.
Keep the original package,
metadata and card together. Hashes and CRCs cannot establish the provenance
of a misplaced card.

| Shelf | SHA-256 naming the installed directory | GSF1 identity after the model number | Standalone files relative to the data directory |
| --- | --- | --- | --- |
| Maemo 63, MeeGo 64 | `card.pkg` and matching `archiveSha256` if recorded | CRC32 of UTF-8 `entry` with embedded line feeds followed immediately by the complete Debian package | `nokia-arm-v1/gph.files`, `nokia-arm-v1/slot.gphstate` |
| MotoEZX 87 | Normalized `payload.zip` | CRC32 of the first MOT1 member's executable bytes | `moto.files`, `slot.motostate` |
| MotoMAGX 88 | Unwrapped `game.mgx` | CRC32 of the first MOT1 member's executable bytes | `moto.files`, `slot.motostate` |

- The [Nokia guest](../../engines/gp2x/linuxphones/init) binds
  `/save/home` at `/home/user`. The [standalone player](../../engines/gp2x/mobile/package.cpp)
  resolves a relative name against its working directory. Its
  [C](../../engines/gp2x/mobile/runtime.cpp) and
  [C++](../../engines/gp2x/mobile/cpp.cpp) file calls pass normalized keys
  to the shared overlay. Thus `home/.profile/ä.sav` on disk becomes
  `home/user/.profile/ä.sav`. Require the empty `configured` marker from
  package setup. It counts against the reader limit, leaving 63 files.
  Reject the entire card on any regular file outside `home/` except that
  marker, including changes under `upper/`. The importer checks Debian magic,
  package hash and a launcher up to 4,096 UTF-8 bytes with up to 32 arguments
  of 1,024 bytes each. It accepts bare commands and launchers under `/opt/`,
  `/usr/games/` and `/usr/bin/`. The native loader remains responsible for
  package contents, script resolution, executable validity and compatibility.
- [EZX](../../engines/gp2x/motoezx/init) and
  [MAGX](../../engines/gp2x/motomagx/init) use the executable directory
  as HOME. Keep the full name below `upper/`, including the directory.
  EZX can also use `games/data/<executable stem>/` when the companion
  `carddata.zip` is present and the directory exists in the prepared tree.
  [The standalone resolver](../../engines/gp2x/motorola-portable/paths.cpp)
  chooses working and data directories before loading saves. Reject
  changes that would switch these directories. MAGX
  [retries guest reads](../../engines/gp2x/motomagx/card-paths.c)
  with another spelling. The replacement can resolve writes that way too.
  Reject ASCII case collisions, including directories. Reject program
  replacement and file versus directory conflicts. The import directory
  rules are separate from validation of later writes by the standalone player.
- [MotoProgram](../../engines/gp2x/motorola-portable/java/MotoProgram.java)
  supplies the actual MOT1 file. The transfer compares its members with
  the payload and any EZX companion. The MOT1 limits are 2,048 files,
  256 MiB total and 16 MiB for the executable. The collision check allows
  8,192 distinct file and directory names. MAGX additionally requires a
  ZIP or gzip-compressed tar installer with identical regular members.
  The tar path compares expanded bytes while streaming, caps the number
  of visible entries at 8,192 and enforces a 256 MiB regular-file budget.
  RAR and 7z installers remain unsupported here. The Motorola archive hash may
  describe an outer ZIP that installation discards. It cannot be used as
  the normalized payload hash. The [Motorola storage change](../../engines/gp2x/motorola-portable/portable.patch)
  binds manual slots to the whole program tree and file saves to the
  executable. The importer never writes a slot.

## Opening the original card

[MotoPortable](../../engines/gp2x/motorola-portable/java/MotoPortable.java)
prepares the transfer after building its temporary MOT1 image. The same
cleanup path runs on validation failure. [NokiaPlayer](../../engines/gp2x/mobile/java/io/github/eriark/abyssme/gp2x/NokiaPlayer.java)
reads the card before creating its standalone directory. The [ext4 reader](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xLegacyExt4.java)
visits the root on Nokia and the overlay tree on Motorola. Both sessions
remember a completed transfer and explain the QEMU limitation when asked
to load an absent standalone checkpoint.

The root-level `phone.legacy` contains the 32 raw SHA-256 bytes of the
entire unchanged `sd.qcow2`, including saved VM memory. The player must
be closed and storage operations serialized. A shared card lock, a second
card hash before publication and exclusive synced writes protect the
ordinary migration path. Two writes are not a single transaction. A crash
can leave an incomplete pair that requires recovery from a matching backup.
An existing standalone file or slot alongside an unrecorded card blocks
launch. The importer also rejects `sd.new`, unexpected entries in the
save tree, a changed card or a missing member of a recorded transfer.
Newer standalone file contents survive a verified reopen.

[HandheldBackup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
treats `sd.qcow2`, `sd.new`, `phone.legacy` and the two relative files
listed above as one history. It validates the receipt and complete pair,
stages fresh directories and fills missing members only if every existing
member matches the incoming bytes. Nested Nokia members are compared
individually. The receipt alone cannot distinguish two later standalone
histories for the same card. Unrelated backup files cannot be injected
into an existing phone transfer. GamePark retains its extra files.

## Reproduction and limits

From the checkout root on the Linux workstation, run

```bash
bash tools/gp2x-phone-saves/check.sh
```

The [driver](../../tools/gp2x-phone-saves/check.sh) checks the pinned
Java dependencies from `PHONE_JARS` (defaults to
`build/continuation-nokia/inputs`). Set `PHONE_JOB` to a scheduling wrapper
to limit individual host commands. The local run used a shared CPU lock,
low priority and a thermal guard. The JDK 17 pass compiles the production
readers and MotoProgram with `--release 8 -Xlint:all -Werror`. The fixtures
use `--release 11` for CRC32C and filesystem helpers.

[PhoneCard](../../tools/gp2x-phone-saves/PhoneCard.java) constructs the
subset of QCOW2 v3 and 4 KiB ext4 structures visited by the reader in Java.
The disk is synthetic, with different active and snapshot payloads and
one opaque VM memory cluster. It is neither bootable nor independently
validated by filesystem tools. [PhoneGame](../../tools/gp2x-phone-saves/PhoneGame.java)
generates inert ARM headers, a Debian package, Motorola ZIP members and
installed metadata. There were no downloads or private game inputs.
[PhoneSaveProbe](../../tools/gp2x-phone-saves/PhoneSaveProbe.java)
decodes the resulting GSF1 bytes separately. It simulates later file writes
and an opaque slot and runs the replay in a second JVM. Refusal cases
compare file inventories and hashes, including links. A separate race
fixture deliberately changes only the source and checks that no output
was published.

All 69 cases passed with the production readers in
`build/continuation-phone-saves/run-kC23idBq`. This run also includes
the final 272 MiB expansion ceiling for compressed tar metadata and
contents and the requirement for empty directory entries. The four
package JNI trial below preceded those additional input limits and
the backup checks for links and unrelated extras.

| Group | Passed | Checked |
| --- | ---: | --- |
| compressed | 3 | MAGX gzip tar, reopening the card and refusal after an installed resource changed |
| import | 4 | All shelves, no-card launch, active bytes, exact paths, lengths, model, identity, CRC and complete card comparison |
| replay | 4 | Fresh JVM with newer GSF1 bytes and a standalone slot on every shelf |
| mapping | 24 | EZX with and without companion data, later native path, marker, empty card, path limits, program and directory conflicts, MAGX spelling, guest links, dirty journal, damaged filesystem and QCOW2 |
| conflicts | 18 | Pending import, partial pair, host links, busy disk, different histories, VM-only change, bad GSF1, missing card and card mutation during transfer |
| identity | 16 | Archive, directory, model, launcher, installed metadata, changed package, truncated or foreign MOT1, companion link, payload and unsupported installer |

The generated GSF1 identities were `26467d55` for the same Debian package
and arguments on both Nokia shelves, `53c6d105` for EZX and `0335678a`
for MAGX. The model is stored in its own word.

[GameParkBackupTest](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/GameParkBackupTest.java)
passed all 11 host cases. These include missing members, conflicting
progress, unrelated backups, linked paths and cancellation. The existing
[exit probe](2026-12-30-handheld-exit.md) passed 39/39 with the new
transfer entry points stubbed. It exercises the player callbacks and
shared screen lifecycle, independently of card parsing. Local logs are
`build/continuation-1229/logs/phone-backup3` and `phone-exit`.

## Native transfer and restore

The [JNI driver](../../tools/gp2x-phone-saves/jni/check.sh) needs `MOTO_JARS`,
`ANDROID_JAR` and `PHONE_NATIVE` pointing to the two host JNI directories
separated by a colon. Supply the four locally authorized packages in order.

```bash
bash tools/gp2x-phone-saves/jni/check.sh "$ALIEN_DEB" "$QUEST_DEB" "$COLORLINES_MPKG" "$LBREAKOUT_PEP"
```

The local run at `build/continuation-phone-saves/jni-cHKoeOyB` imported
Alien Blaster, A Quest Too Far, Color Lines and LBreakout2. Each native
player opened a generated card's transferred files. The test checked the
missing checkpoint error, closed each player and recorded its GSF1 digest.
A separate JVM invoked the production extracted-backup restore in a fresh
library. A third JVM reopened the four players under `-Xcheck:jni`. All
four digests matched the first run. Android framework calls and archive
cleanup had stand-ins. Separate diagnostic packages passed the previous
JNI import, pause, resume, checkpoint and conflicting disk checks. See the
local `build/continuation-1229/logs/{transfer,phones-regress}`.

No real VM state, user card, Android archive round trip, app update,
APK, device, physical input, new gameplay, audible sound, visible FPS or
live release state was checked. Performance on large cards and archives,
Android filesystem locking and power-loss recovery remain unverified.
Reopening hashes the card and checks the installed package again.
Motorola also compares the prepared members with the archives.
