# Early iPhone OS compatibility on Android ARM64

The private combined APK updated the existing Retroid Pocket Classic installation (Android 14). The first update preserved all 4,419 existing library file paths and the SHA-256 hashes of 166 sampled save/data files. The APK was signed with the existing private test-install key and updated in place. Its only runtime replacement was the Android ARM64 touchHLE library. The new source lives in the downstream [touchHLE module](../../engines/iphone/README.md). Commercial IPA files stay outside the repository.

## Runtime checks

The [guest program](../../engines/iphone/tests/compatibility.m) runs from an imported IPA through AbyssME's own frontend and embedded ARM emulator. It checks both Core Location availability selectors, guest and host method pointers, inherited methods, a contended spinlock and a once token shared by two guest threads. Other checks cover borrowed audio-file handles, short PCM reads at EOF, UTF-16 code units and ownership, direct-provider callbacks, status-bar geometry and image-view frame advance, finite repetition, infinite repetition and stop. The guest also streams a PCM WAV in one-byte fragments, checks an ARM11 load used by older games, queries a directory inside the IPA, enumerates the guest mount, finds a named Mach-O section, round-trips a signed character through stdio and waits for a condition variable with a relative timeout. UIKit uses an opacity reveal for legacy view transitions. Original flip and curl visuals are still approximate.

## Supplied games

| Issue | Supplied build | Retroid observation |
| --- | --- | --- |
| #128 | Aeon Racer 1.1.0 | Passed the Modern Alchemists splash. Selected level 1 and reached the ship and score display. |
| #130 | Pac-Man Remix 1.0.3 | Cold-launched repeatedly, selected the controls and started a new game. Entered maze 1-1 from the map and scored 10 with the touchscreen controls. A 20.83-second capture of Android playback during startup and menus measured −19.0 dB mean. |
| #131 | Adventures of Veronica Wright 3.0.1 | The first build stopped when AIR requested an audio-buffer start time. The [follow-up build](2026-12-02-veronica.md) reached the farmhouse and opened the scale puzzle. |
| #131 (comment) | Duck Hunt Crazy 1.6 | Initially reached the promotional screen. The [follow-up check](2026-12-02-iphone-batch.md) reached Round 1 with touch and audio. |
| #131 | Angry Birds Space 2.2.13 | The executable is ARM64-only and the bundle specifies iOS 13.0 and OpenGL ES 2. The reported early build's once path cannot run from this IPA. |
| #132 | Dinosaur Slayer 1.0 | Selected New Game and reached Stage 1 with the castle and health display. |
| #133 | Ernie Els Golf 2008 1.0.1 | Passed the loading screen. Opened Practice, created a player and reached Reception and the Trophy Room, then started the tutorial on its rendered 3D course. Saving the player exercised the signed-character write that previously stopped in fputc. |
| #140 | Potty Racers 1.8 | The original game, bundle ID `com.mtvn.pottyracer`, reached Unity initialization and hit a guest null-memory access. The reported sequel has a different bundle ID. See the [subsequent Unity startup check](2026-12-02-iphone-batch.md). |

Anna's Dress Up (#131), Fast & Furious Adrenaline (#134) and Potty Racers 2 (#140) remain without title-level acceptance. Their specific API calls are covered by the guest program. No playthrough or speaker listening test was performed.

Castle Smasher 2.01, already installed before the update, advanced from its introductory screen to the main menu on the updated engine. The taps in these checks were sent over USB. Sound and save behavior in Aeon Racer were not independently tested.

The final regression log contains `ABYSS COMPATIBILITY PASS`. The signed private APK has SHA-256 `7eba534815c640dbf9365c696667798ace05445b21a1ba025b3ab867a1e3137b`. The embedded ARM64 core has SHA-256 `c8dcc02388c83adce1e8dae9148fba74815917deb0ecd115c50ba32438fd9d0b`. The private build, regression log, selected screenshots and audio capture are stored locally under `build/checks/2026-12-02-iphone-compatibility/`.
