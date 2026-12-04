# Linux test APK workspace verification

The cleanup was limited to APKs from identified, completed AbyssME tasks. Their owner, open-file/process references and signatures or build records were checked before removal. The 40 directory entries referred to 39 separate files. One instrumentation APK had two hard links. The amounts below count allocated blocks once per inode.

| Filesystem | APK files | Bytes released |
| --- | ---: | ---: |
| /dev/shm | 21 | 6,598,733,824 |
| /tmp | 18 | 3,689,312,256 |
| Total | 39 | 10,288,046,080 |

Fourteen final or reference APK entries mapped to 13 distinct digests. Eleven files were copied to Data. The other digests already had verified on-disk copies. The other 26 directory entries were intermediates. The private Data audit under `build/checks/apk-ram-cleanup-20261204/` includes the file manifest and a copy of the run evidence. Original logs, screenshots and test reports were retained.

## Workspace checks

- The build server assembled the ARMv7 debug APK. The Linux launcher received it into a fresh run on Data, verified signing and ABI, and retained the 36,847,433-byte artifact and its evidence.
- A separate run aligned and signed the 90-platform ARM64 tester. SHA-256 matched the existing published tester byte for byte (`7d8b604bca438ae912896947a346052294eeb4cd78f9e46836b8e740230b611c`).
- Both runs removed their private working directories. The regression checks covered simultaneous runs, a nonzero build exit and cancellation by INT, TERM and HUP, including an unresponsive packager. Failed and cancelled builds preserved evidence and discarded partial APKs. The launcher rejected a tmpfs destination.
- No APK from the 39-file inventory remained in either RAM filesystem after these checks. The test builds were local verification artifacts.

[Linux test packaging instructions](../REMOTE_BUILDS.md#linux-workstation-test-apks)
