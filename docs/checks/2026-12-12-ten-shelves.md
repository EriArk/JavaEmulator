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
