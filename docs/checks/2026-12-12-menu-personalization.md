# Menu personalization on Retroid Pocket Classic

Unreleased source and local ARM64 tester. The shared menu backdrop is drawn behind the Modern Library, Archive, Museum and settings. Space is the default, and Solid color uses the palette background alone. Rain uses a fixed arrangement of dots when Android animations are disabled. The original music, sound set, enable switches and volume settings carry over.

## Settings and themes

- Existing XML preference keys were retained. All eight UI locales have labels for the new controls. The new menu sound screen has independent music and effects selections.
- The settings overview uses one column on a narrow phone and two at 480 dp and above. Global profiles opens graphics, touch and physical controller presets. Screen layout contains orientation, the controller margin and the two game area editors.
- Tested with Russian text on a Retroid using USB-injected gamepad and touch input. Selected all seven backgrounds and compared consecutive Rain frames. Switching from AMOLED to Ocean retained Rain and changed its base color. Eleven sampled save files kept their SHA-256 digests after the in-place update.

[Settings layouts](../../screenshots/development/2026-12-12-menu/settings.webp) · [Backgrounds and audio](../../screenshots/development/2026-12-12-menu/choices.webp)

## Audio checks

The [audio notice](../../app/src/main/assets/licenses/menu-audio.txt) credits the existing recordings. The new tracks and twelve cues use original synthesized audio. Decoding the new Ogg files to 22.05 kHz mono PCM gave these measurements.

| Track | Loop length | RMS |
| --- | ---: | ---: |
| Quiet Orbit | 120 s | −27.4 dBFS |
| Midnight Station | 96 s | −27.3 dBFS |
| Pixel Coast | 76.8 s | −27.3 dBFS |

The [instrumentation test](../../app/src/androidTest/java/ru/playsoftware/j2meloader/ui/MenuAudioTest.java) exercised live track changes, four sample IDs per set, independent channel lifetimes, activity pause/resume and zero volume. The Retroid media stream stayed muted. Audible playback through its speaker was not evaluated.

## Intensity and layout review

The Modern Appearance screen uses the same drawable for the preview and the page background. One saved level applies to all six patterns. At 50 the original opacity is preserved. Zero shows only the palette color and stops scheduling Rain frames. Solid color hides the slider and retains its last value.

The Library strip uses its measured width. Archive recommendations have a three-column limit, and the bottom bar uses a shorter Updates label. On short landscape screens Museum hall stickers sit above their names. The Museum action now uses its own Open label, independent of lobby visibility. The global profile picker no longer repeats the profile category. Some detailed editors still contain English text.

- Checked the Russian UI against the [Museum reference](../../design-concepts/abyssme-museum-approved-reference.webp) on a Retroid Pocket Classic, including narrow portrait, square and landscape Android display overrides. The overrides were removed after the checks.
- USB-injected touch and controller events exercised the slider, background selection and Archive navigation. With the page opened by touch, D-pad presses moved the slider from 50 to 55 to 60 without losing focus. Reopening retained 60 and two left presses returned it to 50. Solid color hid the slider without stripping the row backgrounds. Eleven save digests matched across the in-place tester update.
- [MenuBackdropTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/ui/MenuBackdropTest.java) compared rendered pixels for all seven choices at zero, midpoint and maximum with AMOLED and Ocean. Checked resource coverage in all eight app locales. Only Russian was visually reviewed in this pass.
- These are development captures of the private combined tester. They do not document a published update.

[Intensity and sample](../../screenshots/development/2026-12-12-menu/intensity.webp) · [Navigation](../../screenshots/development/2026-12-12-menu/navigation.webp) · [Display formats](../../screenshots/development/2026-12-12-menu/formats.webp)

## Localized controls and installer

Unreleased implementation, verified with a local combined ARM64 build on Retroid Pocket Classic. [Editor and installer captures](../../screenshots/development/2026-12-12-menu/controls.webp) · [Profile and controller captures](../../screenshots/development/2026-12-12-menu/profiles.webp)

- [LocalizedMenuTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/LocalizedMenuTest.java) opened the actual touch editor using English, Spanish, Brazilian Portuguese, Russian, French, German, Japanese and Simplified Chinese contexts. The 320 × 480 dp case used 125% text. The other two windows were 440 × 440 and 560 × 300 dp. All 24 combinations showed the whole selected tab after changing pages. These are test windows on one device. The locale overrides did not change the user's language.
- In the Russian interface, USB-injected touch opened the layout editor, gamepad events selected Extra, and a tap selected Style. Back returned without saving a draft.
- The device run passed 61 tests across LocalizedMenuTest, GameMenuLayoutTest, InstallerDialogTest, ControllerMapperTest, SharedProfileUiTest, SharedProfilesTest, PhysicalProfilesTest and GraphicsProfilesTest. The ZIP fixture used twelve identically named JAR entries in different folders. Back preserved the original archive. Profile checks used temporary games and exercised assignment, graphics selection and the right-stick mapping. The installed library stayed visible and eleven sampled game data files matched their pre-update hashes.
- A focused resource comparison found entries for 309 translatable strings and arrays referenced by the menu, display and controls editors, shared profiles and installer in all seven non-English locales. At that checkpoint the full [localization audit](../../tools/LocalizationAudit.java) reported 818 missing resource/locale pairs, with zero array or format errors. See the follow-up below. Resource presence does not establish translation quality.
- No public APK, shared tester download or release metadata changed.

