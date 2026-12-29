# Nokia Linux applications on the standalone ARM interpreter

**29 December 2026, continued after midnight on 30 December in Jerusalem.**
Local Linux host work for [#78](https://github.com/EriArk/JavaEmulator/issues/78)
and the source replacement in [#161](https://github.com/EriArk/JavaEmulator/issues/161).
The [November check](2026-11-30-linux-phones.md) covers a different, private
Linux guest on Retroid. Its device results stay separate. The integration
keeps the original platform IDs, installed cards and existing saves.

## What runs

The [optional module](../../engines/gp2x/mobile/) reads the installed Debian
package in memory and interprets its own ARM instructions. It resolves selected
armel C, old GNU C++, SDL 1.2, SDL_image and SDL_mixer calls. This includes
startup constructors, guest event filters and the 20-byte handset SDL event
layout. Graphics, audio decoding, virtual files and checkpoints reuse
[GamePark source](../../engines/gp2x/portable/) without modifying it. The
CPU implements A32 and a scalar VFP subset locally, using only the existing
[register and snapshot interface](../../engines/arm/sky/arm.h). The build
uses system zlib and the MIT option for [stb](https://github.com/nothings/stb/blob/21866938dc8288aec83f31bb02e655a0d3847cd7/LICENSE).
The [pins](../../engines/gp2x/mobile/stb.sha256) match the existing
[source manifest](../../engines/gp2x/portable/prepare.py). The generated
notice includes the upstream license and the [device art credits](../../design-concepts/platform-stickers/README.md).

There is no system image, Nokia firmware, kernel, QEMU, handset shared
library or game in the module. The limited launcher reader resolves a direct
executable or a literal working directory and one executable. A matching
configuration copy instruction in Alien Blaster's post-install file exposes
read-only defaults under the virtual home. No shell, maintainer script,
guest syscall or guest library is executed by the host.

## Authorized test inputs

Both game hashes match the [November package list](2026-11-30-linux-phones.md).
The offline replay checks the supplied bytes before opening them. Packages,
extracted data, captures, binaries and checkpoints remain in the ignored
`build/continuation-nokia/` tree. They are excluded from the source handoff.

| Local name | Provenance and edition | SHA-256 |
| --- | --- | --- |
| `alien.deb` | [Maemo Extras Fremantle free pool](https://maemo.plan9.de/apt-mirror/mirror/repository.maemo.org/extras/pool/fremantle-1.3/free/a/alienblaster/alienblaster_0.1-2_armel.deb), Alien Blaster 0.1-2 armel. [Upstream GPL project](https://www.schwardtnet.de/alienblaster/) | `4162a2859920ffb9b444a49d8dfe600ddc0f68fa65d8c8310dc60d32f1146f74` |
| `quest13.deb` | [N9 OpenRepos mirror](https://n9.mpw.sh/setup/), [package index](https://n9.mpw.sh/openrepos/Packages.gz) and [A Quest Too Far 1.3-maemo13 armel](https://n9.mpw.sh/openrepos/games/questtoofar_1.3-maemo13_armel.deb). Geoffrey White's `opt/questtoofar/readme.txt` specifies GPLv3 or later | `b3aa506f5e084430f6cd948b88c3f3429efc80fe9ff3d55d472c1b92c0c1ea09` |

The original [Harmattan port page](https://openrepos.net/content/rzr/questtoofar)
returned HTTP 503 during this check. The earlier [Fremantle 1.3-maemo11 package](https://maemo.plan9.de/apt-mirror/mirror/repository.maemo.org/extras-devel/pool/fremantle/free/q/questtoofar/questtoofar_1.3-maemo11_armel.deb)
with the same GPLv3+ readme helped diagnose startup. Its SHA-256 was
`7efb042230e38eb8d95be687709b6cea2e3b66f9749e4270e312cee17fdb84b3`.
Only the pinned 1.3-maemo13 edition counts for the N9 replay.

## Host reproduction

Use the repository root, a little-endian Linux host, C11 and C++17 compilers,
zlib development files, Python 3 and a JDK 17 with `JAVA_HOME` set. The native
test has no game or Java dependency. The default offline header directory is
`build/gp2x-portable/sources/stb`. Set `ABYSSME_NOKIA_STB` to another directory
containing the exact `LICENSE`, `stb_image.h` and `stb_vorbis.c` if needed.
The JNI check uses [Commons Compress 1.26.2](https://repo.maven.apache.org/maven2/org/apache/commons/commons-compress/1.26.2/),
[Commons IO 2.16.1](https://repo.maven.apache.org/maven2/commons-io/commons-io/2.16.1/)
and [Commons Lang 3.14.0](https://repo.maven.apache.org/maven2/org/apache/commons/commons-lang3/3.14.0/)
from Maven Central, with their Apache 2.0 notices. The [jar pins](../../tools/nokia-linux-probe/importer.sha256)
give filenames and SHA-256 values. Place them under `build/continuation-nokia/inputs`
or set `ABYSSME_NOKIA_JARS`. The optional two Debian inputs use the names above
in `inputs`. Omit both JNI arguments to run only generated packages.

The shared workstation's `cold_job` acquires `build/continuation-1229/cpu.lock`
and starts one nice 18 command below 68 °C. The scripts use that function
internally. The Java check limits the VM to one CPU and a 160 MiB heap.
On a separate cold host without this local helper, use `nice -n 18` in place
of `cold_job` and omit the source line. All commands are offline.

```bash
source build/continuation-1229/environment
bash tools/nokia-linux-probe/build.sh
cold_job python3 -B tools/nokia-linux-probe/check.py -v
bash tools/nokia-linux-probe/jni.sh build/continuation-nokia/inputs/{alien,quest13}.deb
NOKIA_CAPTURES=1 bash tools/nokia-linux-probe/replay.sh build/continuation-nokia/inputs
```

Omit `NOKIA_CAPTURES=1` to run without Pillow or PNG output.
[The replay](../../tools/nokia-linux-probe/replay.py) records ticks, SDL key
transitions, new frames, panel CRC-32 values and interleaved PCM checksums.
It reopens the package in a new process for each slice. A restored panel
must match the last saved panel before the next guest instruction and the
new session's presentation counter must still be zero.

## Observed results

The host library linked with undefined symbols disallowed. `nm -D --defined-only`
listed just the 13 functions declared in `nokia_linux.h`. The three shell
scripts passed `bash -n`. A dry run with
`git apply --check build/continuation-nokia/nokia-linux-wiring.patch`
passed on the shared main checkout at `7806a061`. This checked patch context
only. The local implementation was uncommitted.

All five [native test groups](../../tools/nokia-linux-probe/check.py) passed.
The generated packages contain original A32 instructions, test rectangles,
a stereo waveform and a virtual score file. Both fixed-address and position-
independent programs ran, including relative and imported function relocations.
The checks covered both shelves,
16/24/32-bit surfaces, panel borders, scaled pointer drag and release,
simultaneous keys, a short queued tap, a sentinel after the event union,
repeated pause, silent pause buffers and no duplicate presentations while
waiting. A half-volume chunk on a half-volume channel produced exactly
`875, -875, -425, 425` at the start of each of three ticks, then silence.
The first two channels were reserved and the effect expired after 50 ms.
Loading its checkpoint reproduced the remaining sound and expiry.

The score file persisted across close and reopen. A changed package, shelf
or launcher could not mount the saved overlay. Truncated, extended and
damaged checkpoints were rejected. Tests also covered invalid paths,
duplicates, links, complex launchers, invalid relocation targets, unsupported
entry modes, a rejected direct syscall and return to the host from a busy
loop. Local reports under `build/continuation-nokia/` are `host-report.log`
and `native-final.log` (rerun including the position-independent program).

The [Java/JNI test](../../tools/nokia-linux-probe/PlayerProbe.java) passed
on JDK 17 with `--release 11`, the real importer, the proposed reflective
player lookup and the host AAudio and log stubs. Both generated packages
passed startup, display, pointer, packed key, pause, checkpoint, load, close
and reopen checks. The original virtual disk sentinel was preserved.
The importer found both historical icons and launchers. The native player
opened each historical package while paused. Gameplay below used the C
interface. The importer offered only 63 for Alien Blaster and both 63 and
64 for A Quest Too Far. The N9 test explicitly selected 64. The local
report is `build/continuation-nokia/jni-report.log`.

### N900, Maemo 5, shelf 63

Alien Blaster 0.1-2 loaded from `alienblaster` and reached the one-player
menu. KP Enter (SDL 271) selected the difficulty screen and started a flight
on Easy Going. The sampled scene showed the sea, islands, enemy craft,
the player's ship and 299 on the timer. From the same flight checkpoint,
ten neutral ticks kept the ship at about x=320. Holding Right (275) and
left Ctrl (306) for eight ticks and releasing both for two moved the ship
to about x=332. The controlled run produced a different PCM stream, with
a peak absolute sample of 5,599 against 2,041 for the neutral run. A new
process loaded the same slot and reproduced the controlled frame sequence
and PCM checksum.

| Slice | Ticks | New frames | Last 800 × 480 panel CRC-32 | PCM CRC-32 |
| --- | ---: | ---: | --- | --- |
| Menu | 10 | 4 | `f9df9f41` | `803aab6a` |
| Difficulty | 14 | 4 | `a419360f` | `c9f43c61` |
| Flight | 11 | 8 | `39090622` | `cb8dfa63` |
| Neutral | 10 | 10 | `629653bd` | `4bdabc88` |
| Right and fire, twice | 10 each | 10 each | `5abfc39a` | `976bdc7f` |

### N9, MeeGo Harmattan, shelf 64

A Quest Too Far 1.3-maemo13 used `/usr/bin/questtoofar.sh`. After 32 ticks
and four 48-tick startup slices, the next slice presented the title at
zero-based tick 19. Two Space taps entered the cave. Up revealed more
of the map and moved the character toward a snake. The encounter showed
a hit for 10 damage with 50/50 HP on dungeon level 1. Repeating from
the map checkpoint produced the same five presentation times and panel
checksums. The final three presentations showed identical pixels.
All sampled N9 PCM buffers were silent.

| Slice | Ticks | New frames | Last 854 × 480 panel CRC-32 |
| --- | ---: | ---: | --- |
| Startup and title | 272 | 1 | `9b12d67e` |
| Cave | 43 | 2 | `b767e678` |
| Map | 50 | 4 | `8996b289` |
| Encounter, twice | 38 each | 5 each | `18189acd` |

The final host run recorded `build/continuation-nokia/replay-report.log`
and `build/continuation-nokia/replay-uk3jmryG/{alien,quest13}/` with text
traces and locally inspected PNG captures. Frame counts refer to SDL
presentations, including repeated artwork. They are independent of wall-clock
speed. Game-native file persistence was exercised with the generated program.
Both historical games used the interpreter checkpoint path.

## Integration boundary

- Keep [LinuxPhoneDeb](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LinuxPhoneDeb.java),
  `LinuxPhoneLibrary`, `card.pkg`, `entry`, `maemo` 63 and `meego` 64.
  [The C interface](../../engines/gp2x/mobile/nokia_linux.h) takes the shelf,
  package path, newline-separated `arguments()` and a dedicated existing
  directory. Serialize all calls for one guest per library.
- At 60 virtual ticks per second, `nokia_step` outputs 800 stereo frames at
  48 kHz. A true return means fresh opaque ARGB8888 pixels at 800 × 480 or
  854 × 480. Use `nokia_done` and `nokia_error` to distinguish a wait from
  termination. Pass SDL symbols and panel coordinates to `nokia_key` and
  `nokia_touch`. Scaling fits the source aspect and maps touch back into it.
  `nokia_pause(true)` releases input and flushes writes. A manual load uses
  `nokia_checkpoint(false)` followed by `nokia_screen` for the restored pixels.
- [NokiaPlayer](../../engines/gp2x/mobile/java/io/github/eriark/abyssme/gp2x/NokiaPlayer.java)
  implements the existing `Gp2xPlayer` interface. It retains `LinuxPhoneKeys`,
  touch, pause, save/load and `Gp2xActivity.frame` as the input to the shared
  Show FPS path. The JNI frontend uses the shared handheld runner and reports
  fresh surfaces, with a one-time redraw on load. It keeps `gph.files` and
  `slot.gphstate` under `<engine>/data/<id>/nokia-arm-v1/`. An existing
  `sd.qcow2` blocks this route to preserve the original progress.
- The optional debug flags are `-Pgp2xProbe=true -Pgp2xCore=portable
  -PnokiaCore=portable`. The [bridge](../../engines/gp2x/bridge/build.gradle)
  adds the two handset stickers, a Debian MIME filter and only the
  selected stages. The [dispatcher](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPhones.java)
  uses fixed class names and preserves errors from the selected player.
  The Linux, webOS and Sailfish guests stay separate.
- [Build](../../engines/gp2x/mobile/build.sh) from the existing GamePark
  sources. The offline NDK recipe targets ARM64 API 29. The intended
  `build/nokia-portable` stage contains
  `jniLibs/arm64-v8a/libabyssnokia_portable.so` and
  `assets/licenses/nokia-portable.txt`. The combined notice includes the
  [author credit](https://commons.wikimedia.org/wiki/File:Nokia_N900,_type_RX-51-7969.jpg)
  and license for [each sticker](https://commons.wikimedia.org/wiki/File:Nokia_N9.jpg).
  Expected SHA-256 after the credit update is
  `9840fa512a83ef3b2e055965967e1babf04431e3e8b4b1c15d20bc7fb2c841d5`.
- The JNI probe also passed through the shared dispatcher's 48 selection
  cases, both generated packages, a second start, checkpoints, the virtual
  disk refusal and both original game packages. Alien Blaster selected 63.
  A Quest Too Far offered 63 and 64 and opened as 64. This last launch
  check opens and closes the real inputs with emulation paused.

## Limits

The reader accepts the three standard ar members with plain or gzip tar,
up to 32 MiB input, 1 MiB control, 48 MiB data, 16 MiB per file and 2,048
regular files. It rejects links, duplicate file paths and traversal.
The loader covers little-endian ARM ET_EXEC and a subset of ET_DYN with
REL relocations. RAM is 96 MiB including the display and C++ arena.
A step allows up to 600,000 main instructions, with additional yields for
bulk library operations. The overlay supports 64 files, 2 MiB each and
8 MiB total. Checkpoints are local to the component, package, arguments
and shelf. No legacy disk or state conversion is implemented.

Unsupported areas include Thumb, NEON, hard-float calling conventions,
general C++ exceptions and dynamic linking, Linux processes and services,
Qt, Hildon, Harmattan invoker and GLES. SDL key repeat and Unicode are
incomplete. Mixer timing uses whole ticks with up to 16 effects plus music.
Only signed PCM buffers were checked. Host AAudio stand-ins discard output.
No real-time speed, speaker output or complete playthrough is established.

No Gradle, SDK, APK, device test, installation update, physical controls,
Android layout or FPS overlay inspection, backup round trip, private build
comparison or live release check was performed. Device validation and
release decisions remain open.
