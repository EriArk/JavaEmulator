# Gamebuino META and Tiny Arcade standalone cores, 29 December 2026

**Local development source and Linux checks.** This extends the work for
[DIY handhelds #113](https://github.com/EriArk/JavaEmulator/issues/113)
and [component replacement #161](https://github.com/EriArk/JavaEmulator/issues/161).
The two boards are existing private shelves. Together with the
[earlier modules](2026-12-26-portable-packaging.md) and the
[Tiger extension](2026-12-29-tiger-portable.md), seven opt-in modules now
target 13 of the 31 shelves outside the recorded public ARM64 selection.
The 59 public ARM64 and two ARMv7 counts refer to the previous inventory.
No release, tag or live store listing was rechecked.

## Component boundary

The new [ARMv6-M interpreter](../../engines/samd21/thumb.h),
[SAMD21 peripherals](../../engines/samd21/machine.cpp) and
[SD card](../../engines/samd21/card.cpp) are GPL-3.0-only project code.
The [build script](../../engines/samd21/build.sh) includes the existing
AbyssME Android frontend and TinyScreen+ display/input header. It takes no
gm0 source, private machine adapter, SDL headers, firmware, BIOS, game,
save or generated guest image as input. The original private selectors
remain available separately. See [build and test instructions](../../engines/samd21/README.md).

Hardware and library references include the
[SAM D21 data sheet](https://ww1.microchip.com/downloads/en/DeviceDoc/SAM-D21-DA1-Family-Data-Sheet-DS40001882H.pdf),
[Gamebuino META SDK](https://github.com/Gamebuino/Gamebuino-META/tree/5164dedd3822a427982ebe661d23de08fb79329b),
[TinyCircuits board package](https://github.com/TinyCircuits/Arduino-Boards/tree/105145bd3033ce5aac02b79cc569fb1c0d489365)
and [Andy O'Neill's emulator](https://github.com/aoneill01/gamebuino-emulator/tree/9631729a59f630973f0752a61010dab9104ad4c8).
The [META notice](../../engines/samd21/gamebuinometa.txt) retains O'Neill's
MIT terms for the board illustration. The [Tiny Arcade notice](../../engines/samd21/tinyarcade.txt)
identifies the project illustration. External reference sources were not
added to the kit. The project still needs review of an actual ARM64 artifact
and its complete corresponding sources before distribution.

## Inputs and workflows

The following two homebrew releases were used only as private test inputs.
No game content is in the implementation or the generated diagnostic.

| Shelf and source | Input SHA-256 | Host observation |
| --- | --- | --- |
| 82 Gamebuino META, [Gruniożerca META](https://github.com/arhneu/gruniozerca-meta/tree/17b353868a62b813ed35eb724d1e2bb4cc6d96b8) and [author's terms](https://github.com/arhneu/gruniozerca-meta/blob/17b353868a62b813ed35eb724d1e2bb4cc6d96b8/LICENSE) | BIN `fba321d0026826eaa97cac244023d0ebf49412d62467ba944e93db3b5a65638b` | Imported a ZIP with a renamed folder, the original binary and three WAVs. The sketch directory resolved to `gruniozerca-meta`. The title, menu, gameplay, movement, a point and Game Over rendered at 160 × 128. |
| 83 Tiny Arcade, [Jumprope package](https://github.com/TinyCircuits/TinyCircuits-Tiny-Arcade-Games/tree/04ff85be1019dfe594d9ad67858d06cdb01158ef/Tiny-Arcade-All-Games/Jumprope) and [author's terms](https://github.com/aksommerville/tinyarcade-jumprope/tree/e39a3de1d2c6d55f8436313454b7e42e20fac1a0#license) | ZIP `1dccd978558df1748fc0e6c43ab5de452283a7d39d06fc6deb45235bafb6327a`, BIN `deadadd36cf4900db82ad6ab362942ff1898157a218a344eff15f36aae2ca424` | Imported the SD ZIP with the score and TSV. Timed direction and face-button input cleared nine jumps at 96 × 64. The game updated the original high score of eight to nine. A fresh machine showed high score nine and current score zero. |

[HandheldFormat](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldFormat.java),
[SamdLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/SamdLibrary.java)
and [CartridgeLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/CartridgeLibrary.java)
ran on the host with Android stand-ins. Both shelf IDs, archive identities
and SD paths matched. Bitmap compression, Android file picking, library UI,
backup/restore and real controller events were outside this check.

### Saves, display and sound

- The [replays](../../tools/samd21-probe/verify.py) used the two imported
  trees and disposable per-game directories. Both new FAT16 images passed
  `fsck.fat -n` after gameplay. The existing-card test used a separate
  8 MiB sector image with no input tree. A card from the installed Retroid
  was unavailable. No user save was tested or modified.
- META presented 153 fresh frames in 220 host slices, then 81 in 124. The
  game created a 330-byte `SAVE.SAV` with a score of one. Its SHA-256 stayed
  `ae66362132f05f5ce0e43b7e12c7e9d207c2f996a99f9b379fbb193e6791a83f`.
  **The next zero-point round still displayed a top score of zero.** A sector
  trace showed reads of settings and sound files, with no read of the score
  sector on that run. The [global initializer](https://github.com/arhneu/gruniozerca-meta/blob/17b353868a62b813ed35eb724d1e2bb4cc6d96b8/gruniozerca-meta.ino#L14)
  runs before `gb.begin()`. This matches the [earlier private device result](2026-12-04-gamebuino-meta.md#stored-score-and-sd-layout).
  The emulator does not patch the guest. Title music and effects produced
  changing mono PCM ranging from −17354 to 21024 in the first replay.
- Tiny Arcade presented 867 fresh frames in 868 slices, then ten in eleven.
  The four-byte `HISCORE` was `09 00 00 00` and its SHA-256 stayed
  `9f076b7eb7fdc0311cd3208cdbbebbf8014dd3a05e35191c96947b358a362b40`.
  The high-score label also changed after restart. This game was silent.
  Fixing the initial DAC bias eliminated a full-scale startup transient.
  A generated DAC transition produced PCM on both boards. A Tiny Arcade
  title with music still needs an audio check.
- [JNI probe](../../tools/samd21-probe/JniProbe.java) with JDK 17 and
  `-Xcheck:jni` exercised the actual C frontend and both Java loaders.
  Each diagnostic and game ran twice. The diagnostic covered a bad path,
  pause, resume, A, RGB565 conversion, one-time fresh-frame delivery, stop
  and restart. Each library exposed seven expected JNI methods. Android
  log and AAudio were stand-ins. The counts above refer to guest writes
  during deterministic slices. They are not measured device FPS.
- The generated diagnostic checked flash erase/program, exact flash length,
  idle frames and refusal of invalid vectors, symlink input and truncated
  save files. [ASan and UBSan checks](../../tools/samd21-probe/board_tests.cpp)
  passed for integer flags, shifts, nested interrupts with separate stacks,
  memory bounds, incomplete writes and multi-sector reads and writes.

## Build checks and remaining work

- Ten [portable verification tests](../../tools/test_portable_cores.py), two
  [kit tests](../../tools/remote-build/test_portable_kit.py) and six
  [catalogue tests](../../tools/test_platform_catalogue.py) passed. The APK
  tests use synthetic archives and ELF reports. The checks reject private
  gm0 libraries and notices, changed stickers and stray game/save inputs.
  The Groovy harness exercised property selection, missing or unexpected
  stage members and invalid values. Gradle and AGP were not executed.
- An obsolete local 122-file archive failed verification. Using the pinned
  Unifont notice and the existing standalone Dynarmic filter reproduced
  **both** [recorded ZIP hashes](2026-12-26-portable-packaging.md#input-boundaries).
  The actual seven-selector check accepted 123 upstream files and three
  RP2040 companions. The SAMD21 additions require zero new upstream entries.
  The verified copies remain under the ignored
  `build/samd21-check/verified-inputs/` directory. The original archive
  is unchanged. Local logs are under `build/samd21-check/log/`.
- Neither a server build nor APK installation, signing, publishing or USB
  testing occurred. Keep the public selection unchanged. Review the ARM64
  output and notices, then use the existing combined tester ID and key for
  the Retroid update. Check that the installed library and saves remain,
  then test original ZIP import, a pre-existing card, physical and touch
  input, audio, pause, relaunch, backup/restore and visible Show FPS on
  both boards. Preserve the single installed application.
