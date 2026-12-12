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
