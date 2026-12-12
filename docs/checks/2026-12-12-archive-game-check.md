# Archive game downloads on Retroid · 12 December 2026

Local combined tester from Data run `20261212-215022-q7r6xcn6` on a Retroid Pocket Classic. The installed base APK and local artifact both had SHA-256 `1eba7702babbf575b0059e7c1132c31b2ecb28306db7bfbc18be3fd5cfcc0a71`. The cached revision 13 game list matched the [candidate catalogue](../../archive/packages/baseline.json). No public deployment.

## Results

- Retrieved all 45 files across 22 platforms from the pinned addresses on the workstation. Every file matched its byte count and SHA-256. No uncompressed APK entry matched a package by size and digest.
- Pocket Lights (KaiOS) was absent from both the queue and the installed package directory. Used D-pad and A events to install from the Archive. The downloaded ZIP and installed game ZIP matched the catalogue. Back returned to Play. Library search found one copy. After one move and a full app process restart, launching from Recents restored the board and move count.
- CloudSort (Palm webOS) was already installed from a local file. Temporarily moved its package directory aside, keeping its separate data in place. Used Archive search and a tap to download and install. Both the cached IPK and newly installed payload matched the catalogue and original IPK. Restored the original directory and verified the package, metadata and storage digests before launching from Play. Removed only the temporary duplicate. The game rendered its board.
- The Archive list showed Play for all 45 games after installation. Launched the previously installed Retro Snake (Java ME) from the edition using A and reached gameplay. Eleven sampled Gamebuino META and BlackBerry save digests remained unchanged. Inputs were injected Android events. Audio stayed muted. This was not a complete playthrough or 45 on-device downloads.

## Open usability finding

Both installs opened Downloads at the oldest entry (Playdate). With an existing queue longer than the viewport, neither requested game was visible at first. Both appeared as ready at the bottom. Back showed Play on the correct edition. The installation succeeded in both cases.

Local evidence under `build/checks/arcGame13/evidence` includes the fetch report, device digests, queue snapshots, list captures, launch frames and before/after checks. The contact sheet is `build/checks/arcGame13/check.webp`.
