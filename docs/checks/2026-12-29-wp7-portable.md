# Windows Phone 7 XNA portable player, 29 December 2026

**Local debug source and Linux host evidence for shelf 66.** This is a
candidate for [#77](https://github.com/EriArk/JavaEmulator/issues/77) and
[#161](https://github.com/EriArk/JavaEmulator/issues/161). The checks used
generated homebrew on the shared main checkout. The previous
[Retroid results](2026-11-30-winphone.md) and
[2150 A.D. checks](2026-12-04-winphone8.md) belong to other runners.
No release state, private build or device result was rechecked.

## Selection and inputs

The existing [settings](../../settings.gradle) include the WP7 module only
with `-Pwp7Probe=true`. The [app](../../app/build.gradle) adds it and the
shared host to debug. The [bridge](../../engines/winphone/bridge/build.gradle)
selects exactly one loader. Include the move of `host/EngineLoader.java`
to [src/wpr/java](../../engines/winphone/bridge/src/wpr/java/EngineLoader.java)
when integrating.

| Debug flags | WP7 inputs |
| --- | --- |
| `-Pwp7Probe=true` or with `-Pwp7Core=wpr` | Private default. The existing manifest, WPR loader, Open activity and staged `build/wp7/assets/wp7/engine.apk` are still required. |
| `-Pwp7Probe=true -Pwp7Core=portable` | Separate [manifest](../../engines/winphone/bridge/src/portable/AndroidManifest.xml), Java [player](../../engines/winphone/bridge/src/portable/java/Player.java), pass-through loader, [core](../../engines/winphone/portable/), sticker and [notice](../../engines/winphone/bridge/src/portable/assets/licenses/wp7-portable.txt). No payload staging. |

The portable branch excludes the WPR loader and asset tree even if a private
payload is staged. It selects no JNI inputs, FNA, Mono, .NET, vendor libraries
or external engine dependency. The original GPL-3.0-only code uses the Java
and Android APIs alongside the existing app controls. The selection rejects
unknown core names and excludes ARMv7 and the public release configuration.
The core flag alone does not include the module. The source inventory covered
15 Java files including the shared host. Android dependency resolution,
manifest merging and packaged contents remain unverified.

The notice credits the existing Lumia 800 sticker. The
[original photograph](https://commons.wikimedia.org/wiki/File:Nokia_Lumia_800_front.jpg)
identifies Petar Milošević and [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
Both WebP and notice digests are pinned in the bridge. Format and API
references included [ECMA-335, partitions II and III](https://ecma-international.org/publications-and-standards/standards/ecma-335/),
[PE format](https://learn.microsoft.com/en-us/windows/win32/debug/pe-format),
[XNB layout](https://ritchie.page/stuff/xnb.html),
[XNA ContentManager](https://learn.microsoft.com/en-us/previous-versions/windows/xna/bb195436%28v%3Dxnagamestudio.40%29),
[WP7 touch polling](https://learn.microsoft.com/en-us/archive/msdn-magazine/2011/march/msdn-magazine-ui-frontiers-touch-gestures-on-windows-phone)
and [touch state values](https://docs.monogame.net/api/Microsoft.Xna.Framework.Input.Touch.TouchLocationState.html).
No upstream code, firmware, SDK, runtime binary or third-party game was
downloaded for the initial Tide Lights and Clock checks. The local source
inventory and upstream search did not establish a suitable independently
licensed, ready-to-test third-party WP7 XNA package.

## Runtime boundary

- The unchanged [importer](../../engines/winphone/host/Wp7Library.java)
  keeps the XAP digest, card ID, icon and profile route. The portable player
  reads `game.xap` in place. ZIP names accept either slash. The manifest
  must specify XNA and select an IL-only PE32 DLL and direct Game subclass.
  The library can list games whose code this player cannot execute.
- [Metadata](../../engines/winphone/portable/Assembly.java) and
  [CIL](../../engines/winphone/portable/Interpreter.java) support the entry
  class, its fields and methods, numeric operations, branches, locals,
  strings and explicit [framework calls](../../engines/winphone/portable/Xna.java).
  Limits include 4 MiB of assembly data, 2,047 rows per metadata table,
  32 call levels, 128 stack slots and locals per method, 50,000 instructions
  per startup or tick and 4,096 ZIP entries. No arbitrary linking, general
  CLR, exception regions, native code, Silverlight, WP8 or protected packages.
- Uncompressed XNBm version 5 textures use the Color format and base mip
  level. SpriteBatch supports position or destination rectangle and tint.
  The opaque back buffer is limited to 1,048,576 pixels. Content is capped at
  256 cached assets and 16 MiB of XNB data. A short mono 16-bit PCM effect
  can play once per tick, up to two seconds at 8–48 kHz. No music, mixing,
  fonts, sensor input or 3D support was demonstrated.
- The [existing controls](../../engines/winphone/host/Wp7Controls.java) attach
  to the same Player name in the separate WP7 process. The fitted SurfaceView
  receives touch and mapped contacts. The guest polls one snapshot per tick
  with up to eight contacts. The shared FPS source `abyssme.wp7.frames`
  advances after a successful presentation. On Android this follows
  `unlockCanvasAndPost`.
- The [settings dictionary](../../engines/winphone/portable/Settings.java)
  stores integers, floats and strings in `wp7/packages/<id>/portable-settings.bin`.
  The limit is 128 entries and 64 KiB. A successful tick honors Save and
  clean pause or exit flushes changes by same-directory atomic replacement.
  Failed guest execution suppresses pending writes. The private `saved/`
  tree stays separate. No save conversion or VM snapshot is provided.

## Observed host results

[Tide Lights](../../tools/wp7-probe/tide_lights.py) 1.0.0.0 and its
[CLI emitter](../../tools/wp7-probe/cli.py) are original GPL-3.0-only test
sources. The emitter writes CIL, metadata and PE32 directly. The game owns
the 5 × 3 puzzle, graphics, chime and save logic. Its XAP contains generated
art and mono audio. The system `file` tool recognized a Mono/.NET PE32 DLL.
The generated package has not been verified with a Microsoft runtime.

- Tide Lights XAP SHA-256 was `5b71034baf1d23c776367d493fc55c4eb500247169ea1d9ea3ea0c3636dbceff`
  before and after play. The DLL was `e94abeffb5189ec9c59f71b0a95bf43e858cd7fc7d00a3b7fcd3522742c2dded`.
- The [host test](../../tools/wp7-probe/Probe.java) read the board from pixels.
  The shared ControllerInput and ControllerZones classes drove a held left
  stick and a second button contact. Moving the stick did not fire twice.
  The lit mask went from `73e7` to `6223` to `6200`. Two 1,920-sample
  effects at 16 kHz reached the host. Direct touches, release, cancellation
  and short taps also passed. The harness replaces Android MotionEvent
  transport and supplies its own bindings.
- A new JVM read `6200`. A changed button position selected the last lamp.
  The clear banner and replay appeared. A copied card retained independent
  progress. A separate variant omitted explicit Save and recovered its board
  after pause. Existing private save and metadata markers survived.
- Thirty simulated ticks at 333,333 guest ticks per frame gave 30 presentations.
  One declined frame and pause added none. The first process ended with 35
  submissions. This checks the producer counter. It does not measure elapsed
  device FPS. A separate Clock XAP with a different assembly, entry type and
  480 × 800 buffer drew two timed colors and exited before the third submission.
- A separate XAP with different local and central ZIP slash spellings ran.
  Unsupported calls, a nonterminating update, missing entry type, Silverlight,
  compressed XNB, mismatched resource type and unknown settings format stopped
  without a new presentation. The failed update and unreadable save checks
  preserved previous file bytes. Both existing XNA content staging tests passed.
- Inspected the 800 × 480 board and win screen and fitted previews at
  360 × 800, 720 × 720 and 960 × 540. Enlarging both hints fixed lost strokes
  on the narrow preview. The phone view has substantial letterboxing.
  These are host buffer captures without Android menus or HUD.

## Reproduction

Run from the repository root with Python 3 and a full JDK 17. The local
workstation uses the shared 68 °C gate, one worker and a 160 MiB JVM heap.
Choose a fresh output directory for each run. The recorded output is under
`build/continuation-wp7/final`. Generated files stay outside the module.

```bash
source build/continuation-1229/environment
out=build/continuation-wp7/recheck
cold_job python3 -B tools/wp7-probe/check.py "$out" &&
cold_job bash -c 'javac --release 8 -Xlint:all -Werror -d "$1/classes" engines/winphone/portable/*.java app/src/main/java/ru/playsoftware/j2meloader/input/{ControllerInput,ControllerZones}.java tools/wp7-probe/Probe.java' bash "$out" &&
cold_job java -Djava.awt.headless=true -cp "$out/classes" io.github.eriark.abyssme.wp7.runtime.Probe "$out" play &&
cold_job java -Djava.awt.headless=true -cp "$out/classes" io.github.eriark.abyssme.wp7.runtime.Probe "$out" restore
cold_job bash -c 'sha256sum "$1/play/game.xap" "$1/board.png" "$1/solved.png" && unzip -p "$1/play/game.xap" TideLights.dll | file -' bash "$out"
cold_job bash -c 'cd engines/winphone && python3 -B -m unittest -v test_xna_content.py'
cold_job bash -c 'java tools/wp7-probe/Parse.java engines/winphone/host/*.java engines/winphone/bridge/src/{portable,wpr}/java/*.java'
```

The host compile covers the portable core and shared controller logic.
Android sources have a syntax-only check. No Gradle, Android SDK, APK,
emulator, device, ADB, publication or private runtime execution was used.
Remaining checks include a clean debug build of both selections, a package
inventory, independent game compatibility and in-app Retroid verification.
Exercise install, reimport, existing cards and saves after update, backup and
restore, picture, audible sound, real touch and controller focus, saved mappings,
pause and resume, Show FPS and exit before considering distribution.

## Follow-up with a C# compiler, 30 December 2026 local time

The next host check used a real C# compiler and an original game.
The earlier Tide Lights and Clock binaries were emitted directly by Python.
The existing selector, sticker notice and shared controls were left in place.

### Source selection

No authorized independent WP7 game was identified in the tracked test games,
Archive games or app tests. The [Astro Flare project](https://github.com/JoeMarsh/Astro-Flare-Rampage)
describes its game but I could not confirm an applicable grant there.
The author terms for [Moto Trial Racer](https://github.com/microsoft/moto-trial-racer-wp/blob/946455688d051c698dd2f0606fb6b09358ba7065/Licence.txt#L267-L288)
and [Solitaire](https://github.com/microsoft/solitaire-wp/blob/master/Licence.txt#L268-L289)
refer to Microsoft Mobile devices. I left all three out of the Linux test.
No third-party XAP, protected package or original phone framework was used.

[Signal Dock](../../tools/wp7-probe/csharp/SignalDock.cs) 1.0.0.0 is new
GPL-3.0-only C# 4 homebrew. The game moves a boat, drops six signals, tests
collisions, counts catches and saves its progress. A second contact widens
the boat. The [framework](../../tools/wp7-probe/csharp/Framework.cs) and
[storage](../../tools/wp7-probe/csharp/Storage.cs) sources are original
compile-time declarations. [Packaging](../../tools/wp7-probe/csharp/package.py)
takes the unmodified compiler output and generated PNG, XNB and manifest data.
Only SignalDock.dll is present as code in the XAP. Neither stub assembly is in
the XAP or Java class path. This host build references System.Private.CoreLib.
The Java player accepts that metadata name alongside mscorlib and still
resolves only its explicit method implementations. This host test uses WP7
manifests and does not establish compatibility with Microsoft hardware.

### Host tool provenance

Only the standalone compiler and Linux runtime were fetched for this follow-up.
They are local test tools under `build/continuation-wp7/csharp`, outside all
Android source and asset directories. There was no system package installation
or .NET SDK. Both upstream archives stay ignored.

| Tool | Verification |
| --- | --- |
| [Microsoft.Net.Compilers.Toolset 4.11.0](https://www.nuget.org/packages/Microsoft.Net.Compilers.Toolset/4.11.0) | MIT in the NuGet manifest, [Roslyn revision 5e3a11e](https://github.com/dotnet/roslyn/blob/5e3a11e2e7f952da93f9d35bd63a2fa181c0608b/License.txt). Checked the NuGet SHA-512 response header. Compiler version `4.11.0-3.24376.4`. Package SHA-256 `db165c75f0d0386d078d01448f96c93f8222320633e4fe828f5d1bf8c99b7d6f`. |
| [.NET 8.0.12 Linux x64 runtime](https://builds.dotnet.microsoft.com/dotnet/Runtime/8.0.12/dotnet-runtime-8.0.12-linux-x64.tar.gz) | [MIT license](https://github.com/dotnet/runtime/blob/v8.0.12/LICENSE.TXT) and separate included component notices. Checked the SHA-512 from the [publisher's release metadata](https://dotnetcli.blob.core.windows.net/dotnet/release-metadata/8.0/releases.json). Archive SHA-256 `d69c1c9f1cef10af5a702a7a5c0120405ff90f3be37c3c7f8b6893e366804434`. |

The game was compiled with optimizations and deterministic output. SignalDock.dll
SHA-256 was `18f88c317bd94ff07bced50f6676eaf1bbf12d7681fe18511f65339fe36c07b6`.
The local XAP SHA-256 was `b9acf2c9fb40ac438c1f5f64cf3876ad626406f968efbb0384776b67e9d748bd`.

### Changes driven by compiler output

The previous host classes stopped at `Unsupported CIL 0x8d in .ctor at 2`
on this XAP. Roslyn emits `newarr`, a static field token and
`RuntimeHelpers.InitializeArray` for the lane table. The player now reads
bounded ClassLayout and FieldRVA data. It also accepts one-dimensional
Int32 and Color arrays, typed element access and managed field addresses.
The compiler updates Vector2.Y through `ldflda`, `ldind.r4` and `stind.r4`.
The player replaces the addressed value without changing other copies.

The graphics additions cover [creating and filling a texture](https://docs.monogame.net/api/Microsoft.Xna.Framework.Graphics.Texture2D.html),
clamping the boat position and Rectangle.Intersects. The
[three-argument effect call](https://docs.monogame.net/api/Microsoft.Xna.Framework.Audio.SoundEffect.html)
accepts centered mono playback. Volume scales PCM samples and pitch changes
the playback rate. Pan away from center and simultaneous mixing remain
unsupported. Array limits are 262,144 elements each and 1,048,576 allocated
elements per session. Initializers and texture uploads share a transfer limit
of 1,048,576 elements per startup or tick. Dynamic texture allocations count
against the content budget.

### Signal Dock results

The [Java harness](../../tools/wp7-probe/csharp/SignalProbe.java) loads the
XAP through the same Xap, Assembly, Interpreter and Xna classes as the
portable Android player. It inspects the rendered pixels and audio buffers.
No title, game ID or game rules are used in the runtime.

| Process | Observed behavior |
| --- | --- |
| First JVM | 96 submitted frames. A missed signal flashed the waterline. The shared stick mapper moved the boat off center. A second mapped contact extended it to catch the signal. Releasing both restored normal width. The FPS source stopped on pause. A short mapped press after resume caught the second signal. |
| New JVM, same card | 117 submitted frames. The saved two lamps were lit and the third signal appeared in its expected lane. A different button location and three short touches completed all six catches. A tap on the clear screen restarted the game with no lit lamps. |

Each posted frame matched the shared FPS source. Six effects delivered
1,920 samples each with absolute peaks over 6,500 and at most 7,000,
consistent with half volume. The first five had a 16 kHz playback rate and
the last used 32 kHz for the requested octave. The inspected captures are
`signal-drag.png`, `signal-saved.png` and `signal-complete.png` in the
ignored `build/continuation-wp7/roslyn` directory. This is simulated time
and host PCM. Physical gamepad input, Android MotionEvent delivery, saved
mapping profiles, visible FPS and audible Android playback remain unchecked.

Recompiling just the game with Roslyn optimizations disabled produced a
different DLL and XAP in `build/continuation-wp7/roslyn-unoptimized`.
Both processes passed again with 96 and 117 submitted frames. SHA-256 matched
between builds for each of the three PNG captures. The unoptimized DLL
SHA-256 was `202ab3fbc513ed7386e66cef182b663c53712b6cf2bac129bd173bec5b43e61b`
and the XAP SHA-256 was `256204775f5c1c187d4ec6ed8f7e462686bfafa8ed675137d60af74ef046379e`.

The same compiled Java classes passed the original two-process Tide Lights
test, Clock exit test, separated ZIP path spellings and all seven rejection
cases in `build/continuation-wp7/after-roslyn`. The original generated DLL and
XAP digests were unchanged. The integration flags are still
`-Pwp7Probe=true -Pwp7Core=portable`. There was no Gradle, Android, device,
APK, release or independent third-party game test in this follow-up.

### Repeating the compiler check

Use a fresh output directory. The local tool directory contains the
extracted Linux runtime and the following files from
`tasks/netcore/bincore/` of the [NuGet package](https://www.nuget.org/packages/Microsoft.Net.Compilers.Toolset/4.11.0).
Only `csc.dll`, `csc.deps.json`, `csc.runtimeconfig.json`,
`Microsoft.CodeAnalysis.dll` and `Microsoft.CodeAnalysis.CSharp.dll` are
needed. The [compile script](../../tools/wp7-probe/csharp/compile.sh) makes
one direct Roslyn invocation per step. No build server runs.

The commands below show each foreground job under the shared workstation
lock. The local run additionally used `build/continuation-wp7/csharp/env`
and its `wp7_job` wrapper around `cold_job` to pause only its own child at
78 °C, resume below 68 °C and abort the child if cooling took too long.
Use `wp7_job` in place of `cold_job` when sourcing that local environment.
Do not nest locks. All production and test sources remain separate from
the local heat controls.

```bash
source build/continuation-1229/environment
export DOTNET_ROOT="$PWD/build/continuation-wp7/csharp/runtime"
export CSC_DLL="$PWD/build/continuation-wp7/csharp/compiler/csc.dll"
export DOTNET_CLI_HOME="$PWD/build/continuation-wp7/csharp/home"
out=build/continuation-wp7/roslyn-repeat
cold_job bash tools/wp7-probe/csharp/compile.sh "$out" framework &&
cold_job bash tools/wp7-probe/csharp/compile.sh "$out" storage &&
cold_job bash tools/wp7-probe/csharp/compile.sh "$out" game &&
cold_job python3 -B tools/wp7-probe/csharp/package.py "$out" &&
cold_job javac --release 8 -Xlint:all -Werror -d "$out/classes" \
    engines/winphone/portable/*.java \
    app/src/main/java/ru/playsoftware/j2meloader/input/{ControllerInput,ControllerZones}.java \
    tools/wp7-probe/Probe.java tools/wp7-probe/csharp/SignalProbe.java &&
cold_job java -Djava.awt.headless=true -cp "$out/classes" io.github.eriark.abyssme.wp7.runtime.SignalProbe "$out" first &&
cold_job java -Djava.awt.headless=true -cp "$out/classes" io.github.eriark.abyssme.wp7.runtime.SignalProbe "$out" second
```

For the second run choose a fresh sibling output directory and replace
`game` with `game-unoptimized` in the third compiler command. The recorded run
reused the same two reference DLLs and Java classes. Compare the captures
with `cold_job sha256sum build/continuation-wp7/{roslyn,roslyn-unoptimized}/signal-{drag,saved,complete}.png`
using the chosen directory names.

## Shared integration and restore, 30 December

The local source matrix now selects shelf 66 with both `WP7_PROBE` and
`WP7_PORTABLE`. This brings the static projection to 29 of 31 additional
shelves over the published 59. The portable verifier also checks the
notice, illustration, isolated XAP manifest route and absence of private
runtime and player payloads. The [DEX reader](../../tools/portable_dex.py)
uses [Android's class definitions](https://source.android.com/docs/core/runtime/dex-format).
The two Android loaders must remain separate. Multidex fixtures covered
missing, referenced-only, duplicate and unexpected definitions, the private
loader, invalid tables and malformed headers. Four targeted packaging checks
and eight matrix tests passed. As a parser check, local RC11 and profile-test
APKs contained respectively 462 and one definitions in the selected
namespace, both DEX 039. Neither APK was built with this player.

After creating the Signal Dock package as above, supply the Android
platform jar, kXML2 jar and a new directory on disk.

```sh
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar" KXML_JAR="$KXML2" \
    bash tools/wp7-probe/csharp/restore.sh "$out/signal/game.xap" "$out/round-trip"
```

The [restore probe](../../tools/wp7-probe/csharp/restore.sh) compiled
both shared launcher paths separately, including the portable Android
Player and the private loader. The app's controller overlay, AndroidX
component factory, base provider, Android XML factory and archive staging
cleanup use host stand-ins. Controls in the guest exercise use the actual
ControllerInput and ControllerZones. No WPR binary is required or loaded.
The importer read the XNA title and icon, produced the same package digest
as the test source and looked up the installed game. Signal Dock saved two
catches in 96 frames, then [HandheldBackup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
restored the extracted package in another JVM. A fresh player continued
from two to six and started a replay in 117 more frames. The saved and
completed PNGs matched the earlier direct runs. The original XAP,
metadata, icon and private save sentinel survived. Restoring the first copy
again left the updated settings unchanged. The probe recorded these SHA-256 values.

- Initial progress `b77b675e52def76cb469e34ab23f5f3fe7dd1b63770f10cc6c88c57069764d13`.
- Existing progress after a second restore `8766b34c60a9cf1eaf2da15253b8aeb6022f5e700e58e193de15f6c3a8b4726f`.

Local evidence is in `build/continuation-1229/wp7check` and
`build/continuation-1229/logs/{wp7check,wp-integrate,dex-read}`.
The probe begins with extracted files. APK merging, a full Android backup
archive, UI, physical controls and third-party game compatibility remain open.
