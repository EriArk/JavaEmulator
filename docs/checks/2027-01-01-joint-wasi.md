# Joint source ZIP and the locked touchHLE WASI crate, 1 January 2027

Local Linux host checks for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
The [joint exporter](../../tools/portable-distribution/joint_sources.py) now
allows `+` only in this exact, case-sensitive member name.

```text
supplements/iphone-16k/cargo/wasi-0.11.1+wasi-snapshot-preview1.crate
```

The compressed crate itself is 28,477 bytes. Its Cargo.lock SHA-256 is
`ccf3ec651a847eb01de73ccad15eb7d99f80485de043efb2f370cd654f4ea44b`.
The exporter checks this digest when reading platform supplements and again
on output readback. Directory checks still inspect names and metadata only.

## Projection before editing

At `724b09ff`, [cargo_cache.packages](../../tools/iphone-probe/cargo_cache.py)
verified all [nine input pins](../../tools/iphone-probe/cargo-inputs.sha256)
in `build/continuation-1229/iphone-AAA8/with-audio-iAdL/touchHLE/`.
Cargo.lock lines 1125–1128 identify WASI. The names and checksums from
`archives()` matched the [frozen ledger](2026-12-30-iphone-cargo.md#reproduce-from-the-retained-cache)
for all 132 crates and the rust-sdl2 tarball.
Only the small WASI archive in `build/continuation-iphone-cargo/archives/`
was rehashed against the lock.

I ran [iphone_candidate.select](../../tools/remote-build/iphone_candidate.py)
for names with stand-ins for the native stage, full checkout hash and archive
checks. Adding the [three optional credit tools](2026-12-30-iphone-five.md)
and inventory name to the projection gave 154 additions. Exactly one had
`+`. The original `check_entries` rejected that regular member in a one-file
ZIP. With the change all 154 names passed.

## Host results

All 11 [module tests](../../tools/portable-distribution/test_joint_sources.py)
passed on Python 3.12.3 with the local edits on `192ad9f2`. The four new
tests cover a separate fixture ZIP pin, independent crate digest, near
misses, case collisions, wrong archive root and invalid ZIP metadata.
The current inventory test also rejects WASI as an unexpected addition.

```bash
source build/continuation-1229/environment
export TMPDIR="$PWD/build/continue-0101/joint-wasi"
mkdir -p "$TMPDIR"
(ulimit -v 450560 && cold_job python3 -B tools/portable-distribution/test_joint_sources.py -v)
```

Separate miniature `stage` and `verify` runs used the same test harness.
The control kept seven entries without WASI. A new fixture pin admitted
154 more members, with verified WASI bytes and 153 placeholders. All 161
output entries verified, the retained files matched and the superseded
ExEn archive stayed out. A same-size substitute failed both with a matching
input ZIP hash and with a matching output inventory. Local logs under
`$TMPDIR` include `before.log`, `tests-final.log`, `after.log` and `roundtrip.log`.

The [existing source pins](2026-12-30-joint-sources.md#input-evidence)
and counts (1,767 platform and 1,636 portable) are unchanged. Neither full
source ZIP nor any candidate was opened. A future platform ZIP needs separate
digest and count review, full export and readback. Android alignment and
Retroid checks of library, saves, launch, controls, audio and Show FPS
remain with the coordinator. No build, device or distribution result here.
