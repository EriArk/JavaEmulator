# Pocket PC and Gizmondo kernel type checks, 30 December 2026

Linux x86-64 only, #66, #84 and #161. Shared `main` at `fce6bcbd5391`
with the pending [Dock Push change](2026-12-30-wince-title.md#input-failure).
**Pocket PC passed. The Reborn kernel remains unverified.**

| Portable library | Changed dispatch sites in `src/lib.rs` | Result |
| --- | --- | --- |
| PocketHLE 0.3.2, `25d13039d8f0ad3755b441215745a53e382edb1b` | 2723 | Exit 0, no diagnostics. All 16 Rust inputs in dep-info match the previous kernel's module list. |
| PocketHLE Reborn 0.4.9, `d243f1da20c5e4b382b2b2cc84af5d832f9b60ba` | 5545 and 5555 | Exit 1, 30 errors and one warning. No metadata emitted. The compiler listed 55 Rust files and 14 TTFs in dep-info. |

Pocket PC produced `pc/libpocket_kernel.rmeta` (709,780 bytes, SHA-256
`2242e79b259fb402fc93d4fe9bb71e34150c48fa4138ac3dc3d833c8fa644335`).
This closes the whole-library type check left open by the
[earlier rlib timeout](2026-12-30-wince-title.md#what-ran).
The checks requested only metadata and dependency lists. No Cargo, dependency
builds, code generation, linking or guest runs. The full WinCeDispatcher,
Emulator, Android, device behavior and live release state were outside scope.

## Inputs and fingerprints

Used the existing Linux workspaces `pc-1` and `giz-1` in
`build/continuation-wince`. Their kernel sources, manifests and input fonts
matched the corresponding `restore-{pc,giz}3/hle` copies. This preserves
the [clock and menu changes](../../engines/wince-portable/workspace.py).
Only `src/lib.rs` came from each prior `wince-title/loop-*/overlay`.
The only differences from the prepared library roots were the
[generated helper](../../engines/wince-portable/prepare.py) `arm_key_result`
and its calls at the lines above. The updated files have these SHA-256 digests.

- PC — `0ab5fedda4f57f7577cd928d888e4d85eeaa4c05cd31996cec07db8f5382704c`
- Reborn — `049605b306e29bb13be64e38d090f73953c2a393df299623943788ca05d3e9dd`

The cached compiler's `-vV` matched the target record for rustc 1.91.1
(`ed61e7d7e242494fb7057f2657300d9e77bb4fcb`, LLVM 21.1.2,
`x86_64-unknown-linux-gnu`). Both library roots use Rust 2021 and only
`feature="sky"`. The prior Dock Push CPU archives have the same `lib.rmeta`
members as the corresponding Cargo archives. Their CPU features were
`default,sky` and `default,sky,sky-reborn` respectively.

The previous Pocket PC kernel fingerprint was
`target/debug/.fingerprint/pocket-kernel-f28f782f4da83eb9/lib-pocket_kernel`
with value `4024fa6983a3573e`. Its JSON had SHA-256
`2349f88cc855e54c86d8afb123a7bd999b796623c1928c9bd44f3299503cb5fe`.
All ten direct dependency fingerprints matched the little-endian values in
its `deps` array. The previous kernel itself was never passed to rustc.
Direct rustc created no new Cargo fingerprint. Shared dependency versions
were `anyhow` 1.0.102, `bytemuck` 1.25.0, `byteorder` 1.5.0, `indexmap`
2.14.0, `log` 0.4.29, `rmp3` 0.3.1 and `thiserror` 1.0.69.
Each profile used its own CPU and PE pair at the kernel version.
Reborn also used `libc` 0.2.186.

## Reborn dependency gap

There was no Reborn kernel fingerprint in the Linux target. Of 18 direct
Linux dependencies in the [portable lock](../../engines/wince-portable/giz.lock)
and prepared manifest, 11 had an rlib at the locked version. Only 10 of
those covered the requested features. The first attempt included the only
cached `flate2` 1.1.9 (`91662282879d0776`, `rust_backend`). Reborn
requires `zlib-rs`, absent from that fingerprint. No compiled `zlib-rs`
0.6.8 was present either. The four-second wrapper stopped that attempt
with exit 75 before rustc finished. The final command omitted the
incompatible `flate2` and used only the ten matching direct inputs.

The seven remaining packages had matching source archive checksums but no
compiled rlib, rmeta or library fingerprint in the WinCE target. The compiler
reported unresolved references to `ab_glyph` 0.2.32, `quick-xml` 0.39.3,
`serde` 1.0.228, `serde_json` 1.0.149, `sha1` 0.11.0 and
`ttf-parser` 0.25.1. The manifest also declares `png` 0.17.16.
The portable menu omits the logo decoder, so this run gave no missing
`png` diagnostic.

The final compiler run reported seven E0432 and twenty E0433 errors
across those six names and `flate2`, plus three missing `serde` attributes.
The warning was unused `height` in `src/shell_menu.rs:80`. No diagnostic
cited `src/lib.rs`. Missing dependencies prevent a conclusion about the
changed static and runtime thunk paths. A complete check needs compatible
compiled dependencies, including the right compression backend. No stand-ins
were used. The two Reborn dependency lists agreed. Of the 60 Rust files
staged, the compiler excluded four Windows modules and `heap_virtual_tests.rs`.

The cache finding concerns the prior WinCE inputs. A wider filename search
under `build` hit unreadable directories and the short time limit. It does
not establish absence elsewhere on this workstation.

## Offline reproduction

Run in Bash at the checkout root with the same private inputs and no
other rustc job. The original output directory was
`build/continuation-1229/wince-kernel`. The commands below use a fresh
subdirectory. The second command is expected to fail on this cache.
Only the final Reborn rustc command used the longer wrapper (below 68 °C
to start or resume, one core, 21-second budget) after the shorter limit
was exhausted. Incremental compilation was off.

```bash
set -eo pipefail
d=build/continuation-1229
source "$d/environment"
umask 077
W="$PWD/build/continuation-wince"
T="$PWD/$d/wince-title"
K=$(mktemp -d "$PWD/$d/wince-kernel/repro-XXXXXX")
deps="$W/target/debug/deps"
export TMPDIR="$K" RAYON_NUM_THREADS=1 CARGO_INCREMENTAL=0
kernel_leaf() { python3 -B "$d/gentle.py" taskset -c 6 "$@"; }

for p in pc giz; do
    base="$W/$p-1/crates/pocket-kernel"
    out="$K/$p"
    mkdir "$out"
    kernel_leaf cp -R "$base/src" "$base/Cargo.toml" "$W/$p-1/LICENSE-MIT" "$out/"
    kernel_leaf cp "$T/loop-$p/overlay/crates/pocket-kernel/src/lib.rs" "$out/src/"
    unix=()
    compression=()
    dest="$out"
    if [[ $p == pc ]]; then
        runner=(python3 -B "$d/gentle.py" taskset -c 6)
        compression=(--extern flate2="$deps/libflate2-91662282879d0776.rlib")
        cpu=8b30499c4f60398b
        pe=87e233eec1d39892
        cfg='cfg(feature, values("audio-cpal", "default", "sky"))'
    else
        mkdir -p "$out/assets/fonts"
        kernel_leaf cp "$base"/assets/fonts/*.ttf "$out/assets/fonts/"
        dest="$K/giz-matched"
        mkdir "$dest"
        runner=(taskset -c 6 python3 -B "$d/leaf.py")
        cpu=5935e4edcb78f70c
        pe=68b4441627e454a0
        cfg='cfg(feature, values("audio-cpal", "default", "sky", "unicorn-tests"))'
        unix=(--extern libc="$deps/liblibc-ead54ea31095ca90.rlib")
    fi
    "${runner[@]}" "$W/tool/bin/rustc" --crate-name pocket_kernel --edition=2021 \
        --crate-type lib --emit=metadata,dep-info -Clinker-features=-lld -Ccodegen-units=1 \
        --cfg 'feature="sky"' --check-cfg 'cfg(docsrs,test)' --check-cfg "$cfg" \
        -Ldependency="$deps" \
        --extern anyhow="$deps/libanyhow-7980b3f5546a5f78.rlib" \
        --extern bytemuck="$deps/libbytemuck-fae68f3888c6cf47.rlib" \
        --extern byteorder="$deps/libbyteorder-905b7e8dfa5fb86e.rlib" \
        "${compression[@]}" --extern indexmap="$deps/libindexmap-2d822b3e0bdf9d37.rlib" \
        "${unix[@]}" --extern log="$deps/liblog-ccda2b9b3215e984.rlib" \
        --extern pocket_cpu="$T/libpocket_cpu-$cpu.rlib" \
        --extern pocket_pe="$deps/libpocket_pe-$pe.rlib" \
        --extern rmp3="$deps/librmp3-f7ffbe1255ad3b4e.rlib" \
        --extern thiserror="$deps/libthiserror-e4b97bb34c36aca7.rlib" \
        --out-dir "$dest" "$out/src/lib.rs"
done
```

The original short Reborn attempt used the Pocket PC runner and `compression`
array, keeping the Reborn CPU, PE, `libc` and feature declarations, with
`dest="$out"`. The private evidence directory retains the expanded
`{pc,giz,giz-matched}.command`, `.exit`, `.stdout` and `.stderr` files.
`giz-matched.stderr` records the final failure (SHA-256
`995e71f7e788a85d4c82ad1bf5662976b0fee399bc00081fceb2766a0bfa0096`).
See `compiler.log`, `inputs.log`,
`{pc,giz}.inputs.sha256`, `features.log`, `host_cache.log` and
`outcomes.log` for compiler identity, direct artifact hashes, feature
checks and the emitted file lists.
