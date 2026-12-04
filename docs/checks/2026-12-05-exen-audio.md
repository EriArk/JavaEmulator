# ExEn sound in Beta 5

The signed ARM64 release and combined tester were checked before and after the ExEn audio change. Both previously contained the same ExEn binary. Checks used the original EXN files, the V2 simulator runtime data and ordinary library import. Games and simulator data are external inputs. [Issue 163](https://github.com/EriArk/JavaEmulator/issues/163)

| Game (SHA-256 prefix) | Retroid Pocket Classic, Android 14, tester | Android 11 Pixel 2 AVD, signed public APK |
| --- | --- | --- |
| Crazy Cobra (1b9901747385) | Gameplay and input. Peak went from −32.7 to −26.8 dBFS. | Raw stereo PCM peak went from 158 to 305 counts. The final process requested three melodies. |
| Nightmare Buster, Flynn.exn (e1656e04a8b7) | Moving game scene. Peak went from −32.0 to −26.8 dBFS. Audio returned after Home and resume. | Peak went from 163 to 323 counts. The final process requested five melodies. |
| Banjo-Kazooie: Grunty’s Revenge Missions (f363f526fc65) | Reached the Rescue Kazooie menu. Both captures measured at the recorder floor. | Eight seconds of zero PCM in each build. No melody call from the traced final game process. |

The Retroid figures are peaks in roughly 14 seconds of Android playback capture. The phone-layout figures are absolute peaks in eight seconds of signed 16-bit stereo remote-submix PCM. The captures exercise Android output and cannot establish speaker loudness. Switching the emulator capture route produced AAudio disconnects, with subsequent audio from the musical games. Retroid media volume was returned to 6/15. The host decoder test separately checks that a game can request silence and full volume without clipping.

The Banjo file is 128,380 bytes, internal version T01.00.09, SHA-256 f363f526fc65f3735eb633a7286c0de95bbb560d66126f43dcf0da601f1ff182. None of its 19 parsed classes or the 54 built-in classes references the native playMelody method from a method-reference table. The other games do. This result covers this edition and the exercised scenes. The reporter's three files and a physical phone comparison remain outstanding. [Independent intake for this edition](https://wakkatobakka.github.io/bridges-before-you-played-them/stories/banjo-kazooie-exen/index.html)

The Android decoder formerly stopped at 0x82. It now carries a duration override to the next note and applies 0x83 tempo changes. This follows the integrated Handyplay frontend interpretation. The original Windows simulator reportedly stalls on 0x82. Its 0x84 level and 0x85 balance support retaining the Android volume and stereo controls. The engine still uses one square-wave voice, without instrument or percussion timbres. The mixer gains 6.02 dB, retaining game-specified relative levels, with a maximum sample of 20,910/32,767. The decoder accepts a full 16-bit guest byte array. AAudio retries a failed open or restart during gameplay. [Pinned SDL implementation](https://github.com/mohamedahmed166e/my-mre-emulator/blob/460b149302e9a52523bc314a37efabbee9f3d666/exen-core/frontends/sdl/audio.zig) · [Original simulator analysis](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/re/NATIVES.md)

Decoder regression check on Linux:

```sh
cc -std=c11 -Wall -Wextra -Werror -fsanitize=undefined engines/exen/tests/melody.c -lm -o /tmp/exen-melody-test
/tmp/exen-melody-test
```

On Retroid, the existing Crazy Cobra H01 slot loaded into a running game. A new Flynn H02 slot was saved and cold-loaded. The in-place tester update preserved the library file inventory and the existing audited save hashes. Comparing APK entries found only the ExEn native payload changed, apart from signing data. The public ARMv7 build does not include ExEn.

EXENME 1.3.0 is a separate MIDP 2.0 emulator. Its distributed JAR includes two Pikubi fixtures that match the independent collection byte-for-byte. The classes mention playMelody but contain no standard MIDP media API reference. Its author confirmed audio was pending. It offers a comparison for screens and input, rather than a reference recording. No EXENME code or assets were included in AbyssME. [Author’s release and audio reply](https://www.reddit.com/r/J2MEgaming/comments/1y4ulrx/exenme_an_infusio_exen_emulator_for_j2me_devices/)
