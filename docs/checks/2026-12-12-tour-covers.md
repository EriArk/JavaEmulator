# Modern Museum tour covers, December 12, 2026

[Issue 188](https://github.com/EriArk/JavaEmulator/issues/188) · [All 36 covers](../../design-concepts/museum/generated-tour-covers-v2/contact-sheet.webp) · [Artwork and reproduction notes](../../design-concepts/museum/tour-covers.md) · [Source credits, hashes and guide assignments](../../design-concepts/museum/generated-tour-covers-v2/manifest.json)

The home feature, group tiles, tour lists and itinerary use one print per route. The guide is a decorative layer with no focus or touch target. A separate caption allows the paper and guide to scale together without covering controls. The Japan tour still leads the carousel. Classic, tour text, journal storage and the stop reader were left unchanged.

## Checks

- The installer matched 36 distinct 960 × 640 WebP files to the ordered catalogue IDs and all six 512 × 512 sprites to the owner's hashes. It also compared installed placement metadata with the manifest.
- Local Chromium fixtures used the bundled tour renderer with all 36 Russian and English titles, sample progress and both guide settings. They checked image decoding, print proportions, horizontal overflow and title widths at 320×640, 390×844, 440×392, 480×480, 640×480, 800×450, 720×450 and 568×320. A missing pose exercised the original reader guide fallback.
- The local ARM64 combined tester from server build run `20261212-201529-xw9wt72d` updated the existing Retroid Pocket Classic installation in place. The library appeared after cold start and the same eleven sampled save hashes were present. No public download changed.
- [TourArtworkTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/applist/TourArtworkTest.java) ran two passing tests per display shape (resource checks and WebView rendering, ten test results in run `20261212-201743-fivfx1su`). The instrumented test used `tourProof=true`. It waited for six prints per page and checked the expected guide count, loaded images and horizontal fit. The pairs below were also inspected visually.
- On the native display, ADB gamepad events switched slides with R1 and L1, opened the Japan itinerary with A, navigated the grid with the D-pad and returned with B. An injected swipe followed by a tap opened a different itinerary. The Japan itinerary showed existing progress at 4/6. No stops were marked for this check. The guide setting and display size were restored and the temporary runner removed.

These are Android screenshots on one Retroid with temporary resolution overrides, resized for review. They do not establish behavior on five physical devices or a hand-operated gamepad. The device sample covers the carousel, groups, a six-tour list and two itineraries. Full-collection layout checks used the browser fixture. Classic and gameplay were not retested.

## Native Retroid navigation

| Home | R1 | A after L1 |
| --- | --- | --- |
| ![home](../../screenshots/development/2026-12-12-tour-covers/home.webp) | ![next](../../screenshots/development/2026-12-12-tour-covers/next.webp) | ![route](../../screenshots/development/2026-12-12-tour-covers/route.webp) |

| Swipe | Tap | D-pad focus in a group |
| --- | --- | --- |
| ![swiped](../../screenshots/development/2026-12-12-tour-covers/swiped.webp) | ![opened](../../screenshots/development/2026-12-12-tour-covers/opened.webp) | ![listreal](../../screenshots/development/2026-12-12-tour-covers/listreal.webp) |

## Museum home

| Display | Guide on | Guide off |
| --- | --- | --- |
| Portrait 800×1600 | ![Museum home, Portrait 800×1600, guide on](../../screenshots/development/2026-12-12-tour-covers/phone-museum-on.webp) | ![Museum home, Portrait 800×1600, guide off](../../screenshots/development/2026-12-12-tour-covers/phone-museum-off.webp) |
| 1:1 960×960 | ![Museum home, 1:1 960×960, guide on](../../screenshots/development/2026-12-12-tour-covers/square-museum-on.webp) | ![Museum home, 1:1 960×960, guide off](../../screenshots/development/2026-12-12-tour-covers/square-museum-off.webp) |
| 4:3 1280×960 | ![Museum home, 4:3 1280×960, guide on](../../screenshots/development/2026-12-12-tour-covers/classic-museum-on.webp) | ![Museum home, 4:3 1280×960, guide off](../../screenshots/development/2026-12-12-tour-covers/classic-museum-off.webp) |
| 16:10 1440×900 | ![Museum home, 16:10 1440×900, guide on](../../screenshots/development/2026-12-12-tour-covers/wide10-museum-on.webp) | ![Museum home, 16:10 1440×900, guide off](../../screenshots/development/2026-12-12-tour-covers/wide10-museum-off.webp) |
| 16:9 1600×900 | ![Museum home, 16:9 1600×900, guide on](../../screenshots/development/2026-12-12-tour-covers/wide-museum-on.webp) | ![Museum home, 16:9 1600×900, guide off](../../screenshots/development/2026-12-12-tour-covers/wide-museum-off.webp) |

## Tour groups

| Display | Guide on | Guide off |
| --- | --- | --- |
| Portrait 800×1600 | ![Tour groups, Portrait 800×1600, guide on](../../screenshots/development/2026-12-12-tour-covers/phone-tours-on.webp) | ![Tour groups, Portrait 800×1600, guide off](../../screenshots/development/2026-12-12-tour-covers/phone-tours-off.webp) |
| 1:1 960×960 | ![Tour groups, 1:1 960×960, guide on](../../screenshots/development/2026-12-12-tour-covers/square-tours-on.webp) | ![Tour groups, 1:1 960×960, guide off](../../screenshots/development/2026-12-12-tour-covers/square-tours-off.webp) |
| 4:3 1280×960 | ![Tour groups, 4:3 1280×960, guide on](../../screenshots/development/2026-12-12-tour-covers/classic-tours-on.webp) | ![Tour groups, 4:3 1280×960, guide off](../../screenshots/development/2026-12-12-tour-covers/classic-tours-off.webp) |
| 16:10 1440×900 | ![Tour groups, 16:10 1440×900, guide on](../../screenshots/development/2026-12-12-tour-covers/wide10-tours-on.webp) | ![Tour groups, 16:10 1440×900, guide off](../../screenshots/development/2026-12-12-tour-covers/wide10-tours-off.webp) |
| 16:9 1600×900 | ![Tour groups, 16:9 1600×900, guide on](../../screenshots/development/2026-12-12-tour-covers/wide-tours-on.webp) | ![Tour groups, 16:9 1600×900, guide off](../../screenshots/development/2026-12-12-tour-covers/wide-tours-off.webp) |
