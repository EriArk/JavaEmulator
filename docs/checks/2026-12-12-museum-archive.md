# Museum layout and Archive controller navigation

The local combined ARM64 tester was updated in place on a Retroid Pocket Classic. The checks used Russian interface text, Android touch and gamepad events sent over USB, and captures from the device.

## Museum

The featured tour shares grid rows with the hall tiles. On Retroid the heading and four hall tiles sit to the right of the tour. All nine buttons share one tile size at a given viewport, including the partial final row. The longest label sets the common row height, and shorter labels keep their content centered. The lower edge of the second row aligns with the tour card, and the remaining tiles use the full grid width. The illustration scales proportionally and can crop inside the card. On a narrow phone the complete illustration sits above its caption and the halls.

The device was checked at WebView sizes of 360 × 652, 480 × 432, 640 × 432 and 880 × 372 CSS pixels. The tour and the lowest adjacent hall shared a baseline, with a six CSS pixel gap to the row below. All nine hall buttons measured 107 × 111, 108 × 99, 146 × 99 and 133 × 70 CSS pixels respectively. Touch and D-pad/A both opened a hall. L1/R1 changed tours.

[Retroid at the owner’s display settings](../../screenshots/development/2026-12-12-museum/retroid.webp) · [Phone, square and landscape captures](../../screenshots/development/2026-12-12-museum/layouts.webp)

## Archive

In Beta 6 the Modern Archive could give initial focus to its root layout. On the local tester the Games entry took focus on opening the Archive. D-pad Down selected System files, A opened its list, and B returned to the Archive. Eleven sampled save file digests matched before and after the update.

[Initial focus, D-pad Down and A](../../screenshots/development/2026-12-12-museum/archive.webp)
