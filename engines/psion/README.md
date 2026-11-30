# Psion Series 3

The private ARM64 debug host interprets SIBO OPL using [OpoLua](https://github.com/inseven/opolua/tree/f93157ec8201f5d226e4b4e4e25cd29c6566f140). Each installed package gets a writable M: drive. A ZIP keeps its program and companion data together. The importer supports PKWARE implode compression, used by early shareware archives. The OPL interpreter needs no Series 3 firmware.

## Building the private runtime

1. Check out OpoLua at the revision above with its submodules. Apply `opolua-sibo.patch` at its root. The patch includes the decoder for Series 3 FN1 bitmap fonts and the SIBO console and timer calls used by the two test games.
2. In a separate desktop build directory run `qmake6 /path/to/opolua/qt/opolua.pro` and `make -j4 sub-app-pro`. This produces the Qt resource, meta-object and Lua bytecode sources used by the Android adapter. The validation host used Qt 6.4.2 on x86-64 Linux. Both hosts use the same Lua bytecode representation.
3. Supply the Android ARM64 Qt 6.6.3 base, multimedia and 5compat packages, the corresponding Qt source directory `qtbase/src/plugins/platforms/minimal`, NDK 28.2.13676358 and the host Qt tools containing moc and rcc. Run `python3 engines/psion/build-runtime.py --help` for the input paths. Pass the desktop build directory for `--generated` and the project's `build/psion` for `--output`.
4. Build the private combined debug configuration with `-PpsionProbe=true`. The combined package supplies libc++_shared. The Android parent sends input to a separate guest process and receives native-size LCD frames and signed 8 kHz mono audio.

The bridge and import code are project source. Upstream Qt, OpoLua resources and any accompanying notices need a distribution review before publishing a binary. User games and firmware stay outside the repository. Series 5 ARM applications use a different runtime.

[Game checks](../../docs/checks/2026-11-29-psion.md)

## Native EPOC32 compatibility check

The private Series 5mx check uses [Psion Web Emulator by Joe Haines](https://joehaines.com/psion) at [revision 774e230](https://github.com/joehaines/psionEmulators/tree/774e230e8f9e9c4cf188b164910f6bb8d54609c6). Apply [series5mx-cf.patch](series5mx-cf.patch) at the root of that checkout before compiling the native test core. This local modification lets the 5mx guest schedule its own CompactFlash retries during SIS installation. An earlier installation can leave damaged application files on the guest's internal disk. Reinstall the original SIS after updating the core.

The Series 3 Android host above uses a separate interpreter. [Native firmware and game results](../../docs/checks/2026-11-29-psion5.md)

### Replaying the native check

Apply both local compatibility patches, then build the pinned core with its native harness. Link [epoc32-replay.cpp](tests/epoc32-replay.cpp) with the same C++17 flags, its `core` include directory and the core objects in `harness/obj`. The driver accepts a machine name, a user-supplied ROM and a FAT16 card image. It boots fresh for each run and keeps guest writes in memory.

Use a fresh, partitioned 8 MiB card with the supplied package at its root as `4PLAY.SIS`. The upstream card editor can create it, or call `createBlankImage(8 * 1024 * 1024)` and `addFile(image, "4PLAY.SIS", bytes)` from its `frontend/src/lib/fat16.ts`. Run in a temporary directory for the frame and audio captures.

```sh
PSION_RTC_SEED=30000000 epoc32-replay 5mx-16 "$MX_ROM" "$CARD" < "$ABYSSME/engines/psion/tests/series5mx-4play.in"
python3 "$ABYSSME/engines/psion/tests/check-series5mx-board.py" board.ppm
PSION_RTC_SEED=30000000 PSION_S7_LEGACY_TOUCH=1 epoc32-replay 7 "$S7_ROM" "$CARD" < "$ABYSSME/engines/psion/tests/series7-4play.in"
python3 "$ABYSSME/engines/psion/tests/check-series7-turns.py" .
```

On 5mx, inspect `config.ppm` for the game's player setup dialog. On Series 7, the empty `board.ppm` and the two-piece `move.ppm` should match SHA-256 `0a54e7fd55e1acb818c35489a3225b50c59e709ccde318da19557ac317074119` and `4b21dcef8d23f65cb3edf79f83d262de9519e396a59469400d78c9d772fd1b4a`, respectively. The `moves.pcm` recording starts immediately before the tap. It uses signed 16-bit samples at 8 kHz in host byte order.

### Private Android EPOC host

Shelf 47 distinguishes early EPOC SIS files by their two installer UIDs. The existing OPL handler continues to own Series 3 programs. On the first launch, choose a machine and import its raw ROM with the Android document picker. The ROM is shared by games using the same model. The 5mx firmware-default and 16-grey choices also share the ROM and keep separate resume journals. The latter supplies WINDOWMODE Gray16 to the EPOC window server in session memory. Series 7 provides the taller LCD for fixed-size colour titles. The system opens the original SIS on a generated CompactFlash card. Confirm installation on C: and open the game from Psion Extras in the game menu. The same menu exposes the Psion keyboard, Ctrl shortcuts and firmware selection.

For a private ARM64 build, apply `series5mx-cf.patch` and `series7-audio-service.patch` to the pinned emulator checkout. Set `CXX` to the NDK's `aarch64-linux-android29-clang++`, run `engines/psion/native/epoc/build.sh /path/to/patched-checkout /path/to/output`, then copy `libpsionepoc.so` to `build/psion/jni/arm64-v8a/` before the combined debug build. Psion Web Emulator by Joe Haines — https://joehaines.com/psion. The Android bridge, the 5mx media fix and the Series 7 audio interrupt pacing change are local modifications. Retain the upstream LICENSE and NOTICE.md with the private build inputs.

The host stores a versioned input journal under each game's data directory, separately for each machine and ROM digest. On relaunch the guest boots, mounts the same installer card and replays the session silently before accepting input. Restore time grows with the guest time recorded. The host checkpoints periodically and on pause or exit. Each OPL game retains its existing M: drive.

## Public ARM64 edition

The public Psion shelf runs EPOC32 SIS packages on the native Series 5/5mx and Series 7 backend. Supply the matching machine ROM in the player. The SIBO OPL/Qt runtime for Series 3 remains available in the combined tester. Psion Web Emulator by Joe Haines — https://joehaines.com/psion. The source archive includes the core, with the Android changes in this repository.
