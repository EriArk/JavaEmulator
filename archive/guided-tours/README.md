# AbyssME — Guided Tours / Экскурсии

**Editorial edition of 20 December 2026.** The owner commissioned the new texts in [#192](https://github.com/EriArk/JavaEmulator/issues/192) and [#195](https://github.com/EriArk/JavaEmulator/issues/195). The six EN/RU manuscripts and structured catalogue are canonical. Preserve the wording, itinerary and optional play links when presenting the collection. For historical corrections update the [route ledger](../editorial/routes) and translations together.

## Collection

| Group / Раздел | Tours | Canonical manuscript |
| --- | --- | --- |
| Through time / Сквозь время | 01–06 | [01-through-time](manuscript/01-through-time.md) |
| Gaming geography / Игровая география | 07–12 | [02-geography](manuscript/02-geography.md) |
| Futures that might have been / Несбывшееся будущее | 13–18 | [03-alternative-futures](manuscript/03-alternative-futures.md) |
| Game engineering / Игровая инженерия | 19–24 | [04-game-engineering](manuscript/04-game-engineering.md) |
| The culture of pocket games / Культура карманных игр | 25–30 | [05-pocket-culture](manuscript/05-pocket-culture.md) |
| Games against the odds / Игры вопреки всему | 31–36 | [06-games-against-the-odds](manuscript/06-games-against-the-odds.md) |

- [catalog.json](catalog.json): 36 tours, six authored stops each (216 total), stable tour/stop IDs, canonical EN/RU narration and titles, 76 editorial play prompts, exhibit links.
- [media-sources.json](media-sources.json): 86 resolved exhibit IDs, existing repository illustration paths, original visual reference candidates with repository credits, seven independently checked Commons photographs, existing gameplay screenshot references and historical source links.
- Existing [platform history records](../platform-history/README.md) remain canonical for device metadata and card descriptions. Do not duplicate or overwrite them.
- [fetch-verified-photos.mjs](fetch-verified-photos.mjs) is an explicit, optional maintainer command to fetch only the selected independently rights-checked Commons photographs from their file pages, verify actual bytes and produce a local provenance inventory. It is not called at runtime. The seven bundled files have their own [photo credits](photos/credits.json).

## Content and media contract

A guided tour is a historical argument told through a sequence of exhibits, not a hall or a platform list. The same exhibit can appear multiple times when its role changes. The six stops are compact narration cards, not long encyclopedic pages; time depends on whether the visitor chooses to play games. Do not impose timed reading or completion gates.

Use the exact titles and narration. Six translations join EN/RU in the Android assets. The same stop IDs also have Arabic and Hebrew versions [for the website](../editorial/web). Keep editorial play prompts and audit notes outside the guide's dialogue. A prompt can point to a local game without implying the museum supplies it. Each stop selects its own evidence from the linked exhibits and any supplemental entries in its route ledger. The section and source numbers are one-based.

**Visual direction:** use actual photographs of the relevant hardware where rights are verified, plus the existing illustrated device stickers and relevant gameplay captures. A photo should clarify the stop's point (e.g. Microvision with removable game modules, Game & Watch segmented screen, N-Gage physical controls, Zodiac layout, DoJa handset), not act as generic decoration. Do not represent generative illustrations as authentic photographs, or emulator screenshots as photographs of the original device. Existing screenshots are specifically labelled as AbyssME development captures; check rights before redistribution, and retain evidence links. Do not conflate Coleco Donkey Kong with Nintendo Donkey Kong II.

For the 86 exhibits used on tours, `historyRecord.evidence` in the media index points to the current claim ledger. The earlier research links remain as leads, separate from the readings. The exhibit label is independent of the photographed subject and its credit.

For every stop resolve its explicit exhibit IDs through media-sources.json. Prefer the checked original photographs when locally imported; otherwise use the actual rights-cleared existing illustration or omit the photograph transparently. The remaining photoCandidates are specific source links selected from the existing repository credit catalogue; the credits are a lead, not a fresh rights clearance. Audit the individual original photo license and attribution before copying into the project or APK. Never use arbitrary search-engine thumbnails, AI-generated pseudo-historical photos, copyrighted ads or covers merely because they are online. Historic advertisements/packaging/game screenshots may be added only if rights are independently established. Preserve author, original URL, exact license/version, source revision, file hash, and edits. Keep rights-specific assets separate from the code license. Use compact local images, no runtime remote requests, and avoid duplicate copies of the same asset.

## Gameplay

Editorial prompts are invitations, not declarations of compatibility or redistribution rights. Resolve the real game edition using shared game catalogue and engine registry; keep N-Gage generations, mobile runtime variants, calculator formats and device revisions distinct. Use already installed games where possible; only offer authorized downloads through Archive #183 with documented redistribution rights. If a game is not locally installed, its launch is unsupported, or its original edition is unverified, offer catalogue detail/import guidance or skip the optional demo. Never synthesize a fake game, substitute an unrelated port without labelling it, or auto-download commercial ROMs. A visitor can complete all historical narration with no games installed, offline.

When returning from any playable stop, restore the exact stop and focus. Store stable progress keys and keep the journal separate from game saves. Mascot can be disabled without losing narration. Reuse the existing UI, accessibility, layouts, controller navigation, localization and signed offline content pipeline from #184/#183. The tours must be part of the actual offline bundled baseline, not remote web pages or an AI service.

## Translation assets

The English and Russian manuscripts are the editorial source. Files in `translations/` provide the six additional editions, keyed by the same stable group, tour and stop IDs. Android packages all eight editions offline. The asset task checks every title and stop field against the manuscript and includes the source links for each stop. Update the matching translations when a stop changes.

## Editorial checks and remaining verification

- Catalogue generation checked 36 unique tours / 216 stops with Russian and English text and all referenced exhibit IDs against the six actual platform-history JSON groups. Revalidate against the current registry during integration.
- The [review register](../editorial/review.tsv) records the new research pass. Each route file gives the narrative thread, individual scenes, evidence and qualifications. Older manuscripts and research notes remain available in history.
- GVM/GNEX belongs to South Korea. The LavaX exhibit has ID `lavax`. A stop may also mention an object outside the collection. Such a mention adds no platform or download rights.
- The photo manifest deliberately distinguishes selected source pages from downloaded binary photos. Only rights-checked assets that have actually been imported and validated may be marked locally bundled.
- Validate manuscript/JSON exact narration parity; all eight language records, unique IDs, stable links, local media existence and licenses; six groups and 36 complete tours; test offline install, missing games, portrait/landscape/controller, back/return and progress persistence.
