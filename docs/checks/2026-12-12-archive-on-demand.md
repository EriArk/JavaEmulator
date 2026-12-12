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
