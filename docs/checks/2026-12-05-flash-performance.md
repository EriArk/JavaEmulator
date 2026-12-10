# Flash presentation and compatibility on Android

[Issue #164](https://github.com/EriArk/JavaEmulator/issues/164) reported 17 and 26 FPS. The reporter identified two games. These local test editions can be identified independently of their filenames.

| Local input | SWF header | SHA-256 |
| --- | --- | --- |
| [Super Mario Bros. Crossover 1.0.01](https://archive.org/download/smbc-all-version/all-version/smbc.1.0.01.swf) | SWF 10, AVM2, 512 × 480, 60 FPS | `46bdcf0b60721bbe0f006cdb083f503e0312feacede6f65f2942f7a5a406b1eb` |
| [Sierra 7, Addicting Games edition](https://www.addictinggames.com/shooting/sierra-7) | SWF 9, AVM1, 750 × 340, 24 FPS | `7a32de9dfde1f588b28a6432579219b67b2e8861e9b7b136b1f6e97606a2bf5c` |

## Frame transfer

Android's virtual display already produces RGBA bytes in native bitmap order. Flash now copies those bytes directly into its display bitmap. A reusable row buffer handles padded surfaces. Artwork inspection and graphics filters can still request ARGB pixels. Idle desktop cursors no longer schedule animation callbacks. The Flash HUD labels the Android presentation rate and shows the movie's authored rate alongside it.

The table gives median and 95th-percentile transfer time in milliseconds. Each comparison alternated the old Java swizzle plus `setPixels` with the new bitmap copy for 160 measured frames per method after 40 warm-up frames. Both paths consumed the same direct buffer. All output pixels matched, including padding that ends before the last row's trailing bytes.

| Stage and padding | Retroid Classic old → new | Android 11 x86-64 phone emulator old → new |
| --- | --- | --- |
| 512 × 480, tight | 1.149 / 1.319 → 0.164 / 0.206 | 0.757 / 0.856 → 0.058 / 0.083 |
| 750 × 340, 72 bytes per row | 1.074 / 1.196 → 0.487 / 0.626 | 0.768 / 1.489 → 0.209 / 0.598 |
| 160 × 160, tight | 0.066 / 0.078 → 0.008 / 0.010 | 0.061 / 0.105 → 0.005 / 0.008 |

## Games and renderers

On the physical Retroid (Android 14, WebView 113), a six-second sample of Mario's title sequence showed about 60 WebGL draw callbacks per second with both stable Ruffle 0.8.0 and the self-hosted 0.9.0 nightly from December 5. Sierra's publisher intro showed roughly 15–16 such callbacks per second in all three comparisons (original stable, optimized stable and nightly). Its shooting tutorial measured about 24 with stable Ruffle while the browser scheduled about 60 animation callbacks per second. The measurements group WebGL clears within a browser frame. They do not count ActionScript instructions or establish the speed of every level.

The same SWFs also opened from local storage in standalone native Ruffle Android 0.261123 on Retroid. Android SurfaceFlinger recorded 59.65 presentations per second in Mario and 23.96 in Sierra. The standalone app supplied its own keyboard and stage scaling. These surface timestamps and WebGL callback counts measure different stages in the rendering pipeline. The embedded runtime remains pinned to stable 0.8.0.

The Android 11 phone emulator uses WebView 83 and SwiftShader. On the original public APK, Mario failed before gameplay because wgpu's vertex shader exceeded the driver's 256-uniform limit. Direct WebGL displayed the game on the same emulator. The host now retries a wgpu panic once in a fresh WebView page using Ruffle's direct WebGL renderer. The movie URL and save origin stay the same. The emulated phone's software-rendering speed is not representative of a physical Android handset.

A 24 FPS Flash Lite diagnostic flushed a SharedObject every 24 guest frames. On Retroid the writes arrived about one second apart. The save file contained 384 guest frames while the movie was still active. After a cold launch its saved launch count advanced from 1 to 2. The tight/padded pixel and Flash import instrumentation suite passed all four tests. FlyGuy and Canabalt opened on the shared host, and Leapster Explorer reached the Pet Pad title screen.

The comparison APKs and game binaries are private test inputs. The reporter's exact SWF hashes, handset and scenes remain unknown.


## Distribution check

The signed public Beta 5 APK upgraded the existing installation on the Android 11 phone emulator. Both games logged the original wgpu failure and reopened using direct WebGL. Mario displayed the scrolling cloud scene and Sierra reached its title sequence. The combined tester upgraded the existing Retroid installation in place. Its World 1-1 sample rendered about 60 frames per second as Mario moved, and its Sierra shooting tutorial measured 23.98. The Retroid speaker remained muted.

Both existing download URLs were streamed back and hashed after replacement. Public ARM64 SHA-256 is `4532139faefaba88eecb81fec887c527e98ad8f7f59a2845c35ac8f463197434`. Combined tester SHA-256 is `2512ed86954899c78b43d8204fc7bebb7faa9d7b72773aa31f0a8034650e4043`. The public release also includes the updated app source and checksum list.

## December 10 gameplay recheck

The current local combined tester (APK SHA-256 `69b1c10feaa02619fa94bce30025994c3fa9b54d3bf095685768fcc25f816d00`) ran both SWFs identified above on a physical Retroid Pocket Classic, Android 14, WebView 113.0.5672.136. The runtime reported stable Ruffle 0.8.0 and wgpu-webgl. Game speed was set to 100%. The speaker stayed muted.

| Active gameplay | SWF target | Browser callbacks/s | Browser frames with WebGL draws/s | 95th-percentile gap between draws |
| --- | ---: | ---: | ---: | ---: |
| Super Mario Bros. Crossover, World 1-1, after dismissing the instructions | 60 | 60.05 | 60.05 | 20.8 ms |
| Sierra 7, tutorial range, firing at targets | 24 | 60.10 | 24.20 | 52.2 ms |

Each row uses the whole ten-second wall-clock window, including idle time. The [measurement script](../../engines/flash/tests/measure-frame-pacing.js) runs in the debug player page's DevTools console. It groups WebGL clears by host frame, so redraws during input can contribute to the count. Android presentation and guest timeline updates are separate measurements. Mario moved across the stage and its timer went from 341 to 315. Sierra aimed and fired at the tutorial targets. The slower Sierra publisher intro remains visible before the interactive scene.

![World 1-1 and the Sierra 7 shooting range on Retroid](../../screenshots/development/2026-12-10-flash/gameplay.jpg)

The performance fix was shipped on December 5. This recheck required no player or APK change. The reporter's exact handset, SWF hashes and scenes remain unknown. The earlier phone check used an Android emulator.
