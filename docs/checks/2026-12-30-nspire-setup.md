# TI-Nspire Play setup, 30 December 2026

Local Linux host check for [#185](https://github.com/EriArk/JavaEmulator/issues/185)
on the existing `main` checkout. Shelf 89 uses the existing
[setup dialog](../../app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java),
localized prompts and system importer. No APK or release was produced.

## Required files

The [library](../../engines/nspire/host/NspireLibrary.java) checks each
game's directory under `nspire/data` before Play and again during
[preparation](../../engines/nspire/host/NspireActivity.java). A new calculator
needs a matching 128 or 512 KiB boot ROM and a Firebird NAND of 34,603,008
or 138,412,032 bytes. A complete calculator can start without `nspire/system`.
A partial first copy can use its own boot ROM and a shared NAND. A missing
boot ROM can come from shared storage while the writable NAND stays in place.
The document must be nonempty in the session or available for its first copy.

An invalid existing session file blocks launch. If `installed`, `session.gz`,
`session.tmp` or `runtime.lock` survives without the NAND, the check returns
the existing Restore backup wording. Importing a clean seed cannot recover
those saves. The system picker still imports shared files only. Restore the
matching game data separately. The worker serializes preparation within the
app process and copies only missing files.

The [frontend](../../engines/nspire/frontend/main.cpp) sends `system.tcc2`
only on the Install OS command. A blank CX II CAS needs that update for
[guest setup](../../engines/nspire/README.md). Play cannot determine from the
file lengths whether an OS is installed or the model matches.

## Host results

Before the change, Play without either image requested one activity and
stored one play. The focused [JVM probe](../../tools/resource-probe/ResourceProbe.java)
now passes. Fourteen blocked cases checked Play and trial separately against
persisted count and last-played time. They include missing, short and
non-file inputs, a dangling link, an empty document and each orphan marker.
Opening settings did not record a play.

Generated files exercised both sizes of each image, a boot-sized uppercase
`.TCC2`, rejected boot replacement, import, partial preparation in both
directions, reimport and reuse with the shared directory removed. The test
checked the last byte of the writable NAND after changing the shared images,
kept the checkpoint bytes after failed preparation and verified three plays
on the first card and zero on a second card without the required images.

The test uses the real registry, card, provider and preparation method.
The driver reported SHA-256
`1255a469bf2736019710d43a1629526dc69c7b3619462672217c59cdfb1d74b2`
for the non-generated Java inputs in compile order.
Android classes, the activity, file picker and setup offer are doubles.
The documents, sparse files, markers and checkpoint are generated in an
ignored temporary directory. No firmware, real save or user library was
read. Android compilation, UI, guest boot, hardware, backup restoration,
changes to storage between Play and launch and live releases were not checked.

## Reproduction

Run from the checkout root with the local JDK 17 environment and short
shared-lock wrapper. The [driver](../../tools/resource-probe/check.py)
uses Java 11 source compatibility, one processor and a 160 MiB heap.

```sh
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" python3 -B tools/resource-probe/check.py --nspire
python3 -B "$d/gentle.py" python3 -B -c '
import sys
sys.path.insert(0, "tools/resource-audit")
import audit
src = audit.Sources()
shelves = audit.source_selection(src)[0]
ids = set(shelves)
provider = audit.providers(src, ids)[89]
row = audit.rules(src.read(audit.ROUTES), ids)[89, "base"]
hint = audit.check_route(89, row, shelves[89]["provisioning"], audit.system_hints(src), provider, src)
assert (row["player"], row["entry"], hint) == ("required", "setup", "R.string.platform_files_nspire")
print(89, hint, src.evidence(row["evidence"], provider))
'
```

The separate [route](../../tools/resource-audit/routes.tsv) check resolved
the provider, `required`, `setup`, `R.string.platform_files_nspire` and four
source references. The following two shared tests initially stopped before either ran.
The [audit](../../tools/resource-audit/audit.py) expects a literal
`rp2040/thumby.rom` in the [Thumby recipe](../../engines/thumby/bridge/build.gradle),
which builds that path from a prefix and a filename. No change to that
recipe or the shared checker was made in the Nspire change. The subsequent
[board audit fix](2026-12-30-board-resources.md) ran both tests successfully,
including the new Nspire route.

```sh
python3 -B "$d/gentle.py" python3 -B tools/resource-audit/test_audit.py \
  ResourceChecks.test_separate_build_targets_and_required_files \
  ResourceChecks.test_shared_setup_and_backup_review
```