## Platform setup, profiles and storage

The follow-up covers English, Russian, German, Spanish, French, Brazilian Portuguese, Japanese and Simplified Chinese in unreleased source and a local combined ARM64 build. The public APKs and shared tester download are unchanged.

- Of the 818 missing entries, 790 were display resources. The other 28 were four arrays of stable preference values counted across seven languages. Background, music, interface sound and orientation identifiers stay the same when switching languages. Display labels have separate resources.
- Platform tabs use shared brand names. Import dialogs, system file instructions, firmware warnings, profile assignment, storage recovery and the game area editor use localized strings.
- With JDK 21, `java tools/LocalizationAudit.java --check` and `java tools/LocalizationAudit.java --self-test` passed. All seven translations include all 2,043 translatable keys. There were zero format or array structure errors and no direct text literals in the scanned layouts. The 16 Java candidates in the inventory include platform names, URL and color examples, account placeholders and a dimension separator. The scan cannot judge natural phrasing or cover every runtime error.
- On Retroid Pocket Classic, 77 instrumentation tests passed in the combined candidate. They included editor checks at 320 × 480, 440 × 440 and 560 × 300 in each language, profile edits and bulk assignment, controller mapping, installation dialogs, game area calibration and storage recovery. The [storage tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/storage/LibraryMoveTest.java) moved temporary fixtures through internal and removable storage. The actual library stayed in place. No live card ejection was attempted.
- In the Russian UI, USB-injected taps opened Storage and the portrait and landscape editors. Injected gamepad events moved focus to the removable storage action and returned to the library. Retroid display overrides provided narrow, square and wide checks. The original display size was restored. Opening portrait from landscape initially produced a 1 × 1 selection. After ignoring empty layout drafts, the editor reported 1080 × 1240 on the same transition and 720 × 1450 in the narrow view. [GameAreaTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/ui/GameAreaTest.java) also covers drawing, saving, reopening, pixel entry and reset.
- Inspecting the compiled resource table caught an outdated server copy of the About screen. After syncing the existing Discord link change, AAPT2 found 2,043 of 2,043 keys for each language in the final tester. The focused rerun passed 17 tests on that APK, including Help and About, after correcting an old test that expected the unreadable descriptor template without its platform argument. All 11 sampled save hashes matched before and after the in-place update. The instrumentation package was removed.
- The screenshots below show the Russian interface with test profile names. The other languages had editor and resource checks only. Physical gamepad buttons and other Android devices were not tested in this pass.

![Portrait calibration, square storage with focus, graphics settings and profile assignment](../../screenshots/development/2026-12-12-menu/localization.webp)

## D-pad joystick and menu polish

Unreleased source and a local ARM64 tester on Retroid Pocket Classic. Public release files and the shared tester download are unchanged.

In a game that supports **Controls → Controller touch zones**, choose **D-pad as joystick**, drag from the center to the edge of the game's virtual stick, confirm and save the game settings. The preview follows the finger. The D-pad sends eight directions at a fixed reach. Opposite inputs cancel on the corresponding axis. Unbinding the joystick brings back any separate direction targets. Placing an individual direction also switches back to separate taps.

- All 27 host input tests passed, including overlapping key and HAT reports, diagonals, disconnects and simultaneous analog stick input. See [ControllerZonesTest](../../app/src/test/java/ru/playsoftware/j2meloader/input/ControllerZonesTest.java).
- The final device run passed 67 instrumentation tests. [MenuPolishTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/MenuPolishTest.java) set a center and radius against a synthetic 480 × 320 frame, reopened the draft and canceled an unbind. It also checked that A on a slider leaves the first action alone and that returning to the page restores slider focus. [ControllerZoneGestureTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/ControllerZoneGestureTest.java) saved and reloaded a temporary game profile. An Android guest view received one down, three moves and one up for up → up-right → right → release.
- The source audit and AAPT2 resource dump found 2,046 of 2,046 keys in each of eight languages. The Russian zone editor was rendered at 320 × 540, 440 × 440 and 600 × 300 dp. USB-injected taps and gamepad events opened the pixel editor. The original display size was restored. The library and recent games were visible, the 11 sampled save hashes matched and the test package was removed. These checks used synthetic input and a test view. Physical button feel and individual game behavior remain unverified.

