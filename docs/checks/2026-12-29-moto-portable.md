# Motorola ARM host checks, 29 December 2026 UTC

This local experiment covers [#117](https://github.com/EriArk/JavaEmulator/issues/117)
and the source work for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
Shelf 87 uses MotoEZX and shelf 88 uses MotoMAGX. Only the Linux host ran here.
The [December 4 EZX](2026-12-04-motoezx.md) and [MAGX](2026-12-04-motomagx.md)
checks describe separate private builds. Their Retroid results do not transfer
to this implementation. No APK, device, remote build, distribution, live release
or complete game was checked in this pass.

## Inputs

The [Motorola build](../../engines/gp2x/motorola-portable/build.sh) takes a
temporary copy of [GamePark](../../engines/gp2x/portable) and applies a
[local patch](../../engines/gp2x/motorola-portable/portable.patch) with zero
fuzz. [Preparation](../../engines/gp2x/motorola-portable/prepare.py) checked
the complete five-file inventory and SHA-256 values from the
[existing source pins](../../engines/gp2x/portable/prepare.py) for
[SkyEmu](https://github.com/skylersaleh/SkyEmu/tree/c40cef7797143a37ae57dc771cd32899e02191f9)
and [stb](https://github.com/nothings/stb/tree/21866938dc8288aec83f31bb02e655a0d3847cd7).
Both use the MIT option. The combined notice includes those licenses and the
two handset photo credits. Its SHA-256 was
`77a6cb227aada092b3a2cfbe72adc050f07d67a28aae117ce52b5eea50bc78f4`.

Two open-source games were run from their original handset packages. Both
packages, all extracted materials, generated test programs, pictures, saved
states and binaries stay under ignored `build/continuation-moto/`. Neither
package is a build input. The game code license alone does not clear bundled
art, music, themes or third-party files for redistribution.

| Input | Package SHA-256 | Selected ARM executable and SHA-256 |
| --- | --- | --- |
| [Egor Kuleshov's Color Lines v1.5](https://github.com/Limows/SDL-ColorLines/releases/tag/v1.5), [BSD-2-Clause](https://github.com/Limows/SDL-ColorLines/blob/v1.5/LICENSE), `ColorLines-EZX.mpkg` | `2e9cf13d823144feee63e67956db9df0e132bc8822de85fcab082b38144d53d4` | `ColorLines/ColorLines.ezx`, OABI, `857bf392750e2ae28a57f1064bfbc7ad69f55462fd534bac9d37789e0ddaa1c3` |
| [Lubomyr's MotoMAGX port](https://motoezx.at.ua/news/lbreakout2/2009-11-25-33) of Michael Speck's [LBreakout2](https://lgames.sourceforge.io/LBreakout2/), GNU GPL, `lbreakout2-motomagx_port_by_lubomyr.pep` | `86973b77742271169aca47982f8eb2ca18a451e3633982c80076c5ba96cadc24` | `app/lbreakout2`, EABI4, `75d02cbae693e43587e877f128bd86b52318caf730f86d6cbf52d64fa634d774` |

## Runtime boundary

* The checkout's MotoEzxLibrary and MotoMagxLibrary select the executable,
  key bindings and ordinary files. MotoProgram reads the installed
  `payload.zip` and optional EZX `carddata.zip`. The temporary read-only
  program tree contains the shelf number and at most 2,048 unique file
  names, an executable up to 16 MiB and 256 MiB of data in total. The native
  loader checks the model, ELF32 ARM type, program segments and relocations.
  This implementation accepts fixed-address little-endian executables
  with OABI on EZX and EABI4 or EABI5 on MAGX. MAGX tests used EABI4.
* The ARM interpreter executes the selected guest program. Calls to supported
  Linux, C, GCC stream, SDL 1.2, mixer and PNG interfaces use guest memory
  and virtual files. The host never runs package shell scripts, loads handset
  shared objects or opens paths requested by the guest on the host filesystem.
  No system image, kernel, firmware, QEMU or network service is required.
  There is no general Qt environment, Wireless MMX, arbitrary shared library
  loading or full Linux emulation. The ARMv6 additions cover byte and halfword
  sign and zero extension and their accumulate forms. The local scalar
  VFP2 implementation covers the MAGX game's arithmetic, transfers, flag
  comparisons and legacy stack layout. It uses one guest register bank.
  Separate thread banks, exception semantics and nondefault rounding
  modes remain unsupported. Mixer channel fades stop immediately. MAGX has
  keys and no relative pointer movement. Indexed video is unsupported.
* Scanout fits the guest surface into 240 × 320 on EZX or 320 × 240 on
  MAGX. EZX touch coordinates use the inverse scale and padding. Key state
  and the event queue are separate. Frame polling returns true only on a
  new presentation or an explicitly restored picture. The existing
  [HandheldScreen](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
  increments its serial on this signal and
  [HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
  supplies that serial to Show FPS. The Android overlay itself remains
  unverified. Host PCM observations cover buffers before audio playback.
* Each title has a writable `moto.files` overlay with limits of 64 files,
  2 MiB per file and 8 MiB combined. A program CRC and shelf bind those
  files. A separate `slot.motostate` binds the whole input tree, including
  companion data. CRCs detect accidental mismatch and damage. They do not
  authenticate data. Empty directories last for the session or restored
  checkpoint. MotoPortable refuses a save directory containing the older
  `sd.qcow2`. Migration and preservation of real installed device libraries
  remain untested.

## Evidence

[Generated guests](../../tools/moto-linux-probe/diagnostic.py) exercised OABI
and EABI time calls, ARMv6 UXTH and MAGX scalar floating-point operations,
including a double passed in two ARM registers and a legacy VFP stack save.
The [native checks](../../tools/moto-linux-probe/check.py) verified exact
stereo WAV samples, EZX card access, a case-insensitive MAGX asset lookup,
key combinations, a filtered SDL event, a short press between ticks, pen row
240 on EZX, release, pause input cancellation and frame counts. Both guests
wrote a marker and read it on relaunch. Adding a companion file preserved
the marker and invalidated the old slot. A damaged slot left the active
screen and presentation count intact. Invalid paths, duplicate names,
wrong ABI, changed executable, broken overlays and a linked overlay failed.

The [JNI probe](../../tools/moto-linux-probe/JniProbe.java) used the
checkout importers, Gp2xPhones, Gp2xPlayer and LinuxPhoneKeys with host substitutes
for Android, the library base, source hashing and audio output. It covered
direct MPKG, MGX and PEP, nested ZIP, a companion ZIP, mySDL.cfg,
combined presses, pause, explicit save and load, close, reimport and
refusal of an old disk without modifying it. The second Color Lines check
opened the real game through the Java player, sent KEY_FIRE and compared
the restored board pixel for pixel after closing. RAR, Android installation
and physical controls were outside the host probe.

[Replay](../../tools/moto-linux-probe/replay.py) ran each continuation in
another process. It compared the saved picture before resuming, then hashed
tick index, new-frame flag, presentation count, fresh pixel buffers and
all stereo PCM buffers. Both processes produced the same continuation
SHA-256 for each of the following runs. Counts are simulated 60 Hz ticks.
A presentation can repeat a picture.

| Run | Ticks | Presentations | Distinct frame CRCs | Nonzero PCM buffers | Restored ticks | Continuation SHA-256 |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| EZX Color Lines | 78 | 16 | 16 | 77 | 44 | `60fcbfa26be1394209fa8610b2dbdb42582b3c94ae7ab74ddc818b4bf6931332` |
| MAGX LBreakout2 level | 258 | 216 | 176 | 16 | 84 | `bedac0b341fe83eade381685d0e2b2e7e292af659c23b723508847a4d5f936f5` |
| MAGX LBreakout2 quit | 113 | 76 | 55 | 9 | 52 | `c34bf4eaf513b1eef7da919828c92e292e7cf7a147d16a5b47ec01d6d80ab95f` |

* The EZX title was centered in the portrait panel. A tap opened the
  board. Two taps moved the bottom red piece one cell right. Three new
  pieces appeared. Compare `lines-final/33.png` with `lines-final/77.png`.
* The MAGX menu and score table appeared. Down and Return selected Local
  Game and Start Original Set. Level 1, Late At Night, showed the paddle
  and ball. Right moved both from the center toward the right edge, Return
  launched the ball and Left moved the paddle back. The ball rebounded
  from the bottom row. See `level-final/{60,103,173,189,213,257}.png`.
* A separate Quit selection stopped the program without a runtime error
  at tick 112. The overlay contained `app/var/lbreakout2.hscr` and
  `app/.lgames/lbreakout2.conf`. A new launch with a copy of those files
  reached the Local Game submenu again in 84 ticks. See `reopen-final/83.png`.
  The local run logs are `build/continuation-moto/verified.log` and
  `build/continuation-moto/phones.log` for the shared dispatcher check.

## Reproduction

Use a Linux x86-64 host, C11, C++17, zlib, Python 3, GNU patch and JDK 17.
The host runs used GCC, incremental single-file compilation with the flags
in build.sh, `-O0` for the codec translation unit and `-Wall -Wextra -Werror`
for the C++ units. The prepared shared files were byte-compared against
the compiled inputs. The shell scripts passed syntax checks. An Android
cross-build and a clean end-to-end invocation of build.sh were not run.

The import classpath used Maven Central commons-compress 1.26.2, commons-io
2.16.1, commons-lang3 3.14.0, commons-codec 1.17.0 and XZ 1.9. Their Central
checksums were checked at acquisition. The local SHA-256 inventory is in
`build/continuation-moto/prepare-final.log`. No dependency is fetched by
the probe. The following commands start at the checkout root and use the
workstation's existing cold_job gate below 68 °C with nice 18, the common
lock and one JVM CPU with a 160 MiB heap. Use a fresh run directory each
time. The tested incremental library has SHA-256
`ba2f52c1d434005870ee44eca6ced77fb58566cd5fcfd1873a26dcb0f13780ab`.

```bash
source build/continuation-1229/environment
m=build/continuation-moto
t=tools/moto-linux-probe
p=engines/gp2x/motorola-portable
export ABYSSME_GP2X_SOURCES="$PWD/build/gp2x-portable/sources"
export MOTO_JARS="$PWD/$m/jars"
export TMPDIR="$PWD/$m/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
mkdir -p "$TMPDIR"
work=$(mktemp -d "$m/run-XXXXXXXX")
lib="$m/final/host/libabyssmoto_portable.so"
cold_job python3 -B "$p/prepare.py" "$work/src" "$work/moto-portable.txt"
```

Skip the following block when using the tested local library. To rebuild
the host library independently, use the prepared tree from the previous
block and run one compiler invocation at a time.

```bash
src="$work/src"
mkdir -p "$work/obj" "$work/host"
flags=(-O1 -DNDEBUG -fPIC -fvisibility=hidden -fdata-sections -ffunction-sections
       -I"$p" -I"$src" -Iengines/arm/sky -isystem "$src/sky/src" -isystem "$src/stb"
       -include "$p/exports.h")
cold_job cc "${flags[@]}" -std=gnu11 -fwrapv -fno-strict-aliasing -c "$p/armv6.c" -o "$work/obj/arm.o"
cold_job cc "${flags[@]}" -std=gnu11 -O0 -c "$src/codecs.c" -o "$work/obj/codecs.o"
for unit in "$src"/*.cpp "$p"/*.cpp
do
    cold_job c++ "${flags[@]}" -Wall -Wextra -Werror -std=c++17 -c "$unit" \
        -o "$work/obj/$(basename "$unit" .cpp).o" || break
done
cold_job cc "${flags[@]}" -std=gnu11 -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    -I"$t/include" -Itools/gp2x-probe/include -c "$p/frontend.c" -o "$work/obj/frontend.o"
lib="$work/host/libabyssmoto_portable.so"
cold_job c++ -shared "$work/obj"/*.o -Wl,--gc-sections,-z,defs,-soname,libabyssmoto_portable.so,-z,max-page-size=16384 \
    -lz -lm -pthread -o "$lib"
```

Run the generated tests with the selected host library.

```bash
cold_job python3 -B "$t/check.py" "$lib" 87
cold_job python3 -B "$t/check.py" "$lib" 88
cold_job bash "$t/import.sh" "$work/classes"
cold_job python3 -B "$t/diagnostic.py" "$work/generated"
j=io.github.eriark.abyssme.gp2x
runner=(java -Xcheck:jni -Djava.library.path="$(dirname "$lib")" -cp "$work/classes:$MOTO_JARS/*")
cold_job "${runner[@]}" "$j.JniProbe" "$work/generated"
```

For the optional game checks, use authorized copies with the hashes above.
The local PEP filename is shortened. The importer output contained 13
members on EZX and 273 on MAGX. The first member matched the original
executable SHA-256 in both cases.

```bash
ezx="$m/fixtures/ColorLines-EZX.mpkg"
magx="$m/fixtures/lbreakout2.pep"
cold_job "${runner[@]}" "$j.Import" motoezx "$ezx" "$work/ezx"
cold_job "${runner[@]}" "$j.Import" motomagx "$magx" "$work/magx"
cold_job "${runner[@]}" "$j.JniProbe" "$work" "$ezx"
replay=(python3 -B "$t/replay.py" "$lib")
lines=("$work/ezx/game.mot" "$work/lines" --slot 34 --end 78 --rest-ms 3
       --pen 3 120 180 1 --pen 36 67 220 2 --pen 40 86 220 2 --key 69 275 3
       --capture 0 --capture 33 --capture 38 --capture 54 --capture 77)
level=("$work/magx/game.mot" "$work/level" --slot 174 --end 258 --rest-ms 4
       --key 64 274 3 --key 74 13 3 --key 87 274 3 --key 97 274 3 --key 107 13 4
       --key 177 275 12 --key 191 13 6 --key 214 276 11
       --capture 0 --capture 60 --capture 68 --capture 82 --capture 103 --capture 154
       --capture 173 --capture 189 --capture 199 --capture 213 --capture 232 --capture 257)
quit=("$work/magx/game.mot" "$work/exit" --slot 61 --end 113 --rest-ms 4 --expect-exit
      --key 64 274 3 --key 76 273 3 --key 88 13 3 --key 103 13 4 --capture 80)
cold_job "${replay[@]}" "${lines[@]}"
cold_job "${replay[@]}" "${lines[@]}" --resume
cold_job "${replay[@]}" "${level[@]}"
cold_job "${replay[@]}" "${level[@]}" --resume
cold_job "${replay[@]}" "${quit[@]}"
cold_job "${replay[@]}" "${quit[@]}" --resume
cold_job "${replay[@]}" "$work/magx/game.mot" "$work/reopen" --end 84 --slot 62 \
    --key 67 274 4 --key 77 13 3 --rest-ms 4 --capture 61 --capture 83 \
    --files "$work/exit/saves/moto.files"
```

## Integration, 30 December

The optional ARM64 debug flags are `-Pgp2xProbe=true -Pgp2xCore=portable
-PmotoCore=portable`. The [shared dispatcher](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPhones.java)
uses the existing cache, payload, metadata and save directory. The JNI
probe exercised both constructor paths. The [offline recipe](../../engines/gp2x/motorola-portable/build.sh)
prepares the reviewed sources, applies the handset patch to a working copy
and does not modify the GamePark sources. The [selection checks](../../tools/portable_cores.py)
verify the inputs, 12 JNI methods, notices, the two credited stickers
([E6](https://commons.wikimedia.org/wiki/File:Motorola_ROKR_E6.png),
[Z6](https://commons.wikimedia.org/wiki/File:Motorola_ROKR_Z6.jpg))
and exclusions. The [matrix](../../tools/portable_matrix.py) maps the
pair to 87 and 88. The original virtual disk is left in place.
Packaging, Android UI, real saves on upgrade, the Show FPS switch,
audio playback and device acceptance remain open.

### Shared source and import checks

The source inventory reported 59 public shelves and 90 tester shelves.
The two phone modules raised the local projection from 24 to 28 of the
31 additional shelves. Eight matrix tests and 25 packaging tests passed.
The packaging tests use fixture ELF reports and ZIPs. The Nokia host JNI
build also linked the new frontend against the previously compiled GamePark
and Nokia objects. Its 11 JNI methods and the 12 from the Motorola host
build matched the declarations plus shared frontend hooks. Both combined
notice hashes matched. No Android ELF was tested.

A separate local JVM harness used the actual
[format detection](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldFormat.java),
Debian, EZX, MAGX and Newton readers. File URIs and unrelated providers
were stand-ins. The [extension tests](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/HandheldFormatTest.java)
and three local routing cases passed in each of six configurations, 42
method runs. All included GP2X. The optional combinations were none,
Nokia, Motorola, both, Motorola with Newton and Newton alone. Inputs
included the two [Nokia packages](2026-12-29-nokia-linux.md), generated
Motorola archives, both unmodified Motorola packages and the eight-byte
Newton signature. Dispatch now accepts a Color Lines package named
`ColorLines.PKG` without depending on the Newton switch. A valid Newton
signature still selects 48 with both switches on. This tests selection,
not execution of a Newton application. Local harness and logs are in
`build/continuation-1229/phones2` and `logs/{phone2,routes-now}`.
