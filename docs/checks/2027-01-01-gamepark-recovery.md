# GamePark virtual SD recovery on launch (#88), 1 January 2027

## Problem and scope

The Caanoo report showed “The virtual SD needs offline ext4 journal
recovery. Keep the original card.” The [RC 13 player](2027-01-01-caanoo-journal-cases.md)
stopped on every pending journal, even when the log was empty. A Retroid
Pocket Classic with Android 14 reproduced the same dialog in the private
ARM64 build at `192ad9f2` with the generated `dirty` card. Its digest
matched and neither portable output was created. No player card was used.

The standalone GP2X, Wiz and Caanoo players now attempt one read-only
transfer. Keep the game package, virtual card, portable files and receipts
together. Existing portable progress continues to take precedence with a
matching receipt. A conflicting save, incomplete pair, changed card or
unverified transaction stops the transfer. A verified card with no game
files prompts before starting a new game. Cancelling creates no portable
save. Confirmation is tied to a digest of the entire original, including
its checkpoint. The previous engine is still needed to resume QEMU state.
Linux phone players and the explicit offline recovery tool retain their
own policies.

## What the reader accepts

The [existing QCOW2 limits](2026-12-30-gamepark-saves.md#what-transfers)
still apply. [The Java reader](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xLegacyJournal.java)
uses the [JBD2 on-disk format](https://docs.kernel.org/filesystems/ext4/journal.html)
and the [tag widths](https://codebrowser.dev/linux/linux/fs/jbd2/journal.c.html#2686)
for a bounded internal 4 MiB journal on the guest's 32 MiB filesystem.
Only a private decoded byte array is writable. No host mount, subprocess,
privileged access, library download or network request is needed.

* The ext4 reader checks geometry, descriptor checksums, journal inode,
  extents, allocation and UUID. It defers whole bitmap checksum and orphan
  list consistency until replay because metadata can reach disk in stages.
  An empty journal needs no transaction. Active records require checksum
  v2 or v3. Unknown features and out-of-range writes are refused.
* Replay stages destinations, validates descriptor, data, revoke and
  commit checksums and discards revoked updates. It never writes to the
  journal through a transaction. An incomplete tail or an apparent end
  followed by a commit in the expected sequence range is ambiguous and
  blocks import. A first implementation incorrectly accepted a broken
  revoke header in that position. The regression now rejects that case.
* After replay the superblock and journal are finalized in memory. The
  regular reader then checks the full volume and supported overlay tree
  before the game identity, second card digest and exclusive output
  creation checks. This does not implement general filesystem repair.

## Linux JNI results

Used the [retained host library and fixture steps](2026-12-30-gamepark-saves.md#reproduction)
with OpenJDK 17, Java 8 target, single-worker runs and `-Xcheck:jni`.
Only generated programs and cards were used. Run each suite from a new
output path, using `host`, `probe`, `prefix` and the local JNI path from
that procedure.

```bash
javac --release 8 -encoding UTF-8 -Xlint:all -Werror -d "$work/classes" \
    "$host"/Gp2x{Core,Player,Program,Portable,Legacy*}.java "$probe"/*.java
python3 -B "$probe/journal_cases.py" "$work/base" --suite build/continuation-sd/suite
python3 -B "$probe/journal_edges.py" "$work/edges" "$work/base"
python3 -B "$probe/save_creation.py" "$work/creation"
for name in base edges creation; do
    java -Xcheck:jni "-Djava.library.path=$jni" -cp "$work/classes" \
        "$prefix.JournalProbe" "$work/$name" "$work/results-$name" replay
done
```

| Cases | Result |
| --- | --- |
| [15 baseline cards](2027-01-01-caanoo-journal-cases.md) | Ten nonempty cards produced the expected marker on both starts. Two empty cards prompted for a decision. Three corrupt or incomplete cases stopped without output. |
| [Nine boundary cases](../../tools/gp2x-save-probe/journal_edges.py) | A wrapped transaction and a v2 journal both restored `new!` twice. Seven unsupported or damaged cases left only the original. |
| [Four first-save cases](../../tools/gp2x-save-probe/save_creation.py) | A six-block metadata transaction created the first file with a partially checkpointed bitmap on 1 and 4 KiB filesystems. Both controls without the matching metadata were refused. |

Successful cases checked every pixel of the generated marker, the original
card and SHA-256 receipt, repeated preparation and equal saves across
reopen. The valid boundary and first-save outcomes matched separate
`e2fsck -p -E journal_only` and `e2fsck -fn` checks on disposable copies.
`SaveProbe` also passed `journal`, `empty`, `valid`, `invalid`, `conflicts`
and `caanoo` on the earlier generated suite. These cover nested files,
empty flags, wrong confirmation digests, conflicts, unchanged cards, a
guest write and a standalone checkpoint. Local logs are under
`build/continue-0101/caanoo/`. These runs establish neither compatibility
with every QEMU snapshot nor a complete game or Android update result.

## First Retroid run

The private 90-platform ARM64 tester at `ef8be8f4` was installed in place
in the same Android 14 guest. SHA-256
`688e404fe7fa88926c92f301c472e2c3d8803377198409fb0026cf057f681768`.
The original failing game started and reopened after a force-stop.
The original digest and portable receipt matched. A separate diagnostic
on `linux-v3` displayed green, indicating the committed `new!` rather
than the active `old!` or the snapshot's `cccc`. Instrumentation read
the actual saved value, checked its file CRC and compared the receipt
and card before and after reopening. The shared Show FPS overlay read
52, then 50 on reopen. This is a diagnostic program.

The damaged payload stopped without creating portable output. The
empty card focused **Back to library**. A returned to the shelf without
creating either output. Opening it again, moving down and tapping
**Start a new game** launched the diagnostic with no marker. A cold
start skipped the prompt. Its portable save had zero files and the
original card and receipt hashes matched. The restored Java game retained
its profile inheritance, individual geometry and title.

ADB supplied touch and key events. Inspected native 1240 × 1080, temporary
640 × 1400, 1400 × 640 and 900 × 900 renderings, then restored the native
display. The spinner remained visible behind the portrait prompt and the
failure path still used a different dialog style. The follow-up hides the
spinner while asking and uses the same game menu with only a return action
on failure. Evidence is private under
`build/continue-0101/device/dev3-*`. No original user card or physical
button test was involved.

## Retroid follow-up

Installed the private ARM64 build at `9b02de2c` over that copy in the
same guest. The [old error](../../screenshots/development/2027-01-01-caanoo/before.png)
and [committed marker after recovery](../../screenshots/development/2027-01-01-caanoo/recovered.png)
above used different generated diagnostics. The green frame means the
second diagnostic read its committed save. It is not a game screenshot.

| Actual game menu | Narrow | Square | Landscape |
| --- | --- | --- | --- |
| Damaged transaction | [Back](../../screenshots/development/2027-01-01-caanoo/damaged-phone.png) | [Back](../../screenshots/development/2027-01-01-caanoo/damaged-square.png) | [Back](../../screenshots/development/2027-01-01-caanoo/damaged-wide.png) |
| Verified empty card | [Choice](../../screenshots/development/2027-01-01-caanoo/empty-phone.png) | [Choice](../../screenshots/development/2027-01-01-caanoo/empty-square.png) | [Choice](../../screenshots/development/2027-01-01-caanoo/empty-wide.png) |

Both dialogs wrapped within each view with no spinner behind the text.
The damaged card offered only **Back to library**. A returned to the shelf.
On a newly staged empty card, tapping **Back to library** left no output.
After reopening, Down and A selected **Start a new game**. The program
drew its expected missing-marker frame. Five on-device assertions across
the two runs covered cancellation, the new empty save and receipt, the
unchanged damaged card twice and the restored Java library. The native
display size was restored after both sets. Input was injected with ADB.
