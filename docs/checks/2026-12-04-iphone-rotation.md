# Duck Hunt Crazy 1.6 rotation on Retroid Pocket Classic

The original IPA (com.abc.duckhunt) has no orientation key in Info.plist. Its view controller selects landscape after launch. touchHLE already honoured that request, but the Android host kept copying the game through a portrait 320 × 480 SDL surface. The shared renderer then fitted that entire surface, including its black bars, to the display.

The host now follows SDL's explicit guest orientation hint and updates the surface, frame capture and shared touch coordinates together. Android's profile orientation and scaling settings still control the outer display.

| Android display | Title image before | Title image after |
| --- | --- | --- |
| 1240 × 1080 | 720 × 480 | 1240 × 828 |
| 1080 × 1240 | 828 × 550 | 1080 × 720 |

Dimensions are the bounds of coloured title-screen pixels in the original USB screenshots. [Landscape before](../../screenshots/development/2026-12-04-iphone-rotation/before.webp) · [Landscape after](../../screenshots/development/2026-12-04-iphone-rotation/landscape.webp) · [Portrait after](../../screenshots/development/2026-12-04-iphone-rotation/portrait.webp)

On Android 14, USB commands selected portrait and both landscape rotations during the same session. Start responded in portrait, the promotional skip arrow and mode selector responded in reverse landscape, and Round 1 received three shots in landscape (ammunition 13 → 10). Aeon Racer also cold-launched to its portrait menu. Restored the original Android rotation settings after testing.

The combined private ARM64 test APK was installed in place (SHA-256 `dd1c73e70e430f9bba58b1ad7b2949bb6b552204cf15642d406be18a0dd3d80b`). All ten existing iPhone library entries and the 44 previously listed guest data paths remained present. This fix has not been distributed in a public APK.
