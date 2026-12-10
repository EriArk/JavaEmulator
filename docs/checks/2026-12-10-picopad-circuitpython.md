# PicoPad CircuitPython game check — December 10, 2026

Both Discord ZIPs previously opened the Java installer. The 5 DinoRun files and 21 Pixel Snake files match the [Pajenicko/Picopad game directories at 6a51712](https://github.com/Pajenicko/Picopad/tree/6a5171276e9fa179fea23c41a7be743aad3bdac6/circuitpython/games) byte for byte. Tests used the original ZIPs, with no firmware installation or game edits.

| ZIP | SHA-256 |
| --- | --- |
| dinorun.zip | 8ba4e8633ac72c30763dd2f27521b122c3917d873badabcd36f3f63a064b0299 |
| pixel_snake.zip | 546c29c5fa68bf5097fe47a781f2ff12f29f40484a998534f87a2319959bff0a |

## Retroid Pocket Classic

The local combined ARM64 tester (0.9.0 Beta 5, build 338) was updated in place. Game checks used the Android open-file flow and injected Android button events. The final tester SHA-256 is 48cc03b637749c4bdf2ece1db3150552441d27b5b17739141fa165bde2791c87. The public APK and shared tester were not updated for this check.

- **DinoRun.** Selected PicoPad for the portable Stage ZIP. Verified scrolling scenery, animated sprites, repeated jumps, collision and restart. The native framebuffer's measured median interval was 83.3 ms during gameplay (12 FPS). The paused canvas stayed on the same frame. Android audio capture with the speaker muted contained game audio (mean −15.3 dBFS, peak −0.1 dBFS). Cross-correlation of the Android recording with the original WAVs, downmixed to mono at 2 kHz, matched the jump at 3.80 s (r = 1.000) and impact at 6.24 s (r = 0.996). The original r026 VM run emitted the 23,420-byte jump WAV and the 81,824-byte crash WAV. At 200% commanded speed in the worker harness, ten active frames took about 417 ms. The Android menu initially lost the pending speed command on dismiss. After preserving it across transient focus changes, the final build reported 200% to the worker and rendered active frames 40–44 ms apart on Retroid. [Gameplay screenshot](../../screenshots/checks/picopad-circuitpython/jump5.jpg)
- **Pixel Snake.** The ZIP routed directly to PicoPad. Verified moving green snake, red apple, walls and openings, directional input, a score of one, multiline Game Over and the five-second reset to a fresh board. This game has no audio calls. [Playing field](../../screenshots/checks/picopad-circuitpython/snake-running.jpg) · [Score after collision](../../screenshots/checks/picopad-circuitpython/snake-test2.jpg)
- **Regression checks.** Reopened PicoRacer (start grid), PicoWing (ship and shot) and PewPew Lights Out (LED matrix) through their original packages. All 8,004 pre-update library file paths remained present and SHA-256 matched for 11 sampled saves. The temporary Android test package was removed.

## Runtime checks

The hash-checked r026 VM provides native picogame, digitalio and terminalio. It lacks displayio and uasyncio, and its frozen asyncio loop does not implement the run_until_complete used by Pixel Snake. Bundled CircuitPython libraries have C-magic bytecode. The worker supplies source for the recognized imports and retains the original package. Additional bytecode libraries can require compatible source. The [runtime scope](../../engines/picopad/README.md) lists the supported display and scheduling APIs.

After staging the r026 runtime, run `node engines/picopad/tests/circuitpython.mjs` for framebuffer pixel assertions, transparency/clipping, frame counts, input polarity, timer ordering and collision boundaries. Android instrumentation exercised loose and zipped imports, explicit Stage suggestions, competing board signatures and resource retention. The optional save-fixture instrumentation case was skipped in this run.
