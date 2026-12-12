# AbyssME 0.9.0 Beta 7 candidates, December 13, 2026

Local signed APKs only, version code 340. No release, distribution, new update
offer or announcement. The live [Archive catalogue](../../archive/packages/catalogue.signed.json)
remains at revision 13. The version bump follows Beta 6 (339).

| Build | Platforms | Compatible Archive entries | SHA-256 |
| --- | ---: | ---: | --- |
| Public ARM64 | 59 | 39 | `06cbc2002974142b16a7373238bb59b6ff3e982872dcd287f13eebef185e86b4` |
| Public ARMv7 | 2 | 3 | `82745c091c250fc8f0ccf85783d2179b059df37042da48e0b94d7c3a94f3c880` |
| Private combined ARM64 | 90 | 45 | `d8fd9b8028a5de50a4c892dc04178b10298f256d004b5c34d2e8a70802a0ce3f` |

Counts come from the generated BuildConfig flags, the platform registry
and matching game platform IDs. They are not per-platform game test counts.

## Packaging

- Synced the changes since Beta 6 into the public and combined remote workspaces.
  The combined candidate uses the existing private payload with refreshed code,
  Android resources, catalogue, gallery and engine assets. Linux signing and
  transfer used the disk-backed runner. Local public run
  `20261213-011735-ylbsks1j`, combined run `20261213-010918-_rvtnekv`.
- The first public check required the old embedded Sudoku. Replaced that
  exception in [production verification](../../engines/m3g/verify-runtime.gradle)
  with an exact signed catalogue check and a digest scan for game packages.
  Both production checks then passed. Runtime dependency inventories match
  Beta 6. The [final APK audit](../../tools/archive/museum-coverage.py) found
  the reviewed envelope in all three APKs and no matching game binaries.
  Both coverage regression tests passed.

## Retroid Pocket Classic

- Updated the owner’s private build in place. Library entries remained
  visible. Eleven sampled save digests matched before and after the update
  and again after testing. AndroidJUnitRunner reported OK (17 tests) for
  ArchiveCatalogueTest, ExhibitGamesTest and ModernPopupTest. Optional
  argument-dependent tests have assumptions, so this count does not establish
  full scenario coverage. Test run `20261213-011214-fum6b1g6`.
- Used a separate temporary Android user to install public Beta 6 and update
  to Beta 7 for each ABI. Confirmed cold launch and package ABI. The USB
  prompt partly covered the first ARMv7 capture. Reopened the library
  and confirmed the screen after dismissing it. On public ARM64, downloaded
  Retro Snake from the Archive, started it and steered it. This was an
  Android package upgrade check, not a live in-app Beta 7 update offer.
- On the combined build, inspected the full platform list, the Museum
  halls, The Japan we missed, the Casio A3012CA exhibit, its games, the
  Archive and in-game controls. Recorded BrickBend, PicoRacer, Pico Wing,
  TideLock and Retro Snake using injected taps and controller key events.
  The handheld was muted. No physical controller or game audio acceptance.
- Removed the temporary user, public installation and instrumentation.
  Restored the owner’s Russian app locale and automatic rotation. One
  installed AbyssME package remains, the combined tester. Native 1240 × 1080
  landscape captures throughout. Local evidence under
  `build/checks/20261213-rc7/` includes the QA logs, captures, film sources
  and checksum comparisons. No game files or private APKs in this report.

## Local post video

One 206.4-second 1920 × 1080 H.264 / AAC cut at 30 fps. All app and
gameplay imagery came from the Retroid. The continuous platform pass
uses aligned overlapping captures. Titles and device graphics use project
art. Music and UI cues come from the app with additional transition sounds.
The public ARM64 download and the full tester library are labelled separately.
The finished file decoded through all 6,192 frames. No post or video upload.
