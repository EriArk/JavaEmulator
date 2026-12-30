# Board flash after interrupted writes, 30 December 2026

Local Linux host work for #113 and #161 on main at `e06198cc` plus the
working changes. The [card repair](2026-12-30-board-life.md) checked a
marker after reimport. The [browser check](2026-12-30-boards-browser.md)
simulated sector storage. This probe writes and reads files through the
Java player callbacks.

## Findings

Both players enumerated numeric names before requesting each sector.
If an interrupted replacement left only `N.bak`, the player never asked
for sector N. The native player also returned an empty index when it
could not list an existing directory. The page could then start without
the saved sectors. A failed deletion could still receive an `ok` reply.

[BoardRuntime.Flash](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/BoardRuntime.java)
now includes each in-range number once, including a lone legacy backup.
Only an absent directory or an actual empty selection gives an empty
index. The committed backup takes precedence over a replacement in
progress. Reading leaves both files alone. A malformed backup blocks
the read and any update to that sector. A padded numeric alias also stops
the load. Pending `.new` and temporary files are never promoted.

Each write stages 4,096 bytes in the same directory and syncs the file.
After staging, any valid backup returns to the numbered path before the
atomic replacement. A reset to the original image removes the override
through a checked delete. Errors propagate to the existing prompt or
resource failure path. The player still validates ordinary sector lengths
in the [native page](../../app/src/main/assets/boards/common/screen.js)
and [original runtime](../../engines/thumby/bridge/src/main/assets/thumby/runtime.js).
No changes to the page, worker, importer, pin checks or save locations.

## Host results

The [callback probe](../../tools/board-storage-probe/BoardStorageProbe.java)
ran 30 checks with eight failed assertions before and zero after.
The same generated inputs exercised the following paths.

| Player and endpoints | Prior failed assertions | Changed result |
| --- | --- | --- |
| [Thumby Color native](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/BoardWebActivity.java), `/sectors.json`, `/sector/4095`, `board-sector` | Backup-only restore, subsequent write, damaged backup, denied deletion, unreadable index | 16 of 16 passed |
| [Original Thumby](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyGameActivity.java), `/game.json`, `/disk/351`, `thumby-write` | Backup-only restore, subsequent write, damaged backup | 14 of 14 passed |

The missing index entries and unreadable directory reproduced before
any sector read. The two subsequent write failures depended on the prior
miss and the test model of `AtomicFile`. That stand-in renames a backup
on read, stages to `.new` and has no error return from rename or delete.
The counts describe assertions in this model. They do not establish
eight independent defects or the behavior of a particular Android version.
The changed sector code uses the host filesystem directly.

Other checks included an index entry disappearing before fetch, a
37-byte replacement beside a good backup, refused writes, a new host
after restoring permissions, out-of-range files and a pending first write.
The native card used generated `board=rp2350` metadata. Original Thumby
opened a generated ZIP with an empty `Test/Test.py`. Android services,
asset header bytes, prompts and JSON containers were stand-ins. The JSON
stub exposes just the original manifest's sector list.

The separate [short write](../../tools/board-storage-probe/FlashWriteProbe.java)
used the shared storage class with the ESPboy limit of 1,024 sectors.
Linux `RLIMIT_FSIZE` left a 1,024-byte control file. Attempts to write
4,096 bytes to sectors 0 and 1023 both raised I/O errors. Both old blocks
matched byte for byte. The partial base file, `1023.bak`, `0.new` and
out-of-range file 1024 survived and no temporary sector remained.

## Reproduction

Use a non-root Linux account and a fresh directory under the ignored
work area. The [driver](../../tools/board-storage-probe/check.py) uses
Ubuntu OpenJDK 17.0.21.1 targeting Java 11, one processor, Serial GC
and a 160 MiB heap cap. Run each command separately from the checkout.
The local wrapper shares the CPU lock at nice 18. It starts short bursts
below 73,500 millidegrees and pauses at 77,000.

```bash
d=build/continuation-1229
source "$d/environment"
mkdir -p build/continuation-board-storage
work=$(mktemp -d build/continuation-board-storage/check-XXXXXXXX)
probe=tools/board-storage-probe/check.py
h=app/src/main/java/ru/playsoftware/j2meloader/handheld
t=engines/thumby/host/io/github/eriark/abyssme/thumby
mkdir "$work/before"
for file in "$h"/{BoardRuntime,BoardWebActivity}.java "$t"/Thumby{Color,Game}Activity.java
do
    git show "e06198cc:$file" > "$work/before/${file##*/}"
done
python3 -B "$d/gentle.py" python3 -B "$probe" compile "$work/baseline" --before "$work/before"
python3 -B "$d/gentle.py" python3 -B "$probe" run "$work/baseline"
# The preceding baseline command exits 1 on the failed assertions.
python3 -B "$d/gentle.py" python3 -B "$probe" compile "$work/current"
python3 -B "$d/gentle.py" python3 -B "$probe" run "$work/current"
python3 -B "$d/gentle.py" python3 -B "$probe" short-write "$work/current"
```

Local logs are `baseline.log`, `current.log` and `short-write.log` under
`build/continuation-board-storage`. No game, ROM, firmware or user save
was used. No ESPboy boot, Color Python state, JS execution, Android
filesystem, WebView exit, backup transfer, reimport, app update, APK,
device, FPS or live release check. This covers one sector at a time.
It does not guarantee persistence of unsent worker messages, detect
corruption inside a full-length block or establish power-loss durability.
