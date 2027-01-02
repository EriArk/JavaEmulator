# AbyssME

### An Interactive Archive of Pocket Gaming History.

**AbyssME is a free, open-source Android emulator and interactive museum of mobile and portable gaming.**

Explore the history of Java phones, early smartphones, Japanese carrier games, pocket computers, electronic dictionaries, calculators and unusual handhelds. Discover their games in the Museum, download compatible freely distributable titles from the Archive, or bring your own collection and play in the Library.

[**Download AbyssME**](#download) · [**Project website**](https://abysstail.art/en/projects/abyssme) · [**Visit the online Museum**](https://abysstail.art/en/campaigns/abyssme) · [**GitHub releases**](https://github.com/EriArk/JavaEmulator/releases) · [**Discord**](https://abysstail.art/discord)

<!-- release-summary:start -->
| Public ARM64 | Combined ARM64 tester | Development roadmap |
| :---: | :---: | :---: |
| **89 platforms** | **90 platforms** | **96 planned platforms** |
| 1.0.0 RC 17 | Experimental development build | 6 remaining |
<!-- release-summary:end -->

<p align="center">
  <img src="screenshots/development/2026-12-12-tour-covers/home.webp" width="48%" alt="Modern Museum home with the Japanese mobile gaming tour and themed halls">
  <img src="screenshots/development/2026-12-12-tours/retroid-07-06.webp" width="48%" alt="The Japan we missed guided tour, with interactive Aquaplus P/ECE and Sharp Zaurus exhibits">
</p>

<p align="center">
  <a href="https://github.com/EriArk/JavaEmulator/blob/3ee02c4bcb2ebb5a8edc6737dd466407a5a32298/screenshots/releases/v0.9.0-beta.7/retroid-pocket-classic-tour.mp4"><b>▶ Watch AbyssME in action — 3:12</b></a><br>
  <a href="https://raw.githubusercontent.com/EriArk/JavaEmulator/3ee02c4bcb2ebb5a8edc6737dd466407a5a32298/screenshots/releases/v0.9.0-beta.7/retroid-pocket-classic-tour.mp4">Open the MP4 directly</a> · <a href="https://abysstail.art/en/projects/abyssme">Watch on the project website</a>
</p>

*Actual Retroid Pocket Classic development captures from December 12, 2026. The walkthrough demonstrates the public download flow and the separate 90-platform experimental tester library; it is not a demonstration of 90 platforms in the public APK.*

## Download

**AbyssME 1.0.0 RC 17 for ARM64** requires Android 10 or newer. The ARMv7 download remains on RC 11.

**On public RC 13 through RC 16?** Back up first. In **Archive → ⋮ → App updates**, choose RC 17, then **Download and verify**. Confirm the update in Android. Daily notifications are optional. On public RC 12, download the APK below and install over your current app. If you use RC 11 or earlier, keep the old app installed. [Back up and restore your library](docs/LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12) and transfer Symbian / N-Gage phones separately. Check the restored saves and profiles before removing anything.

| Edition | Included platforms | Archive titles compatible with edition | Download |
| --- | --- | ---: | --- |
| Public ARM64 | 89 | 45 | [ARM64 APK](https://github.com/EriArk/JavaEmulator/releases/download/v1.0.0-rc.17/AbyssME-1.0.0-rc.17.apk) |
| Public ARMv7 | Java ME and Mophun | 3 | [ARMv7 APK (RC 11)](https://github.com/EriArk/JavaEmulator/releases/download/v1.0.0-rc.11/AbyssME-1.0.0-rc.11-armv7.apk) |
| Combined tester | 90 | 45 | [Join Discord for the tester](https://abysstail.art/discord) |

The public ARM64 APK requires 64-bit ARM support; ARMv7 requires 32-bit ARM support. The **90-platform experimental tester is distributed separately through Discord**, not through the public GitHub release or website download buttons. Some additional engines still need compatibility, stability or redistribution work.

RC 17 keeps quick turns in iPhone OS swipes and lets games replay short audio clips. Folder previews can show a title and icon before IPA installation. A touch button configured as a switch stays down until you tap it again. On Retroid Pocket Classic, Infinity Blade 1.4.3 resumed at the bridge after installing Public RC 17 over RC 16. The game is not included. The 30 platforms added in RC 13 are experimental. Game compatibility varies.

[Release notes](docs/releases/v1.0.0-rc.17.md) · [Release verification](docs/checks/2027-01-02-rc17-candidates.md) · [APK checksums](docs/releases/v1.0.0-rc.17/SHA256SUMS) · [Changelog](CHANGELOG.md)

## Explore the Museum

The Museum is a fully browsable offline collection, even if you have never imported a game. Switch between **Library** and **Museum** in Modern mode or use L2/R2 on a compatible controller.

| Collection | Contents |
| --- | --- |
| Historical exhibits | 90 illustrated device and platform histories, specifications, galleries and sources |
| Museum halls | 9 themed collections covering phones, pocket computers, calculators, handhelds and more |
| Guided tours | 36 illustrated routes with 216 stops and saved reading progress |
| Historical discovery | Six decades of history, timelines and regional collections |
| Languages | English, Spanish, Brazilian Portuguese, Russian, French, German, Japanese and Simplified Chinese |

The full historical collection is independent of the playable engine selection in your installed edition. An exhibit can be explored even when its emulator is not available in that build.

<p align="center">
  <img src="screenshots/development/2026-12-12-tour-covers/listreal.webp" width="48%" alt="Guided tour selection with new editorial covers and individual reading progress">
  <img src="screenshots/development/2026-12-12-tours/retroid-07-06.webp" width="48%" alt="A guided tour stop with individual device links and historical narration">
</p>

Each guided tour has its own editorial cover and illustrated scenery. The lighting changes from morning to evening across its six stops. An optional museum guide uses six different poses as a separate visual layer, and each device can be opened directly from the story. Swipe or use L1/R1 to turn the page.

<p align="center">
  <img src="screenshots/development/2026-12-12-japan/phone.webp" width="95%" alt="Portrait tour reader at three different stops, with changing light, Japanese phones and the optional guide">
</p>

*The Japan we missed — portrait layout previews captured using Android display overrides on Retroid.*

Explore all 36 tours in the [online Pocket Gaming Museum](https://abysstail.art/en/campaigns/abyssme), or see the [complete tour cover collection](design-concepts/museum/generated-tour-covers-v2/contact-sheet.webp) and [additional guided tour screenshots](docs/checks/2026-12-12-tours.md).

Historical photographs and illustrations carry source and artwork credits. Decorative cover art and SVG scenes are editorial visuals, not archival photographs.

## Discover the Archive

The shared Archive makes the museum playable without requiring an existing game collection. The current signed catalogue contains **45 downloadable games across 22 platforms**, including open-source homebrew and original games developed for AbyssME. All 45 entries target platforms included in the ARM64 release and the full tester.

- Open a Museum exhibit and select **Games** to see compatible catalogue entries and your existing installed games. Use the action beside a title to download or play it.
- Browse the Archive for game artwork, screenshots, descriptions, editions, authors, licenses, source links and compatibility.
- Download games on demand through the shared queue. Installed titles appear in your existing Library, with the same saves and control profiles.
- Check for new games, historical articles, credited photographs, guided tours and app updates through signed catalogues. Museum materials can be updated independently of the APK; optional daily checks respect your network preferences.

<p align="center">
  <img src="screenshots/development/2026-12-12-archive-play/installation.webp" width="82%" alt="Archive download queue, completed installation and Pocket Lights running on Retroid">
</p>

**Try it:** Museum → Mobile phones → Nokia 6230 → Games → Retro Snake. Download the game and start it when the Play action appears.

The long-term goal is to offer at least two legally distributable games for every integrated platform wherever legally and technically possible. This is still a growing collection, not a complete library of commercial games. No commercial ROMs or proprietary firmware are bundled; some systems require files supplied by the player.

[Archive coverage and source records](archive/packages/museum-coverage.json) · [Game licensing and sources](archive/games/EDITION_SOURCES.md) · [Archive package documentation](archive/packages/README.md) · [Museum content updates](docs/checks/2026-12-12-museum-sync.md)

## Your Library

Keep your games organized in one place, browse illustrated platform shelves, import supported files or archives and play with a touchscreen or controller. **Continue playing** reopens the most recent game; supported sessions also record a private gameplay thumbnail and elapsed play time.

<p align="center">
  <img src="screenshots/development/2026-12-12-menu/continue.webp" width="100%" alt="Modern Library with Continue playing, frequently used platforms and recent games at portrait, square and wide layouts">
</p>

- Platform and game galleries, list and grid views, search, sorting, collections, favorites, recent games and play-time tracking.
- Individual game profiles, custom artwork and Android home-screen game shortcuts.
- Native saves, save states and virtual devices where supported, plus library backup and restore. Registered removable microSD cards can hold independent libraries.
- External launcher support with documented Daijisho, Beacon, Pegasus and ES-DE workflows.

Single-player emulation and museum browsing do not require an account.

## Controls, display and appearance

Designed for Android phones and gaming handhelds, with adaptive portrait and landscape layouts, controller navigation and per-game settings.

- **Controls:** configurable phone keypads, virtual gamepads, stylus/touch input, remappable physical buttons, reusable profiles and controller-to-touch mappings. Move, resize, hide or adjust touch buttons; use one or two virtual sticks where supported. The D-pad can simulate a continuous touchscreen joystick gesture on compatible engines.
- **Display:** original screen sizes, aspect ratio, rotation, game-area placement, scaling and FPS overlay. Supported rendering paths offer pixel smoothing, xBRZ, FSR, CRT and LCD effects.
- **Appearance:** nine color palettes, custom accents, adjustable lighting, seven backgrounds (including animated rain), four menu music tracks and four sound sets. Search localized settings and preview audio before saving.
- **Classic or Modern:** choose either interface in Appearance. The original library workflow remains available.

<p align="center">
  <img src="screenshots/development/2026-12-12-visual-themes/themes.webp" width="48%" alt="Dark, OLED and light Archive appearances and the nine-palette selector">
  <img src="screenshots/development/2026-12-12-modern-popups/tiletwins.webp" width="48%" alt="Classic and Modern game menus, display filters and exit confirmation in TileTwins">
</p>

Not every engine supports every setting, input method or save-state feature. Compatibility varies by game and by the specific emulated device.

## Platform catalogue

A platform is a library shelf. Inclusion does not guarantee compatibility with every game. The public ARM64 release includes the platforms in the middle column. The 90-platform experimental tester additionally includes the right column.

<!-- platform-catalog:start -->
| Category | Public ARM64 (89) | Additional tester platforms (1) |
| --- | --- | --- |
| **Mobile phone & browser runtimes** (16) | Java ME · Mophun · WIPI / SKVM · Flash Lite · J-SKY · DoJa / i-mode · Star i-appli · KDDI EZplus · Qualcomm BREW · GVM / GNEX · SnowFish / STEP · Mythroad / Sky-Mobi MRP · Coolbar / CBE · In-Fusio ExEn · Adobe Flash (browser games) · MediaTek MRE | — |
| **Smartphones & mobile operating systems** (18) | Symbian · N-Gage / N-Gage 2.0 · Palm webOS · Firefox OS · KaiOS · Early iPhone OS · Tizen Mobile (web games) · BlackBerry OS (classic Java) · Sailfish OS (local web games) · Danger Hiptop / Sidekick · BlackBerry 10 (WebWorks) · Maemo 5 · MeeGo Harmattan · Windows Phone 7 (XNA) · Samsung bada (Marmalade) · Motorola MotoEZX · Motorola MotoMAGX | Siemens / BenQ-Siemens |
| **Pocket computers & PDAs** (8) | Palm OS · Atari Portfolio · Psion · Apple Newton · Pocket PC · Tapwave Zodiac · Nokia Communicator · Sharp Zaurus | — |
| **Electronic dictionaries & calculators** (6) | LavaX · BBK A-Series · Wenquxing NC1020 · Casio fx-9860G · Casio Prizm / fx-CG · TI-Nspire | — |
| **Portable media players** (1) | Microsoft Zune HD (XNA homebrew) | — |
| **Cartridge, multimedia & open handhelds** (18) | Dingoo A320 · Gemei A330 · Aquaplus P/ECE · Watara Supervision · Mega Duck · Cybiko · Gamate · Playdate · Letcool / SPMP8000 · GamePark GP32 · GameKing · Gizmondo · Hartung Game Master · Epoch Game Pocket Computer · Tiger Game.com · GP2X · GP2X Wiz · Caanoo | — |
| **Early electronic games & LCD handhelds** (6) | Tamagotchi · Game & Watch · Microvision · Brick Game · Tiger LCD · Tiger R-Zone | — |
| **Educational handhelds** (4) | Leapster Explorer · V.Smile Pocket · Leapster · LeapFrog Didj | — |
| **Maker & programmable handhelds** (12) | Arduboy / FX · Gamebuino Classic · Pokitto · Thumby · Thumby Color · ESPboy · MakeCode Arcade · PewPew / Lite · PicoPad / picogame · Pimoroni PicoSystem · Gamebuino META · Tiny Arcade | — |
| **Mobile-derived console exception** (1) | Zeebo | — |
<!-- platform-catalog:end -->

### A few important distinctions

- Java ME includes Nokia Asha / Series 40 games; Asha is not counted again.
- BlackBerry 10, Tizen, Sailfish and bada cover particular application formats or runtime paths, not the complete original operating systems.
- TI-Nspire focuses on supported calculator document games; Zune HD focuses on XNA homebrew. Windows Phone 7 XNA is distinct from native Windows Phone 8.
- Game & Watch includes supported MGW simulators and device-specific emulation paths; not every LCD title is supported.
- The two N-Gage generations share a shelf. Zeebo is a deliberate home-console exception because of its mobile BREW heritage.

Six remaining roadmap platforms: iPod Click Wheel, RockIt Twist, PlayStation Mobile, native Windows Phone 8, OpenPandora and Motorola P2K. They are **not counted in the 90-platform tester**.

[Platform roadmap](docs/PLATFORM_ISSUES.md) · [Detailed development and compatibility status](docs/PROJECT_STATUS.md)

## Games in action

A few examples of games running on the different systems that AbyssME brings together:

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/development/2026-12-04-shift-palm/shift-os7-race.jpg" alt="Need for Speed SHIFT running on BlackBerry OS7"><br><b>Need for Speed SHIFT</b> — BlackBerry OS<br><a href="docs/checks/2026-12-04-shift-palm.md">Gameplay and audio checks</a></td>
    <td align="center" width="50%"><img src="screenshots/development/2026-12-04-adobe-flash/canabalt.png" alt="Canabalt running through Adobe Flash"><br><b>Canabalt</b> — Adobe Flash<br><a href="docs/checks/2026-12-04-adobe-flash.md">Rendering and input</a></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/development/2026-12-04-wqx/golden-heroes.png" alt="Golden Heroes running on Wenquxing NC1020"><br><b>Golden Heroes</b> — Wenquxing NC1020<br><a href="docs/checks/2026-12-04-wqx.md">Dictionary RPG</a></td>
    <td align="center"><img src="screenshots/development/2026-12-04-nspire/tetris.png" alt="Color Tetris running on TI-Nspire"><br><b>Color Tetris</b> — TI-Nspire<br><a href="docs/checks/2026-12-04-nspire.md">Calculator document games</a></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/development/2026-12-04-motomagx/openjazz-save.png" alt="OpenJazz running through Motorola MotoMAGX"><br><b>OpenJazz</b> — Motorola MotoMAGX (tester)<br><a href="docs/checks/2026-12-04-motomagx.md">Native SDL game and save restoration</a></td>
    <td align="center"><img src="screenshots/development/2026-12-04-gamewatch/donkey-kong-retroid.jpg" alt="Coleco Donkey Kong tabletop game in AbyssME"><br><b>Donkey Kong (Coleco)</b> — Game &amp; Watch shelf<br><a href="docs/checks/2026-12-04-coleco.md">Cabinet simulator and restart checks</a></td>
  </tr>
</table>

These are actual development captures. They demonstrate specific editions and tested scenes, not complete playthroughs or universal compatibility. Commercial games shown are user-supplied, not Archive downloads.

## Getting started

1. Install the official APK for your Android architecture.
2. Choose **Museum** to explore the collection and download an available game from an exhibit, or choose **Library** to import your own games.
3. Open a platform shelf. Enable **Show platforms without games** to discover additional systems. Use **Add game** for supported files or archives and install matching system files where required.
4. Launch a game and adjust controls, display or performance settings as needed.

Java ME and Mophun do not require phone firmware. Symbian and N-Gage require matching virtual phone system files; N-Gage 2.0 also needs its separate platform installation. Other engines have their own input and dependency requirements.

[Setup FAQ](docs/FAQ.md) · [Library transfer and backup](docs/LIBRARY_TRANSFER.md) · [External launcher setup](docs/LAUNCHER_INTEGRATION.md)

If migrating from J2ME Loader or the former AbyssME Phone package, follow the documented transfer workflow before uninstalling the original app.

## Multiplayer and social features

Optional Fluxer sign-in provides friends, messages and lobbies. **Play Together** is an experimental multiplayer feature for some Java games using Bluetooth APIs. Players need matching editions and their own copies of the game.

This is not a universal multiplayer layer for all Java games or all platforms. Network conditions and unsupported Bluetooth behavior can prevent connections. [Multiplayer guide and current limits](docs/MULTIPLAYER.md)

## Community, testing and development

Development focuses on preserving more portable gaming systems, expanding the legal game Archive, improving compatibility and keeping the Museum accurate and accessible.

If you encounter a problem, include your device, Android version, platform, game title and exact edition, what happened and how to reproduce it. Screenshots and short recordings help. Do not attach commercial games or proprietary system files to public issues.

[**Join Discord**](https://abysstail.art/discord) · [**Report a bug or request a platform**](https://github.com/EriArk/JavaEmulator/issues) · [**Contributing**](CONTRIBUTING.md) · [Testing evidence](docs/checks/)

For developers, the ordinary debug build includes Java ME and Mophun:

```sh
./gradlew :app:assembleFdroidDebug
```

Combined ARM64 builds require additional pinned source trees, native dependencies, prepared inputs and build flags. Use the [release build instructions](docs/releases/v1.0.0-rc.17.md#build-inputs), [build workflow](docs/REMOTE_BUILDS.md) and [Symbian preparation guide](engines/symbian/DISTRIBUTION.md). A compiled module or local probe is not a released engine.

## Credits and licensing

AbyssME began as an independent fork of [J2ME Loader](https://github.com/nikita36078/J2ME-Loader) by Nikita Shakarun and contributors, and includes work originating in [JL-Mod](https://github.com/woesss/JL-Mod). Its Java 3D and Mophun paths build on FreeJ2ME-derived work and Wolphun; the broader collection draws on projects including EKA2L1, touchHLE, Ruffle, CloudpilotEmu, Handyplay and Firebird, among many others.

The application is licensed under [GNU GPL version 3](LICENSE). Third-party components retain their respective licenses, notices and attribution. Experimental integrations have separate distribution requirements; source availability alone is not a redistribution grant.

[Component and source inventory](docs/LICENSING.md) · [Device artwork credits](design-concepts/platform-stickers/README.md) · [Historical collection](archive/platform-history/README.md) · [Tour artwork and reproduction](design-concepts/museum/tour-covers.md) · [Game information service](services/game-archive/README.md)
