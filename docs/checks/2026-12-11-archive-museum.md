# Archive, Museum and firmware checks, December 11

**Availability.** Unreleased source and a local combined ARM64 build on Retroid Pocket Classic. These checks cover parts of [#183](https://github.com/EriArk/JavaEmulator/issues/183), [#184](https://github.com/EriArk/JavaEmulator/issues/184) and [#185](https://github.com/EriArk/JavaEmulator/issues/185). The published Beta 5 and the Nextcloud tester were not replaced.

## Offline installs and game progress

- With Wi-Fi disabled in an empty temporary Android user, installed the bundled Sudoku J2ME 0.1 through Archive → Games. Its normal Java installer finished and the puzzle board opened. After a cold start, Museum offered **Play** for the same game. Sudoku chooses a random new puzzle and deletes its Moves record on startup in its own source.
- Installed the original Pocket Lights KaiOS ZIP from Archive. Its KaiOS shelf showed one game. Played a move from Library, updated AbyssME in place, then launched Pocket Lights from Museum with Wi-Fi still disabled. The board and move count matched. This exposed and fixed an earlier error where the Archive looked only in the Java database and overlooked the existing engine-owned installation.
- Both games use their ordinary library importer and engine. Archive package signatures authenticate catalogue data and file hashes. Android's system installation UI is reserved for updating AbyssME itself. The test profiles were removed and Wi-Fi restored.

## Firmware status

The compact status card reports the bundled firmware, the user's firmware, a mixture of the two or a file needing attention. File details provides the individual checks and sources. Original Thumby and PicoSystem validate custom RP2040 ROMs using their import format rules. The Thumby flash check also reads UF2 block headers. A structurally valid override can be a different version from the bundled firmware.

The owner profile contains two custom Thumby files and a custom PicoSystem boot ROM. The inspection is read-only. Android instrumentation used an isolated directory to exercise verified bundled images, missing overrides, valid and damaged overrides, a missing bundled asset and rejection of an out-of-library path. The test compared damaged input bytes after inspection. Separately, the installer checks rejected an altered or incorrectly signed manifest, stale and conflicting revisions, bad partial responses and a game package with an invalid filename. A partial HTTPS transfer resumed at the exact previous offset in a controlled-response test.

On the physical Retroid, the short Thumby card showed **Your firmware is in use**. File details opened the technical report and Change opened the existing Android system-file picker. Cancelling left all three override hashes and eleven sampled saves unchanged. The original owner-library paths were present apart from twelve temporary audio cache files. The final local tester SHA-256 was `2c4e87555f9c2f3198f9ca7695385abf20428a602711745a66d2f60562cf68d7`. Five Android instrumentation tests and thirteen host archive-service tests passed. [Retroid capture](../../screenshots/development/2026-12-11-archive/thumby-firmware.png)

## Museum navigation and the live update check

The physical Retroid was updated in place under its existing tester ID. The APK index contains 89 exhibits assigned to nine halls. From Museum → Museum halls → Pocket computers and PDAs, the Psion Series 3 history opened with Wi-Fi disabled. In the owner library, Archive → Games showed **Play** for Sudoku J2ME and **Install** for Pocket Lights. Eleven sampled save files had the same hashes before and after the update. Wi-Fi was restored after testing.

The public HTTPS catalogue now serves signed revision 4, byte-identical to the reviewed repository envelope (SHA-256 `cb2bbceedd67a3e466d9993166fd0c0a0af942e7b275239e0f70c2abec39ed77`). On Retroid, **Check now** displayed the time of the successful check. With Wi-Fi disabled, a repeat check displayed a short failure message and retained the catalogue. This tested discovery and offline fallback. No new APK was distributed by the feed or installed through the Android updater. The service passed its 13 host tests.

[Halls](../../screenshots/development/2026-12-11-archive/museum-halls.png) · [Games](../../screenshots/development/2026-12-11-archive/archive-games.png) · [Updates](../../screenshots/development/2026-12-11-archive/app-updates.png)

## In-app upgrade on Retroid

A temporary Android user started with an ARMv7 rehearsal build (public package ID and signing certificate, version code 337). A local Java ME test game, Grid Walk, wrote square 4 to its RMS record store after three Right presses. Archive offered the official 12.92 MB ARMv7 Beta 5 APK from the signed catalogue. Android settings opened after the download. Returning without granting permission left **Install** available on the saved update.

With Wi-Fi off, tapping **Install**, enabling installation from AbyssME in Android settings and returning opened Android’s update confirmation automatically. After confirmation, Package Manager reported version code 338. Opening Grid Walk from the updated library restored square 4. The rehearsal package and temporary user were removed. Wi-Fi was restored and the owner’s combined tester updated in place; eleven sampled owner saves matched their original hashes. This exercised a real public-channel APK and Android installer. Private-channel distribution and ARM64 installer acceptance remain outstanding.

[Android confirmation](../../screenshots/development/2026-12-11-archive/android-update-confirmation.png) · [Restored game](../../screenshots/development/2026-12-11-archive/restored-square.png)

## Shared download queue on Retroid

In a temporary Android user, the queue showed bundled Sudoku J2ME ready alongside the official ARMv7 update waiting for Wi-Fi. After reconnecting, the update was paused and AbyssME was force-stopped. Reopening Archive restored the paused transfer with 201,052 bytes on disk. After Resume, returning to the library let the transfer finish. The resulting 12,921,956-byte APK matched the signed catalogue digest `e4475f34e804c357ed03b97325e5180f5336c142d4d23d102ce21a793d2b77ba`. Removing the Sudoku download left the game in the library. [Queue after reopening AbyssME](../../screenshots/development/2026-12-11-archive/downloads-paused.png)

The queue runs while the app process is alive. After Android stops the process, opening Archive restores pending transfers. Explicitly paused downloads wait for Resume.

## Downloadable exhibit notes

Catalogue revision 5 adds a separately downloadable Playdate note in eight languages. A note is identified by the shelf and signed file digest. Revising it leaves the previous note readable until the replacement finishes. The installed history, illustrations and game saves are separate. Current scope is additional exhibit text for existing shelves.

On the Retroid Classic the **Museum content** page downloaded the 2,925-byte Playdate note through the shared queue. Its on-device digest matched the signed manifest. After disabling Wi-Fi and force-stopping AbyssME, **Read exhibit note** opened the Root Bear text. Wi-Fi was restored. The owner’s eleven sampled save files matched their hashes before the in-place tester upgrade. [Offline reading on Retroid](../../screenshots/development/2026-12-11-archive/playdate-note-offline.png)

## Classic library navigation

The Museum and shared Archive can be opened explicitly from the Classic menu, after its original actions. The Classic title has its original role. Before the in-place update on Retroid, tapping the title opened Museum and set the old museumMode preference to true. With that preference retained, cold-launching the updated tester opened the platform library. Tapping the title left it there. The menu opened on its original actions, and scrolling revealed Museum and Archive. Eleven sampled save hashes matched before and after the update. This covers Classic navigation; the Modern Library/Museum selector is a separate deliverable.

## Modern home and layout choice

Settings → Appearance stores the layout separately from palette and brightness. An installation first opened after an in-place package update starts in Classic unless a layout was already selected. A fresh installation first opened before updating starts in Modern. The platform startup and empty-platform options retain their original meanings. Modern uses the existing game inventory, recent play records, device artwork, installers and exhibit data.

On the Retroid Classic, the combined tester was updated in place. The upgrade initially selected Classic. Switched to Modern in Appearance, opened the Mophun shelf, switched to Museum and returned to Mophun with Boulder Dash selected. Switching back to Classic from settings kept the same shelf, selection and AMOLED palette. A cold launcher start while last in Modern Museum reopened Museum. The final tester was left on the Modern Library home. Eleven sampled saves matched before and after. [Modern Library](../../screenshots/development/2026-12-11-archive/modern-library.png) · [Modern Museum](../../screenshots/development/2026-12-11-archive/modern-museum.png)

This check covers the two landing screens. The Museum guide, deeper Modern exhibit and Archive designs, and independent accent and lighting controls are still open.

## Modern exhibition and Archive

The visual target is the [approved five-screen board](../../design-concepts/abyssme-museum-approved-reference.webp) in #184. The new Library, Museum and Archive homes use native Android views, the active app palette and the existing library, catalogue, queue and tour routes. A shared segmented switch and grouped bottom destinations are accessible by touch and Android focus. The Japanese mobile games banner opens Sharp J-SH51, NEC N503i and Casio A3012CA. The separate rotating exhibit remains below the halls. The Archive recommends actual packages from the available catalogue. Its Installed filter is scoped to games from that catalogue.

The guide illustration belongs to the modern exhibition header. Turning it off retains the phones and tour. The monthly exhibit, game records and hall stickers come from the existing catalogue. The artwork is editorial illustration and is not a historical photograph. Image generation used the approved board as reference:

> Use only the small featured illustration in the second phone on the attached AbyssME design board as your exact art direction. Produce its clean stand-alone wide banner art, without lettering, labels, frame, UI or typography. Landscape 2.4:1. Match the approved friendly anime museum guide on right: lavender bob, violet over-ear headphones, dark vest over light sleeves. On the left, four early Japanese candybar and clamshell feature phones against pink cherry blossoms and muted periwinkle sky. Crisp hand-inked editorial illustration, warm pink and violet colors. Keep the phones and character face in middle half vertically for responsive cropping. Text will be typeset in the app.

[Illustration](../../app/src/main/res/drawable-nodpi/museum_japanese_exhibition.webp) · [Library](../../screenshots/development/2026-12-11-archive/reference-library.png) · [Museum](../../screenshots/development/2026-12-11-archive/reference-museum.png) · [Archive](../../screenshots/development/2026-12-11-archive/reference-archive.png)

On the physical Retroid the same local tester installation displayed the Japanese games tour with the guide enabled and disabled. Both paths opened the three device exhibits. Archive opened Downloads and its Installed list, which showed the owner’s Sudoku J2ME with Play. The owner’s eleven sampled saves matched before and after the upgrade. The portable layout was also exercised by changing the Android window from 1240 to 800 pixels wide at 320 dpi. The Library changed from six columns to three. These portrait captures use a phone-sized viewport on Retroid. Physical phone acceptance, the full exhibit layout, contextual guide narration, accent and lighting controls remain open. The owner’s original display size and menu orientation were restored.

[Phone-sized Library](../../screenshots/development/2026-12-11-archive/reference-phone-library.png) · [Phone-sized Museum](../../screenshots/development/2026-12-11-archive/reference-phone-museum.png) · [Phone-sized Archive](../../screenshots/development/2026-12-11-archive/reference-phone-archive.png)

## Offline HTML Museum

Modern Museum serves its packaged HTML, CSS, JavaScript and existing device illustrations locally. The gallery presents the tour above the halls in portrait and beside them on the Retroid. The exhibition, monthly exhibit, halls and discovery links come from the same local data and lead to the existing Android screens. The gamepad cursor follows the geometry of the visible layout. Modern library shelves, Archive pages and device history accept an inward edge swipe. Classic retains its native presentation.

[Handheld gallery](../../screenshots/development/2026-12-11-archive/css-museum-retroid.png) · [Phone-sized gallery](../../screenshots/development/2026-12-11-archive/css-museum-phone.png)

The combined tester was upgraded in place on Retroid Pocket Classic. With Wi-Fi off, injected Android D-pad and A events opened Mobile phones and the NEC N503i exhibit. The search keyboard stayed closed. B returned to the selected NEC row. An inward edge swipe returned to the highlighted Mobile phones tile and A reopened that hall. A vertical swipe scrolled the gallery; an edge swipe returned to Library. The comparison covered eleven saved-file hashes. The controller events were sent with ADB. The portrait capture used an 800 × 1600 viewport on the Retroid. With the illustrated guide switched off, the same tour opened from the handset artwork. Switching to Classic opened the native Museum list with its original back control. Public and shared tester downloads were not updated.

## Handheld screen formats

The Modern Museum places the localized A and B hints beside the title when using a controller. Touch hides the hints. The bottom navigation keeps the same footprint when switching input. On the native Retroid layout, the footer fell from 72.6 to 53 CSS pixels, the header stayed at 26, and nine complete hall tiles fit above the footer at the top of the page, up from six.

The three captures below use Android display-size overrides on the same Retroid Pocket Classic. Wide layouts put the tour beside the halls. The square layout stacks a shallow banner above the grid. The 16:9 and 4:3 captures show all nine halls without scrolling. A touch swipe hid the hints and an injected D-pad event restored them. After opening and backing out of Mobile phones, focus returned to its tile. All eleven saved-file hashes matched after the in-place update.

[Compare 16:9, 4:3 and 1:1 on Retroid](../../screenshots/development/2026-12-11-archive/museum-screen-formats.webp)

## Illustrated device exhibits

The Modern Museum opens the full device exhibit directly. The Library keeps its quick history card and links to the exhibit. Overview displays the complete authored headline and article, the illustration, maker, origin, date and specifications. History also includes the sources and any installed exhibit note. Gallery enlarges the credited device illustration. Games lists launchable local titles and available Archive records for that shelf, using the existing game actions. The Classic history view remains available.

The 89 packaged device records were byte-identical to the preceding tester, including 712 localized articles. On Retroid, the rendered English headlines and full articles for Nokia N-Gage and NEC N503i matched the editorial source on both Overview and History. The N-Gage shelf showed two installed games; returning restored focus to Games. The NEC exhibit opened from the Japanese tour and displayed its source dialog. The portrait, 16:9, 4:3 and square captures use display overrides on the same Retroid. The original resolution was restored and eleven sampled saves kept their hashes.

[N-Gage exhibit on four screen shapes](../../screenshots/development/2026-12-11-archive/device-exhibit-formats.webp) · [Guided tour cover briefs](../../design-concepts/museum/tour-covers.md)

## Tour selection and itineraries

The Modern tour selector and itinerary use the existing local stops, names and visit journal. The selector adapts from stacked covers to a row of three in landscape. Opening a stop leads to its ordinary exhibit. Narration will come from the owner separately. [Cover artwork and credits](../../design-concepts/museum/tour-covers.md)

The combined tester was updated in place on Retroid. With 16:9, 4:3, square and portrait display overrides all three cover illustrations loaded within the viewport. ADB controller events opened the organizer route, selected the Newton MessagePad and returned to the same stop. The visit indicator updated. The calculator route also opened and an edge swipe returned to the chooser. The packaged platform-history JSON matched the preceding tester byte for byte, including 712 localized articles. The original display size was restored and eleven sampled saves matched.

[Tour selector and itinerary on Retroid](../../screenshots/development/2026-12-11-archive/modern-guided-tours.webp)

## Museum halls and device shelves

Modern Museum uses the same nine halls and 89 exhibit records as Classic. The hall directory shows up to three illustrations from each collection and its size. Device cards retain the model, date, maker, country and platform. Search uses the original catalogue metadata, keeps the query while an exhibit is open and offers a clear action for an empty result.

[Hall directory and smartphone exhibits on Retroid](../../screenshots/development/2026-12-11-archive/modern-museum-halls.webp)

On the Retroid, filtering 17 smartphone exhibits to Nokia N-Gage kept its card width within 0.01 CSS pixels in portrait, 16:9, 4:3 and square layouts. The illustration used aspect-preserving scaling in all four. The controller opened the exhibit and Back restored the query and selection. All 91 platform-history JSON files in the tester matched the previous package byte for byte, including 712 localized articles. [Single N-Gage search result](../../screenshots/development/2026-12-11-archive/hall-search-n-gage.webp)

## Authored guided tours

The complete offline catalogue supersedes the three-route prototype on the Modern screens. All 36 covers were checked in the locally installed combined ARM64 APK. Its bundled catalogue is byte-identical to the editorial source, with English and Russian narration verified against the six manuscripts. Other interface languages currently read the English narration. The editorial gameplay invitations and the six additional narrative translations are pending.

On Retroid Pocket Classic, the Museum home showed six distinct cover illustrations, retained its selection on Back, and accepted a horizontal touch swipe and D-pad paging. Opening the focused cover led to its own itinerary. The same deck fitted portrait, landscape, 4:3 and square display overrides. Opening Microvision from the first authored stop and returning restored the reader. After advancing and a cold start, Continue reading reopened the Game & Watch stop. Eleven sampled game saves matched across the in-place update.

[Retroid screenshots](../../screenshots/development/2026-12-11-archive/guided-tours-retroid.webp) · [All 36 covers](../../screenshots/development/2026-12-11-archive/guided-tour-covers.webp) · [Generation briefs](../../design-concepts/museum/tour-covers.md)

## Leaving a guided tour

On Retroid Pocket Classic, opened “When games became pocket-sized” through the group directory, advanced from stop five to six and tapped **Return to Museum**. The original featured selection returned. In a tour opened from the featured banner, ordinary Back from stop six returned to the itinerary. Reopened the last stop, focused **Return to Museum** with directional input and pressed A. A single Back from Museum then returned to the library. Eleven sampled save hashes matched across the tester update.

## Scope of the release gate

The offline catalogue contains two games, and the firmware integrity entries cover three assets. The registry has policy rows for 90 integrated shelves and six planned systems. This is not full firmware provenance and model validation for every shelf. The local exhibit index has 89 authored histories in eight languages. The three curated device lists and visit journal are available. The deeper Modern designs, guide, fuller content and updates to other museum assets still need implementation and device acceptance.

Both **published Beta 5 APKs** were examined for hash, signing certificate, package name, version code, minimum SDK and ABI before recording them in the signed catalogue. App update discovery/verification code is present for the sideload flavor. The shared download queue covers games, public app updates and exhibit notes. Private channel delivery remains outstanding. Do not release or close the three issues on the strength of these checks alone.
