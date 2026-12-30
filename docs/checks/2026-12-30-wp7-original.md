# Windows Phone 7 XNA with unmodified PongTwo C# on 30 December 2026

Local Linux host evidence for [#77](https://github.com/EriArk/JavaEmulator/issues/77)
after `c722e1e4`. The [previous check](2026-12-30-wp7-compat.md) compiled
the upstream C# but stopped while reading the four finally clauses in the
4,185-byte Update. The same DLL now runs with generated content. Both
the old adapted build and the previous local results were retained.

## Inputs

The [MIT license](https://github.com/carios23/Pong/blob/7d6e132d554673e95672d0b3bc75ffe2970c0e0d/LICENSE)
and [game source](https://github.com/carios23/Pong/blob/7d6e132d554673e95672d0b3bc75ffe2970c0e0d/PongTwo/PongTwo/Game1.cs)
are from Christian Rios's PongTwo at `7d6e132d554673e95672d0b3bc75ffe2970c0e0d`.
The [offline fixture builder](../../tools/wp7-probe/csharp/compat.py)
verified all eight cached text files again. The read-only source record
`build/continuation-wp7-compat/upstream/sources.json` still had SHA-256
`c963663c11051476bd569373e0ff399bab68b8fa298a45edffc446bf38e180f6`.

Used the [existing host tools](2026-12-29-wp7-portable.md#host-tool-provenance)
and the [local declarations](../../tools/wp7-probe/csharp/Framework.cs).
Roslyn 4.11.0 on .NET 8.0.12 compiled Game1.cs, AssemblyInfo.cs and Program.cs
without edits, as optimized C# 4 with TRACE and WINDOWS_PHONE. The DLL
matched the earlier build byte for byte. No project, upstream build step
or guest code ran on the host CLR. The VM interpreted the DLL.

| Item | SHA-256 |
| --- | --- |
| Game1.cs | `9da3d1fdfb1f13ce9e756b63340405323f3a47559a379df7f480620b97d47b15` |
| PongTwo.dll | `1089a1972f51b5f9fe7689857a4316c9ef4534948449a4a2f7c52a6c2bffabee` |
| Local XAP with generated fonts | `4ac599c409710b9baa66d27d4cee3bb1b752f12127665472723366e91984e9bc` |
| Earlier adapted XAP, unchanged | `d04c527aa67449451f7e993c22a45d6117450a4400978e4b2c240cb6bb92e8c2` |

The previous test XAP lacked the two SpriteFonts requested in LoadContent.
The new XAP has the phone manifest, a deployment entry derived from its
template, the MIT notice, one compiled DLL, generated textures, two generated
bitmap fonts and six generated mono tones. The letters share uppercase
pixel patterns. All compiled inputs, third-party material and PNGs remain
in the ignored build area. No new downloads, original artwork, original
recordings, phone SDK or externally compiled game were used.

## Guest control flow

[Assembly](../../engines/winphone/portable/Assembly.java) reads aligned
small, fat and chained method data sections.
[FinallyClause](../../engines/winphone/portable/FinallyClause.java) checks
ranges, nesting, instruction boundaries, branches including untaken switch
arms, fallthrough, return and handler entry. A constrained prefix and its
call share a single entry point. The [interpreter](../../engines/winphone/portable/Interpreter.java)
clears the evaluation stack on leave and endfinally. It runs exited regions
from inner to outer and preserves a pending continuation across a nested
try inside a handler. A new guest exception supersedes the earlier transfer.
See [ECMA-335](https://ecma-international.org/publications-and-standards/standards/ecma-335/)
II.25.4 and III.1.7, III.3.35 and III.3.46.

- Only finally clauses are accepted. Catch, filter and fault clauses are
  rejected. Up to 16 clauses per method, 65,536 bytes of IL per method
  and 1 MiB of decoded method bodies per assembly. The 4 MiB assembly,
  2,047 rows per metadata table, 128 locals, 128 stack slots, 32 call
  levels and 50,000 instructions per startup or tick still apply.
  Handlers and nested calls share that budget.
- Explicit throw of a parameterless System.Exception, throw of null,
  null virtual calls, integer division and remainder faults, null arrays,
  negative array lengths and bad element indices can unwind guest frames.
  Unsupported instructions, invalid metadata, host failures and resource
  limits stop execution directly. This subset has no general CLR type
  verifier, exception matching, rethrow or arbitrary interface dispatch.
- The original [C# diagnostic](../../tools/wp7-probe/csharp/Finally.cs)
  and [host assertions](../../tools/wp7-probe/csharp/FinallyProbe.java)
  ran ten paths each with and without compiler optimization. A return
  through nested handlers wrote 123457 to the pixel trace. Continue and
  break wrote 1324. Division by zero, replacement of an exception in
  finally, throw of null and both array faults wrote 12345 without a post.
  A copied enumerator and a foreach break wrote 2114. A spinning handler
  stopped at the instruction limit. Recursion stopped at the depth limit
  without running guest cleanup on a VM failure.
- Raw CIL checks covered both orders of chained small and fat sections,
  long leave with stack clearing and 27 rejections. These included
  truncation, unsupported clauses, bad sizes, crossing ranges, invalid
  targets, a split prefix, illegal transfers, return and stray endfinally.

## Framework behavior and bounds

- [Touches](../../engines/winphone/portable/Touches.java) snapshots up to
  eight contacts. Value copies of a TouchCollection enumerator advance
  independently. Constrained IDisposable.Dispose releases the addressed
  cursor's snapshot. Only this enumerator and interface pair is supported.
  Tap, DoubleTap and Hold use guest ticks, a 35-pixel radius, 300 ms
  from first release to second press and a one-second hold. The queue
  retains 32 gestures. These thresholds and a fixed 480 × 800 native
  window with a separate 800 × 480 default back buffer are host models.
  There is no measured phone timing or orientation change.
- [Xna](../../engines/winphone/portable/Xna.java) supplies zero-initialized
  Int32 enums, Point, the nullable Rectangle used by Draw, bounded string
  concatenation and a [subtractive Random](../../engines/winphone/portable/LegacyRandom.java).
  The default seed uses monotonic milliseconds. Per-tick sound attempts and
  concurrent player voices are each limited to 16. The existing two-second,
  8–48 kHz, 16-bit mono PCM limit remains.
- [Xap](../../engines/winphone/portable/Xap.java) reads uncompressed XNBm
  version 5 with version-zero readers. The [font reader](../../engines/winphone/portable/SpriteFont.java)
  supports inline Color atlases, matching glyph and crop lists, a sorted
  UTF-8 map of up to 1,024 single UTF-16 code units, spacing, bearings and
  an optional default character. Measurement and drawing share advances
  and line handling. No shared resources, compressed textures or system
  font substitution. See the [reader layout](https://libcna.com/deep-dives/content/xnb-type-readers.html)
  and [SpriteFont metrics](https://docs.monogame.net/api/Microsoft.Xna.Framework.Graphics.SpriteFont.html).
- [Screen](../../engines/winphone/portable/Screen.java) supports alpha
  blending, deferred, immediate and both depth orders, rectangular
  cropping, origin, uniform scale from 0 to 1,024 and axis flips.
  Equal depth preserves submission order. Rotation, texture sorting and
  other blend modes are unsupported. Rendering uses integer placement
  and nearest-neighbour sampling. Limits are 4,096 sprites including
  glyphs and 4,194,304 written pixels including clears per tick.
  Text traversal and concatenation share the 1,048,576-element transfer
  budget. Strings are limited to 4,096 code units. The existing 16 MiB
  content budget, 256 assets and 1,048,576 pixels per texture still apply.
- [RuntimeProbe](../../tools/wp7-probe/csharp/RuntimeProbe.java) checked
  gesture timing, drift, cancellation, multiple contacts, queue eviction,
  sprite order, crop, scale, clipping, flips, the sprite cap, malformed
  content, multiline metrics, non-ASCII lookup and fallback. Five seeded
  number sequences matched a separate local .NET 8.0.12 console check,
  including Int32.MinValue, negative intervals and a wide range.

## Host observations

[PongProbe](../../tools/wp7-probe/csharp/PongProbe.java) drove PlayerSession
with simulated time, injected contacts, a shared controller mapping and
memory PCM voices. It inspected guest pixels and the successful post
counter, without reading or changing game fields.

- A double tap started two-player mode. The mapped button and a second
  contact moved the paddles from y=240 to 300 and 180. Cancellation
  stopped motion. The first collision at play tick 66 overlapped a
  1,600-sample effect with the 32,000-sample start tone at 16 kHz.
  Regular and delayed callbacks posted 75 and 66 buffers in 76 ticks
  respectively, including one declined post each. The control and
  collision PNGs matched byte for byte between schedules.
- In a longer run the input stopped after the initial rally. Following
  pause and resume, each point highlighted one score until the last.
  Red won 10 to 5. Holding the center returned to the menu. The run
  posted 821 of 822 ticks and started 21 effects.
- A hold selected solo mode. The first miss at play tick 71 produced
  the yellow score digit and a 4,800-sample effect. An initial full run
  reached ten points after 739 play ticks, posted 780 frames and played
  23 effects. The last point and winner sounds both started. A double
  tap restored the initial menu pixels. The freshly recompiled DLL took
  977 play ticks in the repeat, with 1,018 posts and 28 effects.
  The random seed means scores, times and sound counts can vary.
  Both modes returned to byte-identical initial menus. Inspected the
  800 × 480 menu, controls, collision, first score and winner captures.
  The game does not use settings.
- The unchanged adapted fixture retained its 734-tick solo round and all
  seven earlier PNGs. It started 25 effects instead of 24 because the
  last point and winner effects can now share a tick. Meter retained its
  16-voice limit, decline, reuse, interval change, pause, save, cold
  resume at beat 26 and catch-up exit. Signal Dock retained its three
  PNGs, 96 and 117 posts and two saved catches across JVMs.
- Tide Lights reached 6200 in 35 submissions with one declined post and
  two effects, then cleared the board and replayed in a fresh JVM.
  Independent copies, pause saving and all seven rejection cases passed.
  Clock showed two portrait frames and exited. The source inventory
  covered 19 Java files. Both XNA content staging tests passed and the
  syntax-only host check parsed nine Android sources.

## Debug package guard

The [DEX inventory](../../tools/portable_dex.py) now expects all eleven
portable runtime classes in addition to the Android player and host entry
points. A reference alone cannot satisfy a definition. The [package
tests](../../tools/test_portable_cores.py) omitted each runtime class in turn
and required rejection. All three WP7 and DEX tests passed via
`python3 -B tools/test_portable_cores.py -k wp7 -k debug_dex`. These tests
use generated DEX and ZIP data. The [source export check](../../tools/portable-distribution/review.py)
also requires each runtime source file.

## Reproduction

Use fresh directories on the shared host. Keep the eight verified text
files in the paths in compat.py. Each CPU command runs separately through
the common cpu.lock, nice 18, the below-68 °C start gate, 77 °C slicing
and 21-second active budget. The Java heap is 160 MiB on one processor.

```bash
set -e
source ./build/continuation-1229/environment
job=build/continuation-1229/job
wp=build/continuation-wp7-compat
out=$wp/recheck-original
tests=$wp/recheck-original-tests
p=tools/wp7-probe
cs=$p/csharp
bridge=engines/winphone/bridge/src/portable/java
host="$PWD/build/continuation-wp7/csharp"
export DOTNET_ROOT="$host/runtime" CSC_DLL="$host/compiler/csc.dll"
export DOTNET_CLI_HOME="$PWD/$wp/home" TMPDIR="$PWD/$wp/tmp"
mkdir -p "$DOTNET_CLI_HOME" "$TMPDIR"
export DOTNET_PROCESSOR_COUNT=1 DOTNET_EnableDiagnostics=0 DOTNET_GCHeapHardLimit=0xa000000
export DOTNET_NOLOGO=1 DOTNET_MULTILEVEL_LOOKUP=0 DOTNET_gcServer=0 DOTNET_CLI_TELEMETRY_OPTOUT=1
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
"$job" python3 -B "$p/check.py" "$tests"
"$job" python3 -B "$cs/compat.py" "$out" prepare
for part in framework storage finally finally-unoptimized original adapted meter game; do
    "$job" bash "$cs/compile.sh" "$out" "$part"
done
for part in control package meter; do
    "$job" python3 -B "$cs/compat.py" "$out" "$part"
done
"$job" python3 -B "$cs/package.py" "$out"
"$job" javac --release 8 -Xlint:all -Werror -d "$out/classes" \
    engines/winphone/portable/*.java "$bridge/PlayerSession.java" \
    app/src/main/java/ru/playsoftware/j2meloader/input/{ControllerInput,ControllerZones}.java \
    "$p/Probe.java" "$cs/"{Signal,Meter,Pong,Finally,Runtime}Probe.java
pkg=io.github.eriark.abyssme.wp7.runtime
vm=(java -Djava.awt.headless=true -cp "$out/classes")
"$job" "${vm[@]}" "$pkg.FinallyProbe" "$out"
"$job" "${vm[@]}" "$pkg.RuntimeProbe"
for mode in original-duel original-solo original-late original regular late solo; do
    "$job" "${vm[@]}" "$pkg.PongProbe" "$out" "$mode"
done
for state in controls collision; do
    "$job" cmp "$out/original-$state-regular.png" "$out/original-$state-late.png"
done
for mode in solo duel; do "$job" cmp "$out/original-menu.png" "$out/original-$mode-menu.png"; done
for probe in MeterProbe SignalProbe; do
    for phase in first second; do "$job" "${vm[@]}" "$pkg.$probe" "$out" "$phase"; done
done
for phase in play restore; do "$job" "${vm[@]}" "$pkg.Probe" "$tests" "$phase"; done
"$job" sha256sum "$out/original/"{Game1.cs,PongTwo.dll,game.xap} "$out"/original-*.png
"$job" java "$p/Parse.java" engines/winphone/host/*.java "$bridge"/*.java engines/winphone/bridge/src/wpr/java/*.java
"$job" bash -c 'cd engines/winphone && python3 -B -m unittest -v test_xna_content.py'
```

The runs used `$wp/stock`, `$wp/stock-check`, `$wp/stock-regression` and
`$wp/unmodified/classes`. To avoid unnecessary rebuilds the checks reused
the declaration DLL, adapted DLL, Meter and Signal Dock packages under
`$wp/final`. Recompiled the unmodified game into `stock-check` and compared
its DLL with `final` and its XAP with `stock`. The commands above also give
the independent build steps for the reused inputs. Without the cache of
third-party source, omit the compat.py prepare and package modes, the
original and adapted compiler modes, the PongProbe loop and its comparisons
and hashes. Keep package.py for Signal Dock. The remaining tests use
original diagnostics and generated data.

This is host evidence only. No Gradle, Android SDK, APK, ADB, physical
device, private runtime, release or distribution check. Actual phone timing,
hardware audio, physical controls, visible FPS, import and upgrade behavior,
installed library and save visibility and backup restoration remain open.
