# AbyssME

### An Interactive Archive of Pocket Gaming History.

**AbyssME is an open-source multi-platform emulator for Android, dedicated to the history of mobile and portable games.** From Java phones and early smartphones to Japanese carrier games, PDAs, electronic dictionaries, calculators and tiny independent handhelds, it brings together very different gaming systems in one place.

Explore the illustrated device gallery, import your own games and play using a touchscreen or a controller. Each platform has its own software, hardware characteristics and history; the library brings them together without erasing their differences.

[**Download AbyssME**](https://abysstail.art/en/projects/abyssme) · [**GitHub releases**](https://github.com/EriArk/JavaEmulator/releases) · [**Discord**](https://abysstail.art/discord) · [**Report an issue**](https://github.com/EriArk/JavaEmulator/issues)

<!-- release-summary:start -->
| Public ARM64 | Combined ARM64 tester | Development roadmap |
| :---: | :---: | :---: |
| **59 platforms** | **90 platforms** | **96 planned platforms** |
| 1.0.0 RC 1 | Experimental development build | 6 remaining |
<!-- release-summary:end -->

Android 10 or newer. A separate 32-bit ARMv7 edition supports Java ME and Mophun. AbyssME 1.0 is at the release candidate stage. Compatibility varies by game.

<p align="center">
  <img src="screenshots/development/2026-12-04-nspire/platforms.png" width="48%" alt="Platform gallery with BlackBerry 10, Tiny Arcade, calculators and Motorola phones">
  <img src="screenshots/development/2026-12-04-zune/library.png" width="48%" alt="Microsoft Zune HD homebrew games in the AbyssME library">
</p>

*Development captures from the Retroid Pocket Classic, December 4, 2026.*

[**Watch the Retroid walkthrough**](screenshots/releases/v0.9.0-beta.7/retroid-pocket-classic-tour.mp4) · 3 min 12 s, including the separate 90-platform tester library

## Download

Download [AbyssME 1.0.0 RC 1](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.1) or open **Archive → App updates → Check now** in Beta 6.

| Edition | Included platforms | Requirements |
| --- | --- | --- |
| Public ARM64 | 59 | Android 10+, 64-bit ARM |
| Public ARMv7 | Java ME and Mophun | Android 10+, 32-bit ARM support |
| Combined tester | 90, including the experimental platforms listed below | Android 10+, 64-bit ARM |

For the combined tester and feedback, join the [AbyssME Discord](https://abysstail.art/discord). Tester availability is separate from the public release: several engines still need compatibility, stability or redistribution work before wider release.

**Games and system files.** Import your own games or download compatible homebrew and demos from the Archive. Archive games are installed on demand. AbyssME does not bundle commercial games, proprietary firmware, BIOS or ROM images. Some platforms require additional matching system files.

[Release notes](docs/releases/v1.0.0-rc.1.md) · [Current status and testing evidence](docs/PROJECT_STATUS.md) · [Changelog](CHANGELOG.md)

## Explore the museum

In Modern, explore nine halls or choose one of 36 illustrated guided tours. Open an exhibit and select **Games** to find compatible titles. Try the Nokia 6230 exhibit for Retro Snake. The Archive can receive new games and Museum material independently of app updates.

The platform gallery is a collection of illustrated devices, not a list of technical core names. Select a device to open its library. Turn on **Show platforms without games** to discover more systems, even before importing anything.

Long-press a device tile, or press **X** on a controller with the tile focused, to open its history card. Almost every integrated platform has an illustrated article covering its origins, design, unusual features and place in gaming history, together with a few technical facts and source credits. The articles are bundled and readable offline in **eight languages**: English, Spanish, Brazilian Portuguese, Russian, French, German, Japanese and Simplified Chinese.

The archive also has optional on-demand game information. Local game metadata is available immediately; when online lookup is enabled, supported titles can receive sourced game descriptions that remain readable offline after retrieval.

<p align="center">
  <img src="screenshots/development/2026-12-04-zune/device-history.png" width="48%" alt="Illustrated history of the Microsoft Zune HD">
  <img src="screenshots/development/2026-12-04-prizm/history.png" width="48%" alt="Illustrated history of Casio Prizm graphing calculators">
</p>

[Historical collection and editorial guidelines](archive/platform-history/README.md) · [Game information service](services/game-archive/README.md)

## Features

- **Unified library.** Platform gallery, game gallery, list and grid views, search, sorting, collections, favorites, recent games, play-time tracking and game artwork. Import individual games or scan supported folders and archives.
- **Touch and controller support.** Phone keypads, virtual gamepads, stylus and touch input, platform-specific controls, remappable physical buttons and controller-to-touch mappings where supported.
- **Individual game profiles.** Move, resize or hide touch buttons; adjust their appearance and choose overlay or dedicated control areas where supported. Reuse named control profiles without changing the original game's configuration.
- **Display and performance tools.** Original screen sizes, orientation, image rotation, aspect ratio, scaling, screen placement and FPS overlay on supported engines. Pixel smoothing, xBRZ, FSR, CRT and LCD effects are available on compatible rendering paths. Preview supported display changes before keeping them.
- **Storage and continuity.** Per-game data, native saves and save states where supported, virtual phones, writable flash or SD cards where required, and library backup/restore. Registered removable microSD cards can hold independent libraries with their own saves and virtual phones.
- **Designed for Android phones and gaming handhelds.** Adaptive portrait and landscape layouts, dark/light themes and controller navigation. Single-player emulation does not require an account.
- **External launcher integration.** Documented workflows for Daijisho, Beacon and Pegasus, plus ES-DE setup examples; compatibility can vary by frontend and configuration.

Not every engine supports every setting, state or input mode. The shared interface keeps these differences visible where they matter.

<p align="center">
  <img src="screenshots/releases/v0.9.0-beta.2/minimal-keypad-portrait.png" width="30%" alt="Minimal phone keypad appearance">
  <img src="screenshots/releases/v0.9.0-beta.2/docked-toolbar-java-portrait.png" width="30%" alt="Docked game toolbar and touch controls">
</p>

## Platform catalogue

The catalogue counts platform shelves, not individual hardware models or independent emulator cores. Related models and the two generations of N-Gage can share a shelf. Public platforms are included in the signed ARM64 APK; the tester also includes every entry in the last column.

<!-- platform-catalog:start -->
| Category | Public ARM64 (59) | Additional tester platforms (31) |
| --- | --- | --- |
| **Mobile phone & browser runtimes** (16) | Java ME · Mophun · WIPI / SKVM · Flash Lite · J-SKY · DoJa / i-mode · Star i-appli · KDDI EZplus · Qualcomm BREW · GVM / GNEX · SnowFish / STEP · Mythroad / Sky-Mobi MRP · Coolbar / CBE · In-Fusio ExEn · Adobe Flash (browser games) | MediaTek MRE |
| **Smartphones & mobile operating systems** (18) | Symbian · N-Gage / N-Gage 2.0 · Palm webOS · Firefox OS · KaiOS · Early iPhone OS · Tizen Mobile (web games) · BlackBerry OS (classic Java) · Sailfish OS (local web games) · Danger Hiptop / Sidekick · BlackBerry 10 (WebWorks) | Siemens / BenQ-Siemens · Maemo 5 · MeeGo Harmattan · Windows Phone 7 (XNA) · Samsung bada (Marmalade) · Motorola MotoEZX · Motorola MotoMAGX |
| **Pocket computers & PDAs** (8) | Palm OS · Atari Portfolio · Psion · Apple Newton | Pocket PC · Tapwave Zodiac · Nokia Communicator · Sharp Zaurus |
| **Electronic dictionaries & calculators** (6) | LavaX · BBK A-Series · Wenquxing NC1020 · Casio fx-9860G · Casio Prizm / fx-CG · TI-Nspire | — |
| **Portable media players** (1) | Microsoft Zune HD (XNA homebrew) | — |
| **Cartridge, multimedia & open handhelds** (18) | Dingoo A320 · Gemei A330 · Aquaplus P/ECE · Watara Supervision · Mega Duck · Cybiko · Gamate · Playdate · Letcool / SPMP8000 | GamePark GP32 · GameKing · Gizmondo · Hartung Game Master · Epoch Game Pocket Computer · Tiger Game.com · GP2X · GP2X Wiz · Caanoo |
| **Early electronic games & LCD handhelds** (6) | Tamagotchi · Game & Watch | Microvision · Brick Game · Tiger LCD · Tiger R-Zone |
| **Educational handhelds** (4) | Leapster Explorer | V.Smile Pocket · Leapster · LeapFrog Didj |
| **Maker & programmable handhelds** (12) | Arduboy / FX · Gamebuino Classic · Pokitto · Thumby · Thumby Color · ESPboy · MakeCode Arcade · PewPew / Lite · PicoPad / picogame | Pimoroni PicoSystem · Gamebuino META · Tiny Arcade |
| **Mobile-derived console exception** (1) | Zeebo | — |
<!-- platform-catalog:end -->

### A few important distinctions

- Java ME includes Nokia Asha / Series 40 games; Asha is not counted again.
- The BlackBerry 10, Tizen, Sailfish and bada entries currently cover particular application formats or runtime paths, not the complete original operating systems.
- TI-Nspire currently focuses on supported calculator document games; Zune HD focuses on XNA homebrew. Windows Phone 7 XNA is distinct from native Windows Phone 8.
- Game & Watch includes supported MGW simulators and device-specific emulation paths; the existence of the shelf does not mean every LCD title is supported.
- Zeebo is retained as a deliberate home-console exception because of its mobile BREW heritage.

Six remaining roadmap platforms: iPod Click Wheel, RockIt Twist, PlayStation Mobile, native Windows Phone 8, OpenPandora and Motorola P2K. They are **not counted in the 90-platform tester**. Some already have isolated research or startup results, but not integrated Android game shelves.

[Platform roadmap](docs/PLATFORM_ISSUES.md) · [Detailed development and compatibility status](docs/PROJECT_STATUS.md)

## Games in action

<table>
  <tr>
    <td align="center" width="50%"><img src="screenshots/development/2026-12-04-shift-palm/shift-os7-race.jpg" alt="Need for Speed SHIFT running on BlackBerry OS7"><br><b>Need for Speed SHIFT</b> — BlackBerry OS<br><a href="docs/checks/2026-12-04-shift-palm.md">Racing gameplay and audio checks</a></td>
    <td align="center" width="50%"><img src="screenshots/development/2026-12-04-adobe-flash/canabalt.png" alt="Canabalt running through Adobe Flash"><br><b>Canabalt</b> — Adobe Flash<br><a href="docs/checks/2026-12-04-adobe-flash.md">Browser game rendering and input</a></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/development/2026-12-04-wqx/golden-heroes.png" alt="Golden Heroes running on the Wenquxing NC1020"><br><b>Golden Heroes</b> — Wenquxing NC1020<br><a href="docs/checks/2026-12-04-wqx.md">Original dictionary RPG</a></td>
    <td align="center"><img src="screenshots/development/2026-12-04-nspire/tetris.png" alt="Color Tetris running on TI-Nspire"><br><b>Color Tetris</b> — TI-Nspire<br><a href="docs/checks/2026-12-04-nspire.md">Calculator document games</a></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/development/2026-12-04-motomagx/openjazz-save.png" alt="OpenJazz running through Motorola MotoMAGX"><br><b>OpenJazz</b> — Motorola MotoMAGX (tester)<br><a href="docs/checks/2026-12-04-motomagx.md">Native SDL game and save restoration</a></td>
    <td align="center"><img src="screenshots/development/2026-12-04-gamewatch/donkey-kong-retroid.jpg" alt="Coleco Donkey Kong tabletop game in AbyssME"><br><b>Donkey Kong (Coleco)</b> — Game &amp; Watch shelf<br><a href="docs/checks/2026-12-04-coleco.md">Cabinet simulator and restart checks</a></td>
  </tr>
</table>

These are actual development captures. The linked reports record what was exercised, including short gameplay sessions, input, audio and restoration checks where applicable. They do not certify complete playthroughs or universal compatibility.

## Getting started

1. Install the correct official APK for your Android device.
2. Open the platform gallery and select the device or runtime you want to use. Enable empty platforms if needed.
3. Select **Add game** and import a compatible file or archive. For systems that need firmware, use the platform's system-file setup.
4. Launch the game and adjust controls or display settings if needed.

Java ME and Mophun do not require phone firmware. Symbian and both generations of N-Gage need matching virtual phone system files; N-Gage 2.0 also needs its separate platform installation. Other engines have their own input requirements.

[Setup FAQ for the original phone platforms](docs/FAQ.md) · [Library transfer and backup](docs/LIBRARY_TRANSFER.md) · [External launcher setup](docs/LAUNCHER_INTEGRATION.md)

Back up games and saves before updating, especially when moving between APK editions. For migration from the former separate AbyssME Phone package or J2ME Loader, use the documented transfer tools rather than uninstalling the original app first.

## Multiplayer and social features

Optional Fluxer sign-in provides friends, messages and lobbies. **Play Together** is an experimental multiplayer feature for some Java games that use Bluetooth APIs. Players need matching game editions and their own copies of the game.

This is not a universal multiplayer layer for all Java games or all 90 platforms. Network conditions and unsupported Bluetooth behavior can prevent connections. Single-player games remain usable without a social account.

[Multiplayer guide and current limits](docs/MULTIPLAYER.md)

## Testing and development

The current focus is expanding the archive while systematically improving the compatibility of existing engines. A report about one game can expose missing or incorrect behavior shared by many games on the same platform.

If you encounter a problem, please tell us the title, platform and exact game edition if known, what happened and how to reproduce it. Screenshots and short recordings help. Do not post commercial game files or proprietary system images in public issues.

[**Join Discord**](https://abysstail.art/discord) · [**Report bugs and request platforms**](https://github.com/EriArk/JavaEmulator/issues) · [**Contributing**](CONTRIBUTING.md)

For developers, the ordinary debug build includes Java ME and Mophun:

```sh
./gradlew :app:assembleFdroidDebug
```

The combined ARM64 builds require additional pinned source trees, native dependencies, prepared inputs and build flags. See the [current release build instructions](docs/releases/v1.0.0-rc.1.md#build-materials), [build workflow](docs/REMOTE_BUILDS.md) and [Symbian preparation](engines/symbian/DISTRIBUTION.md). A local probe or a compiled module is not equivalent to a released engine.

## Credits and licensing

AbyssME began as an independent fork of [J2ME Loader](https://github.com/nikita36078/J2ME-Loader) by Nikita Shakarun and contributors, and includes work originating in [JL-Mod](https://github.com/woesss/JL-Mod). Its Java 3D and Mophun paths build on FreeJ2ME-derived work and Wolphun; the broader archive draws on projects including EKA2L1, touchHLE, Ruffle, CloudpilotEmu, Handyplay and Firebird, among many others.

The application is licensed under [GNU GPL version 3](LICENSE). Third-party components retain their own licenses, notices and attribution. Experimental integrations have separate distribution requirements; source availability alone is not a redistribution grant.

[Component and source inventory](docs/LICENSING.md) · [Device artwork credits](design-concepts/platform-stickers/README.md) · [Historical sources](archive/platform-history/)

---

**AbyssME — An Interactive Archive of Pocket Gaming History.**
