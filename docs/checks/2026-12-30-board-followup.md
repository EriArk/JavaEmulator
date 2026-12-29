# Thumby notices and native board save migration, 30 December 2026

**Local Linux host only.** This follows [#161](https://github.com/EriArk/JavaEmulator/issues/161),
[#113](https://github.com/EriArk/JavaEmulator/issues/113) and the
[29 December board checks](2026-12-29-board-execution.md). The reported error was
`java.io.IOException: Native board runtime is unavailable in this build`.
The [RC 11 inspection](2026-12-26-board-runtimes.md#reported-launch-error)
found both native modules missing from the public ARM64 package. The report
did not identify the game, APK or ABI. These changes cannot repair an installed
RC 11 package. LGE and Color Python have separate launch paths.

## Original Thumby

The [pinned editor](https://github.com/TinyCircuits/TinyCircuits-Thumby-Code-Editor/tree/5b3710cc100a5e9aefeb627bb5b4e166abebc879)
export matched the [47 selected files](../../engines/thumby/prepare.py).
All 28 staged RP2040js modules were reachable by following static imports
from [runtime.js](../../engines/thumby/bridge/src/main/assets/thumby/runtime.js).
The 30 TypeScript inputs include a clock interface and a test clock. The
staged CPU uses 2 MiB flash. Both editor and fork licenses and all 12 guest
library files matched their source bytes. Eight API scripts retain GPLv3
or later headers. The modified SSD1306 driver and three bitmap fonts are
identified in the [runtime notice](../../engines/thumby/bridge/src/main/assets/licenses/thumby-runtime.txt).
The firmware credits contain the MicroPython MIT notice. This comparison
does not establish the independent authorship of every glyph or driver line.

The fork's [rp2040.ts, lines 1641–1666](https://github.com/TinyCircuits/TinyCircuits-Thumby-Code-Editor/blob/5b3710cc100a5e9aefeb627bb5b4e166abebc879/rp2040js/src/rp2040.ts#L1641-L1666)
and the emitted module include a scheduler adapted from
[L. David Baron's example](https://dbaron.org/log/20100309-faster-timeouts).
Its [demo HTML](https://dbaron.org/mozilla/zero-timeout) carries the Mozilla
Foundation's 2010 BSD-2-Clause terms in the opening comment. Those terms were
absent from the board notices. The new [app notice](../../app/src/main/assets/boards/common/thumby-zero-timeout.txt)
and `board-support/thumby-zero-timeout.txt` in the source ZIP match. The
1,330-byte grant from the copyright line through the final disclaimer and
LF has SHA-256 `9b5861bddbbca6d6e9c42adc905a2b4a907caa3d0149cb4c88271aabbd53ac53`.
Keep the notice with any separate editor export.

## Distribution checks

[The kit](../../engines/boards/kit.py) previously accepted the same mistake in
the checkout and a synthetic app ZIP. Both preflight and archive comparison
missed an old boot image, editor UF2, debugger, Python cache, absent provenance
or empty re1.5 credit. All 12 cases now fail as intended. The checks require
the 14 host files across the three shelves and reject extra files and links.
ESP8266 ROM and Color game placeholders in host directories failed too.
The original guest UF2 stays in the generated Thumby assets. The two boot
images and guest source ZIP remain in the separate RP2040 stage. Only the
Thumby guest and source ZIP belong in the public app from that stage.

Six mixed ZIP examples also passed before the archive check was tightened.
It now rejects board sources in the inputs ZIP, staged board trees in the
sources ZIP and the local `build/boards` cache in either. An unrelated
supplement still passed. Four focused Python tests and the app asset
comparison passed, including missing and stale notice cases. The app
comparison used generated ZIP entries.

| New local partial archive | Entries | SHA-256 |
| --- | ---: | --- |
| `board-inputs.zip` | 120 | `ce91de214d219bc5516b123a186c49bd948a4f682205afd81631d847f4f35912` |
| `board-sources.zip` | 1,672 | `378fe23bc6120ac85a7cd249a4dafcefaa29406090711d38b806309bdc9bb689` |

All 120 inputs and 1,671 previous source entries matched the prior selection
on the same staged files byte for byte. The sole addition is the notice.
Regenerate the board source ZIP before preparing a platform pair. Older
copies lack the notice. No shared pins changed.

## ESPboy BIN and Thumby Color UF2 saves

The [page](../../app/src/main/assets/boards/common/screen.js) used to write
and remove legacy `sector.N` entries before the [worker](../../app/src/main/assets/boards/common/worker.js)
opened the game. An empty value reached the host's sector deletion command.
When a later write failed, an earlier key had already disappeared.

The page validates the index, 4,096-byte sectors and nonempty system image
length before migration. The worker opens the image and restores flash while
paused. The page waits for that acknowledgement and every required sector
write before removing legacy keys. A failed write can leave earlier sector
files in place. Retry gives those files priority and preserves unrelated
storage keys. This is per-sector recovery. There is no transaction spanning
all files or guarantee after WebView destruction.

All **11 new page tests** failed against the scripts at `5e492e40` and passed
after the change. They cover invalid data and indexes, failed open, failed
second write, retry, a tap, pause during open, cold restore and a 65,535-byte
ESP system image. The tests use separate Node contexts and simulated storage,
clock, CPU, display and input. They check sectors 0 and 1023 or 4095.

A separate local run substituted the [verified loaders and Wasm](2026-12-29-board-execution.md#local-color-module).
The ESP module rejected a 32-byte zero image with a zero-filled 64 KiB system
buffer. Color rejected a zero reset vector. Neither attempt wrote sectors
or removed the old key. A generated one-block M33 UF2 read bytes `12 34`
from address `0x10fff000` and sent them to the LCD with RAMWR. Pixel zero was
RGBA `16 69 165 255` after migration and in a fresh worker using the saved
sector. Only the first run wrote sector 4095. No player ROM or game was used.

## Reproduction

Run from the project root with Node 24.24.0, Python 3 and the reviewed local
board stage. The local wrapper uses the shared lock, nice 18, a start below
68,000 millidegrees and a 21-second execution budget per leaf. Use a fresh
export destination.

```sh
source build/continuation-1229/environment
work="$PWD/build/continuation-boards-followup"
mkdir -p "$work"
export TMPDIR="$work"
job=build/continuation-1229/job
"$job" python3 -B engines/boards/test_kit.py -v \
    BoardKit.test_host_and_archive_cannot_share_a_stale_editor_cache_or_missing_notice \
    BoardKit.test_timeout_notice_in_app_and_editor_distribution \
    BoardKit.test_board_files_in_the_wrong_archive \
    BoardKit.test_user_images_do_not_belong_in_either_host \
    BoardKit.test_final_assets_and_hosts
"$job" node --single-threaded --test-name-pattern=legacy engines/boards/test-browser.mjs
"$job" python3 -B engines/boards/kit.py export "$work/repeat"
"$job" python3 -B engines/boards/kit.py verify \
    --inputs "$work/repeat/board-inputs.zip" --sources "$work/repeat/board-sources.zip"
```

For the negative comparison pass a directory containing the two old scripts
as the final Node argument. On this workstation `$work/before` matches
`5e492e40`. The ignored `$work/audit.py` compares the original selection with
`$work/review` and the grant extracted from the demo. Run it with
`"$job" python3 -B "$work/audit.py"`. The local `"$job" node --single-threaded "$work/real.mjs"`
uses the page harness with the two staged modules and its in-memory UF2.

No compiler rebuild, Android package, live release lookup, installation,
real browser, device input, audio, Show FPS, library upgrade or backup
test. The original Thumby overrides and Donut Clicker restore retain their
[earlier evidence](2026-12-26-board-runtimes.md#web-runtime-checks).
No full-game or distribution acceptance.

The additional platform merge run first caught the previous fixture without
the scheduler notice. The updated [merge test](../../tools/remote-build/test_prepare_platform.py)
keeps the authentic notice, refuses a replacement before writing the pair
and checks its inclusion in the consolidated sources. All five methods
passed with `python3 -B tools/remote-build/test_prepare_platform.py`
under the same thermal wrapper, with generated platform layers. The
[distribution review](../../tools/portable-distribution/review.py)
also pins the complete notice including its introduction and requires
the three common board page files. No combined pair for a release was built.
