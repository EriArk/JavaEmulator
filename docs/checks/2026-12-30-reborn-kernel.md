# Gizmondo Reborn kernel type check, 30 December 2026

**Passed on Linux x86-64**, #84 and #161. rustc exited 0 for the entire
`pocket-kernel` 0.4.9 library with only `sky` enabled. This closes the
[missing-dependency check](2026-12-30-wince-kernel.md#reborn-dependency-gap)
for the key-state change. The compiler checked `arm_key_result` at line 3097
and both its static and runtime thunk calls at lines 5545 and 5555.

| Kernel output | Bytes | SHA-256 |
| --- | ---: | --- |
| `libpocket_kernel.rmeta` | 2,014,951 | `e4a35f5c7e5814336ebe72a77326a926c507a30b935f17f3f53353540a5444a4` |
| `pocket_kernel.d` | 25,148 | `1d8ea12768d316fa588872d748e7808771c9821a17ded654fac987fddcce46a7` |

The dependency list contained the same 55 Rust sources and 14 fonts as
the earlier attempt. All 69 hashes matched the input ledger. The Linux
library excludes four Windows modules and `heap_virtual_tests.rs`.
The sole kernel warning was the existing unused `height` at
`src/shell_menu.rs:80:21`. Seven dependencies emitted another 95 warnings,
including 77 from `zlib-rs`. The private logs retain the diagnostics.

## Offline inputs

This run used the [audited Linux graph](2026-12-30-reborn-meta.md) for
PocketHLE Reborn 0.4.9 at `d243f1da20c5e4b382b2b2cc84af5d832f9b60ba`
with the [AbyssME overlay](../../engines/wince-portable/prepare.py) from
`aa4496f5cbf0c7c82c832e4c0ad71d479d968886`. The private, prepared workspace
retained the clock and menu changes. The [portable lock](../../engines/wince-portable/giz.lock)
had SHA-256 `3de9bd28a76230ed21aecb0ced0f1d4c4723ae9af8b1e4979e2bd99c36ec26ea`.
The staged kernel `src/lib.rs` had SHA-256
`049605b306e29bb13be64e38d090f73953c2a393df299623943788ca05d3e9dd`.

Before compilation, 75 kernel inputs and 57 existing host artifacts matched
their recorded hashes. All 885 unpacked files for the 27 outstanding packages
matched the corresponding checksummed local archives. The compiler was the
audited rustc 1.91.1 (`ed61e7d7e`, LLVM 21.1.2) for `x86_64-unknown-linux-gnu`.
The earlier frozen Cargo tree supplied versions and unified features.
This run invoked rustc directly with incremental compilation disabled.

The four build scripts were read before execution. `serde_core` 1.0.228
generated its own `private.rs`. `zmij` 1.0.21 checked the compiler version.
`serde_json` 1.0.149 selected `fast_arithmetic="64"`.
`serde` 1.0.228 generated a separate `private.rs`. Both generated modules
used patch number 228 and appeared in the respective dependency lists.
The library invocations used the actual `rustc-cfg` and `rustc-check-cfg`
directives from each script.

## Execution and verification

All 32 compilation steps completed once. They produced 26 dependency
metadata files, the kernel metadata, four host build scripts and the host
`serde_derive` 1.0.228 procedural macro. Only the scripts and macro required
linking. The four script executions ran separately. No kernel or application
binary was linked.

The verifier matched 51 explicit package references against the planned
arguments, including all 18 direct kernel dependencies. `png` 0.17.16
used `bitflags` 1.3.2 alongside the cached 2.11.1 for `pocket-cpu`.
The `flate2` 1.1.9 dependency list included `src/ffi/zlib_rs.rs` and
excluded `src/ffi/miniz_oxide.rs`. The unified features still included
`rust_backend`. No component or source substitution was needed.

Each command ran separately under `leaf.py`, pinned to CPU 6 with the
shared lock and temperature guard. The 32 compiler commands and four
script runs used 18.971469 CPU seconds including their descendants.
The kernel alone used 2.986438 CPU seconds and peaked at 329,380 KiB RSS.
The sum including launchers, input checks and final verification was
**25.532 CPU seconds** of the 45-second budget. Bash recorded 228.535
elapsed seconds across those calls, including pauses inside the launcher.
Time between calls, including waits for Godot, is excluded.

## Local reproduction and scope

The private directory is `build/continuation-1229/reborn-meta/`.
`RUN.md` records the isolated procedure from the earlier prepared inputs.
`kernel-run/order.txt` and `steps.json` record the command order and
environment. The numbered `.request` files include the final arguments.
Step 32 used the unchanged `audit/kernel.rsp` with `--emit=metadata,dep-info`
and both cfg checks. `kernel-run/verify.log`, `results.json`,
`kernel-inputs.sha256` and `outputs.sha256` record the comparisons and costs.
The 66 files in `audit/next/` total 43,131,434 logical bytes.

This result covers compilation for the Linux configuration. It does not
establish runtime key behavior, a full emulator build or device compatibility.
No game or Pocket PC rerun, Android work, shared cache modification, network
access or publication. Live release state was not rechecked.
