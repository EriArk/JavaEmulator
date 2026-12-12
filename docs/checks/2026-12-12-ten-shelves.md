# Ten more playable Museum shelves, 2026-12-12

Revision 13 is an unreleased signed Archive catalogue. No production deployment or Android release. The [edition sources](../../archive/games/EDITION_SOURCES.md#ten-phone-and-handheld-shelves-2026-12-12) identify the formats and grants. The [inventory](../../archive/packages/museum-coverage.json) records the exact files, digests, credits, pinned addresses, devices and captures.

Used the existing combined ARM64 [Retroid tester](2026-12-12-archive-on-demand.md) with revision 12 in its APK. Opened the twenty packages through the app's Android file importer. Confirmed a rendered game screen for each and retained two viewport captures per edition. Review was deliberately limited to startup. Some frames use injected Android input. No physical button, audio, progress, cold restart or full-game acceptance. Local capture directory is `build/checks/eleven187/evidence`.

| Shelf | Games | Rendered content |
| --- | --- | --- |
| PewPew / Lite | Frog, Snake | Moving traffic and snake on LED matrices |
| Thumby Color | CoralShift, Firefly | Colour board and moving obstacles |
| Palm webOS | CloudSort, HarbourHop | Stacks and crossing lanes. The initial HarbourHop build misdecoded its arrow. Escaped the symbols and recaptured the corrected package. |
| Firefox OS | BloomLoop, IceRink | Flowers and ice flags |
| BlackBerry 10 | NightVault, PixelWeave | Vault and thread board |
| Tizen Mobile | 2048 (Tizen), CometLine | Number tiles and falling comets |
| J-SKY | MolePop, ThreeMarks | Targets and game board |
| Star i-appli | StarLift, PulseRing | Rocket and moving marker |
| DoJa / i-mode | FlagDrop, TileTwins | Disc board and matching tiles |
| KDDI EZplus | BrickBend, RubyRush | Brick field and ruby chase |

The combined inventory now has 45 games across 22 of 90 integrated platforms. The 68 remaining shelves require at least 136 distinct games. The six unintegrated platforms remain separate. Issue #187 stays open.

## Staged catalogue and launch

Verified the sizes and SHA-256 digests of the twenty packages and forty frames at their pinned URLs. The installed tester fetched [revision 13](https://raw.githubusercontent.com/EriArk/JavaEmulator/3dd55c2768b0138fcf0b02ea4caef6402c33ca0d/archive/packages/catalogue.signed.json) in the optional staged test (local run `20261212-193547-uss7axni`). Its cached SHA-256 was `4868f53101e22ba9aabbf535b12fe981b3035ac7e2e7ddc60164e75eedae90e4`. The previous client accepted the signature but failed to index installed games because four Japanese Java shelves went through the external handheld reader. Play and Install disappeared across the Archive.

Updated the combined tester in place with the shared repository fix. Local server build `20261212-193755-07rlrimj`, APK SHA-256 `28137cc6f80db2926311c8cbc66f2ea19d66ceddaba79d26859fbd75614b330c`. The embedded baseline remained at revision 12. The cached revision 13 digest and eleven sampled save digests matched after the update. ArchiveCatalogueTest and ExhibitGamesTest reported OK (13 tests, optional staged case exercised separately) in `20261212-194015-8ebkr8sr`. Removed the instrumentation package.

On the updated Retroid, Play and Install returned to the list. Opened TileTwins by touch, launched the installed copy with an injected gamepad A press and saw the matching board. The NEC N503i exhibit listed both FlagDrop and TileTwins with Play alongside existing games. Local captures include `afterList.png`, `afterDetail.png`, `viaArchive.png` and `doja.png`. This checks catalogue recognition and launch of an imported edition. The twenty imports did not individually exercise Archive downloads. The production feed remains unchanged.
