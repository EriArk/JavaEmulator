# Play from Downloads · 12 December 2026

Unreleased Android source and the combined ARM64 tester on a Retroid Pocket Classic. The [earlier installation check](2026-12-12-archive-game-check.md) showed Playdate at the top of Downloads after installing a game below the fold.

## Behaviour

Opening Downloads directly shows the newest additions first. An install from an edition keeps that transfer at the top for the lifetime of the screen, including when the package is cached. The presentation order does not change the transfer queue. An inline Play button appears for a ready game whose platform and digest match a launchable library entry. A starts it without another dialog. X or tapping the row outside Play opens the download actions. Notes and app updates retain their own actions.

[Transfer, Play, resumed game and normal list order](../../screenshots/development/2026-12-12-archive-play/installation.webp) · [Native, portrait, square and wide screens](../../screenshots/development/2026-12-12-archive-play/layouts.webp)

## Verification

- Local run `20261212-224537-onx2c1h9` updated the single existing tester in place. APK SHA-256 `6c786e6703742b28c63741a63e78f5600a3ed59c862bc79ffa5cd8c5c98f2091`. The library remained visible. Eleven sampled save digests matched before and after testing.
- In the initial build the first A press could leave the selection empty after a touch transition. The final build requests controller focus and selects the first row on entry. It limits external library checks on Downloads to represented shelves.
- Run `20261212-224739-zmwoew7a` reported OK (16 tests in the native Archive and exhibit run, including conditional cases). The opt-in Downloads check passed again at 800×1600, 960×960 and 1600×900. The separate Museum capture and remote staging cases were not requested. The display was restored and the temporary instrumentation app was removed.
- Used a queue of twelve items. CloudSort was the newest. Temporarily set aside the Pocket Lights installation and then its cached ZIP to check actual retrieval. Both the downloaded and installed ZIP matched the catalogue digest. Pocket Lights moved ahead of CloudSort on entry. Play appeared after installation. A single A event opened the puzzle with its saved move. Repeated the installation with a cached ZIP and verified the same selection. Restored the original package and checked its data. The Pocket Lights and CloudSort storage hashes were unchanged.
- D-pad Down and X opened CloudSort actions. Tapping the Pocket Lights row opened its own actions. Tapping Play on CloudSort opened the board. Scrolling to the bottom showed the Playdate note without a Play button. Reopening Downloads from the Archive restored CloudSort to the top.
- Local captures and digests are in `build/checks/arcPlay/evidence`. Used injected Android touch and controller events, Russian UI and muted audio. This was not a physical button or audio test. No release, catalogue promotion or external APK upload.
