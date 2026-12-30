# Optional credits in the iPhone candidate pair, 30 December 2026

Local Linux check for #161 on top of `6bc43d2c`. The [assembler](../../tools/remote-build/prepare_platform.py)
accepts `--iphone-credits BUNDLE` only alongside `--iphone-candidate`.
The [builder instructions](../../engines/iphone/README.md#optional-native-credits-for-the-16-kib-candidate)
show the opt-in command. Only small fixture ZIPs were produced here.

## Archive checks

The [selector](../../tools/remote-build/iphone_candidate.py) checks the
same historical reference, exact stage, native pair, patched checkout,
templates, Boost, Cargo archives and 14-file recipe as before. The recipe
digest remains `8710ac0e01c63bef9bdf9f1192c7e332111b53b036d6528c74e4fe0e8e171203`.
Neither the historical path nor the candidate without credits requires
the new bundle. The stage must still exclude both credit files.

For the opt-in path the selector pins two additional source files and
uses [verified_inputs](../../tools/iphone-probe/credits.py#L58-L65)
against the fully merged inputs. It rejects case-insensitive collisions,
checks the exact two output paths and digests, and passes the verified
bytes to the writer. The inventory lists all four additions under its
existing `inputs` and `sources` maps. The written input ZIP is checked
before its hash enters `supplements/iphone-16k/inventory.json`. The written
source ZIP, including that inventory, is checked before promotion.

| ZIP and member | SHA-256 |
| --- | --- |
| Inputs · `build/iphone/assets/licenses/iphone/SDL-yuv2rgb.txt` | `f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18` |
| Inputs · `build/iphone/assets/licenses/iphone/OpenAL-Soft-BSD-3Clause.txt` | `b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff` |
| Sources · `supplements/iphone-16k/tools/iphone-probe/credits.py` | `123d79bee6e2f3dc37d5f36c905b115150318c0a2a0b24f8433e856062ec135a` |
| Sources · `supplements/iphone-16k/tools/iphone-probe/notice-inputs.sha256` | `8eadddb05c97dc5da71b66fece0aca5e36963af79a04ff947974c1ff0100e906` |

## Evidence

All ten [IphoneCandidateTest cases](../../tools/remote-build/test_prepare_platform.py#L184)
passed on Python 3.12.3. Five new tests cover the CLI dependency before
archive access, the exact delta, stage and native failures, collisions,
changed or missing files, extra helper output, and deletion or alteration
of each of the four members during writing. The other five exercise the
existing candidate checks. The wider platform suite was not rerun.

A separate fixture used the two [original credit texts](2026-12-30-iphone-credits.md#inputs-and-results)
from `iphone-AAA8/with-audio-iAdL/touchHLE` and the retained
`iphone-credits/bundle`, both under `build/continuation-1229/`. SDL 2.26.4
`vendor/SDL/src/video/yuv2rgb/LICENSE` (1,480 bytes) and OpenAL Soft
1.22.2 `vendor/openal-soft/BSD-3Clause` (1,652 bytes) matched the ZIP
entries byte for byte. The real 14 recipe files and the two new source
files matched their pins. A miniature nested source ZIP included both
originals and stayed unchanged between the two runs.

| Fixture | Members before → after | Changes to earlier members | Opt-in ZIP SHA-256 for this run |
| --- | --- | --- | --- |
| Inputs | 9 → 11 | None | `5a5534d6b731f7de0318b7d4653d3d736c877187defea37adbaa2da2450534ec` |
| Sources | 22 → 24 | Only `inventory.json` | `61bdd133e3c6103c4ec83ae862408464f300755cde25c8f7babe72f1b34d14f4` |

The private evidence directory is `build/continuation-1229/iphone-stage-credits/`.
It contains `candidate-tests.log`, `real_pair.py`, `real-comparison.json`
and `fixture-only/{without,with}`. The fixture uses two generated historical
layers, synthetic ELF headers and a small substitute checkout, dependency
cache and board kit. Java and native validators use stand-ins. The nested
ZIP carries fixture timestamps, so compare member bytes and the inventory
across runs. These pairs are unsuitable for installation or distribution.

## Reproduce

Use a quiet Linux host with Godot closed. The second command uses the
retained local comparison script. Copy it to a fresh run directory to
keep earlier evidence intact.

```bash
set -e
umask 077
d=build/continuation-1229
source "$d/environment"
p=tools/remote-build
e="$d/iphone-stage-credits"
run="$(mktemp -d "$e/run-XXXXXX")"
export TMPDIR="$PWD/$run"
python3 -B "$d/gentle.py" python3 -B "$p/test_prepare_platform.py" -v IphoneCandidateTest
cp "$e/real_pair.py" "$run/"
PYTHONPATH="$p" python3 -B "$d/gentle.py" python3 -B "$run/real_pair.py" \
    "$d/iphone-AAA8/with-audio-iAdL/touchHLE" "$d/iphone-credits/bundle"
```

No real historical archive, full checkout digest, native link, SDK, APK,
device, in-app dialog or live release was checked. No existing pair changed.
The [source and notice review](2026-12-30-iphone-notices.md) remains
separate from any distribution decision.