![Joystick placement on phone, square and landscape layouts](../../screenshots/development/2026-12-12-menu/joystick.webp)

The left column shows the earlier profile and pixel dialogs. The right column shows the revised palette, spacing and action buttons.

![Profile assignment and pixel entry before and after](../../screenshots/development/2026-12-12-menu/prompts.webp)

### Retroid game follow-up

On December 12 the same local tester ran two installed games. USB commands injected HAT events through the Retroid controller input device. No one pressed physical buttons by hand.

- **2048 for Tizen.** In the touch zone preview, left, down, right and up moved the board once each. The score went from 24 to 28. In a second run, the board stayed unchanged while the pad turned from up through up-left to left. The game then made one left move. Its input handler reads the displacement at touch end. This confirms a continuous swipe, with no duplicate keyboard moves. A game with a persistent analog joystick still needs a separate check.
- **Pac-Man Remix 1.0.3 for iPhone.** The center and radius survived saving and reopening the game menu. Neither simulated directions nor direct injected swipes produced reliable movement in Flick mode. Unbinding restored all four original targets. In Arrow Keys mode the same controller moved Pac-Man and scored 40 in maze 1-1. This result only covers the separate direction targets.
- The original Tizen board and both AbyssME profiles matched their pre-test files byte for byte after restoration. Local captures and comparison logs are in `build/checks/dpad-live`. No release or tester download changed.

From left to right, the board is shown before input, while holding up, up-left and left, and after release.

![Four identical boards followed by one move to the left](../../screenshots/development/2026-12-12-menu/held-turn.webp)

## Continue playing and exhibit games

Unreleased implementation, checked on Retroid Pocket Classic with local combined ARM64 testers. The device remained muted. Input came from USB-injected touch and controller events. The phone, square and wide captures use Android size overrides on this handheld.

- Modern Home reopened Tizen 2048. After closing it, the home card showed the board without overlay buttons or FPS. After Sudoku J2ME, the replacement thumbnail and timer survived an in-place update. The card uses the normal launch path. Recovery of the exact game state depends on the engine. Only sessions observed by the Java ME Canvas and shared HandheldActivity hooks contribute time. There is no historical backfill. One replaceable frame is held in private cache.
- Entering “орб” in Russian settings found the music choice through its translated track name. Selecting the result focused the track preference. Android reported a started media player. Cancelling both a track and a button sound selection preserved the saved values. Audible mixing was not assessed.
- The compiled resource table contained 2,052 of 2,052 translatable entries for English, Russian, German, Spanish, French, Brazilian Portuguese, Japanese and Simplified Chinese. Resource presence does not certify translation quality.
- In the Nokia 6230 exhibit, opened the signed Sudoku J2ME edition from its name, returned to the same row and launched it from the separate Play action. The playing board appeared. Exiting returned to the same action. Also opened an imported game's information and reached its title screen. Signed package actions use the process-wide Archive queue, recheck file length and SHA-256 and request the normal interactive installer. The tested Sudoku edition was already installed. No new remote download, interrupted transfer or firmware acquisition was verified.
- Issue #187 remains open. The 216 authored tour stops reference exhibits and editorial prompts without exact game edition IDs. No games were inserted into the narration. No catalogue expansion, release upload, change to the public update feed or tester distribution was made.

![Home after 2048 on three viewport shapes](../../screenshots/development/2026-12-12-menu/continue.webp)

![Settings search, selected result and previews](../../screenshots/development/2026-12-12-menu/find-sound.webp)

The final tester passed 67 Android instrumentation checks plus the dedicated [exhibit navigation and localized action test](../../app/src/androidTest/java/ru/playsoftware/j2meloader/applist/ExhibitGamesTest.java). B dismissed the imported-title dialog and returned focus to its row. Installed icons loaded on the three viewport shapes. Adjacent A, B and X targets kept distinct labels at 320, 440 and 600 dp. Eleven sampled save files retained their digests across the final update and checks. The device size override and temporary instrumentation package were removed.

![Exhibit games with separate controller targets](../../screenshots/development/2026-12-12-menu/exhibit-games.webp)

![Neighbouring controller targets](../../screenshots/development/2026-12-12-menu/zone-labels.webp)

Local evidence under `build/test-runs` includes the initial workflow captures in `20261212-170659-n5o9ll9w`, final tester in `20261212-171604-yyucpbo_`, menu checks in `20261212-171808-x_i4v01h` and exhibit checks in `20261212-172017-_6zf7rx3`. Final private APK SHA-256 is `7f1120ed8d1f4ed6b9558b57961edf35c1c6e2b260b8e841d4cb4c9227836f9f`.
