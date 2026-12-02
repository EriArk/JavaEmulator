# Existing-platform bug review, December 2, 2026

Reviewed the [repository issues](https://github.com/EriArk/JavaEmulator/issues) in both states, including updated descriptions and comments. The snapshot contained 159 issues (127 open, 32 closed) and 150 comments. Platform proposals, distribution work and pending hardware acceptance also have open issues. The following queue tracks reported game failures and distinguishes them from work with a dated fix.

| Priority | Report | Evidence and next check |
| --- | --- | --- |
| 1 | [N-Gage 2.0, Brothers in Arms, #159](https://github.com/EriArk/JavaEmulator/issues/159) | Build 335 can list an installed game and tell the owner it is no longer registered. Reproduced the shared defect on a copied phone. See below for the diagnosis and the remaining uninstall work. |
| 2 | [Java ME, Ghost Recon 2 SE 128×160, #15](https://github.com/EriArk/JavaEmulator/issues/15) | The shared Canvas repair shipped and the game reached its first level on Retroid. The pre-fix comparison also sometimes passed. Repeat cold launches of the same edition at 128×160 and retain the lifecycle and first-frame logs for any black launch. [Earlier comparison](2026-10-15-canvas-lifecycle.md) |
| 3 | [Symbian / N-Gage LCD preset freeze, #48](https://github.com/EriArk/JavaEmulator/issues/48) | There are successful warm preset changes, including Snakes, and a separate cold-start failure with Original selected. Verify that gameplay is running before switching Original → LCD Soft / Classic, then check input and a fresh frame after resume. |
| Exact editions needed | [Java ME low volume, #41](https://github.com/EriArk/JavaEmulator/issues/41), [excessive speed, #22](https://github.com/EriArk/JavaEmulator/issues/22), [Crash Bandicoot launch, #52](https://github.com/EriArk/JavaEmulator/issues/52) | For volume, compare Avatar 1.1.6 and Cops 1.2.3 after the shipped gain fixes. The original speed report lacks a confirmed edition. Crash Titans 1.3.7 has a [separate resource diagnosis](2026-11-15-tomb-underworld.md); the original #52 report gives too little information to identify it as that JAR. |
| Existing engines, secondary | [bada, #75](https://github.com/EriArk/JavaEmulator/issues/75), [Letcool, #143](https://github.com/EriArk/JavaEmulator/issues/143) | The November 30 bada comment distinguishes BadaDoom's failure before its first frame in standalone Badanaut from Slam Dunk's working Marmalade route. Letcool GoBang works; xrick stops at guest file access. [bada checks](2026-11-30-badanaut.md) · [Letcool checks](2026-11-30-spmp8000.md) |
| Deferred by owner | Early iPhone OS [#128](https://github.com/EriArk/JavaEmulator/issues/128), [#130](https://github.com/EriArk/JavaEmulator/issues/130), [#131](https://github.com/EriArk/JavaEmulator/issues/131), [#132](https://github.com/EriArk/JavaEmulator/issues/132), [#133](https://github.com/EriArk/JavaEmulator/issues/133), [#134](https://github.com/EriArk/JavaEmulator/issues/134), [#140](https://github.com/EriArk/JavaEmulator/issues/140) | Keep the individual guest API failures. Duck Hunt Crazy was added in a comment to #131 and shares the missing methodForSelector: selector with Anna's Dress Up. |

The amended [#135](https://github.com/EriArk/JavaEmulator/issues/135) identifies Dirk Dagger on a Nokia 5320. Its SIS directory cleanup and Zeebo Bejeweled Twist [#154](https://github.com/EriArk/JavaEmulator/issues/154) have build 331 checks. The hidden Java keypad viewport [#156](https://github.com/EriArk/JavaEmulator/issues/156) has build 332 checks. N-Gage installer [#47](https://github.com/EriArk/JavaEmulator/issues/47) has a [verified repeated-UID repair](2026-10-28-ngage-platform-preflight.md). These are candidates to reopen for diagnosis if a matching failure recurs on a later build. Previous [release checks](../releases/v0.9.0-beta.2-checks.md) were reviewed; those games were not replayed in this audit. Auto-import [#158](https://github.com/EriArk/JavaEmulator/issues/158) was withdrawn.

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

**Remaining for #159.** The local Symbian collection contains Brothers in Arms SIS editions. The reporter's N-Gage 2.0 edition and exact Nokia 5320 guest state were not verified. A platform game directory and matching executable establish identity for discovery; they do not establish exclusive ownership of guest catalog records, shared files or saves. Trace the guest platform's own uninstall on a copy, compare the catalog and files before and after, verify a neighboring game still launches and reinstall the selected game before enabling removal from the shelf.
