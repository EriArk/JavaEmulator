# Playable Museum additions on 2026-12-12

[Issue 187](https://github.com/EriArk/JavaEmulator/issues/187) remains open. Revision 9 is in source and the private combined ARM64 test build. No live catalogue, public APK or tester distribution was replaced. The [generated report](../../archive/packages/museum-coverage.json) uses the Beta 6 platform gates, independently of the APK containing the new content.

| Inventory | Platforms with two or more | Editions | Further distinct games needed |
| --- | ---: | ---: | ---: |
| Public ARM64 platforms | 3/59 | 7 | 112 |
| ARMv7 subset | 1/2 | 3 | 2 |
| Combined tester platforms | 3/90 | 7 | 174 |
| Including planned systems | 3/96 | 7 | 186 |

Java ME has three games. KaiOS and original Thumby have two each. Every other row currently has zero signed games. The deficit counts a maximum of two titles per platform. The [candidate list](../../archive/packages/MUSEUM_GAME_CANDIDATES.md) records open leads and next actions. Locally installed games do not count toward these numbers.

## Edition checks

The [source record](../../archive/games/EDITION_SOURCES.md) and [signed baseline](../../archive/packages/baseline.json) identify the authors, revisions, artifact URLs, grants, exact lengths and SHA-256 values. Retrieved all four new artifact URLs by HTTPS and compared bytes by size and digest. Only version and games changed from revision 8. The first three editions remain identical. Descriptions cover all eight app locales.

| Museum exhibit | New content | Retroid Pocket Classic observation |
| --- | --- | --- |
| Nokia 6230, Java ME | [Retro Snake](../../app/src/main/assets/archive/edition-frames/74ba3b5cdca1e269b2f421dd34e342dd302cf0dce51c6692c8fd8402062d2cd0/01.png) 1.0.0 ([play](../../app/src/main/assets/archive/edition-frames/74ba3b5cdca1e269b2f421dd34e342dd302cf0dce51c6692c8fd8402062d2cd0/02.png)) | Installed from Games, opened Play and turned down and left on the board. |
| Nokia 6230, Java ME | [Lost Keep](../../app/src/main/assets/archive/edition-frames/7207b75603386ffd39ec77afb55a32209ec4e9f4466f998d8d22a6046bedbc10/01.png) 1.0.0 ([play](../../app/src/main/assets/archive/edition-frames/7207b75603386ffd39ec77afb55a32209ec4e9f4466f998d8d22a6046bedbc10/02.png)) | Installed and selected Go north from the Courtyard. The Great Hall and new narrative appeared. |
| Original Thumby | [Tiny Annelid](../../app/src/main/assets/archive/edition-frames/32c5b1e8fdca7620c1446ebb2353436d825efb1f6bb814af83595885738e0224/01.png) 2021-09-09 ([play](../../app/src/main/assets/archive/edition-frames/32c5b1e8fdca7620c1446ebb2353436d825efb1f6bb814af83595885738e0224/02.png)) | Downloaded the original Python source. Held A past the title prompt and moved the worm down. Short injected pulses were not reliable at the polling interval. |
| Nokia 8110 4G, KaiOS | [Beacon Run](../../app/src/main/assets/archive/edition-frames/37cbe391ee267eea1f4d2fa6c89ec8bc80cdd1d0eddb733871c795a7f659e4ea/01.png) 1.0.0 ([play](../../app/src/main/assets/archive/edition-frames/37cbe391ee267eea1f4d2fa6c89ec8bc80cdd1d0eddb733871c795a7f659e4ea/02.png)) | Started and steered by touch and by injected keys. Passed a gate, missed a later gate, then confirmed BEST 1 after exiting, relaunching and updating. |

Java ME requires MIDP 2.0 and CLDC 1.0. Beacon Run targets the KaiOS 3 packaged web engine. Tiny Annelid uses original Thumby MicroPython and the existing runtime. The first three new bundled files are the two JARs and the KaiOS ZIP. Tiny Annelid uses a pinned upstream download with its license and frames available offline. Installed titles launch through the existing engines. No proprietary firmware was added. These checks use Android 10+ builds with the corresponding platform gate enabled. Earlier engine versions were not qualified.

Two [frames per edition](../../app/src/main/assets/archive/edition-frames/CREDITS.txt) come from the game viewport on Retroid, sampled to 240 × 320 or 72 × 40. Each pair is linked in the inventory by its digest. The device was muted. Android input commands exercised the gamepad event path. No hands-on button, audible sound or full-game completion claim is made.

## Reproduction and limits

Run these checks at the repository root.

```sh
node archive/games/beacon-run/test.cjs
python3 tools/platform_catalogue.py
python3 tools/archive/museum-coverage.py
(cd services/game-archive && python3 -B -m unittest discover)
```

Build the private tester using the maintainer workflow. Run ArchiveCatalogueTest and ExhibitGamesTest with the matching debug instrumentation APK. From Museum, choose each exhibit above and open Games. Install from the row, launch, play, exit and check Play in the same exhibit. For the first-direction regression, launch Beacon Run by touch, then send exactly one gamepad A and one left event, with no other navigation. The boat should pass the first gate. Before the change Android focused the floating menu and the boat missed the gate.

These were new game installs into an existing library. The tests exercise cache repair, revision rejection and interrupted range transfers in isolation. A clean device, alternate volumes, physical controller presses, network isolation, public ARMv7 execution and a full tour walkthrough were not rechecked. Tour text and ordering were untouched.

## Permission drafts for owner review

No messages sent. Neither candidate is offered for download.

- [Falling Numbers](https://github.com/W4IT-Dev/Falling-Numbers) — Hi! Could we share an offline KaiOS build of Falling Numbers in the AbyssME museum? We'd leave out KaiAds. Could you confirm whether the font and music can be redistributed with the game, and how you'd like us to credit their authors?
- [Frogr](https://github.com/Tombarr/kaios-frogger) — Hi! We'd love to feature Frogr in the AbyssME museum. Do the graphics and fonts in the KaiOS release have the same redistribution terms as the code? If any need separate permission, could you point us to the artists or the license details?

## Local evidence

- Initial installs and gallery captures in `build/test-runs/20261212-174031-dy97lg83/evidence/`. The signed package URLs were verified against the same digests.
- Final private combined build `20261212-180609-gig9v75h`, APK SHA-256 `d6ab9beb9ae2ecf68d05ae70f91598706fcf73b71dd1239e1165d65d65e2db07`. Server Gradle, APK signing verification, six packaged games, seven license files and fourteen frame comparisons passed. Updated the existing debug package in place. Eleven sampled file digests matched before and after. The final gamepad checks are in `finalKai.png`, `finalReady.png`, `finalLeft.png` and `finalGate.png`.
- Android instrumentation `20261212-180635-trwnyk8g` passed all 10 tests. Removed the temporary runner. The local Archive service passed 13 tests. The Beacon Run script check exercised keypad and touch, pause on background, retry and storage failure.
- Build worker `20261212-180340-cjmitks4` ended after signing and checksum generation, before moving its artifact. The recovery run reverified the expected signing certificate, alignment and hash, then compared the output byte for byte before cleanup. Only the final tester was retained from this batch.
- Chromium drew a focus outline over the KaiOS canvas after the first directional event. The B2G host now excludes the default outline for a sole body-level canvas without a tabindex. The same untouched installed ZIP passed the first gate with the outline absent on the final capture. Firefox OS shares this host but was not exercised separately.
