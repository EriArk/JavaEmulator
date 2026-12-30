# WinCE Thumb calls through a table, 30 December 2026

**Local Linux x86-64 check for #161 and #66.** The portable Pocket PC and
Gizmondo CPUs could jump into a data page after loading a function pointer.
The [earlier probe](2026-12-30-wince-execution.md) covered ARM preloads and
calls through registers. This [generated Thumb guest](../../tools/wince-probe/probe.rs)
loads the call target into the register that held the table address.

## Reproduction and cause

At `0x11600` the guest saves R4 and LR, executes `ldmia r0,{r0,r4}`
(`0xc811`) and calls `blx r0`. The two words at `0x123c0` are the ARM hook
address `0x70000000` and the value 2. With the cached CPU from the
previous check, **both profiles** reported a four-byte `BadMemory` at
`0x123c8` and exited 101. The CPU tried to fetch from the end of the table.

[Arm's LDM encoding T1](https://documentation-service.arm.com/static/651be9bfbc48b0381ce0c64a#page=156)
uses address writeback only when the register list excludes the base.
In the pinned SkyEmu header, `arm9t_mult_ldst` always requests writeback.
The [WinCE adapter](../../engines/wince-portable/sky.c) now sends loads that
include the base to the same ARM9 block transfer handler with W clear.
Other Thumb lists, stores and ARM instructions keep their existing paths.

## Results

Pocket PC 0.3.2 and Gizmondo Reborn 0.4.9 both exited 0. Each reached
the ARM hook with R0 = `0x70000000`, R4 = 2 and LR = `0x11607`.
After a simulated return of 40, Thumb code added 2 and popped R4 and PC.
The exit hook at `0xf000ff00` saw 42 in R0, the original R4 = 99 and
the original stack pointer.

Each profile also passed the following checks.

* One instruction per slice for all 2,040 nonempty Thumb LDMIA combinations.
  In 1,024 cases the base received its word from the table. In the other
  1,016 it advanced by four bytes per register. The probe checked the base,
  PC advance of two bytes and unchanged CPSR `0xa0000030` in each case.
* With the table at `0x12ffc`, the missing second word caused a four-byte
  fault at `0x13000`. PC stayed at `0x11602`. This checks the fault address
  and PC only. Earlier loads can still complete before a fault.
* Existing import, stack, ARM preload, memory and CPU isolation checks passed.
  Pocket PC passed explicit code publication. Reborn passed page protection,
  unmap and the slice timeout check.

The four logs and temporary objects are under the ignored directory
`build/continuation-wince/runtime-1230-W393GC`. The baseline stopped at the
call before reaching the register sweep. The page fault and CPSR assertions
were added after reproducing the call failure.

## Offline reproduction

Use Bash from the repository root with the [local CPU inputs and Rust toolchain](2026-12-29-wince-portable.md).
The baseline is the archive **after** the PLD change, SHA-256
`2720af4459d4a5ea15cc26ace84f8888b2ea7d3bbfc729ecf2e1e076bedce1bc`.
The [SkyEmu verifier](../../engines/arm/sky/prepare.py) checked the pinned
header and MIT license. For each profile, nine overlay inputs and three
probe inputs matched the manifests. The regenerated Rust contracts and
the Rust adapter matched the cached copies. Run each CPU step separately
under the workstation's shared lock.

```sh
d=build/continuation-1229
source "$d/environment"
W=build/continuation-wince
B="$W/execution-1230-OcfbS6"
D=$(mktemp -d "$W/runtime-XXXXXX")
export TMPDIR="$PWD/$D" ABYSSME_SKYEMU_SOURCES="$B/sky" RAYON_NUM_THREADS=1
wince_short() {
    python3 -B "$d/gentle.py" "$@"
}
wince_short python3 -B engines/arm/sky/prepare.py "$D/sky"
wince_short python3 -B - "$W" "$B" "$D" <<'PY'
from pathlib import Path
import hashlib, sys
w, b, out = map(Path, sys.argv[1:])
sys.path.insert(0, 'tools/wince-probe')
import run
print(hashlib.sha256((b / 'libwince_sky.a').read_bytes()).hexdigest())
for name in ('pc', 'giz'):
    root, dst = w / name, out / name
    extra = run.prepare.inputs(name, root, manifest=Path('tools/wince-probe/inputs.sha256'))
    run.prepare.overlay(name, root, dst)
    contract = run.contract(dst, name == 'giz', extra)
    assert contract == (b / name / 'contract.rs').read_text()
    assert (b / name / 'sky.rs').read_bytes() == (run.ENGINE / 'sky.rs').read_bytes()
    (dst / 'contract.rs').write_text(contract)
PY
wince_short cc -std=c11 -fPIC -fwrapv -pthread -Wall -Wextra -Werror -Wno-unused-function \
    -isystem "$D/sky/src" -c engines/wince-portable/sky.c -o "$D/sky.o"
wince_short ar rcs "$D/libwince_sky.a" "$D/sky.o"
for p in pc giz
do
    cp engines/wince-portable/sky.rs tools/wince-probe/probe.rs "$D/$p/"
    flags=(--cfg 'feature="sky"')
    if [[ $p == giz ]]
    then
        flags+=(--cfg 'feature="sky-reborn"')
    fi
    for stage in before after
    do
        native="$D"
        [[ $stage == before ]] && native="$B"
        wince_short "$W/tool/bin/rustc" --edition=2021 -Ccodegen-units=1 -Clinker-features=-lld \
            -Dwarnings -Adead_code -Lnative="$native" "${flags[@]}" "$D/$p/probe.rs" -o "$D/$stage-$p"
        status=0
        wince_short "$D/$stage-$p" > "$D/$stage-$p.log" 2>&1 || status=$?
        echo "$stage $p exit $status"
        cat "$D/$stage-$p.log"
    done
done
```

Only generated instructions and small host contracts ran. The probe supplies
the import return value and stand-ins for unrelated kernel and dispatcher
state. No kit or pin changed. No game, firmware, PE loader, full Cargo build,
Android package, device, audio, controls, saves, Show FPS or release check.
Actual game impact and distribution readiness remain open.
