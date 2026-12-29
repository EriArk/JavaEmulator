# GP2X, Wiz and Caanoo standalone source candidate, 29 December 2026

**Linux host only.** Local implementation for [#88](https://github.com/EriArk/JavaEmulator/issues/88)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). Previous
Retroid tests used the private Linux guests for [GP2X](2026-11-29-gp2x.md),
[Wiz](2026-11-29-wiz.md) and [Caanoo](2026-11-29-caanoo.md).
They do not validate the new host.

## Inputs and boundaries

- [SkyEmu](https://github.com/skylersaleh/SkyEmu/blob/c40cef7797143a37ae57dc771cd32899e02191f9/LICENSE)
  supplies `src/arm7.h` and its MIT notice. The existing
  [AbyssME adapter](../../engines/arm/sky/arm.c) hosts the ARM interpreter.
- [stb](https://github.com/nothings/stb/blob/21866938dc8288aec83f31bb02e655a0d3847cd7/LICENSE)
  supplies `stb_image.h` and `stb_vorbis.c` under the MIT option and its
  notice. The [source list](../../engines/gp2x/portable/prepare.py) pins the
  five files. ZIP SHA-256 for these source entries alone was
  `9b0fb32c609468922516e9d41305e80c75fc8298f7079c5727676d73d43ca641`.
- The local GPL-3.0-only implementation uses the published
  [SDL 1.2 video ABI](https://github.com/libsdl-org/SDL-1.2/blob/release-1.2.15/include/SDL_video.h),
  [event layout](https://github.com/libsdl-org/SDL-1.2/blob/release-1.2.15/include/SDL_events.h),
  [ARM stat layout](https://github.com/torvalds/linux/blob/v6.6/arch/arm/include/uapi/asm/stat.h),
  [OABI structure translation](https://github.com/torvalds/linux/blob/v6.6/arch/arm/kernel/sys_oabi-compat.c),
  [OSS requests](https://github.com/torvalds/linux/blob/v6.6/include/uapi/linux/soundcard.h),
  [framebuffer requests](https://github.com/torvalds/linux/blob/v6.6/include/uapi/linux/fb.h)
  and the existing [AbyssME device model](../../engines/gp2x/guest/display.c)
  as interface references. No SDL source, kernel code, MagicEyes code,
  vendor libraries or firmware images are compiled into this selection.
- The combined notice includes the upstream licenses and the three
  [artwork credits](../../engines/gp2x/bridge/src/main/assets/licenses/).
  Cropped [Kozuch F100](https://commons.wikimedia.org/wiki/File:GP2X_01.JPG)
  and [Elvis untot Caanoo](https://commons.wikimedia.org/wiki/File:CAANOO.jpg)
  images retain CC BY-SA 3.0 terms. The [Wiz photograph by vxv](https://commons.wikimedia.org/wiki/File:Gp2xwiz.jpg)
  is marked public domain. Package checks verify individual stickers and
  reject guest payloads in the isolated debug variant.
- The ZIP importer checks paths and file limits, resolves simple relative
  GPE launchers and preserves the original source identity. The native core
  receives a read-only game directory and opens no path named by the guest.
  ARM code runs through the interpreter, including LinuxThreads tasks and
  music callbacks. The host never invokes launcher commands. The game
  files are separate from the source kit.

## Host reproduction

Use a Linux JDK, a local Android API jar for compilation of the importer,
C and C++17 toolchains, pthreads, zlib and Python. Supply a fresh working
directory and a verified offline tree at `ABYSSME_GP2X_SOURCES`. The host
JNI target adds [test-only stand-ins](../../tools/gp2x-probe/include/) for
Android logs and an audio sink that checks the requested format. It
creates no installable package. The actual workstation used the same
translation units with a per-file compiler wrapper and cooling intervals,
`-O1` for the interpreter and C++ and `-O0` for the codecs. The following
is the repository build recipe with its default optimization flags.

```bash
work=$(mktemp -d)
bash engines/gp2x/portable/build.sh host-jni
host=$PWD/build/gp2x-portable/host
lib=$host/libabyssgp2x_portable.so
python3 -B tools/gp2x-probe/check.py "$lib"
python3 -B tools/gp2x-probe/diagnostic.py "$work/guest"
bash tools/gp2x-probe/import.sh "$work/classes"
java -Xcheck:jni -Djava.library.path="$host" -cp "$ANDROID_JAR:$work/classes" \
    io.github.eriark.abyssme.gp2x.JniProbe "$work/guest"
```

Seven [host checks](../../tools/gp2x-probe/check.py) passed. The original
ARM ELFs use real relocations and an independent stereo WAV. They tested
model-specific keys, the Caanoo axis, pen events, display and audio samples,
manual checkpoints, file persistence and rejection of malformed or foreign
state. A separate OABI test clones a writer and yields. Without the scheduler
change the parent missed the first write and exited with an error. It now
observes the first fragment before the writer can reacquire the mixer.
The real F100 program previously remained on the intro at 13 updates.

The [JNI probe](../../tools/gp2x-probe/JniProbe.java) used the checkout's
library importers and player with stand-ins for Android storage and artwork.
Raw ELF and relative launcher import passed. Missing and ambiguous targets,
an out-of-directory target and a command with redirection were rejected.
All three models displayed distinct frames for idle and B, stopped presenting
during pause, saved through the asynchronous callback, loaded after reopening
and read the virtual file again. An old `sd.qcow2` sentinel survived a
refused start byte for byte. The physical controller, Android Activity,
actual sound output and visible FPS overlay remain untested.

## Player-supplied software on Linux

The authors' [Retroguru Xump](https://www.retroguru.com/xump/) and
[rerofumi CAR](https://www.fumi2kick.com/gp2xwiz/) archives matched the
earlier test pins. The files and screen captures remain local. The host
Java importer generated the same four read-only packs as the replay
harness. Each row refers to a separate handheld binary.

| Archive | SHA-256 | Observed |
| --- | --- | --- |
| Xump F100 | `cb6b3c8e48bcd4250c374171bc090a18436505c3784693bfb9c4fd836aeaed93` | Intro, menus, pause and level 01, score increased from 0 to 1 |
| Xump Wiz | `2c4c713121084fc8ffc5bd09084abcf6d774a2ba2e84659d0c7f11552428063d` | Level 01, score increased from 0 to 6 |
| Xump Caanoo | `cce9117fc2a988213638416852cb17275dc98fcdcac08925c0b9226a469783c4` | Level 01, score increased from 0 to 7 |
| CAR Wiz | `736d4dd4a864728c05383085e4eb73a5c6ec4b10e5c6853125374cf3e4696ccb` | Rotated menu and audio |

With the appropriate original ZIPs in `$fixtures`, stage each input once.

```bash
for model in gp2x wiz caanoo; do
    java -cp "$ANDROID_JAR:$work/classes" io.github.eriark.abyssme.gp2x.ImportProbe \
        "$model" "$fixtures/$model.zip" "$work/$model.gph"
done
probe=tools/gp2x-probe/replay.py
python3 -B "$probe" "$lib" "$work/wiz.gph" "$work/wiz" --slot 550 --end 683 \
    --press 142 13 10 --press 216 13 5 --press 270 13 5 --press 340 13 7 \
    --press 477 13 7 --press 524 6 33 --press 580 6 21 --press 629 6 25 \
    --capture 525 --capture 595
python3 -B "$probe" "$lib" "$work/caanoo.gph" "$work/caanoo" --slot 440 --end 560 \
    --press 170 8 10 --press 240 13 6 --press 280 13 5 --press 356 13 5 \
    --press 422 6 32 --press 480 6 20 --press 520 6 25 --capture 419 --capture 463
python3 -B "$probe" "$lib" "$work/gp2x.gph" "$work/f100" --slot 878 --end 1100 \
    --press 190 8 12 --press 326 13 24 --press 391 13 32 --press 497 13 26 \
    --press 643 13 43 --press 732 13 30 --press 836 6 84 --press 999 6 62 \
    --capture 736 --capture 835 --capture 980
python3 -B "$probe" "$lib" "$work/gp2x.gph" "$work/f100-play" --slot 794 --end 920 \
    --press 190 8 12 --press 326 13 24 --press 391 13 32 --press 497 13 26 \
    --press 643 13 43 --press 735 6 53 --press 816 6 33 \
    --capture 728 --capture 805 --capture 873
```

The [replay check](../../tools/gp2x-probe/replay.py) compares the restored
frame and then digests each presentation decision, serial, changed image
and stereo PCM block. Independent processes matched for 133 ticks on Wiz
and 120 on Caanoo, with 67 distinct images in each continuation. A first
F100 run matched 195 ticks from tick 420. The workstation resumed this
earlier slot for the level and pause check above. Its second continuation
matched 222 ticks from tick 878, including four distinct pause images.
In another pass the same slot at tick 420 was resumed with the last
command's remaining input. Removing the pause press and moving in level
01 raised the score from 0 at tick 728 to 1 at tick 873. The 126 ticks
from the new slot at 794 matched in a fresh process, with 13 distinct
images and 80 nonzero audio blocks. The digest was
`988d729d6c2ac88f885e2466a6cdb8ecfb435e4f18b9b151ceafdb0852e6cb74`.
Use `--seed path/to/earlier/run --start 420` with the earlier tick-420
slot to avoid replaying the intro. The checked-in branch option was
also exercised on the tick-794 slot, saving again at 796 and comparing
five more ticks. The probe copies the files into a fresh directory.
This does not establish level completion or real-time performance.

## Integration

At this step, `tools/portable_matrix.py` compared the release source flags,
the recorded [RC 11 inventory](../catalogue/published.json), the tester
flags and the gallery predicate. The 11 source modules covered **20 of
31** additional ARM64 shelves. ExEn was already public. The Linux builder
kit rejected the previous incomplete input set, verified 736 upstream
files, added three RP2040 companions and restored into a new directory.
Every restored source matched. Source ZIP SHA-256 was
`4117634050823f8d739cfb1531079b36caa69d5597ec197221d8e61479707c95`,
kit SHA-256 `8d9746891b6d29add156a34631e36d0fa5df0822d155501db7c81a3d48bd3a46`.
The local selectors are `-Pgp2xProbe=true -Pgp2xCore=portable`.
Neither a production flag nor a published package changed.

The limited syscall, hardware and SDL subsets will not run every GPE.
OSS buffers can underrun. Legacy disk and QEMU checkpoints are not
interchangeable with the new overlay or slot. Test firmware-free imports,
existing libraries, saves, physical controls, pause, sound, menu exit,
relaunch and Show FPS on a real Android build before acceptance.
