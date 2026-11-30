# Tizen Mobile web widgets

The optional Android build flag `-PtizenProbe=true` adds a **Tizen Mobile** shelf. Import a .wgt, a widget ZIP with its config.xml at the root, or a ZIP containing one .wgt. A collection can be unpacked and its widgets selected together in the file picker. Import reads the W3C widget and Tizen application namespaces, start page, title, version, profile, orientation and icon. A SHA-256 identity keeps the same widget linked to its save across repeat imports. No firmware is required.

The activity reads resources from the widget and runs them in the Android system WebView. It uses the shared handheld screen, isolated game origin, storage backup, FPS counter, picture settings and button mapping. Touch is the default. The virtual and physical controls support directions, Enter, Menu and Back. The adapter delivers tizenhwkey events and implements current application information, hide, exit and basic preference storage. Games can also use web localStorage. The host serves local resources and does not grant network or Tizen system-service privileges. This is a mobile web implementation. WebKit differences, privileged device APIs, native .tpk programs, television and watch compatibility remain outside the verified scope.

## Retroid Pocket Classic, November 28, 2026

| Original game | Results |
| --- | --- |
| [TizenTeam 2048](https://github.com/TizenTeam/tizen2048/tree/ad1179bad10cbf47133e175031241ea10256257e), widget 1.0.0 | Packaged the author's runtime files with their original manifest. Screen swipes, an on-screen arrow and injected controller hat events changed the board. The game saved the board and best score of 20. Cold launch, a duplicate wrapped-ZIP import and launch from the library all recovered the same state. The manifest requests landscape. A 480 × 800 game screen showed the complete board and was retained for this title. The game's sources contain no soundtrack. |
| [Vikram Dattu's PacMan](https://github.com/vikramdattu/PacMan/tree/ec4b060a302958a01e2e6553c0ab7c7907977799), widget 1.0.1, mobile profile, required version 2.3.1 | Touching Start entered level 1. The capture shows the player, ghosts and score 30. The digital recording of the game measured −16.3 dBFS mean and −2.1 dBFS peak. The original page contains invalid JavaScript literals such as 30px and the bundled jQuery reported a second error. Play and audio continued. A complete level and PacMan's swipe directions were not verified. |

A Retroid instrumentation test exercised manifest detection, nested start pages and a backup restore of a widget and its save into an isolated folder. The in-place APK update preserved 169 catalog entries, 155 existing managed cards and 607 previously hashed game-data files. Both game cards show artwork from their manifests. The handheld checks used injected screen and controller events. Device screenshots (local device capture).

## Native TPK research

Run `python3 engines/tizen/inspect_tpk.py path/to/game.tpk` with GNU readelf installed to inspect the package profile and executables. The original ScummVM 1.7.0 mobile TPK opened an OSP window in a separate Tizen 2.2 guest on Retroid. Game rendering still requires a working GLES driver. [Test setup and trace](../../docs/checks/2026-11-30-tizen-native.md)

## Components and distribution

| Component | Source and availability |
| --- | --- |
| Android host, parser and JavaScript adapter | AbyssME, GPL-3.0-only. The system WebView is supplied by Android. The APK does not include the Tizen SDK, firmware or a proprietary runtime. |
| Samsung Z1 sticker | Cropped from AnVuong1222004 (11)'s CC BY-SA 4.0 image. [Packaged notice](bridge/src/main/assets/licenses/tizen-art.txt). |
| Test widgets | Prepared privately from the pinned projects above. 2048 includes an MIT notice and PacMan includes a BSD-3-Clause notice. These source notices do not establish separate artwork, font or sound rights. The game packages and audio recordings are excluded from the APK and repository. |
