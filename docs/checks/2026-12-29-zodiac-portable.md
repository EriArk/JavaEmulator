# Tapwave Zodiac standalone runner, 29 December 2026

Local Linux x86-64 result for shelf 49. The [local registry](../PLATFORM_ISSUES.md) identifies [Tapwave Zodiac #85](https://github.com/EriArk/JavaEmulator/issues/85). A read-only GitHub check on 29 December confirmed that [#161](https://github.com/EriArk/JavaEmulator/issues/161) coordinates independent replacements for components with unresolved redistribution terms across platforms. The standalone runner executed a generated interactive application and 16 unchanged native modules from the official ScummVM Zodiac package. Graphics and demo testing followed the initial command-line checks below.

## Inputs and redistribution boundary

- The [private build](../../engines/zodiac/native/build.sh) pins [Ecliptic 5edb1a165ff5dc4e7fc1774f13c5fd8478691d28](https://github.com/vs-sr-dev/ecliptic/tree/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28). Its [license](https://raw.githubusercontent.com/vs-sr-dev/ecliptic/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28/LICENSE) is MIT, copyright 2026 Samuele Voltan. The upstream tar.gz SHA-256 was `9dad8d6d4e30afe583a28912ce0fa46d6a80e57a59e4a27980ba9c990fbcbc5c`. Its LICENSE matched the private Ecliptic.txt byte for byte, SHA-256 `43e86cda77fdfbae61e09ea0076a55205aee1e5d2589d5b3ed0d4277b065857d`.
- Upstream CMake requires Unicorn, SDL2, SDL2_image and zlib. The private Android child statically links Unicorn ARM and M68K `8028ec436f2d9376525352dd38ed9ed6b9f6be10`, SDL2 `5d249570393f7a37e037abf22cd6012a4cc56a71` and SDL2_image `c1bf2245b0ba63a25afe2f8574d305feca25af77` with GPL-3.0-only host code. The [existing audit, row 49](2026-12-01-public-platform-audit.md) records the Unicorn/QEMU linkage problem inside that child.
- Ecliptic ships generated files. At that pin, [gen_glue.py](https://github.com/vs-sr-dev/ecliptic/blob/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28/tools/gen_glue.py) reads Tapwave 1.1 SDK TwGlue.h, [gen_traps68.py](https://github.com/vs-sr-dev/ecliptic/blob/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28/tools/gen_traps68.py) reads CoreTraps.h and TwTraps.h, and [gen_r9map.py](https://github.com/vs-sr-dev/ecliptic/blob/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28/tools/gen_r9map.py) uses a Zodiac 1.1 ROM. Rebuilding the checked-in Ecliptic sources does not require running those generators. The private path can also use an owner's ROM for guest services and data.
- The [independent runner](../../engines/zodiac/portable/) uses original GPL-3.0-only loader and service code. Interoperability references included Ecliptic's [format notes](https://github.com/vs-sr-dev/ecliptic/blob/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28/docs/01-material-survey.md), `src/tna.cpp`, service names and call numbers, and the ScummVM source and guest stubs. It implements selected ABI calls and constructs its own call gates. No Ecliptic source or generated tables, Unicorn/QEMU, 68k core, SDL, SDK, ROM, keys, fonts, synthesizer, games or ScummVM binaries are staged. No security service or ROM entry point is emulated.
- The [existing ARM wrapper](../../engines/arm/sky/) was used read-only. Its [preparer](../../engines/arm/sky/prepare.py) verifies [SkyEmu c40cef7797143a37ae57dc771cd32899e02191f9](https://github.com/skylersaleh/SkyEmu/tree/c40cef7797143a37ae57dc771cd32899e02191f9) `src/arm7.h` SHA-256 `ca91de27c5d84e2c6804a2ae33534fc2a9a2bf29f359073d533576f0b1050b86` and MIT LICENSE `1f91405749a4baea5d57b812f4c995949c5008d77a6804d956be82c40b5c5e00`. The staged notice includes that license, SHA-256 of the combined text `9edfb6212aabfc5bb8a75c32ceb53e4ff388c210cae640d0f729a820be17dc72`. The [existing sticker credit](../../design-concepts/platform-stickers/README.md) lists Evan-Amos and public domain. The WebP matched `0b61eaa477bd63847d449131516738ce86009277e4745353963dd69f6da98e8a`.

## Host results

The [probe](../../tools/zodiac-probe/check.py) assembled an original ARMv4T guest from [diagnostic.s](../../tools/zodiac-probe/diagnostic.s). It compiled the repository's ZodiacMedia, ZodiacCard and ZodiacLaunch with a Java fixture. No Android classes were built.

- The real scanner selected one application in a mixed ZIP. The command included the companion resource PDB, installed PALM and SimpleInstaller CARD files, and omitted firmware. First launch copied a synthetic existing card once. Reimport kept the modified portable file and left the private card and RAM sentinels intact. A private command still selected its own runner, RAM and optional ROM argument. Linked directories and parent traversal were refused.
- The ARMZ application initialized and ran ARM and Thumb, read PRC and PDB resources, filled and blitted a 16 by 8 surface and produced a 480 by 320 framebuffer. The test compared all 153,600 pixels after launch and input changes. The guest checked left and A together, analog values −8192 and 4096, and pen position (77, 113). Release, pause, save while paused, resume with cleared input, guest exit and a fresh ARMC process passed. The second process read the saved preference (version 3, value 31) and SD byte 5. Each checked 44.1 kHz PCM packet contained 441 stereo pairs (8192, −16384).
- Sixteen generated errors returned a length-checked E packet and status 1. They cover short input, invalid offset, truncated and trailing gzip data, bad TNA version, ambiguous modules, wrong type and resource ID, unknown ScummVM code, unsupported security and 68k calls, a direct ROM read, null write, an unknown supervisor call and nonzero initialization and application returns. Separate checks rejected a damaged preference and a firmware argument while retaining a good preference.
- The optional input was the [official ScummVM 0.11.1 PalmOS Zodiac ZIP](https://downloads.scummvm.org/frs/scummvm/0.11.1/scummvm-0.11.1-palmos-zodiac.zip), matched to the [download listing](https://www.scummvm.org/en/downloads/) SHA-256 `87225663ba3c4dc715c338f3e40ac0dbd451e991b99b661fe52df6c02d74ce78`. The [source tree](https://github.com/scummvm/scummvm/tree/5d6afdd765c24f58741843c757b9a8752c32f135/backends/platform/PalmOS/Src) contains GPL-2.0-or-later headers. The host supplies the launcher feature arguments described in `args.h`, `globals.h` and `native/zodiacARM.cpp` directly to the unmodified ScMD/ScVM databases. No game files were used. The normal app scanner accepts appl PRCs, so this direct module test does not demonstrate ZIP installation of ScummVM.
- Sixteen of 17 modules completed `--list-games` with the expected row counts, initialization result 0, PilotMain result 0, guest log exit code 0 and clean process exit. AGI listed one row and SCUMM listed 66. Both also reported version 0.11.1 and read a generated card configuration via `--list-targets`. Initially both stopped on direct ROM access after BmpGetBits. The Kyra module has 16 ARMC segments without the required version 1 header in resource 1. The 68k frontend lacks the entry resource. Both remain rejected.
- The host PIE has only `libz.so.1` and `libc.so.6` in DT_NEEDED and 0x4000 LOAD alignment. The revised base probe passed in `stage/probe-d1dmmj4i`. The earlier pre-graphics run in `stage/probe-dm5ofbp_` also passed under ASan and UBSan in `sanitized/probe-mdaxxih0` with the shared CPU uninstrumented and leak checking off. Sanitizers were not repeated after the graphics and save changes. All paths here are under ignored `build/continuation-zodiac/`.

## ScummVM graphics and OpenQuest

The runner identifies a client build by the expanded ARMZ length and CRC32, then binds the entire application function `_TwGfxOpen` to the ordinary two-argument graphics service. This is an application-level replacement for the [platform-specific helper](https://github.com/scummvm/scummvm/blob/5d6afdd765c24f58741843c757b9a8752c32f135/backends/platform/PalmOS/Src/zodiac_gfx.cpp). The CPU sees a call to the runner's existing graphics gate at that guest symbol. The input file stays unchanged. No ROM address is served, no signature service is provided and no SDK code is required. The module fingerprints select an ABI. The host probe separately verifies the full input SHA-256 values.

The [Palm caption](https://github.com/scummvm/scummvm/blob/5d6afdd765c24f58741843c757b9a8752c32f135/backends/platform/PalmOS/Src/be_os5.cpp) uses indexed bitmap windows and a small original font. The game uses its own text and art. The graphics path handles the guest's monochrome status bitmaps, RGB565 and indexed copies, overlays and clipping. Card directory enumeration handles the empty and last entries and skips links. A case-insensitive lookup prefers exact names. The guest receives frontend defaults of 50 percent volume and 32,768 KiB startup memory.

The test used Michael Sheail's [OpenQuest ScummC 0.1.0](https://github.com/AlbanBedel/scummc/releases/download/v0.2.0/openquest-scummc-0.1.0.tar.gz) from [ScummC release v0.2.0](https://github.com/AlbanBedel/scummc/releases/tag/v0.2.0), asset 509264, 938,136 bytes. The measured SHA-256 was `7085417706af4463a10b07238e80d56a64b90d1300a4ecd68bd35554261695c3`. The archive README and LICENSE were checked. The [port README](https://github.com/AlbanBedel/scummc/blob/v0.2.0/examples/openquest/README) grants GPL-2.0-or-later for binaries and sources and credits Michael Sheail for the game material. The included scripts credit Alban Bedel and Gerrit Karius. Only the three files in its bin directory were used as game data. The port deliberately uses the identifier `tentacle`. ScummVM prints a different title and an unknown-version warning for it. No commercial game data was involved.

| Observed on Linux | Local evidence |
| --- | --- |
| AGI drew the loading caption and the 480 by 320 classic launcher after falling back from a missing theme. | `graphics/test/agi-8hjcojn_/{1,last}.png` |
| The unmodified SCUMM engine drew the OpenQuest title. Pen input at (315,144) led to the skyline and a moving craft. Home advanced the intro to the office. | `graphics/test/scumm-1afo0pm2/last.png`, `graphics/test/scumm-30p9rxgk/last.png`, `graphics/test/scumm-tz0zlxrz/last.png` |
| The demo's own `src/common.scc` entry `boot_param=1` opened the interactive office with verbs and inventory. Fn opened the guest menu. Taps on Save, slot 1 and Save wrote a 10,339-byte gzip file. It expanded to 88,588 bytes with SCVM version 73 and name Save 1. | `graphics/test/scumm-w1t14tdr/{8,12,16}.png` and `card/PALM/Programs/ScummVM/Saved/openquest.s01` under that run |
| A fresh process with `save_slot=1` and no office boot parameter read the slot on a fresh card and rendered the office. | `graphics/test/scumm-pezfot4x/trace` and `last.png` |
| A separate attempt to replace the same slot was interrupted while paused. The s packet reported an unfinished save. The earlier file remained byte-identical and no temporary slot remained after pipe closure. | `graphics/test/scumm-lnbvz696/` |

The first successful save and load preceded the atomic replacement change. The current SCUMM slot handling defers the client's delete/create/truncate sequence and publishes a nonempty replacement after successful sync and close. One slot can be written at a time. A host exit request during the write reports that saving is still in progress. This protects the previous closed slot during the tested interruption. Power loss and arbitrary filesystem failures were not simulated.

The captures in the table used the original module databases. The host-only `--scummvm-arg` option can pass one argument directly to a module. The checked SHA-256 values for `Mods/scumm.engine` and `Mods/agi.engine` are `9ed9dad7fcafbc19a8c77321018eb38e74b04fec9013f3c17a38d2c5f2e2c51d` and `02fa438ef23ea5b84939c4fb74a53891471d07a60702a46e276916a07c4d8339`.

For the normal library import, the [OpenQuest fixture](../../tools/zodiac-probe/openquest.py) put the unchanged ARMZ resource 1 and Tbmp resources into an `appl` PRC with creator `ScVM`. The optional `Zarg` resource 1 names a card INI section using 1 to 31 characters from `[a-z0-9_]` followed by NUL. The target here was `openquest`. The host Java scanner, installer and command builder accepted `graphics/oq1/game.zip` (SHA-256 `aa6986fb182d1c27a05553033ccdb4d94ef16a5e80897d41b458ac2170009136`). The runner rejected an option, a path and an unterminated target with explicit errors. The prepared ZIP stays in ignored local storage. The app cannot install the original 68k launcher as a native game.

The imported version reached the title in `graphics/oq1/title-pwjmuk2s/title.png`. The initial automated tap sent both transitions together and timed out waiting for the skyline. The fixture now holds the pen down across ten PCM packets. A low-load offline check matched all six region checksums against prior captures, decompressed the slot and compared its bytes after interruption. The corrected live sequence through the prepared ZIP remains to be rerun when the host is cool. The separate direct-module runs above establish the gameplay and save observations.

## Reproduction from the repository root

This used GCC 13.3, system zlib with development headers, GNU arm-none-eabi-as and objcopy 2.42, Python 3.12.3 and OpenJDK 17.0.21.1. The Java fixture sets one active CPU and a 160 MiB heap. Put these tools on PATH. The following uses the local verified SkyEmu cache. On another host point the variable at the same two upstream files. No probe downloads files.

These are individual reproduction commands for an idle host. Run one job at a time and allow cooling between commands. The original tests used a 75 °C entry limit. During concurrent Godot work the limit was lowered to strictly below 68 °C at thermal_zone0. The wrapper below checks entry only. Defer builds, emulation, JVM and sanitizer runs during that load. For brief offline checks the local controller used 11 ms slices separated by at least 98 ms, releasing the shared lock and checking temperature and available memory before resuming. It required more than 3,400,000 KiB available. The offline capture check started at 63 °C and sampled up to 71 °C over 20 slices. Reduce CPU duty further if a run exceeds four seconds.

```bash
export work="$PWD/build/continuation-zodiac"
export ZODIAC_STAGE="$work/stage"
export ABYSSME_SKYEMU_SOURCES="$PWD/build/arm-review/sky"
export TMPDIR="$work"
export zodiac_lock="$PWD/build/continuation-1229/cpu.lock"
mkdir -p "$work" build/continuation-1229
zodiac_check() {
    (
        flock -n 8 || exit 75
        read -r temp < /sys/class/thermal/thermal_zone0/temp || exit 75
        (( temp < 68000 )) || exit 75
        exec nice -n 18 "$@"
    ) 8>>"$zodiac_lock"
}
```

Exit 75 means the lock or temperature prevented a start. The [slot fixture](../../tools/zodiac-probe/slot.c) uses the actual card implementation with a small test bus and no emulation. It checks publication on close, a rejected oversized write, case matching and directory enumeration with a symlink. Its final compile was deferred after the controller ran out of cool intervals. The last attempt started at 65 °C, used 9 ms slices with 130 ms breaks, then increased breaks to 220 ms after four seconds. No passing result is claimed for this fixture. Use a new empty directory.

```bash
slot_run=$(mktemp -d "$work/slot-XXXXXXXX")
zodiac_check cc -std=gnu11 -O0 -Wall -Wextra -Werror -Iengines/zodiac/portable \
    engines/zodiac/portable/storage.c tools/zodiac-probe/slot.c -o "$slot_run/slot"
(cd "$slot_run" && zodiac_check ./slot && test -z "$(ls -A ram)")
```

For the base checks, omit the final two probe arguments to run only the generated fixtures.

```bash
zodiac_check bash engines/zodiac/portable/build.sh host
zodiac_check readelf -hdWl "$ZODIAC_STAGE/host/libzodiac_portable.so"
zodiac_check python3 tools/zodiac-probe/check.py "$ZODIAC_STAGE" --scummvm "$work/ScummVM.zip"
```

For the optional demo exercise, use both original archives at the pins above. Keep the same new lab directory across the five commands. Each play phase updates only the test card's INI and records its own captures. The save phase expects a fresh slot. The last two phases require that save. The play fixture allows 15 seconds per phase and checks the framed output. The pending timing check is described above.

```bash
lab=$(mktemp -d "$work/demo-XXXXXXXX")/openquest
zodiac_check python3 tools/zodiac-probe/openquest.py "$ZODIAC_STAGE" "$lab" prepare \
    --scummvm "$work/ScummVM.zip" --demo "$work/graphics/ref/openquest.tar.gz"
zodiac_check python3 tools/zodiac-probe/openquest.py "$ZODIAC_STAGE" "$lab" title
zodiac_check python3 tools/zodiac-probe/openquest.py "$ZODIAC_STAGE" "$lab" save
zodiac_check python3 tools/zodiac-probe/openquest.py "$ZODIAC_STAGE" "$lab" interrupt
zodiac_check python3 tools/zodiac-probe/openquest.py "$ZODIAC_STAGE" "$lab" load
```

The earlier optional sanitizer check used the following commands in the same shell.

```bash
mkdir -p "$work/sanitized/host"
zodiac_check cc -std=gnu11 -O1 -fwrapv -fno-strict-aliasing -Iengines/arm/sky \
    -isystem "$ZODIAC_STAGE/sources/src" -c engines/arm/sky/arm.c -o "$work/sanitized/arm.o"
zodiac_check cc -std=gnu11 -O0 -g -Wall -Wextra -Werror -fsanitize=address,undefined \
    -fno-sanitize-recover=all -no-pie -Iengines/arm/sky engines/zodiac/portable/*.c \
    "$work/sanitized/arm.o" -lz -o "$work/sanitized/host/libzodiac_portable.so"
zodiac_check env ASAN_OPTIONS=detect_leaks=0:halt_on_error=1 UBSAN_OPTIONS=halt_on_error=1 \
    python3 tools/zodiac-probe/check.py "$work/sanitized" --scummvm "$work/ScummVM.zip"
```

## Integration and open checks

The [bridge](../../engines/zodiac/bridge/build.gradle) defaults to `ecliptic`. Use `-PzodiacProbe=true -PzodiacCore=portable` to test the alternative on ARM64 F-Droid debug. Only Ecliptic requires the Palm project and private native paths. The new path has its own PRC associations and omits the unused ROM installer. It preserves the existing handoff to the Palm provider for other PRCs when both shelves are present.

On 30 December the Linux Java harness exercised four configurations with stub Android services. Each passed 14 tests. Both configurations with Zodiac recognized the original generated diagnostic and a ZIP containing it as shelf 49. Changing the resource type to a non-TNA type left the PRC unclaimed unless the Palm shelf was enabled. The empty and Palm-only configurations kept their previous behavior. The actual activity, library, card and launch classes compiled together with `ZodiacMedia` and `NativeHandheldProcess` against the local Android API JAR in both modes. The compile check supplied build flags and stand-ins for the shared activity, configuration, input, storage and library APIs.

The isolated [builder](../../tools/remote-build/build-portable.sh) selects only `jniLibs/arm64-v8a/libzodiac_portable.so` and `assets/licenses/zodiac-portable.txt` for the runner. The [packaging gate](../../tools/portable_cores.py) checks the linker, exported identity, 16 KiB LOAD alignment, zlib dependency, notice, [Evan-Amos photo](https://commons.wikimedia.org/wiki/File:Tapwave-Zodiac2-FL.jpg) and exclusions. The two Zodiac tests, two shared Linux tests and seven matrix tests used fixtures. This step brought the source projection to 24 of 31 extra ARM64 shelves. Inspect the actual Android binary, final APK and corresponding source before any distribution decision.

A fresh Linux build from the verified SkyEmu pair exported `abyssme_zodiac_portable_v1` and reproduced the pinned notice. The diagnostic rerun at `build/zodiac-portable/probe-uoichkqr` passed the real launch and card classes, second launch without overwriting progress, both ARMC and ARMZ framebuffer comparisons, input release, pause, PCM callbacks, 16 malformed or unsupported cases and recovery from invalid preferences. The earlier OpenQuest gameplay check was not repeated after the identity export was added.

The [launch contract](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacLaunch.java) is a PIE child process, `libzodiac_portable.so --headless --ram <absolute ram directory> [--install <companion.pdb>]... <game.prc>`. Its working directory is `zodiac/data/<id>/portable/` with sibling `ram` and `card` directories. The existing game and profile IDs stay in use. The first card copy consumes extra space. The two cards do not synchronize. Private RAM data is never converted.

The portable host uses `NativeHandheldProcess(listener, true)`. Commands are three little-endian 32-bit words for opcode and two arguments. K sets a key mask down or up, J sets the stick axes, T sends pen coordinates (negative x releases), P pauses or resumes and S requests a flush. Replies use one tag byte and a little-endian 32-bit payload length. R carries width and height (480 by 320), F carries ARGB words, A carries stereo S16LE at 44.1 kHz, P confirms pause, s reports flush status, E reports failure and X signals normal guest return. An empty s means success. On a nonempty s the portable activity cancels exit and displays the message. Save and exit flushes files. Each launch starts from the entry point.

The runner accepts one version 1 entry module up to 16 MiB and databases up to 32 MiB each, with up to 64 companions, 8,192 resources and 64 MiB of guest RAM. It provides selected services, one PCM stream, an SD directory with 32 open handles and a 32 MiB write limit per file, and preferences. Record databases, general Palm OS, 68k callbacks, ROM-dependent calls and MIDI remain unsupported.

No Gradle, NDK, APK, Android UI, Retroid, live release or private engine run was performed. Existing [private device results](2026-11-29-zodiac.md) remain separate. Full-game acceptance, measured performance, hardware input and audible sound, source Show FPS, lifecycle on device, existing game and save visibility after update, backup and restore, and physical screen checks remain open.
