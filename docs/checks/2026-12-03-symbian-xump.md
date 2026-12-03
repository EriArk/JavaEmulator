# Xump for Symbian on the Nokia N95

The original S60 edition of Xump reached level 1 on a Retroid Pocket Classic running Android 14 and the Nokia N95 8GB RM-320 virtual phone. This check used the publisher's SISX (UID `0xA0015ED7`, SHA-256 `d899abcde6d35f2d07ebea2a1ca66df5133ab9cca522ca9d54126b6c0bfb92e1`). [Publisher download](https://www.retroguru.com/xump/)

## Two startup failures

1. The old SCDV driver continued copying pixels after the end of the requested scanline. In the previous build the guest read address `0xc9263000` beyond its screen buffer on two independent starts. AbyssME now packages the corrected general and v8.1a guest drivers. Starting an existing virtual phone updates those two APK-supplied files in place. Both installed hashes matched the packaged drivers on the N95. The v8.1a driver was not exercised on a matching phone. [Earlier fault](2026-12-02-ngage-cold-launch.md#december-3-cold-launches-on-n95) · [Driver source and hashes](../../engines/symbian/scdv/README.md)
2. Once the driver returned normally, the game tried to open individual bitmaps while its SISX supplied three ZDA archives under the application's data directory. A missing bitmap led to a null read. Supplying loose files temporarily isolated that failure. The final engine serves named resources directly from the matching application archive on read. Existing loose files take precedence. The on-device check removed the temporary files before launch. The original installed archives remained the only resources on disk.

## Device result

The private ARM64 combined APK was updated in place. The installed base APK matched SHA-256 `7ba9d972365ce30d20771e98b8025125b2679dd40508070d55e8708fb4877092`. Across the update, the 4,629 external library file paths and the hashes of 187 sampled save/data files matched.

The game advanced through startup to level 1. Android gamepad-source directional input moved the character across tiles, removed tiles behind it and triggered the game's “Ouch!” prompt when it left the path. The capture below was rotated 90° for reading. Physical button presses and a complete level were outside this check.

![Xump on level 1 after moving across the first row](../../screenshots/development/2026-12-03-xump/level-01.png)

Two Android audio captures during gameplay were silent. The sound and music loaders in this particular executable call a routine that returns zero without opening the sample. The installed archives contain sound data. Audio remains unavailable in this edition on the tested build.

The standalone ZDA reader regression test checks case-insensitive lookup, decoded bytes, missing names, invalid paths, inconsistent sizes, truncated data and a malformed table. Public Beta 3 predates both repairs. The original N-Gage title reported in #48 is still unidentified.
