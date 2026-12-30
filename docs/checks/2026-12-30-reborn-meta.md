# Gizmondo Reborn offline dependency check, 30 December 2026

Linux x86-64, #84 and #161. **The complete `pocket-kernel/sky` type check
remains open.** The [earlier kernel run](2026-12-30-wince-kernel.md) lacked
compiled dependencies. This follow-up resolved the exact Linux graph offline.
All required source archives were present. Even with the available artifacts,
27 dependency packages still need compilation. No kernel retry ran.

## Inputs

The [overlay generator](../../engines/wince-portable/prepare.py), manifests of
pinned inputs, `sky.rs`, `workspace.py`, [lock](../../engines/wince-portable/giz.lock)
and [registry list](../../engines/wince-portable/giz.registry) matched
`aa4496f5cbf0c7c82c832e4c0ad71d479d968886`. The checkout was on `main`
at `414523f562d1` when inspected. The prepared `giz-1` and `restore-giz3/hle`
locks both matched SHA-256
`3de9bd28a76230ed21aecb0ced0f1d4c4723ae9af8b1e4979e2bd99c36ec26ea`.

A private copy of `restore-giz3/hle` retained the clock and menu changes.
Regenerating the Reborn 0.4.9 overlay from the local kit at
`d243f1da20c5e4b382b2b2cc84af5d832f9b60ba` supplied only the replacement
kernel `src/lib.rs`. Its SHA-256 was
`049605b306e29bb13be64e38d090f73953c2a393df299623943788ca05d3e9dd`.
Both dispatch sites at lines 5545 and 5555 were present. The 60 Rust files,
14 fonts and manifest matched the previous input ledger.

## Resolved graph and cost

Cargo 1.91.1 (`ea2d97820`) and rustc 1.91.1 (`ed61e7d7e`, LLVM 21.1.2)
used the local toolchain. The registry index matched its pin across 205
records. All 146 listed archives matched the lock. A fresh private Cargo
home selected the local registry with networking disabled. From that
prepared workspace the following query exited 0.

```bash
cargo tree --frozen -p pocket-kernel --no-default-features --features sky \
  --target x86_64-unknown-linux-gnu --edges normal,build --prefix depth \
  --format '|{p}|{f}|{lib}'
```

The kernel depends on 55 registry packages (4,136,044 archive bytes) and
the local `pocket-cpu` and `pocket-pe`. The counts below exclude the kernel.

| Linux dependencies | Direct | Transitive | Total |
| --- | ---: | ---: | ---: |
| Matching artifact candidates | 10 | 20 | 30 |
| No artifact at the locked version | 7 | 17 | 24 |
| Same version with different features | 1 | 2 | 3 |
| Still needed | 8 | 19 | 27 |

The search covered 76 selected directories in the prepared work areas.
Only `build/continuation-wince/target` had a matching host layout. This
does not rule out other caches elsewhere. The 30 candidates matched versions,
unified features, compiler identity and flags. All 55 fingerprint links
agreed, including build scripts. The 274 files named by their dependency
lists matched the corresponding prepared sources. Loading these artifacts
together in rustc remains unverified.

`png` 0.17.16 keeps its default dependency on `flate2`, even though the
portable menu omits the logo decoder. Cargo unifies that path with the
workspace's `zlib-rs` request. The following features were absent from
the cached artifacts.

| Package | Missing features |
| --- | --- |
| `flate2` 1.1.9 | `any_zlib`, `default`, `zlib-rs` |
| `miniz_oxide` 0.8.9 | `default` |
| `simd-adler32` 0.3.9 | `const-generics`, `default`, `std` |

The graph also requires `zlib-rs` 0.6.8 and both `bitflags` 1.3.2 for
`png` and 2.11.1 for `pocket-cpu`. Only the latter `bitflags` was compiled.
The 27 outstanding packages account for 1,805,039 compressed bytes.
With all candidates reusable, the proposed direct rustc path needs **32
compiler invocations** to produce 26 dependency metadata files, one host
`serde_derive` 1.0.228 procedural macro, four host build scripts and
the kernel metadata. The scripts for `serde` and `serde_core` 1.0.228,
`serde_json` 1.0.149 and `zmij` 1.0.21 must also run. Compilation time
and memory are unknown. This exceeds the two-leaf allowance.

## Private evidence and limits

`build/continuation-1229/reborn-meta/README.md` records the offline recipe.
`audit/units.tsv` gives every version, checksum, feature set and candidate.
`audit/pending.json` orders the remaining work. The plan check covered 51
external dependency references across 28 argument lists. The final
`rustc --print=cfg @kernel.rsp` reported Linux x86-64 and only `sky`.
This checks options without resolving the eight missing direct inputs.

The seven measured probes used 2.869503 CPU seconds in total, with a
maximum of 0.789663 per probe. `costs.jsonl` records child processes,
excluding the launcher. No 21-second leaf, dependency compilation, host
build script, macro, link or game ran. No shared cache edits, Android,
device or release checks. Live release state was not queried.
