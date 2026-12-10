# Galaxy Attack HD on Sailfish OS

Tested on a physical Retroid Pocket Classic with the local combined ARM64 APK. Galaxy Attack HD 1.0.9.1-1.1.1.bso uses a Zstandard-compressed CPIO in an ARMv7 hard-float RPM. Its desktop entry starts the packaged `harbour-pgz-galaxy-attack-hd` ARM ELF. The game loads its own QML, JavaScript, graphics and WAV effects. The reporter's RPM matched the publisher's package with SHA-256 `b4d56017ddde0a6e4fc3ede79f5750ba3cd3df9680fc01a6d2ad93e958064b94`. [Publisher](https://sailfishos-chum.github.io/apps/harbour-pgz-galaxy-attack-hd/) · [Report #171](https://github.com/EriArk/JavaEmulator/issues/171)

| Check | Observed result |
| --- | --- |
| Import and launch | Android opened the original RPM in AbyssME. The Sailfish shelf showed three distinct cards. The ARM ELF ran in the offline Linux guest. After a normal exit, selecting the installed card started a fresh game and reached level one again. A cold boot took tens of seconds. The prior whole-app crash did not reproduce. |
| Display and touch | The title fit the landscape game surface. Tapping the green button started level one. The ship, invaders, shots and increasing score appeared. [Retroid gameplay](../../screenshots/checks/sailfish-galaxy/level-one.jpg) |
| Audio | A 13.7-second Android playback capture during gameplay peaked at −17.6 dBFS. The handheld speaker remained muted. |
| Recovery | Opening a truncated RPM reported “Truncated RPM header”. Dismissal returned to the shelf with the same three installed cards. Opening the valid game immediately afterwards succeeded. JVM tests also exercise a truncated CPIO, an incompatible ELF and the native guest being absent. |
| Existing games | The original 2048 restored its board at score 20 and advanced to 60 with directional input. NetHack restored the saved wizard at dungeon level one, turn 13, and returned to the library after saving. |
| Existing data | All 8,014 inventoried library files remained present across the in-place update. Eleven sampled save files from other platforms retained their SHA-256 values. |

The final local tester SHA-256 was `e6e72550120a2894c8a885351407de16c84139d438fe4d4994689a0115229d98`. The public APK and the shared tester download were outside this change. The optional runtime targets ARMv7 Qt 5 Quick software rendering. Hardware acceleration, accelerometer steering, full-game completion and restoring a Galaxy Attack HD checkpoint were not verified.
