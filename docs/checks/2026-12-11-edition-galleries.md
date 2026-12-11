# Offline game edition galleries

The Modern game edition page displays thumbnails below its primary action. Selecting a thumbnail enlarges the entire image at its original aspect ratio. Swipe or use Left and Right to page. Close or Back returns to the currently viewed thumbnail. Editions without local images omit the gallery.

| Game edition | Frames | Provenance |
| --- | --- | --- |
| Sudoku J2ME 0.1 | Puzzle and game menu on a Nokia | John Woodell's original photographs from the pinned MIT source archive |
| Pocket Lights 1.0.0 | First puzzle and solved board | Captures of the released KaiOS ZIP running in Chromium at a 240 × 320 CSS viewport |
| Donut Clicker 2.5 | Clicker and upgrade shop | Captures from the installed Thumby game on Retroid, cropped and sampled at native 72 × 40 resolution |

Each reviewed set lives under `app/src/main/assets/archive/edition-frames/<package SHA-256>/`. Use zero-padded numbers to order PNG or JPEG files. A different package digest selects a different directory. The game APK uses local assets for these pictures. [Artwork credits and licenses](../../app/src/main/assets/archive/edition-frames/CREDITS.txt)

## On-device check

The private combined tester was updated in place on Retroid Pocket Classic. The device decoded both full-resolution images for each of the three editions. Android gamepad events opened the first Donut Clicker frame, advanced to the second and returned focus to its thumbnail with B. An Android touch tap and horizontal swipe repeated the sequence. Switching to a square viewport retained frame two. System Back closed the viewer and Play launched the installed Thumby game. The check used USB input injection. Eleven sampled save files retained their digests and the original display settings were restored. [Device captures](../../screenshots/development/2026-12-11-archive/edition-gallery.webp)

Tester SHA-256: `6639e116053aac3e46ff5c5caab93730ee3fc85986f4511866fb032b7061e7e9`. This UI revision is available in source and in the local tester installed on the Retroid.
