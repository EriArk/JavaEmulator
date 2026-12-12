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
- A focused resource comparison found entries for 309 translatable strings and arrays referenced by the menu, display and controls editors, shared profiles and installer in all seven non-English locales. The full [localization audit](../../tools/LocalizationAudit.java) still fails its completeness check. It reports 818 missing resource/locale pairs across the app, with zero array or format errors. Some platform import hints, advanced profile management, graphics explanations and other screens still use English. Resource presence does not establish translation quality.
- No public APK, shared tester download or release metadata changed.
