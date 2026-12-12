# Museum content updates · 12 December 2026

Unreleased source and a local combined ARM64 tester on the Retroid Pocket Classic. No changes to the public catalogue, release assets or tester distribution. Only the existing Playdate note was offered in the on-device catalogue. The new material was exercised with isolated test data.

## What was checked

- The [export tool](../../tools/archive/museum-material.py) generated data for 90 articles, 36 tours and seven attributed photographs. A temporary catalogue with the resulting records passed publisher validation. Article and tour translations were checked for eight languages. All 13 game archive service tests passed.
- Server compilation succeeded. The tester APK passed its checksum check and updated the existing installation in place. The library still showed games and the same 11 sampled Gamebuino META and BlackBerry save files had identical SHA-256 digests.
- Android instrumentation ran ArchiveCatalogueTest and ExhibitGamesTest. The runner reported OK (15 tests including the optional staging case, whose URL was not supplied). The Museum test used a temporary signing key, local files and separate preferences. It exercised an updated route, a second revision, rejection of a broken partial file, fallback after same-length corruption, duplicate stop rejection, adding a route with a WebP cover, retaining the Russian article when only English changed, and verifying or rejecting photo data.
- Opened Museum content with directional and A key events, enabled daily downloads with a simulated tap and disabled them again with Up and A. Android registered the periodic job and removed it after opt-out. The preference was left off. Inspected the Russian screen at native size and three temporary display sizes. Restored the display and removed the instrumentation package.

[Four layouts](../../screenshots/development/2026-12-12-museum-sync/materials.webp) · [Enabled setting](../../screenshots/development/2026-12-12-museum-sync/enabled.webp)

## Limits and local evidence

The offline test used staged bytes. It did not exercise new public downloads over the internet or wait for the next daily execution. New tours use an existing group and known exhibits. Bespoke panoramic backgrounds and guide placement remain bundled. See the [package guide](../../archive/packages/README.md) for the signed update procedure.

Local evidence is under `build/test-runs/20261212-215022-q7r6xcn6/evidence` for installation and saves, `build/test-runs/20261212-215245-_c8wlbv4/evidence` for Android tests and captures, and `build/checks/museumSync/evidence` for navigation and job observations.
