# WinCE font inputs, 30 December 2026

**Local Linux host evidence for #161.** The 14 TrueType files in the
[29 December kit](2026-12-29-wince-portable.md) can be reproduced by taking
unmodified files from Debian and Wine. The [source manifest](../../engines/wince-portable/sources.sha256)
places the 20 Reborn font files and two Wine inputs under Gizmondo. The selected Pocket PC source subset
has no TTF or SFD inputs. This review concerns only these font inputs.

## Source and license findings

[Reborn at d243f1d](https://github.com/guizmox/PocketHLE/blob/d243f1da20c5e4b382b2b2cc84af5d832f9b60ba/crates/pocket-kernel/src/text.rs#L69-L111)
uses `include_bytes!` for all 14 TTFs. Its optional `POCKETHLE_FONTS_DIR`
lookup leaves those bytes embedded in the compiled code. The
[font README](https://github.com/guizmox/PocketHLE/blob/d243f1da20c5e4b382b2b2cc84af5d832f9b60ba/crates/pocket-kernel/assets/fonts/README.txt)
names Debian and the moving Wine master branch. Use these fixed inputs instead.

| Origin | Exact correspondence in `giz/crates/pocket-kernel/assets/fonts/` |
| --- | --- |
| [Debian trixie package and SHA-256](https://packages.debian.org/trixie/all/fonts-liberation/download) | All 12 `usr/share/fonts/truetype/liberation/*.ttf` members keep their names. Mono, Sans and Serif each have Regular, Bold, Italic and Bold Italic. |
| [Wine 11.0 fonts](https://github.com/wine-mirror/wine/tree/wine-11.0/fonts) | `tahoma.ttf` and [tahoma.sfd](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/tahoma.sfd) match `WineTahoma.ttf` and `WineTahoma-Regular.sfd`. |
| Same Wine tag | `tahomabd.ttf` and [tahomabd.sfd](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/tahomabd.sfd) match `WineTahoma-Bold.ttf` and `WineTahoma-Bold.sfd`. |

**Liberation.** The package control fields identify `fonts-liberation`,
`1:2.1.5-3`, architecture `all`. The 1,475,396-byte archive matched Debian's
SHA-256 `3d5c47480067b9615f6bf9b0eda6eefcab9d837af609827015445e8e759b5b8c`.
The [Debian source record](https://packages.debian.org/source/trixie/fonts-liberation)
links the [source descriptor](https://deb.debian.org/debian/pool/main/f/fonts-liberation/fonts-liberation_2.1.5-3.dsc).
The Debian packaging archive matched the descriptor. Its `debian/install`
selects generated TTFs. The binary package copyright and TTFs identify
Google (2010), Red Hat (2012) and SIL OFL 1.1. `LICENSE-Liberation.txt`
matches the [2.1.5 upstream license](https://raw.githubusercontent.com/liberationfonts/liberation-fonts/2.1.5/LICENSE)
byte for byte. Preserve that license and the credits with each copy.
The [OFL conditions](https://openfontlicense.org/open-font-license-official-text/)
permit bundling unmodified fonts with software, prohibit standalone sale
and retain OFL for the fonts. Respect the reserved names Arimo, Tinos,
Cousine and Liberation on modification. The grant has no recompilation
condition.

**Wine Tahoma.** Both TTFs and both SFDs credit Larry Snyder (2004) and
Bitstream Vera Sans, Bitstream Inc. (2003). The font-specific grants in
TTF name ID 13 and SFD `LangName: 1033` expressly allow LGPL 2.1 **or later**.
The [Wine license](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/LICENSE)
agrees. `LICENSE-Wine-LGPL-2.1.txt` matches [COPYING.LIB](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/COPYING.LIB)
byte for byte. The additional Vera terms remain relevant. The
[GNOME Vera 1.10 archive](https://download.gnome.org/sources/ttf-bitstream-vera/1.10/)
matched its [published SHA-256](https://download.gnome.org/sources/ttf-bitstream-vera/1.10/ttf-bitstream-vera-1.10.tar.gz.sha256sum).
The complete grant between the Copyright and Copyright FAQ headings of
`COPYRIGHT.TXT` matches `LICENSE-Bitstream-Vera.txt` after whitespace
normalization. Retain copyright, trademark, permission text and disclaimer.
Observe the naming restriction on modified faces, the standalone sale
restriction and the limits on promotional use of names. The PostScript
names are `WineTahoma` and `WineTahomaBold`.

**Why use the original binaries.** The input target is the exact released
font bytes. Neither Reborn nor this check generates or converts them.
[Wine's font list](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/Makefile.in)
and [output_source_sfd](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/tools/makedep.c)
show the optional in-tree FontForge rule. It calls
[genttf.ff](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/genttf.ff)
with zero flags for these two faces. The script SHA-256 is
`9c5b09bf5d92f3e5b36d82707fd127125ab441901cd858f9518753e75067a2da`.
Reborn's README gives a shorter command. Neither recipe here establishes
a FontForge version that regenerates the published bytes. Recompiling
would test a different property. Preserve the matching SFDs and build
instructions regardless.

## Checks and reproduction

The [verifier](../../tools/wince-probe/fonts/verify.py) uses Python 3.11+
with the standard library including LZMA. It reads the existing source pins,
freezes the reviewed 20-file subset with a separate digest and checks
`text.rs` and its complete font include list. It opens only the pinned
Debian archive, streams its data members without extraction and runs no
package scripts. The [OpenType checks](../../tools/wince-probe/fonts/sfnt.py)
read the [name records](https://learn.microsoft.com/en-us/typography/opentype/spec/name)
of all 14 faces. The [Windows BMP character map](https://learn.microsoft.com/en-us/typography/opentype/spec/cmap)
and [horizontal advances](https://learn.microsoft.com/en-us/typography/opentype/spec/hmtx)
match the encoded [SFD](https://fontforge.org/docs/techref/sfdformat.html)
entries for 846 regular and 835 bold characters, including bold U+02C9.
This comparison excludes unencoded glyphs, outlines, hinting and rasterization.

On Linux with Python 3.12.3 the kit-only run passed. Both the cached and
fresh upstream comparisons passed with identical output. The
[negative checks](../../tools/wince-probe/fonts/checks.py) rejected 13 cases initially and 15 after integration
using disposable copies or in-memory changes. These covered five truncated
inputs (TTF, SFD, font license, Wine license and generator), extra and missing files, invalid Debian and
notice hashes, swapped Liberation and Wine styles, an incomplete Vera grant
in the upstream and notice comparisons, a changed advance and a changed
LGPL grant. No shared input was used as a scratch file.

From the repository root on the shared workstation, use one leaf per command.
The directories under `build` are ignored. The original cached references predate
this check. Integration regenerated the notice. The separate review directory holds independent
HTTPS copies and license materials. Nothing is fetched by either Python script.

```sh
d=build/continuation-1229
source "$d/environment"
W=build/continuation-wince
K="$W/kit-fonts/portable/gizmondo"
R="$d/reference/wince-fonts"
M="$W/font-review-1230"
export PATH="$PWD/$W/tool/bin:$PATH" RUSTC="$PWD/$W/tool/bin/rustc" RAYON_NUM_THREADS=1
dst=$(mktemp -d "$W/relink-XXXXXX")
"$d/job" python3 -B engines/wince-portable/wince_sources.py restore giz "$K" "$dst/new"
N="$dst/new/gizmondo-portable.txt"
T=tools/wince-probe/fonts
"$d/job" python3 -B "$T/verify.py" "$K"
"$d/job" python3 -B "$T/verify.py" "$K" --references "$R" --materials "$M" --notice "$N"
"$d/job" python3 -B "$T/verify.py" "$K" --references "$M" --materials "$M" --notice "$N"
"$d/job" python3 -B "$T/checks.py" "$K" "$R" "$M" "$N"
"$d/job" python3 -B "$T/rebuild.py" "$K" --workspace "$dst/new/hle"
```

For another host use Python directly and supply the Gizmondo kit path.
The basic verify.py command needs only the kit and repository.
The workspace and selector checks also use Rust and Cargo 1.91.1 and
the Linux system linker. For a fresh comparison
use an empty directory as both `R` and `M`. Save these official inputs
under the exact local names. The verifier compares the Wine files against
the independently frozen reviewed set. Keep downloads outside tracked paths.

| Local name | Official input |
| --- | --- |
| `liberation.deb` | [Debian binary](https://deb.debian.org/debian/pool/main/f/fonts-liberation/fonts-liberation_2.1.5-3_all.deb) |
| `wine-11.0-` followed by the original basename | [tahoma.ttf](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/tahoma.ttf), [tahomabd.ttf](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/fonts/tahomabd.ttf) and the two SFD links above |
| `genttf.ff` and `COPYING.LIB` | Wine 11.0 generator and LGPL links above |
| `liberation-LICENSE` | Liberation 2.1.5 license above |
| `vera.tar.gz` | [GNOME archive](https://download.gnome.org/sources/ttf-bitstream-vera/1.10/ttf-bitstream-vera-1.10.tar.gz) |

## Integration and remaining review

The [source collector](../../engines/wince-portable/wince_sources.py) now
pins [Wine 11.0](https://github.com/wine-mirror/wine/tree/db11d0fe6a169c457e23d007e20404643d067aa8)
at commit `db11d0fe6a169c457e23d007e20404643d067aa8`. Keep
[LICENSE](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/LICENSE)
and `fonts/genttf.ff` in the kit beside the Reborn tree with the two SFDs.
The [Android recipe](../../tools/remote-build/build-portable.sh) checks the kit
first and the generated license asset before accepting the staged outputs.
The [notice](../../engines/wince-portable/notices.py) now states the origins,
Wine Tahoma and Bitstream credits, licenses and source mapping. The new
[pin](../../engines/wince-portable/notices.sha256) is
`e0f87f94e7c02d5e90bf52faea38217f985ab1feaba38d414f8c22010375e2db`.
All previous grants were retained. The old notice was 554,296 bytes and
the new one is 555,830 bytes.

* An empty offline workspace restored from just the 464 Gizmondo inputs
  reproduced that notice and the frozen Cargo graph of 145 registry and
  11 local packages. Both WinCE inventory tests and shell syntax passed.
* The [rebuild test](../../tools/wince-probe/fonts/rebuild.py) compiled
  the actual Rust font selection expression from the restored workspace
  twice in a disposable directory. All 16 style combinations returned
  exactly the expected bytes each time. Substituting unmodified Liberation
  Sans Regular for regular Wine Tahoma removed the original TTF bytes from
  the second Linux executable. This exercises the selector alone. The full
  Android library and its replacement procedure remain untested.
* The previous 18-module kit failed the new inventory on exactly those two
  missing files. The replacement kept all 1,634 previous upstream files
  unchanged. Export, fresh restore and byte comparison passed for 1,636
  upstream files and three RP2040 companions. Local output under
  `build/continuation-1229/verified-inputs-18-fonts` includes the following files.
  * `portable-sources.zip` SHA-256
    `580755369a8b54ad0a7ed74803484f2f222740852c2cdd745810a14864565fc5`
  * `portable-kit.zip` SHA-256
    `477c0615c75e845c18d27afb8e9e03b5d239efc09155f44b6c9586b162b18b88`
* Logs in `build/continuation-1229/logs` are `wce-all`, `wcestore`,
  `wce-relink` and `verify-kit-fonts`.

Still review [LGPL 2.1 sections 0, 4 and 6](https://raw.githubusercontent.com/wine-mirror/wine/wine-11.0/COPYING.LIB)
for the final work, corresponding source, prominent notices and the
applicable replacement or relinking route. Other dependencies need their
own review. No archive signature check, FontForge regeneration, Debian
source build, full Rust build, Android build, APK inspection, device
or game test, distribution approval or live release recheck.
