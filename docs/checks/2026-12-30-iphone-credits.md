# Native iPhone credit bundle, 30 December 2026

Local Linux work for #161. The [two native credits](2026-12-30-iphone-notices.md#what-the-restored-notices-cover)
are available as separate, byte-exact files for a future 16 KiB build.
The [opt-in helper](../../tools/iphone-probe/credits.py) writes a new private
directory. The current candidate, archives and app are unchanged.

## Inputs and results

The source root was `build/continuation-1229/iphone-AAA8/with-audio-iAdL/touchHLE`,
the [repaired touchHLE 0.3.0 checkout](2026-12-30-iphone-audio-build.md)
based on `8eb3418b3343bc1e3d1a330b55cb1d708a015721`.
The helper reads only the two source texts below against the existing
[notice pins](../../tools/iphone-probe/notice-inputs.sha256#L30-L47).

| Component and source path | Local filename | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| SDL 2.26.4, `vendor/SDL/src/video/yuv2rgb/LICENSE` | `SDL-yuv2rgb.txt` | 1,480 | `f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18` |
| OpenAL Soft 1.22.2, `vendor/openal-soft/BSD-3Clause` | `OpenAL-Soft-BSD-3Clause.txt` | 1,652 | `b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff` |

The originals are readable in `build/continuation-1229/iphone-credits/bundle/`.
Creation used [offline.fresh](../../engines/iphone/offline.py#L37-L46) and
checked the written files before promoting the directory. A new process
verified both files. Both direct `cmp` comparisons passed. The two command
logs match at SHA-256
`e05e6889ebc356e2379ced1ddd06d42eb9955777737b4829487d469fb30f1762`.
Paths printed in those logs are proposed archive names.

## Reproduction

Python 3.12.3 on Linux. Run each short command when Godot is closed.
Use a fresh destination for creation. To verify the existing bundle alone,
set `bundle="$e/bundle"` and run just the verification command.

```bash
set -e
umask 077
d=build/continuation-1229
source "$d/environment"
s="$d/iphone-AAA8/with-audio-iAdL/touchHLE"
e="$d/iphone-credits"
p=tools/iphone-probe
mkdir -p "$e"
export TMPDIR="$PWD/$e"
bundle="$(mktemp -d "$e/run-XXXXXX")/bundle"
python3 -B "$d/gentle.py" python3 -B "$p/credits.py" create "$s" "$bundle"
python3 -B "$d/gentle.py" python3 -B "$p/credits.py" verify "$s" "$bundle"
python3 -B "$d/gentle.py" python3 -B "$p/test_credits.py" -v
```

All five [regression tests](../../tools/iphone-probe/test_credits.py) passed.
They used synthetic bytes with CRLF, UTF-8 and a missing final newline.
They checked missing, changed, linked and extra entries, duplicate and
missing pins, case-insensitive collisions, failed readback, occupied
destinations and isolation from the checkout and stage. A tiny ZIP used
the real platform writer and iPhone inventory recorder. The old member
list rejected the additions in both the stage and the written ZIP.
The local logs are `tests.log`, `create.log` and `verify.log` under `$e`.

## Packaging handoff

The [resource check](../../engines/iphone/offline.py#L110-L135) pins 41
non-native inputs. The [stage check](../../engines/iphone/tests/check_sdl_rebuild.py#L36-L65)
requires the same file set and permits changes only to the two native
outputs and patched defaults. The [candidate selector](../../tools/remote-build/iphone_candidate.py#L66-L94)
rejects unrecognized paths before copying. Keep the bundle separate.

* A future [assembler option](../../tools/remote-build/prepare_platform.py#L117-L160)
  should require an explicit iPhone candidate and keep the existing default.
  After [select](../../tools/remote-build/iphone_candidate.py#L95-L124)
  completes its checks, `credits.verified_inputs(checkout, bundle, inputs)`
  returns two checked byte values under `build/iphone/assets/licenses/iphone/`.
  Pass the merged input map for collision detection. The existing
  [writer](../../tools/remote-build/prepare_platform.py#L96-L105) accepts
  these bytes. Add their hashes to `review['inputs']` before
  [record](../../tools/remote-build/iphone_candidate.py#L142-L146) so its
  exact written-member check still applies. Cover this opt-in branch in
  [the assembly tests](../../tools/remote-build/test_prepare_platform.py#L184).
* For that option include and pin `tools/iphone-probe/credits.py`
  (`123d79bee6e2f3dc37d5f36c905b115150318c0a2a0b24f8433e856062ec135a`)
  and `tools/iphone-probe/notice-inputs.sha256`
  (`8eadddb05c97dc5da71b66fece0aca5e36963af79a04ff947974c1ff0100e906`)
  in the source supplement and its inventory. The existing 14-file recipe
  already carries `offline.py` and `cargo_cache.py`. Keep its digest intact.
* The [bridge](../../engines/iphone/bridge/build.gradle#L6) uses
  `build/iphone/assets`. [About](../../app/src/main/java/ru/playsoftware/j2meloader/info/AboutDialogFragment.java#L36-L38)
  opens [Licenses](../../app/src/main/java/ru/playsoftware/j2meloader/info/LicensesDialogFragment.java#L35-L40),
  which renders only [licenses.html](../../app/src/main/assets/licenses.html).
  [IphoneActivity](../../engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java#L63)
  supplies the game path. In the checkout, `src/lib.rs:176–177,201–218`
  separates the copyright command and app picker from direct game launch.
  For in-app access the dialog would need to expose the two optional
  `licenses/iphone/` files as plain text when present. No UI change was made.

This check did not rerun the dependency inventory or confirm the full
checkout hash, actual linkage, APK contents, in-app visibility or rights
to distribute. No native build, SDK, network, device or release check ran.
