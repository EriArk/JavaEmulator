# Standalone MediaTek MRE compatibility, 30 December 2026

Local Linux host only for [#58](https://github.com/EriArk/JavaEmulator/issues/58)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). This extends
the [26 December probe](2026-12-26-mre-portable.md). The private Handyplay
core, app data and build selection are unchanged.

## Programs and observations

- **ABookPlayer 1.3**. The [author's release](https://github.com/STACORP/abookplayer-vxp/releases/tag/v1.3)
  lists the two digests checked here for the local VXP and the accompanying
  [source](https://github.com/STACORP/abookplayer-vxp/releases/download/v1.3/abook.cpp)
  ([MIT](https://github.com/STACORP/abookplayer-vxp/blob/v1.3/LICENSE)).
  Before the fix the player reported zero tracks with two WAVs in C.
  Enabling discovery alone listed both but playback returned −1.
  With file audio, Down and OK played B, OK paused for two silent blocks
  and a tap on row two resumed at block 24. The [probe](../../tools/mre-probe/test.py)
  generated two one-second stereo tracks with different samples per channel
  and per block. A new process restored after block 24. All five remaining
  blocks of B and the first six of A matched the generated PCM byte for byte.
  The guest handled end of file and switched tracks. Combined PCM CRC32
  was `acd1da94`. Video CRC32 was `b241b41a` below the 22-row clock header.
- **peanut.vxp 2.3.0**. The local package matched the
  [author's release](https://github.com/gtrxAC/peanut.vxp/releases/tag/2.3.0)
  byte for byte. The [project](https://github.com/gtrxAC/peanut.vxp/tree/2.3.0)
  distinguishes its MIT sources from SDK components. Only the unchanged
  application ran in the guest. The probe generated a 32 KiB diagnostic
  with a button polling loop, no boot image, logo or game. The
  [picker](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/src/menu.c)
  initially showed no files. After wildcard lookup alone, only 16 pixels
  appeared because the [program](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/src/main.c)
  writes 32 bytes past the start of a canvas and binds its pixels as a layer.
  The corrected 160×144 view at (40, 88) changed from CRC32 `4292f055`
  to `c08bb7c3` while the right softkey was held. Key 0 opened the menu.
  Save state wrote 16,904 bytes to slot 1. A fresh process used Load state,
  restored the held input, then reproduced the idle frame on release.
  Activating the touch keypad rebuilt the canvas. Pressing and releasing A
  changed the centre pixel from `a2e9` to `d50a` and back. This is the
  [application's own slot](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/src/emu.c).
  Its open log prevents a portable machine checkpoint.
- **mtmine64**. The author provides [MIT game sources and art](https://github.com/gtrxAC/mtmine64/tree/b05b372c06e9d8cfae55919ef929298d911004a0).
  The local ARM build used the unchanged game logic, block definitions,
  common header, MIT FastNoiseLite and 26 PNGs checked against that tree.
  The author's converter generated the image table. A local entry point
  and declarations resolved the game's calls through the VXP lookup gate.
  No vendor SDK inputs were used. This is a locally linked test package.
  The probe seeded an existing two-plane world and a player at (128, 128).
  Right met a tree. Key 6 cut it and OK showed four planks. After closing
  the inventory, Right moved to (129, 128) and 6 placed a plank on the
  next tile. A clean exit saved three planks. The first frame in a new
  process matched the last frame before exit, CRC32 `e4481e9b`.
  The inventory showed three. Key 6 reclaimed the plank, then Right moved
  to (130, 128) with four planks. The probe compared every byte of the
  262,144-byte world and the 84-byte player record after both exits.
  New world generation and an author-built VXP were outside the check.

## Runtime boundaries

The [drive services](../../engines/mre/portable/storage.c) expose a virtual
`C:\game.vxp` path for the managed title. Both search APIs support ASCII
`*`, `?` and `*.*` within the resolved directory. There are eight cursors,
each limited to 4,096 directory entries examined. Names beginning with a dot,
links, special files and files over 8 MiB are skipped. Enumeration follows
host directory order. Extended records omit timestamps and generated short
aliases. The existing per-component no-follow checks and file limits remain.
Open files or search cursors prevent machine checkpoints. A directory
creation request may end in a slash.

[File playback](../../engines/mre/portable/sound.c) uses the existing short
MP3 and PCM WAV decoders, one voice, up to 4 MiB encoded and 16 seconds
decoded. The tested player expects whole seconds for file duration.
The probe uses milliseconds for playback positions. Audio output routing,
streaming and MIDI remain unsupported.
[RGB565 binding](../../engines/mre/portable/graphics.c) covers a single
same-size view of a live colour-format canvas, with a reserved 32-byte
prefix. It does not implement full canvas metadata, other pixel formats
or arbitrary external buffers. The [service table](../../engines/mre/portable/services.def)
appends gates to keep older guest addresses stable. Layer records stay
24 bytes. The earlier MRE library running Flappy Bird produced an 11,374,096-byte
portable slot and the changed library resumed it in a new process.
Replay CRC32 `962ccb77` and the final serialized state digest matched.

ABI references were the public declarations for
[file records](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/sdk/include/vmio.h#L621-L642),
[strings](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/sdk/include/vmstdlib.h),
[graphics](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/sdk/include/vmgraph.h#L1018-L1037)
and [audio](https://github.com/gtrxAC/peanut.vxp/blob/2.3.0/sdk/include/vmmm.h).
No SDK code, new dependency, VXP or media is included in this change.

## Reproduction

Run from the checkout root on the review workstation. The ignored
`build/continuation-mre` directory holds the local fixtures, test wrapper,
captures, probes and outputs. The [Python probe](../../tools/mre-probe/test.py)
pins the three VXP digests and creates temporary drives. The local
`mine-build` script uses the previously verified [GNU Arm Embedded 10.3 compiler](2026-12-26-board-runtimes.md)
and libgcc, ARMv5TE, the generated declarations in `mine-abi`, and a
single ELF load segment at `0x100000`. The launcher appends the same
uncompressed tag layout as the synthetic probe. Host checks used GCC
with the previous ARM, font, loader and resource objects from
`build/review-mre-agent`. The initial library was that directory's
`libmre_agent.so`. The local `build` helper compiles the requested unit
with `-std=gnu11 -O1 -fPIC -Wall -Wextra -Werror` then relinks with
`-Wl,-z,defs -lm -lz`. Use the shared cooling lock for each compilation
and test.

```bash
source build/continuation-1229/environment
export w="$PWD/build/continuation-mre" p="$PWD/engines/mre/portable"
export src="$PWD/build/mre-portable/sources" ref="$PWD/build/review-mre-agent"
export TMPDIR="$w/tmp" MRE_LIB="$w/libmre.so"
fixtures="$PWD/build/mre-review/fixtures"
cold_job bash "$w/mine-build" game
cold_job bash "$w/mine-build" wrap
cold_job bash "$w/mine-build" link
cp "$w/mine.vxp" "$w/mtmine64-local.vxp"
cold_job bash "$w/build" machine
cold_job bash "$w/build" standard
cold_job bash "$w/build" storage
cold_job bash "$w/build" graphics
cold_job bash "$w/build" sound
cold_job bash tools/mre-probe/services.sh
probe=tools/mre-probe/test.py
cold_job python3 -B "$probe" --external "$fixtures/ABookPlayer-v1-3.vxp" --captures "$w/checks"
cold_job python3 -B "$probe" --external "$fixtures/peanut.vxp" --captures "$w/checks"
cold_job python3 -B "$probe" --external "$w/mtmine64-local.vxp" --captures "$w/checks"
cold_job python3 -B "$probe" --external "$ref/fixtures/Calculator.vxp" "$ref/fixtures/LittleDues.vxp"
cold_job python3 -B "$probe" --external "$ref/fixtures/GradTest.vxp" --captures "$w/checks"
slot=$(mktemp -d "$w/legacy-XXXXXXXX")
cold_job env MRE_LIB="$w/initial.so" python3 -B "$probe" --run "$ref/fixtures/flappybird.vxp" "$slot"
cold_job python3 -B "$probe" --run "$ref/fixtures/flappybird.vxp" "$slot"
```

Calculator reproduced both arithmetic results and the 60-block MP3 replay
with PCM CRC32 `c0061484` and 82,181 sample changes. LittleDues reopened
its 34-byte save twice and responded to Items. Both checks used the
previously recorded packages. The first GradTest attempt stopped at the
cooling guard. A subsequent run using the same library and pinned GradTest
input passed list, selection, grid and tap-to-popup checks with matching
cold resume. Output was `0e699ff6` with serialized state SHA-256
`e8329c164f0041fbadd8c788bf95a7cf16e6661ec8377ba490205866ded59fd1`.
The local log is `build/continuation-1229/logs/mre-grad`. Four synthetic
Python tests also passed.
The [native checks](../../tools/mre-probe/test-services.c)
covered bounds, wildcard records, links, abandoned cursors, UCS2 operations,
failed writes, indexed images, canvas ownership and WAV seeking. The
November [Crossfire](2026-11-21-mre.md) package was absent from the local
project, build and user download collections checked. No replacement was
downloaded. No new Android build, device, physical input, audible playback,
FPS overlay, upgrade, full game or release check. Live release state and
distribution permissions were not reassessed.
