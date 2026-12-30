# iPhone ARM64 binding notices and mcl, 30 December 2026

Private Linux source check for #161, following the [notice inventory](2026-12-30-iphone-notices.md)
and [candidate credit check](2026-12-30-iphone-stage-credits.md). **The GL registry
credit and two distinct gl-rs headers are absent from the reviewed notice inputs.**
The [extractor](../../tools/iphone-probe/bindings_notices.py) recovered all three
in `build/continuation-1229/iphone-bindings/originals/`. The existing mcl summary
already preserves the author, year and terms. No additional mcl output was made.

## Where the bindings go

Paths refer to `build/continuation-1229/iphone-AAA8/with-audio-iAdL/touchHLE`,
the [repaired touchHLE 0.3.0 checkout](2026-12-30-iphone-audio-build.md) based on
`8eb3418b3343bc1e3d1a330b55cb1d708a015721`, or to the named crate root.
The [16 KiB recipe](../../engines/iphone/build-core.sh#L27-L29) targets
`aarch64-linux-android` with defaults off and static OpenAL. The paths below
follow source statements. No bindings were generated in this check.

* `Cargo.toml:23,38,73–74,89` and `src/gles/gl_bindings/Cargo.toml:15–16`
  put `touchHLE_gl_bindings` on the library path and `gl_generator` on the
  build path. See `Cargo.lock:1048–1052,368–376,444–447`.
* `src/gles/gl_bindings/build.rs:11–29,31–54` uses `GlobalGenerator` for
  GL 2.1 Compatibility and GLES 1.1 Core. Both disable fallbacks. The six
  and eleven requested extensions respectively include no ANGLE names.
  `gl_generator-0.14.0/registry/mod.rs:149–160,165–170` selects `GL_XML`
  for both APIs. `khronos_api-3.1.0/src/lib.rs:20–21` embeds `api/xml/gl.xml`.
* `gl_generator-0.14.0/registry/parse.rs:308–309` skips the registry's
  `<comment>` element and types. The only such element spans XML lines 3–25.
  `generators/global_gen.rs:21–54,85–98` writes imports first and delegates
  type generation to `generators/mod.rs:70–84`. This writes the literal
  `generators/templates/types/gl.rs` template. It contains no copyright
  header. The Rust source headers themselves are outside the emitted strings.
* `src/gles/gl_bindings/lib.rs:13–20` includes `$OUT_DIR/gl21compat.rs` and
  `$OUT_DIR/gles11.rs` in the binding crate. `src/lib.rs:41` and
  `src/gles.rs:66–76,92,118–119` connect both backends. The native path
  loads GLES functions at `src/gles/gles1_native.rs:15–16,68,90`. The GL
  backend loads GL functions and uses GLES constants at
  `src/gles/gles1_on_gl2.rs:24–26,434,454`. This establishes a path from
  generator inputs into target source without assuming a runtime selection.

## Original ranges and existing coverage

The [Cargo pins](../../tools/iphone-probe/cargo-inputs.sha256) cover the lock
and eight other Cargo inputs. The [notice pins](../../tools/iphone-probe/notice-inputs.sha256#L16-L17)
cover the binding build script and library. Only two local archives under
`build/continuation-iphone-cargo/archives/` were needed. Both matched the lock.

| Crate and archive stem | SHA-256 of .crate | SHA-256 of source member |
| --- | --- | --- |
| `khronos_api-3.1.0` | `e2db585e1d738fc771bf08a151420d3ed193d9d895a36df7f6f8a9456b911ddc` | `api/xml/gl.xml` · `7dae830ddacefd2af92aef2b438ff89f90fb5496f596dec8282b212eb4fc51e3` |
| `gl_generator-0.14.0` | `1a95dfc23a2b4a9a2f5ab41d194f8bfda3cabec42af4e39f08c339eb2a0c124d` | `generators/global_gen.rs` · `1696013af16bb92a3fa7cf3802a57ec6f7ba460322ede33aa2af30fc9911bd98` |
| `gl_generator-0.14.0` | Same archive | `registry/mod.rs` · `84eed5c113b322e5267b2b130987e6bb726b4e7c38ce50292cd6cc57b8e06994` |

Each file below is one contiguous slice. Byte offsets start at zero and exclude
the end offset. XML tags are outside the range. The provenance paragraph,
Rust comment markers, indentation and final line feeds are preserved.

| Private output | Source lines | Byte range | Bytes | SHA-256 of output |
| --- | --- | --- | ---: | --- |
| `Khronos-GL-registry.txt` | `api/xml/gl.xml:4–24` | `[64,1035)` | 971 | `a09477db54103cef8f5c3bc9c6b4f64c746cd153c50160278f77c4a2a01bc681` |
| `gl-rs-2015.txt` | `generators/global_gen.rs:1–13` | `[0,621)` | 621 | `7eb15307bafc2e83b48490a5a4f1024f860d00c98b173fb5b8fa11e4e6692a31` |
| `gl-rs-2015-2016.txt` | `registry/mod.rs:1–13` | `[0,626)` | 626 | `b185f94aadadfc7d2ddcb32b94c39d84e38cbcef2d8b6ee603ad4d0072802d94` |

The first identifies The Khronos Group Inc. for 2013–2018. The other two
identify Brendan Zabarauskas and the gl-rs developers with different years.
The 2015 bytes also start `gl_generator`'s `lib.rs`, `generators/mod.rs`,
`registry/parse.rs` and `khronos_api`'s `src/lib.rs`. Both manifests declare
Apache-2.0 at `Cargo.toml:23` and `:24` respectively. These are inline notices.

The root `build.rs:24–61` excludes build and dev edges and skips internal
packages when preparing `$OUT_DIR/rust_dependencies.txt`. In the prior
`iphone-notices/review/inventory.json` (SHA-256
`c0dfea876c0b3865a7644aae75fd5f88b1e8bcd90ca2fdb45b0784a771abb874`)
both packages have ARM64 role `other` and no generator row. The default
metadata query and ARM64 build have different feature selections.
`src/licenses.rs:44,52,209–214,280–283` includes the root build's Rust and
Dynarmic summaries. `src/lib.rs:176–178` calls that text path for `--copyright`.

None of the three slices or the literal names `Khronos`, `gl-rs` and
`Zabarauskas` occurred in the 12 pinned restored texts, the [two optional
credits](2026-12-30-iphone-credits.md), `src/licenses.rs`, Dynarmic's README
and license, `vendor/PVRTDecompress/LICENSE.md`, the 90 modeled author lists
or `app/src/main/assets/licenses/Apache-2.0.txt`. The [candidate selector](../../tools/remote-build/iphone_candidate.py#L106-L147)
retains both original crates in `supplements/iphone-16k/cargo/` and the
[locked Beta 1 source ZIP](../../tools/remote-build/platform-archives.sha256#L2)
under `supplements/`. Its optional asset pins still cover only SDL and OpenAL.
Keep the three private extracts separate from both existing sets.

## Dynarmic and target mcl

`src/cpu/dynarmic_wrapper/build.rs:15–16,38–41,108–115` selects the A32 guest
frontend, bundled externals and static mcl before the x86-64 condition.
Under `vendor/dynarmic/`, `externals/CMakeLists.txt:42–54` adds mcl if its
target is absent and selects oaknut for ARM64. `src/dynarmic/CMakeLists.txt:340–344,504–508`
links `merry::mcl` and includes `backend/arm64/a32_jitstate.cpp`. Lines 8–9
and 21–27 of that file use `mcl/bit/bit_field.hpp` and its `get_bit` at line 111.

`externals/mcl/CMakeLists.txt:4` identifies 0.1.12. All 56 files in
`externals/mcl/src/CMakeLists.txt:1–58`, including `assert.cpp`, have identical
first three lines identifying merryhime, 2022 and MIT. Their common three-line
SHA-256 is `22a193c0bf267e280459f4e9062d55d9c33c18a5c588aebf4f4fbbb85c0e7265`.

* `README.md:296–321` groups mcl and oaknut. Lines 299–319, bytes
  `[10825,11909)`, equal `externals/oaknut/LICENSE` exactly, 1,084 bytes.
  The only difference from `externals/mcl/LICENSE` is the 18-byte URL suffix
  on line 3. Both end in LF. See the [README](../../tools/iphone-probe/notice-inputs.sha256#L35)
  and [two original hashes](../../tools/iphone-probe/notice-inputs.sha256#L41-L42).
* Modeling the root `build.rs:67–85` transformations on the pinned README
  and `LICENSE.txt` gave `$OUT_DIR/dynarmic_license.txt` of 11,356 bytes,
  SHA-256 `6c622b377c92c4ff26bf7b96bd1baa2ab8b60ee84f2b89e81dcbfc069edc1abc`.
  The full oaknut form occurs once at offset 4,611. The exact 1,066-byte
  mcl form (SHA-256 `63343a4ec1a8ae9a0183dafe2663c1ea5a95eb583c1447ec2e93c9c9f02817ee`)
  survives separately in `touchHLE/vendor/dynarmic/externals/mcl/LICENSE` in
  the Beta 1 source layout. The [Dynarmic patch](../../engines/iphone/dynarmic.patch)
  leaves it unchanged. The checkout matched the previously retained copy under
  `iphone-notices/review/source/vendor/dynarmic/externals/mcl/LICENSE`.

## Reproduce offline

Python 3.12.3 on Linux. Run from the project root after Godot exits, with the
original local inputs in place and a fresh destination each time.

```bash
set -e
umask 077
d=build/continuation-1229
source "$d/environment"
s="$d/iphone-AAA8/with-audio-iAdL/touchHLE"
c=build/continuation-iphone-cargo
p=tools/iphone-probe
e="$d/iphone-bindings"
mkdir -p "$e"
out="$(mktemp -d "$e/run-XXXXXX")/originals"
python3 -B "$d/gentle.py" python3 -B "$p/bindings_notices.py" "$s" "$c/archives" "$out"
TMPDIR="$PWD/$e" python3 -B "$d/gentle.py" python3 -B "$p/test_bindings_notices.py" -v
```

The real outputs matched an independent line-based comparison against
`$c/frozen/crates/<crate stem>/<member>`. All five [fixture tests](../../tools/iphone-probe/test_bindings_notices.py)
passed, covering exact ranges, changed pins and inputs, missing and linked
members, incomplete output prevention and destination isolation. See
`locators.log`, `target.log`, `originals.sha256`, `comparison.log` and
`tests.log` under `$e`. This check reused the earlier inventory and did
not rehash the full checkout or source ZIP. No Cargo invocation, compiler,
SDK, APK, device, network or UI check ran. This source evidence establishes
neither linked contents nor distribution rights.
