# Adventure Island on Mythroad, 10 December 2026

The original Discord MRP from [issue #173](https://github.com/EriArk/JavaEmulator/issues/173) has SHA-256 `48188696847c25f86d979c1766b00d9a7493ddffb0b86885aa494222a4a5b9bd`. It contains two indexed versions of `start.mr`, a native `cfunction.ext`, graphics and three MIDI tracks. The pinned core already selects the first matching package entry. The game reached the first level on the host with only the system fonts installed.

## Findings

- The original combined ARM64 tester reproduced the reported slot-0 allocation failure at guest LR `0x10015994` on Retroid. In the same MRP on the host, the trace showed the preceding destructor freeing a size-prefixed block at heap offset `0x6a20`. Guest instruction `0x1000c89c` then cleared its first payload word. The allocator had reused that word for the free block's length.
- The core now recognizes that specific cleared word using the last recorded release, extent, list prefix, successor and heap counters. Other entries still undergo normal range and overlap checks.
- Once past the allocator fault, the menu requested font size 20 through text service 123. The bitmap backend can draw it with the handset font. The adapter now maps an unavailable size to the default font.

## Verification

| Check | Result |
| --- | --- |
| Upstream core | SkyEngine `d91245b4` with the AbyssME patch. All 312 enabled core unit tests passed on the build server. Two upstream tests were ignored. Coverage includes clearing a released wrapper, reusing its extent without disturbing the adjacent allocation, and drawing a glyph with the fallback font. |
| Retroid Pocket Classic | The original MRP reached the first forest level. Android gamepad events moved the character. Exiting through the game menu and launching the same installed game again returned to playable level one. [Retroid gameplay screenshot](../../screenshots/checks/mythroad-adventure-island/level-one.jpg) |
| Sound | A seven-second Android playback capture contained game audio with a peak of −4.6 dBFS and a mean of −19.0 dBFS. The Retroid media volume stayed at zero. The host PCM probe also produced a peak of 20,190 out of 32,768. |
| Compatibility and data | Pacific War 1941 launched from the existing installation via its ZIP with bundled plug-ins. All 8,002 pre-update library file paths were present after testing. The hashes of 11 sampled saves matched the preceding tester. |
| Availability | Local combined ARM64 tester installed in place, version 0.9.0 Beta 5, build 338, APK SHA-256 `fbe740711df1e4b799e2c7cd8bf9d0e6fb78674ac2ed5e17cf8fc5a3c5034ce0`. The public download has not been updated for this fix. |

Testing covered the first level and repeat startup. The original game is excluded from the repository.
