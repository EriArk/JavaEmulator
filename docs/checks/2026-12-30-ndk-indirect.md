# Final links through CMake and rustc, 30 December 2026

Local work for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
The isolated portable and joint build recipes now require **17** Android
library records. The [14 direct links](2026-12-30-ndk-links.md) retain
their original path. The three remaining links go through a
[driver launcher](../../tools/portable-distribution/indirect.py).
WP7 is Java only and Siemens has a separate cross-build. This change
does not add platforms to the public package.

## What to check on a real builder

* Bada OSP uses the Ninja [CXX_LINKER_LAUNCHER property](https://cmake.org/cmake/help/v3.22/prop_tgt/LANG_LINKER_LAUNCHER.html)
  on the shared target only. The four expected archives are OSP, Dynarmic,
  mcl and fmt. OSP and Dynarmic must contribute objects.
* Pocket PC and Gizmondo set the linker for the final Cargo target only.
  Check the SkyEmu input, which can arrive through the pocket-cpu crate,
  plus the Pocket PC tracker library. Keep Cargo and toolchain inputs
  distinct. Inspect their pinned sources and notices alongside the trace.
* A ThinLTO build can give LLD a temporary rlib containing only native
  objects. Before rustc removes it the launcher requires one original rlib
  at the expected location, unique names and matching bytes for every
  temporary member. The record contains both archive hashes.
* The driver, unstripped library, input to strip, final bytes and downloaded
  package must agree. Review rejected paths and omitted inputs at source.
  The trace reports objects selected before section removal. It cannot
  account for all code folded into objects by LTO, headers or compiler
  generation. The receipt is one part of the review of corresponding
  source and licensing. It does not establish distribution rights.

## Local evidence and limits

Linux x86-64 only. The isolated work folder was
`build/continuation-1229/indirect`. CMake 3.28.3 and Ninja configured
the real OSP target with Android variables and a host compiler. The last
command was exercised separately with Clang and LLD 17, a startup object,
four tiny archives and no Android system libraries. The control and
traced library had identical stripped bytes. Rust and Cargo 1.91.1 built
two miniature frozen cdylibs using ThinLTO and single codegen units. A
third case moved both native objects into a dependency. The initial
capture rejected the temporary rlib. After adding the origin check both
`fmt.o` and `mcl.o` matched their originals before cleanup. The test
used host binaries, a simulated NDK layout, GNU ar and strip.

| Host fixture | Result of host(4) | Stripped SHA-256 |
| --- | ---: | --- |
| CMake | 17 | `2b5cadf9c9b3ba91422e217608a7556d4862037d30584e5ce26910d267b733b4` |
| Pocket PC layout | 20 | `ef0ecf7973e6d55b826196ab2f034dfeb6385d2ed5807c0bd1c01d9bd783a260` |
| Gizmondo layout | 8 | `2f2fb9d93eea40195d634f50bb80482aff2f411e11c019455055c1f4b42afe8c` |
| Nested dependency | 20 | `062dfe4d6514497df2bf90961c9abf6262aa70a812d35d92489c0e98e98bdb82` |

`pack.log` records the package comparisons and refusal of altered bytes.
The Python checks covered 16 link cases across development, with five
affected cases checked after the last changes, a source selection check
and three targeted local joint transport cases. These include substituted
members, ambiguous origins, an incomplete report and changed package data.
The transport used a fixture. A separate LLD 17 experiment with
`--whole-archive` traced a member missing from archive statistics and was
rejected. Keep such discrepancies visible when checking r28c.

No real NDK, complete engine link, Gradle, remote run, Windows verification,
APK installation, gameplay, device check, signing or release in this pass.
