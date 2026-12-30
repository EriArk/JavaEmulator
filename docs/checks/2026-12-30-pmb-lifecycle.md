# Siemens PMB887x link evidence, 30 December 2026

Local Linux work for #161 and #81 on `main`, starting at `45da1b08bdfa`.
The separate shelf 61 recipe uses the [four pinned sources](2026-12-30-pmb-input-kit.md#provenance-and-contents).
This check reused the [QEMU 11.0.92 host plan](2026-12-30-pmb-config.md)
for `96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9` with Meson 1.11.1.
The source ZIP, manifests and blobs were not revalidated.

## Missing arguments

Lines 1505 and 1515 of the saved `pmb-commands.txt` refer to
`@libqemuutil.a.rsp` and `@qemu-system-arm.rsp`. Neither response file
is in the saved reports. The last command is just `gcc @qemu-system-arm.rsp`.
On a small Ninja graph, changing 65536 to 4096, omitting an object,
repeating an archive member or dropping the archive from the link left
both `ninja -t commands` and `ninja -t inputs` byte-identical in all four cases.
These edits were confined to test copies.

[configure.py](../../tools/pmb887x-probe/configure.py) now uses
`ninja -t compdb -x` for the link rules and retains only the executable and
its local archives in `out/pmb-link.json`. It checks the output names,
the single requested `-Wl,-z,max-page-size=65536`, local archive references,
explicit library paths and the combined object list against Ninja inputs.
The full commands preserve argument order. Unrelated test targets stay out.

| Saved Linux plan | Objects |
| --- | ---: |
| Direct arguments to `qemu-system-arm` | 603 |
| `libqemuutil.a` | 568 |
| `libstubs_arm.a` | 6 |
| `subprojects/tomlc17/libtomlc17.a` | 1 |
| Total, each listed once | 1,178 |

The four commands matched the separate Ninja extraction. The regenerated
source-to-object TSV matched the [earlier digest](2026-12-30-pmb-config.md#results)
byte for byte. The 54,842-byte link JSON has SHA-256
`09bcee61a8245590d2c65ed74fbe9e06795630ed782b304e88e7dbe0f78852f9`.
It contains a workstation-specific zlib path. Replacing only that path with
`/stale/libz.so` in memory was rejected as an undeclared library.

## Build record and regression

[receipt.py](../../tools/pmb887x-probe/receipt.py) now writes
`abyssme-pmb-linux-2`. Creation rechecks the expanded link and regenerates
the exact object map from `compile_commands.json` and `pmb-inputs.txt`.
Duplicate compilation records for a selected output fail. The handoff
requires nine report hashes including the new JSON. Version 1 lacks that
evidence and is rejected. The receiving side only checks the report names
and digest syntax for files retained on the builder.

* The four [Ninja tests](../../tools/pmb887x-probe/test_link.py) passed
  in two invocations. Seven hidden command changes were rejected, including
  an unresolved nested response file and a wrong executable name. Separate
  cases rejected an incorrect archive destination and a changed versioned
  library path. Reordering two objects changed the recorded command.
* The [receipt fixture](../../tools/pmb887x-probe/test_stage.py) accepted
  a synthetic record and rejected 13 mismatches. The five additions cover
  version 1, a missing link digest, a substituted object, a stale source
  name and a duplicate compilation record. Only `exercise_receipt` ran,
  with a generated package row, synthetic source manifests and a substitute
  stage inventory. No ELF inspection or full stage test ran.

## Offline reproduction

Python 3.12.3 and Ninja 1.11.1 ran on CPU 6. The Ninja executable matched
the previously provisioned `build/wave-review/ninja-build.deb` member.
The saved plan is under `build/continuation-pmb-config/host-plan`.
The ignored directory below holds `saved-plan.log`, the scripts and
their logs, `link-rows.json` and `pmb-link.json`. The Ninja queries ran
in the evidence directory with the original `build.ninja` as input.

```bash
d=build/continuation-1229
source "$d/environment"
out="$PWD/$d/pmb-lifecycle"
export TMPDIR="$out" PATH="$PWD/build/wave-review/pkg/usr/bin:/usr/bin:/bin"
python3 -B "$d/gentle.py" taskset -c 6 python3 -B tools/pmb887x-probe/test_link.py -v
# Workstation-only fixtures and saved-plan comparison
for script in before read_link after library receipt_test; do
    python3 -B "$d/gentle.py" taskset -c 6 python3 -B "$out/$script.py" || break
done
```

The saved plan uses native compiler probes and stand-ins. Object membership
is checked across all four commands. The report records archive placement
and link order without prescribing either. It cannot identify which objects
the linker will extract or resolve `-l` options to Debian packages. No
configure run, compilation, link, guest, handset files, server, Android,
device or live release check took place. The [integration limits](2026-12-30-pmb-integration.md)
and the earlier [pause result](2026-12-30-pmb-pause.md) are unchanged.
