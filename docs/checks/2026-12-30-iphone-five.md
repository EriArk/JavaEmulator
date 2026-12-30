# Five optional iPhone credits in the 16 KiB candidate, 30 December 2026

Linux host check for #161 on top of `563869d4`. The [assembler](../../tools/remote-build/prepare_platform.py)
uses the existing `--iphone-credits BUNDLE` with `--iphone-candidate`.
The [builder command](../../engines/iphone/README.md#optional-native-credits-for-the-16-kib-candidate)
and the [two-file bundle](2026-12-30-iphone-credits.md) stay the same.
Only miniature private ZIP pairs were written.

## Selection and verification

The [selector](../../tools/remote-build/iphone_candidate.py) retains the stage,
native, checkout and source checks. The original 14-file recipe still has SHA-256
`8710ac0e01c63bef9bdf9f1192c7e332111b53b036d6528c74e4fe0e8e171203`.
Without the flag, selection neither runs the extractor nor adds credit assets
or optional source tools.

With the flag, [credits.py](../../tools/iphone-probe/credits.py) accepts exactly
the original SDL 2.26.4 and OpenAL Soft 1.22.2 files. The selector calls
[bindings_notices.originals](../../tools/iphone-probe/bindings_notices.py)
on the candidate checkout and its Cargo archive directory. It recovers the
[three source ranges](2026-12-30-iphone-bindings.md#original-ranges-and-existing-coverage)
in memory from `khronos_api-3.1.0.crate` and `gl_generator-0.14.0.crate`.
Both archives already belong in `supplements/iphone-16k/cargo/`. The assembler
takes no loose GL text files and writes nothing to the stage or bundle.

The five new members of `platform-inputs.zip` live under
`build/iphone/assets/licenses/iphone/`. Selection rejects case-insensitive
collisions with merged inputs and checks the complete path and digest set.

| Member | Bytes | SHA-256 |
| --- | ---: | --- |
| `SDL-yuv2rgb.txt` | 1,480 | `f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18` |
| `OpenAL-Soft-BSD-3Clause.txt` | 1,652 | `b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff` |
| `Khronos-GL-registry.txt` | 971 | `a09477db54103cef8f5c3bc9c6b4f64c746cd153c50160278f77c4a2a01bc681` |
| `gl-rs-2015.txt` | 621 | `7eb15307bafc2e83b48490a5a4f1024f860d00c98b173fb5b8fa11e4e6692a31` |
| `gl-rs-2015-2016.txt` | 626 | `b185f94aadadfc7d2ddcb32b94c39d84e38cbcef2d8b6ee603ad4d0072802d94` |

The source ZIP adds `supplements/iphone-16k/tools/iphone-probe/bindings_notices.py`
(SHA-256 `f81e1cedd54f1ab2d1faef277ba4e991fcb55f58e1b625c20f256ec02e328ccf`)
alongside the [previously pinned helper and notice list](2026-12-30-iphone-stage-credits.md#archive-checks).
`supplements/iphone-16k/inventory.json` records all five additions in `inputs`
and the three optional files in `sources`. The assembler verifies the written
input members before recording the input ZIP hash, then checks the written
sources and inventory before promoting the pair.

## Fixture results

All seven selected [candidate tests](../../tools/remote-build/test_prepare_platform.py)
passed on Python 3.12.3. The unit tests supply inert extractor results and check
the call arguments, opt-in boundary, stage and native gates, bundle membership,
five name collisions and missing, altered or extra credits. Omitting or changing
each of the eight optional ZIP members blocked promotion in all 16 cases.

A separate fixture used the real extractor, nine pinned Cargo inputs, both
binding scripts, the original two crates and the actual recipe files. It
compared the extracted ZIP bytes with the retained independent GL references
and the two native files with both their checkout originals and the bundle.
The two crates and nested fixture supplement stayed byte-identical between runs.
Both inventory maps and the recorded input ZIP hash matched the written files.

| Fixture ZIP | Entries without → with | Earlier members changed | SHA-256 with credits in this run |
| --- | --- | --- | --- |
| `platform-inputs.zip` | 9 → 14 | None | `5ec3ab4dcaf7867fb1606e561e92daa2632c979dc07a99585d819710aa61a1be` |
| `platform-sources.zip` | 22 → 25 | Only `inventory.json` | `5bdda7b1ad50f87e92d9991dd4a3b291c1293d262758e82368088c1e72617aa9` |

The fixture uses synthetic historical layers and ELF headers, a small
substitute checkout, Boost and board inputs, and stand-ins for Java and native
checks. Only the fixture limits Cargo archive enumeration to the two crates.
Nested ZIP timestamps can vary. Compare member bytes across runs.
No full historical pair, complete checkout digest, build, APK, device, UI,
network or distribution check ran. Existing packages and earlier evidence
were left in place.

## Reproduce locally

From the repository root after Godot exits, use a fresh private directory.
The retained driver and its independent GL references are local evidence.
`selection.log`, `verification.log`, `recipe.sha256`, `real-comparison.json`
and `fixture-only/{without,with}` are under `$e`.

```bash
set -e
umask 077
d=build/continuation-1229
source "$d/environment"
b=tools/remote-build
e="$d/iphone-five"
run="$(mktemp -d "$e/run-XXXXXX")"
export TMPDIR="$PWD/$run"
python3 -B "$d/gentle.py" python3 -B "$b/test_prepare_platform.py" -v \
    IphoneCandidateTest.test_credit_pair \
    IphoneCandidateTest.test_binding_credits_must_come_from_the_extractor_and_match_all_pins \
    IphoneCandidateTest.test_credits_cannot_bypass_stage_or_replace_a_layer \
    IphoneCandidateTest.test_separate_pair_after_last_overlay_and_exact_source_inventory
python3 -B "$d/gentle.py" python3 -B "$b/test_prepare_platform.py" -v \
    IphoneCandidateTest.test_changed_credit_inputs_or_recipe \
    IphoneCandidateTest.test_written_credit_members_checked_before_promotion \
    IphoneCandidateTest.test_credits_require_candidate_before_archive_access
cp "$e/real_five.py" "$run/"
PYTHONPATH="$b" python3 -B "$d/gentle.py" python3 -B "$run/real_five.py" \
    "$d/iphone-AAA8/with-audio-iAdL/touchHLE" "$d/iphone-credits/bundle" \
    build/continuation-iphone-cargo/archives "$d/iphone-bindings/originals"
```
