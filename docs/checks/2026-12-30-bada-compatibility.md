# Samsung bada OSP resource names and keyboard input, 30 December 2026

**Local Linux x86-64 checks only** for [#75](https://github.com/EriArk/JavaEmulator/issues/75)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). Shelf 67 and the
private Marmalade player keep their existing selection and package handling.

## Inputs and failures

The [26 December report](2026-12-26-bada-osp.md) identifies the external
[BadaDoom 1.0.0 Wave project](https://github.com/UDPSendToFailed/BadaDoom/tree/df9a10270e286c8dae463e47b06165b74e21b40f).
I used the existing local files from that check. The target executable matched
SHA-256 `0cda964f6fdb9aaf2e3a28f7f1a95cc48fe6c45eccde6e7dda92ba17e19ccf75`.
The shareware WAD matched `1d7d43be501e67d927e415e0b8f3e29c3bf33075e859721816f652a526cac771`.
The host reported hard float, 168 imports and 2,860 relocations. The uppercase
filename is a local repack of the same bytes. No new game or download was used.

- The previous probe displayed title CRC32 `d4fa6cb6` with `Res/doom1.wad`
  and returned `exit 0` before any frame with `Res/DOOM1.WAD`. The
  [archive reader](../../engines/bada/host/OspArchive.java) preserves the
  inner spelling. The [drive](../../engines/bada/osp/drive.cpp) now retries
  a missing component under `/Res/` only if there is one ASCII case match.
  Exact names win. Each lookup scans at most 16,384 entries plus the two
  dot entries and retains the no-follow checks. Writable home paths keep
  their original spelling rules. No save directory or card ID is migrated.
- On the quit prompt at frame 45, CRC32 `911bdc41`, the previous probe ignored
  uppercase `Y` at frame 46. The prompt persisted through frame 63 and
  lowercase `y` exited at 64. A control with lowercase `y` at 46 exited
  at 46. The [keyboard bridge](../../engines/bada/osp/phone.cpp) now sends
  unshifted ASCII letter codes on press and release only for the optional
  DoomGeneric queue. The game chooses the case of displayed text.

With both fixes, the two packs produced title CRC32 `d4fa6cb6`. The
uppercase pack reached the same quit prompt and `Y` exited at 46. The
resource test had failed against the previous probe and the keycode test
still failed with the drive fix alone. All seven synthetic tests passed
with both fixes. They covered nested resources with different capitalization,
ambiguous names, exact matches, symlinks, read-only resources, unchanged
home paths and the actual bytes delivered for both key transitions.
The keyboard fixture also checked digits, space, punctuation, carriage
return and rejection of Escape and DEL through the text interface.

## Reproduction

Use the previously verified Linux Dynarmic 6.6.2 objects and headers. The
cached host probe and JNI library matched the 26 December outputs byte for
byte. I rechecked the three [bada-hle digests](../../engines/bada/osp/prepare.py),
both [Symbian archive hashes](../../engines/symbian/source-lock.json) and the
existing notice digest from the earlier report. Only `drive.cpp` and
`phone.cpp` were recompiled. The same objects were linked with the cached
`main.o` for the probe and `frontend.o` for the JNI library. The previous
build and all guest inputs remained separate.

From the checkout root, set `GAME` to the authorized package directory
with the original lowercase WAD. Use the host include and library paths
for EGL, GLES 2 and zlib, Clang/LLD 17 and a serial linker. The machine-local
`job` wrapper takes the shared cooling lock and runs one low-priority job
at a time. All outputs below are ignored. The object and library directories
are local build inputs. They are absent from a source-only checkout.

```bash
work=build/continuation-osp
old=build/wave-review/adapter
job=build/continuation-1229/job
mkdir -p "$work/tmp"
export TMPDIR="$PWD/$work/tmp" LP_NUM_THREADS=1 EGL_PLATFORM=surfaceless
export LIBGL_ALWAYS_SOFTWARE=1 MESA_SHADER_CACHE_DISABLE=true
for unit in drive phone
do
    "$job" g++ -std=c++20 -O1 -DNDEBUG -fPIC -Wall -Wextra -Werror -fvisibility=hidden \
        -Iengines/bada/osp -I"$old/hle/src" -Ibuild/bada-osp/work/dynarmic/src \
        -Ibuild/wave-review/headers \
        -c "engines/bada/osp/$unit.cpp" -o "$work/$unit.o"
done
"$job" g++ -o "$work/probe" "$old/main.o" -lz "$work"/{phone,drive}.o \
    "$old"/{cpu,program,runtime,format,surface}.o \
    "$old"/{libdynarmic,libZydis,libZycore,libmcl,libfmt}.a -lEGL -lGLESv2
"$job" bash tools/bada-probe/fixtures.sh "$work/samples"
"$job" python3 -B tools/bada-probe/test.py "$work/samples" --probe "$work/probe" \
    --badadoom "$GAME" --quick --reference --captures "$work/quick"
```

Use `--reference` only with matching Mesa rasterization. The
[synthetic checks](../../tools/bada-probe/test.py) need no game when the
arguments after `--probe "$work/probe"` are omitted. Rebuild all three
[original fixtures](../../tools/bada-probe/fixture.c), including the new
keyboard variant. The previous two samples alone do not cover the change.

## Gameplay and storage

For the short save check, start with an empty home and the lowercase pack
on the original probe. The [probe](../../tools/bada-probe/main.cpp) numbers
frames from zero. Use 142 frames, with each touch released two frames later.
Type one ASCII character every other frame, releasing it on the next frame.

| Input | Frames pressed |
| --- | --- |
| Escape at (55, 42) | 4, 68 |
| Enter at (740, 42) | 10, 16, 22, 92, 98, 120 |
| Down at (200, 420) | 74, 80, 86 |
| Keyboard `Wave 02` | 104 to 116 in steps of two |

The first slot showed `WAVE 02`. The game wrote 25,350 bytes to
`.savegame/doomsav0.dsg`, SHA-256
`e8e6044bca8e6bcc534b221c2ad01d8b222c7cc422a8f855f751b62b44c02ed6`.
Repeating those inputs with both fixes, another empty home and the uppercase
pack matched all 142 frame CRCs. The seven captures at 24, 64, 70, 96,
102, 119 and 141 and the save file matched byte for byte.

I copied this generated slot to a separate home. In a fresh process with
the drive fix and uppercase pack, I ran 88 frames, tapped Escape at 4,
Down at 10 and 16 and Enter at 22 and 28. The reviewed captures show
`WAVE 02` on the load menu at 27 and the first level with 100 health and
50 rounds at 74 and 87. CRC32 at 87 was `f62577da`. The slot was unchanged.
This was a manual copy of test data between isolated homes. An application
import can assign different IDs to archives whose internal names differ.

I also wrapped the executable, `Info/application.xml`, `Info/manifest.xml`
and `Res/DOOM1.WAD` under `Wave/` in a temporary ZIP named `check.oap`.
Using OpenJDK 17 with one processor and a 160 MiB heap, Android stand-ins
and KXml, I called `BadaLibrary.inspect`, `OspArchive.stage` and
`OspCore.start/frame/stop`. The same OAP retained its uppercase filename
and shelf 67 identity
`2ecf85a6be1e14e315019a358d547ce63d92f72622b1d6b30206db9096984d83`.
The old JNI library returned false on the first frame. The drive fix
returned the original title CRC32. With both changes I repeated the
`--quick` quit sequence via `OspCore.touch` and `OspCore.key`. The
final JNI library matched the title and quit prompt CRCs and exited
on uppercase `Y` at 46. This exercised the OSP route with the desktop
test configuration set to `both`. No private engine was loaded.

## Limits

An initial attempt at a 330-frame mixed-case save run hit the probe's
120-second wall timeout during cooling pauses. Only the shorter runs
above are counted. The full 330 + 165 frame reference sequence from
26 December was not repeated. Input was injected. The tests do not cover
multi-touch, audio, arbitrary OSP games, real Marmalade playback or a
full playthrough. No dependency rebuild, Android build, APK, Retroid
update, physical controls, displayed Show FPS or release check. The host
results and generated test data remain local.
