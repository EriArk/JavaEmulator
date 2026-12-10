# Kitty Tennis on J-SKY, 10 December 2026

The original JAR from the tester reproduced the missing `com.j_phone.system.DeviceControl` error on the Retroid Pocket Classic. MSF/BandaiNW's version 1.0.0 declares JOCL 1.0.0, Game 1.0.0 and MIDP 1.0. Its JAD declares the correct 42,863-byte JAR size. The JAR has SHA-256 `b8cbc4c10dd6144c87e15b7c670863479d115f4befe4059984686aadc24a9b59`. The test used the JAR directly and let the game create its own RMS records. [Issue and tester report](https://github.com/EriArk/JavaEmulator/issues/172)

The game polls handset state before showing its title, composes each frame with ACanvas and uses four phrase tracks for music and effects. The adapter reuses the host's held-key state and sprite framebuffer. Vibration respects the emulator setting and Android hardware availability. The sound renderer reads the MMMG phrase clock, SEQU events and nested voice definitions. Original class names survive R8 in the public ARM64 candidate. [J-PHONE API reference implementation](https://github.com/Yuvi-App/ReMEXA/tree/be74c745a1b8aadb2b1673a30cf91f756325d5cd/src/main/java/com/j_phone)

| Check | Result |
| --- | --- |
| Launch and play | The combined tester reached the title, player and opponent selection and a match. Android directional and confirm events selected Cathy. Touches on the virtual pad moved Kitty and put the ball in play. The game exited via its confirmation dialog and reached the title again on a fresh launch. [Retroid rally screenshot](../../screenshots/checks/jsky-kitty-tennis/rally.jpg) |
| Display | The generic 240 × 320 profile runs the game with a small central court and oversized text. The captured match uses a per-game 120 × 126 canvas and 10-pixel medium font, matching the court dimensions used by the game. |
| Sound | All eight original phrases rendered nonzero stereo PCM on the host, with peak amplitudes from 0.102 to 0.355. Android reported active stereo playback at 22,050 Hz. The speaker stayed muted and the device output recording contained silence. Timbre accuracy on original hardware remains unverified. |
| Other games | The Sample2Db sprite demo reached its score screen, TestMediaPlayer started its SMAF score and Bluetooth Biplanes (MIDP) showed its publisher screen. |
| Regression tests | Four device tests passed, covering JOCL signatures and state, phrase-track release, sample rendering, rejection of a truncated phrase and the shared MIDP layer manager. The public ARM64 candidate contains all five JOCL classes and the native sound renderer. |
| Existing data | All 7,980 inventoried file paths remained present and 11 sampled save-file hashes matched after testing. |

The in-place combined tester on Retroid has SHA-256 `4ffddeca9e0f2881ba72fff3318002610275182a9951c1e0e210a83a55db5f88`. The release candidate was inspected on the server. Both builds are local to the maintainer. No public download was updated in this check.
