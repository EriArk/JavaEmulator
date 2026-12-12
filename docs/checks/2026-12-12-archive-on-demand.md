# Archive downloads and four Museum shelves, 2026-12-12

Unreleased Android source, signed catalogue candidate and local combined ARM64 tester. Production catalogue deployment and release are separate.

The revision 11 APK in Data run `20261212-190020-66hpsxb9` has SHA-256 `741c573810a2c377d7d0a4151dc7e8291114b3aacbd49927c27139cff86bd106`. All 17 edition packages were absent from its assets. Notices and earlier gallery images were present. The in-place Retroid update kept the library visible and all 11 sampled save digests unchanged. Catalogue and exhibit instrumentation passed (run `20261212-190224-wui97xbe`, optional staged refresh separate).

## Game checks

Two captures per edition under [archive/games](../../archive/games/EDITION_SOURCES.md). Retroid Pocket Classic, game imports and injected Android inputs, muted. No physical button, audio, complete playthrough or native board acceptance.

* MakeCode Arcade / PyBadge. Memory accepted an answer and changed the remaining lives. Space Destroyer moved and fired.
* Gamebuino META. DockPush reached the first dock. SwitchRail passed an obstacle and showed a score.
* Tiny Arcade. BatBay served and moved the paddle. GemTrail collected a gem.
* PicoSystem. InkTide changed colour and advanced its counter. OrbitStop registered missed presses and lost lives. Early firmware stopped advancing after a few seconds. Both replacement builds responded beyond that point.

The six original binaries rebuilt byte-for-byte. The two Microsoft projects use the pinned example source. All 25 game URLs and 16 new capture URLs returned the expected SHA-256. Local logs and original captures are under `build/checks/four187/evidence`. Revision 12 has 25 remote entries across 12 of 90 integrated platforms. The two-per-platform goal still requires 156 additional editions, excluding future engines.

## Updating an installed client

The revision 11 client fetched the signed [revision 12 snapshot](https://github.com/EriArk/JavaEmulator/blob/889dd545b0bc70e531803fe959f3f6f576b7c877/archive/packages/catalogue.signed.json) using ArchiveFeed.refresh with a test URL. The debug-only test in run `20261212-190708-mrvu_rou` passed. Its wrapper correctly noted that this instrumentation-only check produced no APK. The device cache matched the signed envelope byte for byte, SHA-256 `6c16dc8cf181d626654b8dd8f79f91daac476b2c08c83b1aec78dfcecbd65a07`. No application replacement between the 17 and 25 game checks. All 16 remote frames passed validation. The four exhibits showed the new entries after cold start. GemTrail downloaded directly from Tiny Arcade, changed to Play and launched. OrbitStop installed from Archive, but returning from Downloads left stale Install labels.

## Final local build

The fix refreshes handheld ownership on returning to the Archive. Initial controller focus waits for the primary action. Combined tester run `20261212-191024-0qrukq4m`, SHA-256 `b5bca6aa57248e3375583d81913dff06d6958a674ad6b3b8b1ddc881cfd56797`, embeds the revision 12 catalogue. No APK entry matched any of the 25 package sizes and digests together. Catalogue and exhibit instrumentation passed again (`20261212-191232-bjvr4e1w`). The archive service passed 13 tests. Eight negative signing checks rejected invalid media or delivery metadata.

BatBay was absent from the library at the start of this check. After a controller-triggered installation the edition page and list both showed Play. A launched the game and served the ball. Reviewed the edition on narrow portrait, square and landscape layouts. Tapping the first frame opened it and D-pad Right showed the second. See local captures `batInfo`, `batAfter`, `batList`, `batRun`, `bat1780x800`, `bat1080x1080`, `bat900x1600`, `zoom` and `zoom2`. The display override was removed. All 11 save samples matched after play. Only one app installation remains, without the instrumentation runner. No public catalogue change, release or external tester upload. The daily scheduled check was not timed.
