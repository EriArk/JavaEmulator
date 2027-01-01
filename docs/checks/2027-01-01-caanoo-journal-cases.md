# Caanoo virtual SD startup cases for #88, 1 January 2027

**Local Linux fixtures and RC 13 source baseline only.** All 11 cards with
`needs_recovery` reproduced the offline journal error in `Gp2xPortable`.
This included two cards with a valid save and no pending transaction.
The seven player sources compiled for this run matched `192ad9f2` on
`main` and the local `v1.0.0-rc.13` tag. No changed production Java was run.

## Inputs and results

[The generator](../../tools/gp2x-save-probe/journal_cases.py) uses the
[previous fixture builder](../../tools/gp2x-save-probe/fixtures.py) and
[AbyssME ARM diagnostic](../../tools/gp2x-probe/diagnostic.py). Model 58
reads the four-byte marker with `fread` and leaves it intact. The screen is
blue for `old!`, green for `new!` and yellow for `cccc`. Red indicates a
missing or unexpected value. The menu ZIP selects `Demo/demo.gpe` and
`/upper/Demo/marker`. The two raw cases use the same ELF as `game.gpe`
and read `/upper/marker`.

The retained directory is `build/continue-0101/caanoo-cases/cases/`.
It contains `caanoo.zip`, `caanoo.gpe`, `cases.tsv`, `reference.log` and
`<case>/sd.qcow2` for every case below. The TSV includes each card's SHA-256,
block size, JBD2 flags, snapshot value, home bytes and expected startup.
The 15 cards total 12,779,520 bytes. All passed `qemu-img check`.

| Cases | Disk and journal | Reference on a separate raw copy | Baseline startup |
| --- | --- | --- | --- |
| `clean` | Active `cccc`, snapshot `old!` | `cccc` | Yellow |
| `clean-1k`, `raw` | Clean, 1 and 4 KiB | `old!` | Blue |
| `dirty`, `dirty-1k`, `raw-dirty` | Committed v3 write, flags `0x12` | `old!` to `new!` | Journal error |
| `linux-v3` | Snapshot `cccc`, active `old!`, committed `new!` | `new!` | Journal error |
| `mounted`, `mounted-1k` | Recovery bit set, journal start zero | `old!` | Journal error |
| `revoke` | Second committed transaction revokes the first write | `old!` | Journal error |
| `empty`, `mounted-empty` | No in-game files | Empty | Checkpoint message, journal error respectively |
| `uncommitted` | Missing commit after descriptor and payload | `old!` | Journal error |
| `bad-super`, `bad-data` | Damaged JBD2 superblock or payload checksum | Corruption reported | Journal error |

`linux-v3` and `revoke` use 64-bit tags, checksum v3 and the revoke feature
(`0x13`). The generator supplies the journal UUID in the first tag and
recomputes the checksums. These are synthetic transactions. The snapshot
includes the builder's opaque VM-state cluster and cannot resume a machine.

The generator decoded each final active mapping into disposable scratch.
Only this raw copy went through `e2fsck -p -E journal_only`. Thirteen cases
also passed `e2fsck -fn` and the marker or empty-directory check.
`bad-super` returned 1 and reported a corrupt superblock. **`bad-data`
returned 0 despite reporting an invalid checksum on block 1551.** Reject
both cases. The proposed startup check also rejects the incomplete
transaction that e2fsck discarded.

[JournalProbe](../../tools/gp2x-save-probe/JournalProbe.java) passed all
15 baseline expectations. Each of the three accepted cards displayed the
expected colour across the full frame on two player instances. Refusals
left only the unchanged card. Separately, the seven recoverable nonempty
dirty cases were decoded, replayed with e2fsck and repacked as temporary
clean QCOW2 controls. All seven opened twice on the same baseline, four
green and three blue. Receipts matched the corresponding card hash and
`gph.files` stayed identical on reopening. The original 15 hashes matched
after testing. The controls do not establish in-app recovery.

## Reproduction and integration

The workstation used Python 3.12.3, e2fsprogs 1.47.0, qemu-img 8.2.2 and
OpenJDK 17 targeting Java 8. The Linux JNI library matched the
[previous SHA-256](2026-12-30-gamepark-saves.md#existing-linux-jni-library).
The following uses the retained baseline classes and a new work directory.

```bash
set -eo pipefail
umask 077
source build/continuation-1229/environment
base="$PWD/build/continue-0101/caanoo-cases"
w=$(mktemp -d "$base/check-XXXXXXXX")
mkdir "$w/logs"
ln -s "$PWD/$d/cpu.lock" "$w/cpu.lock"
jni="$PWD/$d/java"
d="$w"
export PATH="/usr/sbin:$PATH" TMPDIR="$w"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$w"
probe=tools/gp2x-save-probe
cold_job taskset -c 3 python3 -B "$probe/journal_cases.py" "$w/cases" --suite build/continuation-sd/suite
cold_job taskset -c 3 javac --release 8 -Xlint:all -cp "$base/baseline" -d "$w/classes" "$probe/JournalProbe.java"
cold_job taskset -c 3 java -Xcheck:jni "-Djava.library.path=$jni" -cp "$base/baseline:$w/classes" \
    io.github.eriark.abyssme.gp2x.JournalProbe "$w/cases" "$w/run" baseline
```

`--suite` accepts only five pinned generated inputs, including the original
`suite/dirty`. A repeat matched all 15 QCOW2 digests, both programs, TSV
and reference log. Omitting it uses `mkfs.ext4` and `debugfs` from scratch.
This matched both programs and all reference outcomes with fresh disk IDs.
See `verify-baseline.log`, `probe-v2-run.log`, `probe-v2-controls.log`,
`reproduce-pinned.log` and `reproduce-fresh.log` directly under `$base`.

For integration, use the coordinator's compiled player classes in place of
`$base/baseline`, the retained `$base/cases`, a new work path and mode
`replay`. Optional trailing case names select a subset. The ordinary
`Gp2xPortable` constructor gets the first launch with the untouched test
copy. Replay mode then calls the four-argument `Gp2xLegacySaves.prepare`
on the imported pair before reopening. This mode remains unverified here.

On Retroid, verify cold launch, reopen, the save and receipt, byte-identical
QCOW2 including its snapshot, and unchanged existing games and saves.
Check empty and damaged cards without overwriting progress. No player data,
Android build, device, full game, physical controls or release state was tested.
