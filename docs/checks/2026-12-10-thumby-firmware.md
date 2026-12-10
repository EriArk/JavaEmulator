# Original Thumby with built-in MicroPython

The local combined ARM64 tester starts an imported monochrome Thumby game with no manually installed system files. Each optional user override still takes precedence independently. Thumby Color has its own runtime. The download APKs were not refreshed in this check.

## Build and guest checks

Built the [TinyCircuits RP2040 emulator fork](https://github.com/TinyCircuits/micropython/tree/09f2b86450f430ce5c19815bcc624502ce3948ec) on the maintainer server with GNU Arm Embedded 10.3-2021.10. The PICO image reserves flash from 0xa0000 for the existing LittleFS layout. Verified all UF2 records, the target family, the link map and the notices. The source-built UF2 has SHA-256 `357d9dcfd7534d978e3e0702e0ff7be70d149b3c50f855f8dff76eea04bfbbec`. [Build instructions](../../engines/thumby/README.md)

Ran the guest on the Thumby CPU interpreter. A MicroPython command delivered framebuffer address 0x20001000, a 440 Hz tone request, brightness 63 and a display-refresh request. The command then returned the result of 7 × 8 over USB serial. The host distinguishes a refresh issued by firmware from a sector erase issued by the boot ROM. [Run the regression](../../engines/thumby/firmware/test.mjs)

Checked the ARM64 public configuration’s Thumby asset staging on the server. It included the same UF2, its notices, the Thumby boot ROM and the matching boot ROM source archive. This was an asset check, not a published release build.

## Retroid Pocket Classic

Updated the installed combined tester in place. Installed APK SHA-256: `c9d96fbaf4bc299cd84b658fba39d72eb255b72bb368085a460e97f992afc6ae`. Moved both imported system files out of their lookup paths, then launched both games from existing library entries.

- Alien Invasion displayed its title screen, accepted controller input, and entered gameplay. [Title and gameplay](2026-12-10-thumby-firmware/gameplay.webp)
- Donut Clicker opened a copy of the existing save at 11. Three inputs brought the count to 14. Force-stopping and reopening the game restored 14. [Before input, after input and after restart](2026-12-10-thumby-firmware/restore.webp)

Restored the original save and system files, then launched Alien Invasion again and observed its title screen with the original overrides. Compared the three original system-file hashes, eleven sampled save hashes and the pre-test library listing (8,058 files). The files remained present. Device media volume was zero throughout. The 440 Hz check above observed the guest audio request.
