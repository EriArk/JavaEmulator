# Original Tamagotchi on Retroid Pocket Classic

Shelf 39 of the private combined ARM64 build runs Bandai P1 and P2. The supplied P1 archive contained the original program as `tama.b` (CRC32 5c864cb1) and a factory test program. The P2 set contained `tamag2.bin` (9f97539e) and LCD artwork. The emulator drives its own 32 × 16 matrix and eight care indicators, so either program can be imported independently. One card and one pet state are kept per program digest.

## Clock and care

The app saves chip memory, registers and timer phases with an Android elapsed-time anchor. A monotonic clock measures time on the same boot. A wall-clock anchor covers a reboot. Reopening the app advances the pet by the time spent away, including when alerts are off. The OS can postpone background jobs during sleep or battery saving.

**Game menu → More → Turn on pet alerts** registers the Android notification channel and enables care alerts for that pet. A background job simulates ahead from a saved checkpoint to find the next call, without advancing the stored pet into the future. It rechecks the actual attention indicator before notifying. The notification opens the calling pet. A persisted periodic job also checks on the pet. Storage locking keeps the foreground emulator and jobs from advancing a checkpoint twice.

Set the clock on first use by pressing B, adjusting hours with A and minutes with B, then confirming with C. B returns to the pet screen. [Bandai instructions](https://www.bandai.com/amfile/file/download/file/7055/product/1311227/).

## Runtime

The native module uses the CPU and hardware from [TamaLIB ce304d5](https://github.com/jcrona/tamalib/tree/ce304d55f9a73c60232ce3f552e7983db3fa399c), under the GPL-2.0-or-later source headers. The vendored CPU initializes the interrupt gate on the halted path and exposes the pending instruction cycles to the checkpoint code. The adapter skips idle CPU cycles up to the next peripheral edge during catch-up. Full state, buzzer synthesis and Android integration are in the optional module. [Sticker credit](../../design-concepts/platform-stickers/README.md).

## Retroid checks on 2026-11-28

- Installed the combined build in place over the existing Retroid app. The Android file picker imported both supplied ZIPs together. Reimporting a merged archive and then the original two ZIPs left exactly two cards. The prior 169 catalog rows, 161 managed cards and checksums of 618 game-data files matched their pre-update snapshot. [Library](../../screenshots/development/2026-11-28-tamagotchi/shelf.png) · Platform grid (local device capture).
- Set the P1 clock with Retroid controller events injected over USB. Set the P2 clock using the three on-screen buttons. P2 hatched across sessions with alerts off, survived another APK update, and opened its food menu. The shared touch hit-target and release test passed in four viewport sizes. Digital Android playback capture during P2 input measured −43.2 dB mean and −16.1 dB peak. [P2 after restore](../../screenshots/development/2026-11-28-tamagotchi/p2-baby.png) · [Food menu](../../screenshots/development/2026-11-28-tamagotchi/p2-feed.png).
- Enabled P1 alerts through the Android permission prompt, left the pet and ran one background check via ADB. It predicted the next call in 134 seconds. Android subsequently delivered the scheduled alert while P1 was closed. Tapping the real shade notification opened P1 with the attention indicator lit. P2 alerts were switched on and off independently. [Actual notification](../../screenshots/development/2026-11-28-tamagotchi/alert-shade.png) · [Calling pet](../../screenshots/development/2026-11-28-tamagotchi/p1-called.png).
- A separate accelerated chip test booted both owner programs, set their clocks and replayed one minute from a checkpoint. Both yielded byte-identical chip states and asserted the attention icon near the five-minute hatch. Device reboot, prolonged Doze, a complete pet lifetime, acoustic speaker output and manual gamepad use were outside this run.
