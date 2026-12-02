# Existing-platform bug review, December 2, 2026

Reviewed the [repository issues](https://github.com/EriArk/JavaEmulator/issues) in both states, including updated descriptions and comments. The snapshot contained 159 issues (127 open, 32 closed) and 150 comments. Platform proposals, distribution work and pending hardware acceptance also have open issues. The following queue tracks reported game failures and distinguishes them from work with a dated fix.

| Priority | Report | Evidence and next check |
| --- | --- | --- |
| Verified, unreleased | [N-Gage 2.0, Brothers in Arms, #159](https://github.com/EriArk/JavaEmulator/issues/159) | Reproduced the build 335 error with Brothers in Arms 1.2.3 on a Nokia 5320. Verified the fix with both supplied saves and Age of Empires III on the same phone. [Removal and reinstall](2026-12-02-ngage-platform-uninstall.md#brothers-in-arms-on-nokia-5320) |
| Verified, build 335 | [Java ME, Ghost Recon 2 SE 128×160, #15](https://github.com/EriArk/JavaEmulator/issues/15) | Retroid passed 12 cold launches with alternating empty and existing RMS. The published build passed first import and five relaunches on a phone emulator. [Results](2026-12-02-ghost-recon-startup.md) |
| Cold-start recovery, unreleased | [Symbian / N-Gage LCD preset freeze, #48](https://github.com/EriArk/JavaEmulator/issues/48) | Identified a failed game main thread on N95. Direct play and both LCD modes reached gameplay. The exact reporter edition remains unknown. [Device check](2026-12-02-ngage-cold-launch.md) |
| Closed, released | [Java ME low volume, #41](https://github.com/EriArk/JavaEmulator/issues/41) | The maintainer confirmed the sound issue is fixed. Shared audio repairs shipped in 0.7.0 Beta 1. |
| Closed, released | [Java ME speed, #22](https://github.com/EriArk/JavaEmulator/issues/22) | Per-game FPS limiting and emulation speed controls shipped. The original game was never identified. [Frame pacing](2026-10-15-frame-rate.md) · [Emulation speed](2026-10-18-emulation-speed.md) |
| Edition needed | [Crash Bandicoot launch, #52](https://github.com/EriArk/JavaEmulator/issues/52) | Crash Titans 1.3.7 has a [separate resource diagnosis](2026-11-15-tomb-underworld.md); the original #52 report gives too little information to identify it as that JAR. |
| Existing engines, secondary | [bada, #75](https://github.com/EriArk/JavaEmulator/issues/75), [Letcool, #143](https://github.com/EriArk/JavaEmulator/issues/143) | The November 30 bada comment distinguishes BadaDoom's failure before its first frame in standalone Badanaut from Slam Dunk's working Marmalade route. Letcool GoBang works; xrick stops at guest file access. [bada checks](2026-11-30-badanaut.md) · [Letcool checks](2026-11-30-spmp8000.md) |
| API fixes verified in private build | Early iPhone OS [#128](https://github.com/EriArk/JavaEmulator/issues/128), [#130](https://github.com/EriArk/JavaEmulator/issues/130), [#131](https://github.com/EriArk/JavaEmulator/issues/131), [#132](https://github.com/EriArk/JavaEmulator/issues/132), [#133](https://github.com/EriArk/JavaEmulator/issues/133), [#134](https://github.com/EriArk/JavaEmulator/issues/134), [#140](https://github.com/EriArk/JavaEmulator/issues/140) | The [device matrix](2026-12-02-iphone-batch.md) includes Duck Hunt Crazy from the #131 comments, the supplied variants and the remaining title checks. |

The amended [#135](https://github.com/EriArk/JavaEmulator/issues/135) identifies Dirk Dagger on a Nokia 5320. Its SIS directory cleanup and Zeebo Bejeweled Twist [#154](https://github.com/EriArk/JavaEmulator/issues/154) have build 331 checks. The hidden Java keypad viewport [#156](https://github.com/EriArk/JavaEmulator/issues/156) has build 332 checks. N-Gage installer [#47](https://github.com/EriArk/JavaEmulator/issues/47) has a [verified repeated-UID repair](2026-10-28-ngage-platform-preflight.md). Issues #135, #154 and #156 were closed as completed on December 2 against the linked release checks. Previous [release checks](../releases/v0.9.0-beta.2-checks.md) were reviewed; those games were not replayed in this audit. Auto-import [#158](https://github.com/EriArk/JavaEmulator/issues/158) was withdrawn.

## New request after the initial review

[Custom library folder, #160](https://github.com/EriArk/JavaEmulator/issues/160) requests a library visible to ordinary file managers on shared internal storage or a removable SD card. The maintainer clarification covers Android 10 and later. The existing location screen lists app-specific directories from `getExternalFilesDirs(null)`. Both the active library and virtual phones resolve to filesystem paths, and the move journal copies, verifies and cleans up using those paths.

The USB Retroid Pocket Classic reported API 34 and a mounted public removable volume on December 2. The first implementation check is to exercise a dedicated folder on each volume through the system picker, reopen it after restart, and verify a game save and a virtual phone can use it. No library was moved during triage. The subsequent [implementation and device checks](2026-12-02-library-destinations.md) cover the new storage choices.

## N-Gage 2.0 removal preflight

This initial comparison predates the [guest uninstall implementation and subsequent device checks](2026-12-02-ngage-platform-uninstall.md).

The library discovers a platform game from its C: or E: game data, package registry and E32 executable with matching UID. The SIS uninstaller previously looked up an ordinary app registration first. An empty result produced the same error for a real platform installation and an unknown UID.

Ran the stock build 335 ARM64 tester core and the modified native core through the APK's JNI entry points on a USB Retroid Pocket Classic, on a disposable copy of the installed RM-320 N95 profile. Stock listed the platform game (UID 536915939) and immediately returned “This game is no longer registered on this phone” for that same UID. The modified core uses the launcher's executable identification and distinguishes these results before generating a SIS removal plan.

| Case on copied phone | Modified native result |
| --- | --- |
| Verified game, original C: data | Installed through N-Gage 2.0; library uninstall unavailable |
| Same game, data moved to E: on the copy | Same diagnosis; game still listed |
| E: marker only, no matching package | Installation could not be verified |
| Package present, marker withheld, no standalone registration | Package exists; game registration could not be verified |
| Unknown UID, no marker or matching package | No matching installation on this phone |
| Shared platform UID | Removal rejected as a system application |
| Ordinary SIS game, Frozen Bubble | Valid uninstall preview naming Frozen Bubble |

The [Android probe](../../tools/tests/NgageRemovalProbe.java) calls getLibraryApps and inspectRemoval. Its arguments are the APK path, native library directory, copied runtime path, UID and expected case. The seven assertions above passed across separate native processes. Tests exercised inspection only. No title was uninstalled and no APK was published.
