# Museum edition sources

## Agneay B Nair and the J2ME Game Archive contributors

[Release v1.0.0](https://github.com/agneay/j2me-100-games/releases/tag/v1.0.0), [pinned source and licensing statement](https://github.com/agneay/j2me-100-games/tree/4ed2e10c0f8b237a4be2f7747f259f25d04e14e1#license-and-trademarks). The project explicitly covers the original code and graphics. The MIT notice accompanies both games. Download `j2me-100-games-v1.0.0.zip` (SHA-256 `eb7f75eff585e9df97c373f0608f8b2ad3c9703a8a41a10eaeffc0ab140591c9`) and extract `j2me-100-games/{RetroSnake.jar,LostKeep.jar,LICENSE}` unchanged. The JARs contain game and gamekit classes, manifests and one icon each. The icons match their source tree media/icon.png files byte for byte. The games draw their scenes using MIDP graphics. Sound uses the shared gamekit tone helper. No external data or firmware is needed.

- [Retro Snake](https://github.com/agneay/j2me-100-games/tree/4ed2e10c0f8b237a4be2f7747f259f25d04e14e1/games/001-retro-snake) uses `tools/build-game.sh 001`.
- [Lost Keep](https://github.com/agneay/j2me-100-games/tree/4ed2e10c0f8b237a4be2f7747f259f25d04e14e1/games/047-lost-keep) uses `tools/build-game.sh 047`.

The signed digests identify upstream binaries targeting MIDP 2.0 and CLDC 1.0. See [upstream toolchain](https://github.com/agneay/j2me-100-games/blob/4ed2e10c0f8b237a4be2f7747f259f25d04e14e1/docs/building.md) for independent source builds.

## Tiny Annelid

[Original source and grant](https://github.com/TinyCircuits/TinyCircuits-Thumby-Games/blob/486613e834e8199e6b304f57479585b231adf49e/Annelid/Annelid.py) by Mason Watmough for TinyCircuits. GPL-3.0-or-later. The unmodified MicroPython file is the entire game, including its rectangle graphics and tones. It calls the original Thumby firmware's thumby, time and random APIs. The source requires no compiler. Copy as `Games/Annelid/Annelid.py`. The full GPL accompanies the source in this folder and is packaged with the catalogue. The device firmware follows its own system resource rules.

## Beacon Run

[Complete KaiOS project, credits, license and packaging instructions](beacon-run/README.md). MIT.

## Portable arcade batch

SkyDrop, StepTower, LampGrid, MoonVault, PrismPass, PetalPairs, SunDial and TideLock are original AbyssME projects under MIT. Each folder contains the grant and game source. The C projects also use [microkit](microkit/), including the hand-drawn character set and platform drivers. They use no operating system, firmware, external art, audio or third-party game assets. These are new games designed for the indicated targets. They are silent and keep scores only for the session.

- From the repository root, run `bash archive/games/microkit/build.sh`. SkyDrop and StepTower target the ATmega32U4 on the original Arduboy. LampGrid and MoonVault target the ATmega328P in Gamebuino Classic. Use avr-gcc 14.2.0, avr-libc 2.2.1 and avr-objcopy for Intel HEX. These are standalone programs without FX data or SD dependencies.
- The same script compiles PrismPass and PetalPairs using Clang, LLD and llvm-objcopy for the LPC11U68. BIN images target PokittoEmu direct boot. No hardware flashing or physical board support is claimed.
- Run `python3 archive/games/microkit/pack.py` with the official Playdate SDK 3.1.2 compiler `pdc` on PATH. The games use Playdate Lua, buttons and crank. The ZIP contains the game bytecode and metadata, including the compiler's build timestamp. Rebuilds may have different digests. No SDK distribution or runtime is included. AbyssME requires the separate CrankLab companion.

### PicoPad

[PicoRacer](https://github.com/MakerClassCZ/picogame/tree/11c4a657f649314aa88590c696cc36aa2460221a/games/picoracer) and [Pico Wing](https://github.com/MakerClassCZ/picogame/tree/11c4a657f649314aa88590c696cc36aa2460221a/games/picowing) are unmodified picogame projects by Vladimir Smitka (Maker Class). The [MIT license](https://github.com/MakerClassCZ/picogame/blob/11c4a657f649314aa88590c696cc36aa2460221a/LICENSE) is copied alongside each ZIP. The game sources credit Kenney's [Racing Pack](https://kenney.nl/assets/racing-pack) and [Pixel Shmup](https://kenney.nl/assets/pixel-shmup), both CC0. Sound is synthesized. The guest uses the picogame runtime already provided by this engine.

Run `python3 archive/games/microkit/pack.py /path/to/picogame` against the pinned checkout. Each ZIP includes all root files in its game directory, including Python source, metadata, graphics, and the author README. Precompiled MPY and screenshot directories are unnecessary. Keep the original filename capitalization, entry order and ZIP metadata to match the November test imports.

## Four colour shelves, 2026-12-12

* MakeCode Arcade uses Microsoft's MIT examples [Memory](https://github.com/microsoft/pxt-arcade/blob/d33d588c5969b2d378dfbd071a603c3f067e2b13/docs/blocks-games/memory.md) and [Space Destroyer](https://github.com/microsoft/pxt-arcade/blob/0642e6159d3fdb652fb1465a0aff73c5b8188578/docs/blocks-games/space-destroyer.md). Each main.ts matches the example block after stripping surrounding whitespace. Memory is an LZMA MakeCode project (decode the JSON source field as JSON), Space Destroyer is a project ZIP. Both use the built-in device dependency and include no vendor firmware. The corresponding upstream MIT notices are in the project directories.
* Gamebuino META runs DockPush and SwitchRail. Tiny Arcade runs BatBay and GemTrail. PicoSystem runs InkTide and OrbitStop. These six original MIT cartridges target the emulated boards directly. They draw their own graphics and require no third-party SDK or asset pack. Run `python3 archive/games/microkit/colour.py` with Clang, LLD and llvm-objcopy to rebuild the BIN and UF2 files. Physical board boot is untested.
* Each frames directory contains two captures from the running game in AbyssME on Retroid. Only the game viewport is included. Package and frame digests are pinned in the catalogue.

Other candidates remain leads. No clear per-game grant was established for EnGarde, CutieCritters, ColorMonster or PiKart. Gruniożerca needs separate music, art and SDK review. Invader's graphics and fonts and the notices in prebuilt Match 3 firmware still need checking.

## Ten phone and handheld shelves, 2026-12-12

All twenty files are offline game packages for the corresponding AbyssME engines. Two Retroid viewport captures accompany each package. None requires firmware, a game server or a separate asset pack. The Android client selects compatible shelves by engine availability. Use Python 3.14 from the repository root for the following recipes. No Android compilation is required.

* PewPew / Lite. Radomir Dopieralski's [Frog](https://github.com/pypewpew/game-frog/tree/a676f1ff2a8801eaaa990ab9c9a88f3511d47757) and [Snake](https://github.com/pypewpew/game-snake/tree/f7df821143f14353c6ff23cca1fe042e589b4a87) use only the matrix API and built-in Python modules. Each ZIP contains the original unchanged script and CC BY-SA 4.0 notice. The corresponding frames are shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) with the same credit, cropped and scaled for the gallery.
* Thumby Color. CoralShift and Firefly use the Tiny Game Engine scene graph and buttons. Run `python3 archive/games/microkit/packaged.py` for both these and the PewPew ZIPs.
* Tizen. [2048 by Gabriele Cirulli, TizenTeam port](https://github.com/TizenTeam/tizen2048/tree/ad1179bad10cbf47133e175031241ea10256257e) uses the included MIT notice. Run `python3 archive/games/tizen-2048/pack.py /path/to/pinned/tizen2048`. This source widget uses upstream JavaScript and CSS, fits the board to portrait and omits the font, artwork and obsolete browser polyfills. It has a separate display name. All code and styles are readable inside the WGT.
* Palm webOS (CloudSort, HarbourHop), Firefox OS (BloomLoop, IceRink), Tizen (CometLine), BlackBerry 10 (NightVault, PixelWeave). Run `python3 archive/games/microkit/web.py`. These are packaged web games using the respective IPK, manifest.webapp ZIP, WGT and WebWorks BAR runtimes. The shared canvas shell draws the board and handles directions, confirm and taps. No PDK, Cascades or TPK binaries are included.
* J-SKY (MolePop, ThreeMarks), EZplus (BrickBend, RubyRush), DoJa (FlagDrop, TileTwins) and Star (StarLift, PulseRing). Run `python3 archive/games/microkit/phones.py` with JDK 21 on PATH. The compiler combines the common board with each game's rules. J-PHONE and KDDIP use their respective handset key APIs, DoJa uses IApplication and Star uses StarApplication. JARs include only the game classes and notice. API signature stubs are build inputs only. These are emulator-targeted JARs, without carrier provisioning or handset certification.

The 17 original editions, their generated artwork and the shared game build tools use the supplied MIT grant. The other historical candidates remain research leads. No rights were assumed for the independent artwork and libraries of Canada Goose or Far Out Fowl, the unlicensed Wordsel and Firefox puzzle sources, or the commercial carrier titles. Yasminoku has a non-commercial restriction. The two TinyCircuits leads lacked clear per-game grants in the checked tree.
