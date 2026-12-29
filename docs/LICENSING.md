# Licensing

The [December 1 release audit](checks/2026-12-01-public-platform-audit.md) maps the public 0.9.0 Beta 2 package and the outstanding distribution work. Historical private-build notes below refer to their original configurations.

## Zune HD development module

The private Android module runs [Dorado](https://github.com/project-dorado/dorado-emu/tree/8b1fee63b15e7e22c302bf0db0335b36c0efd4c8) under the MIT license, the .NET 8 WebAssembly runtime, Mono.Cecil and System.Formats.Nrbf under MIT terms, and NanoHTTPD 2.3.1 under BSD-3-Clause. The [build procedure](../engines/zune/README.md) packages the runtime notices alongside the [component credits](../engines/zune/bridge/src/main/assets/licenses/zune.txt). The hardware sticker uses Deggle's CC BY 2.0 photograph. Original homebrew cabinets were used as private fixtures. They are obtained separately from the APK.

## TI-Nspire development module

The private debug module builds the GPLv3 [Firebird interpreter](https://github.com/nspire-emus/firebird/tree/f75e590fd43365654ea2bbe6683f15b54e57abfb) with its public-domain gif-h dependency. The build uses the project's headless frontend and excludes the upstream Qt UI and KDE icons. The module carries a source and license notice. The CX II CAS sticker is adapted from Prezi2's photograph under CC BY-SA 4.0. Boot ROMs, NAND images, TI updates and games are imported by the user. Public APK distribution of this module has not been enabled. [Build recipe](../engines/nspire/README.md) · [Photo attribution](../design-concepts/platform-stickers/README.md)

## Motorola MotoMAGX development module

The private ARM64 guest reuses the Linux handset runtime and SDL 1.2.15. The [guest staging script](../engines/gp2x/motomagx/stage.py) lists the community binaries taken from the MotoFan zLibs distribution, including libjpeg, FreeType, libmad, libmodplug and SDL extensions. Binary-to-source correspondence and redistribution preparation remain open. The repository contains the new launcher, import code and compatibility helpers. Game packages and the combined guest image stay in private test storage. The cropped [ROKR Z6 photograph](https://commons.wikimedia.org/wiki/File:Motorola_ROKR_Z6.jpg) by Alx 91 retains its [CC BY-SA 2.5 license](https://creativecommons.org/licenses/by-sa/2.5/).

## Motorola MotoEZX development module

The private ARM64 build uses the existing QEMU host and a separately configured Linux 6.1.193 guest (GPL-2.0-only). New importer and bridge code is GPL-3.0-only. The guest stages binary libraries from the legacy ARM GNU toolchain and community SDL game environment. A public build requires reviewing the matching sources, notices and distribution terms for these binaries. Handset firmware, original Motorola Qt libraries and game packages are outside the APK. The cropped ROKR E6 photograph of AnVuong1222004 retains CC BY-SA 4.0. [Build inputs](../engines/gp2x/motoezx/README.md) · [Image attribution](../engines/gp2x/bridge/src/main/assets/licenses/MotoEZX.txt)

## Leapster Explorer development module

The private build reuses the project's Ruffle distribution and notices. The Explorer importer, firmware reader and AVM1 system-service bootstrap are AbyssME code under GPL-3.0-only. Factory resources use the [Anarres lzo-core 1.0.6 decoder](https://repo.maven.apache.org/maven2/org/anarres/lzo/lzo-core/1.0.6/) under GPL-3.0. The APK includes the dependency notice. Players supply firmware and applications. The device illustration has an entry in the [sticker catalog](../design-concepts/platform-stickers/README.md).

## LeapFrog Didj development module

The [standalone opt-in build](checks/2026-12-29-linux-portable.md) uses a [file-level manifest](../engines/didj/portable/sources.sha256) for the didjemu, SkyEmu, gl4es and Xiph inputs. Its [notice](../engines/didj/portable/NOTICE.txt) is expanded with the selected component terms and credits. No Unicorn, console firmware, root filesystem or game belongs in the portable stage. The ARM64 link and complete package remain unverified.

The private ARM64 process uses didjemu (MIT), gl4es (MIT), the Xiph Ogg, Vorbis and Theora decoders, and the same Unicorn revision used by the private MRE build. The native build copies each component's notices to the APK. Unicorn includes GPLv2 and separately licensed code. The private build uses player-supplied firmware and cartridge contents. A public distribution review is outstanding. [Build sources and pins](../engines/didj/build-native.sh)

## Sharp Zaurus development module

The [standalone opt-in build](checks/2026-12-29-linux-portable.md) selects 322 [source and notice files](../engines/zaurus/portable/sources.sha256) for the SL-C3000 interpreter. The [notice](../engines/zaurus/portable/NOTICE.txt) identifies Frond, its retained components and the offline changes. The original APK, its prebuilt libraries, NAND and disks are excluded. The ARM64 link and complete package remain unverified.

The private SL-C3000 build uses Frond v0.21.0. Its license and component notices are copied into the APK under `assets/licenses/zaurus/`. The build uses the official binary and matching headers. The public build configuration excludes this module. Players provide the NAND, HDD1 archive and game packages. [Build inputs](../engines/zaurus/README.md) · [Upstream licensing](https://github.com/roge-rm/frond/tree/v0.21.0/licences)

## Current Source

The combined AbyssME application uses **GPL-3.0-only**, with the complete text
in [LICENSE](../LICENSE). This applies to the combined distribution and new
AbyssME work without a different explicit license. It does not relicense third-
party files, previously published versions, games or artwork. Individual source
headers and component notices remain authoritative for those components.
The former root Apache license is preserved in [licenses/Apache-2.0.txt](../licenses/Apache-2.0.txt).

On 2026-10-13 the maintainer approved removing the old engine entirely. The
Nokia/Symbian EPL-1.0 M3G native implementation, Java bindings and inherited EPL
tone compiler are removed from this source tree. Ordinary builds use the tested
FreeJ2ME-derived replacement and original tone compiler. They do not link the
old engine. Its history remains available at commit `05562126`; old APKs are
historical artifacts, not part of the new combined distribution.

The [November 22 distribution follow-up](checks/2026-11-22-license-remediation.md) records current permission requests, the WIPI font and Cargo notices, the guest source archives and the changes verified on the Retroid.

## Engine Provenance

| Component | Source and terms |
| --- | --- |
| Danger Hiptop (standalone probe) | Original GPL-3.0-only inspector and audio adapter. Re:Danger host redistribution terms remain unconfirmed. The proprietary Danger SDK, runtime pack and guest titles are separate local inputs. [Component and revision details](checks/2026-11-30-hiptop.md). |
| Windows Phone 7 XNA (standalone debug alternative) | Original GPL-3.0-only Java CIL and XNA subset, Android APIs and existing app controls. No WPR, Mono, FNA, bundled DLL, SDK, nested APK or game. The [Lumia 800](https://commons.wikimedia.org/wiki/File:Nokia_Lumia_800_front.jpg) sticker adapts Petar Milošević’s photograph under CC BY 4.0. [Notice](../engines/winphone/bridge/src/portable/assets/licenses/wp7-portable.txt) and [selection evidence](checks/2026-12-29-wp7-portable.md). |
| Windows Phone 7 XNA (private ARM64 build) | GPL-3.0-only host and importer, MIT WPR and a modified Microsoft Public License FNA fork. Source and component notices for prebuilt Android dependencies still require review before binary distribution. [Pinned build and notices](../engines/winphone/README.md). |
| Sailfish OS (private build) | Original GPL-3.0-only RPM adapter and terminal transport. Separate Linux guest with glibc, libgcc, ncurses and shared QEMU/BusyBox components. The optional private Qt guest includes Debian Qt 5, X.Org, PulseAudio and DejaVu. The stager copies package copyright files into the guest. [Qt component versions and hashes](../engines/gp2x/sailfish/qt-debian.tsv). Android RPM decoding uses zstd-jni under BSD-2-Clause. The Jolla Phone photograph is CC BY-SA 3.0. Games are installed separately. [Component notices](../engines/gp2x/bridge/src/main/assets/licenses/Linux-handsets.txt) · [Pinned guest packages](../engines/gp2x/sailfish/debian.tsv). |
| Maemo 5 and MeeGo Harmattan (private build) | Original APK adapter and guest launcher under GPL-3.0-only. QEMU, BusyBox and the Alpine Linux kernel run separately. The modified SDL 1.2 guest library uses LGPL-2.1-or-later. Debian libraries retain their individual terms and source obligations. The device stickers are CC BY-SA 4.0 (N900) and CC BY-SA 3.0 (N9). Games and Nokia system software are external to the APK. [Component notes](../engines/gp2x/bridge/src/main/assets/licenses/Linux-handsets.txt) · [Build manifest](../engines/gp2x/linuxphones/README.md). |
| Nokia Communicator GEOS (private ARM64 build) | Original GPL-3.0-only adapter, DOSBox-SVN core, GNU mtools 4.0.49, FreeDOS boot sector and utilities, and Syslinux MBR. Public binary distribution requires corresponding source and a component notice review. The handset SDK targets and games are user-supplied. The sticker adapts textlad’s CC BY 2.0 photo. [Component notices](../engines/nokiageos/bridge/src/main/assets/licenses/nokiageos.txt) · [Build inputs](../engines/nokiageos/README.md). |
| PMB887x phone host (private ARM64 build) | Original GPL-3.0-only Android adapter, separate QEMU executable with GPLv2 and per-file notices, MIT board descriptions. Upstream boot ROM and DSP table distribution terms remain under review. Handset flash is supplied separately. [Components and build](../engines/pmb887x/README.md). |
| Classic BlackBerry COD host (optional private ARM64 build) | Original AbyssME interpreter, MIT-licensed identifier tokens from bb-tools, Chaquopy 16.1.0 with CPython 3.12 and Pillow 11.0.0. The Bold 9700 sticker adapts Kpjas’s CC BY-SA 4.0 photograph. [Component notices](../engines/blackberry/bridge/src/main/assets/licenses/blackberry.txt). |
| J2ME Loader / MIDPShell / JL-Mod and inherited Android implementation | Apache-2.0; retained headers |
| PewPew / Lite (private debug host) | The adapted Pix class, font, key constants and board illustration retain separate CC BY-SA 4.0 notices. The Android host uses the existing MicroPython runtime. Games are supplied separately. [Engine and attribution](../engines/pewpew/README.md). |
| Nokia Asha gesture compatibility (optional Java ME debug build) | Original AbyssME gestures and controller integration, GPL-3.0-only. The guest thread adapter in dexlib carries an Apache-2.0 header. The build contains no Nokia SDK, firmware or test game. [Source and device checks](checks/2026-11-21-asha.md). |
| M3G replacement | FreeJ2ME-Plus `baca76a4dda6f30abac67fb4a3db009eed05f91c`, GPL-3.0-or-later; adapted sources, Android GLES/native paths and pinned generator included in [engines/m3g](../engines/m3g) |
| Tone compiler/player | Original Apache-2.0 implementation, not a relicensing of the removed EPL code |
| Mophun | Wolphun `780649421fc5b1faabc7589c3165f17a6a316848`, GPLv3; selected source and modifications in [engines/mophun](../engines/mophun) |
| Underlying Mophun VM/3D work | Wolphun credits nofun; Radrat Softworks copyright and Apache-2.0 license are included |
| Mascot Capsule | Existing Apache-2.0 implementation; independent of M3G, retained |
| piece-emu (optional ARM64 debug integration) | [Pinned upstream revision](https://github.com/autch/piece-emu/tree/9aedad032c5d06a8c6d7cf74142a2b9ac32d77ac), MIT. The libretro-only target links the emulator, its MIT libretro API header and the Android NDK C++ runtime. The optional updater reader uses OrangeSignal CSV 2.2.1 (Apache-2.0), with the retained jLHA redistribution notice. Firmware and game assets are user-supplied. [Bundled notices](../engines/piece/bridge/src/main/assets/licenses). |
| Original Thumby (ARM64) | TinyCircuits editor and Thumby API carry GPL notices. The RP2040js fork carries Uri Shaked’s MIT notice. The December 26 staging change builds the browser modules from the [TypeScript allowlist](../engines/thumby/rp2040.sources), includes the two licenses and [provenance](../engines/thumby/bridge/src/main/assets/licenses/thumby-runtime.txt), and omits editor logos. The editor source export includes font sources. The ARM64 builds stage a MicroPython UF2 built from the pinned TinyCircuits emulator fork. The guest uses compiler floating point and ships the MicroPython, Pico SDK, TinyUSB, mbedTLS and toolchain notices. Original Thumby and PicoSystem run a separate [GPL-2.0-only guest boot ROM](../engines/rp2040-boot/README.md) with its buildable source archive and licenses included in the APK. The APK builds LittleFS from pinned BSD-3-Clause source with an AbyssME adapter. The sticker is a crop of Mbrickn’s CC0 photograph. [Pinned editor](https://github.com/TinyCircuits/TinyCircuits-Thumby-Code-Editor/tree/5b3710cc100a) · [Host and build](../engines/thumby/README.md) |
| MakeCode Arcade (optional private debug host) | AbyssME adapters are GPL-3.0-only. Microsoft PXT, Arcade and common packages include their MIT licenses. The bridge includes the PXT third-party notice and the PyBadge image credit. [Components, versions and artwork](../engines/makecode/README.md). |
| Casio fx-9860G and Prizm / fx-CG (optional ARM64 host) | [emuCasioCalc](https://github.com/joserodpt/emuCasioCalc/tree/63e325708e9eea53eb4769b9c057082614ebd919) uses MIT. The bridge links its hardware, add-in loader and HLE functions with the generated Spleen (BSD-2-Clause) and GNU Unifont (OFL-1.1) glyphs. The native Android host uses AAudio. The fx-9860GII photograph by Thirdechelon is CC BY-SA 3.0. The [fx-CG50 photograph](https://commons.wikimedia.org/wiki/File:Casio_fx-CG50_Front.jpg) by Quinticdot is CC BY 4.0. Both stickers are cropped and have their backgrounds removed. [Packaged notices](../engines/casio/bridge/src/main/assets/licenses/casio.txt). Private tester inclusion only. |
| Standalone Gamebuino META and Tiny Arcade (local debug source) | The [GPL-3.0-only SAMD21 implementation](../engines/samd21/) uses the project frontend and OLED adapter. It needs no gm0, SDL, firmware or game inputs to build. The [META notice](../engines/samd21/gamebuinometa.txt) includes Andy O'Neill's MIT illustration credit and license. [Tiny Arcade](../engines/samd21/tinyarcade.txt) uses original project art. Keep the separate notices, GPL text and corresponding source. Review the actual ARM64 package before any distribution. [Inventory and tests](checks/2026-12-29-samd21-portable.md). |
| Tiny Arcade (optional private ARM64 host) | The TinyScreen+ adapter uses the same pinned gm0 CPU and FAT backend as Gamebuino META, with a board-specific OLED and input implementation. The aggregate upstream terms are CC BY-NC-SA 4.0 with MIT components. Games and firmware are absent from the module. [Module and notices](../engines/tinyarcade/README.md). |
| gm0 (optional private Gamebuino META host) | The [pinned gm0 backend](https://github.com/r043v/gm0/tree/152ebe5c5021450c2b20f771b493312c68d03adc) uses CC BY-NC-SA 4.0 with MIT components. The private ARM64 build links this backend. The repository contains the AbyssME adapter and build instructions. Andy O’Neill’s console illustration uses MIT. [Component notices](../engines/gamebuinometa/bridge/src/main/assets/licenses/gamebuinometa.txt). |
| BlackBerry 10 WebWorks (optional debug host) | AbyssME’s BAR reader and adapter are GPL-3.0-only and use the system Android WebView. The BlackBerry Z10 photograph is credited to Enrique Dans under CC BY 2.0 in the [sticker catalog](../design-concepts/platform-stickers/README.md). Game packages are supplied by the player. |
| Tizen Mobile web games (optional private debug host) | AbyssME adapters are GPL-3.0-only and use Android’s system WebView. The Samsung Z1 sticker is CC BY-SA 4.0. The test widgets are external. [Components and source notices](../engines/tizen/README.md#components-and-distribution). |
| DoJa / i-mode (optional private debug host) | AbyssME Android adapters are GPL-3.0-only. The Keitai Wiki MLD parser, sequencer and sine sampler carry a public-domain dedication. The NEC N503i sticker adapts Ocdp’s CC0 photo. Original game packages are external test inputs. [Source revision and notices](../engines/doja/README.md). |
| J-SKY (optional private debug host) | The Android JBlend adapters are part of AbyssME. The native Yamaha SMAF synthesizer carries the Apache-2.0 license. The Sharp J-SH51 sticker adapts ひおお’s CC BY-SA 3.0 photograph. The game and audio test packages are external inputs. [Pins and credits](../engines/jsky/README.md). |
| Board companion build materials (local source) | [Pinned selections and digests](../engines/boards/support.py) cover ESPboy LGE, LittleFS, TinyCircuits MicroPython for both boards and their dependencies. The [re1.5 credit](../engines/thumby/bridge/src/main/assets/licenses/thumby-re15.txt) accompanies both ports. Staging includes mbedTLS Apache-2.0 terms, Color header credits and Emscripten 3.1.68 notices. The boot ROM sources travel with the guest images. [Reproduction and checks](checks/2026-12-26-board-runtimes.md#offline-distribution-rehearsal) |
| ESPboy and Thumby Color native boards (unreleased packaging change) | [BekenEmulator](https://github.com/openshwprojects/BekenEmulator/blob/29a723f002ef8646ab3a8916be56d1f2ee659fd9/LICENSE) (GPLv3) and [pico-emulator](https://github.com/danish9661/pico-emulator/blob/b83786f856eafee9158300234145747169643dec/LICENSE) (MIT) provide the CPU models. The build exports checked source subsets and packages their licenses, modification notices and Emscripten notices with the loaders and Wasm. The ESP8266 fallback tables are removed. The silicon ROM and game firmware are player inputs. RC 11 ARM64 lacks both native payloads. [Archive checks](checks/2026-12-26-board-runtimes.md) · [Source, patches and build instructions](../engines/boards/README.md) |
| ESPboy Little Game Engine (ARM64) | The corax89 SDK VM, sound and font are staged with its BSD-3-Clause notice. Games from the separate device catalog stay outside the source and APK. The sticker uses a cropped ESPboy EBT Tracker photograph, credited with its project license in the asset notice. [Build and pins](../engines/espboy/README.md) · [Artwork source](https://github.com/ESPboy-edu/ESPboy_EBT_Tracker/tree/88ee4c03215066a0a0f4bcbc2c75406eff0a6b91). |
| PicoPad Stage compatibility | The optional PicoPad runtime adapts stage.py and ugame.py from [picogame-stage at 8a213ca](https://github.com/MakerClassCZ/picogame-stage/tree/8a213cacdde9717c30003bab34c749579dce416f). Its MIT license and author notices ship in [picogame-stage.txt](../engines/picopad/assets/licenses/picogame-stage.txt). Game ZIPs are private test inputs. |
| Thumby Color (ARM64) | Tiny Game Engine carries GPLv3 and the MicroPython fork carries the MicroPython MIT notice. Staging includes the engine notices and those for cglm, FastNoiseLite and bm8563. Games and generated runtime binaries are local inputs. The public build uses an [original launcher vector](../engines/thumby/color/release-res/drawable/sticker_thumby_color.xml). The private tester illustration uses a TinyCircuits product photo as a reference. [Build and source pins](../engines/thumby/color/README.md) · [Sticker reference](https://tinycircuits.com/products/thumby-color). |
| PokittoEmu (optional ARM64 host) | Felipe Manga, MIT. The build also uses the bundled ChaN FatFs module to prepare per-game SD cards. Drummyfish supplied the CC0 device photo. [Pinned engine](https://github.com/felipemanga/PokittoEmu/tree/1bc908e39256accd427a0b8590bfcc2ef2e3c0d4) · [Packaged notices](../engines/pokitto/bridge/src/main/assets/licenses). |
| Simbuino4Web (optional Gamebuino Classic host) | Mark Feldman (Myndale), MIT. The adapter uses the [pinned Classic catalog fork](https://github.com/joyrider3774/gamebuino_classic_games_compiled/tree/9088327dd0168c19bf2abe6d6db720f6a19ef962/webemulator). [Module and artwork notices](../engines/gamebuino/bridge/src/main/assets/licenses). |
| Ardens (optional Arduboy / FX ARM64 host) | [Ardens v0.25.12](https://github.com/tiberiusbrown/Ardens/tree/e811cc6be72c8a802bd3265a84daf4165c177b93), MIT. The module includes notices for miniz, bitsery, LZAV, yyjson, the libretro header and the embedded Cathy3K bootloader. Drummyfish supplied the CC0 device photograph. [Packaged notices](../engines/arduboy/bridge/src/main/assets/licenses). |
| SameDuck (optional Mega Duck ARM64 debug host) | [Pinned MIT source](https://github.com/LIJI32/SameBoy/tree/5619abdb01cee6bedb47599cdb5532c318443b52). The optional module carries the SameDuck and libretro header notices, plus attribution for Evan-Amos’s public-domain handheld photograph. [Bundled notices](../engines/megaduck/bridge/src/main/assets/licenses). |
| Potator (optional Supervision ARM64 debug host) | [Pinned source](https://github.com/libretro/potator/tree/227c5f6f3ce74d32e9002ce24c1420288559a860). The build selects the Unlicense console code and substitutes the MIT [vrEmu6502 core](https://github.com/visrealm/vrEmu6502/tree/aae98cb14386d832cb7357c99626520b6590bc24) for the original M65C02 directory. [Bundled notices](../engines/supervision/bridge/src/main/assets/licenses). |
| Pocket PC and Gizmondo (standalone debug alternatives) | [Source and notice inventory](checks/2026-12-29-wince-portable.md). The two PocketHLE revisions use the MIT option with SkyEmu ARM, without Unicorn or the game-specific renderer. Account for libxmp-lite (MIT), the selected Cargo dependency graphs including MPL and LGPL code, Liberation (OFL) and Wine Tahoma (LGPL and Bitstream Vera terms). Retain matching sources, font materials, notices and relinking instructions for review before any distribution. No Windows CE system image or game is supplied. |
| Gizmondo (private ARM64 debug configuration) | PocketHLE Reborn v0.4.9 (MIT or Apache-2.0), its modified Unicorn 2.1.5 (GPL-2.0 and component terms), xbrz-rs (GPL-3.0-only) and newtua-common/NSIS (LGPL-3.0-or-later). The build records the resolved Rust dependency licenses. The console photograph by Evan-Amos is public domain. Combined binary distribution remains under review. [Revision and configuration](../engines/gizmondo/README.md). |
| Pocket PC (private ARM64 debug configuration) | PocketHLE 0.3.2, MIT or Apache-2.0, with Unicorn 2.1.5 and its component notices. libxmp-lite supplies the tracker decoder under MIT. The HP iPAQ h4150 photograph is CC0. Private package checks use user-supplied game data. [Source revisions and build](../engines/pocketpc/README.md). |
| Atari Portfolio (optional Android host) | Portfoliator uses BSD-3-Clause and includes third-party notices in its LICENSE. The build copies that file with the core. Firmware and games are user-supplied. [Pinned revision](../engines/portfolio/README.md) and [photograph attribution](../engines/portfolio/bridge/src/main/assets/licenses/portfolio-art.txt). |
| Firefox OS / KaiOS (optional Android web host) | Original integration using the Android System WebView. The ZTE Open sticker uses a CC BY-SA 3.0 photograph by Bakkedal and the Nokia 8110 4G sticker uses a CC BY 3.0 photograph by Amanz. Games, vendor firmware and SDKs are supplied separately. [Credits](../engines/b2g/bridge/src/main/assets/licenses/b2g-art.txt). |
| Palm webOS web host (optional debug configuration) | Original Mojo adapter. The pinned Enyo 1 framework includes its Apache-2.0 license and upstream component notices. The Palm Pre photograph is CC BY 2.0. No SDK, firmware or game data is bundled. [Revisions and credits](../engines/webos/README.md). |
| MediaTek MRE standalone candidate (local debug source) | [Independent loader and ABI](../engines/mre/portable/), [MIT SkyEmu](../engines/arm/sky/prepare.py), CC0 minimp3 and OFL-1.1 GNU Unifont. Includes a CC BY-SA 3.0 DE sticker. The portable selection excludes Handyplay, Unicorn/QEMU, TinySoundFont, the sound bank and MRE development kit. [Inputs, links and notice](checks/2026-12-26-mre-portable.md). |
| MediaTek MRE (private ARM64 debug configuration) | Handyplay AGPL-3.0, Unicorn with GPLv2 and separate component grants, TinySoundFont MIT and minimp3 CC0. Uses the existing GeneralUser GS bank and repacks GNU Unifont 16.0.04 glyphs under OFL-1.1. The Nokia 215 sticker uses a CC BY-SA 3.0 DE photo. Combined binary distribution terms remain under review. [Revisions, assets and build](../engines/mre/README.md). |
| Tapwave Zodiac (standalone debug source) | The [independent TNA host](checks/2026-12-29-zodiac-portable.md) uses AbyssME GPL-3.0-only code, the pinned SkyEmu ARM interpreter (MIT) and Android zlib. The [notice](../engines/zodiac/portable/NOTICE.txt) includes the public domain photo credit. Ecliptic, generated SDK tables, firmware, ScummVM and OpenQuest stay outside the package. Host evidence only. |
| Tapwave Zodiac (private ARM64 debug) | [Ecliptic](https://github.com/vs-sr-dev/ecliptic/tree/5edb1a165ff5dc4e7fc1774f13c5fd8478691d28), MIT. The isolated runner links Unicorn with ARM and M68K QEMU targets, SDL2 and SDL2_image with its stb decoder. Pinned source and Android modifications are recorded in the [build script](../engines/zodiac/native/build.sh). [Bundled notices](../engines/zodiac/bridge/src/main/assets/licenses/zodiac). The Evan-Amos Zodiac 2 photograph is public domain. Firmware and games are supplied separately. Public distribution review is pending. |
| Palm OS (optional private ARM64 debug build) | [CloudpilotEmu 2.3.0](https://github.com/cloudpilot-emu/cloudpilot-emu/tree/2.3.0), including its POSE-derived core and uARM. The ARM64 test module also packages a native uARM executable built from revision `064d5d578bcd1f9072de384d05aa217f83db2f7f`. The preparation script includes the upstream GPLv3 text with the runtime assets. The Palm III sticker is adapted from a CC BY-SA 2.5 photograph. ROMs and game databases are user supplied. [Adapter and build](../engines/palm/README.md). |
| Nintendo Game & Watch Ball (optional private ARM64 build) | Uses the existing libretro/MAME subset and its BSD-3-Clause handheld driver by hap and Henrik Algestam. The Android patch selects keyboard bindings and LCD render resolution. The program and segment drawing come from the imported ZIP. [Pin and device checks](checks/2026-11-28-ball.md). |
| Playdate (optional private ARM64 build) | The AbyssME bridge loads the native library from the separately installed, publisher-signed CrankLab companion. The checked runtime source ZIP has dependency notices and lacks a grant covering the complete runtime. Runtime redistribution remains unresolved. Games and launcher images are user imports. Louiemantia's Playdate photograph is CC BY-SA 4.0. [Source audit](checks/2026-11-28-playdate.md) · [Sticker attribution](../design-concepts/platform-stickers/README.md). |
| Standalone Leapster and Leapster 2 (local debug source) | The GPL-3.0-only board adapts [identified BSD-3-Clause references](../engines/gameking/portable/leapster/NOTICE.txt) and retains their credits. [Artwork and catalogue](../engines/gameking/portable/leapster/ART.txt) use CC BY-SA 4.0 and CC0 respectively. Keep all firmware, cartridge and save files outside the package. [Generated guest checks](checks/2026-12-29-leapster-portable.md) do not establish real game compatibility. |
| Standalone V.Smile Pocket (local debug source) | The GPL-3.0-only board retains [ISC and BSD credits](../engines/gameking/portable/vsmile/NOTICE.txt) for individually identified hardware references. Only the reviewed CC0 cartridge identifiers and the credited CC BY-SA 4.0 sticker accompany it. [Inputs, hashes and constraints](checks/2026-12-29-vsmile-portable.md) exclude the MAME aggregate, proprietary system images and cartridges. Firmware and games stay with the player. |
| Standalone Tiger Game.com (local debug source) | The [pinned Cub Spiele.Com license](https://github.com/ONLYUSEmeFEET/cubspielecom-libretro/blob/ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db/LICENSE) covers AJ Ryan's SM8521 and audio units and identifies MAME contributions by Wilbert Pol, Robbbert and MAMEdev under BSD-3-Clause. The GPL-3.0-only adapter ships the upstream terms and credits the [public-domain photograph by Evan-Amos](https://commons.wikimedia.org/wiki/File:Tiger-Game-Com-FL.jpg). Players supply both system files and any cartridges. [Selected files and outstanding verification](checks/2026-12-29-gamecom-portable.md). |
| Tiger Game.com (optional private ARM64 build) | The Game.com driver by Wilbert Pol and Robbbert uses BSD-3-Clause in the pinned libretro/MAME tree. The linked library includes GPL components. The device photograph by Evan-Amos is public domain. Firmware, software and cartridge labels come from user imports. [Device and source references](checks/2026-11-28-gamecom.md). |
| Standalone Tiger LCD and R-Zone (local debug source) | AbyssME's GPL-3.0-only interpreter and adapters use individually pinned BSD-3-Clause Sharp CPU and board references by hap and Henrik Algestam and the CC0 backlight layout by hap. The [file inventory](../engines/gameking/portable/SHARP.txt) and [verification record](checks/2026-12-29-tiger-portable.md) identify the reused renderer, credits, artwork, external inputs and outstanding checks. |
| Tiger R-Zone HeadGear (optional private ARM64 build) | The pinned libretro/MAME R-Zone driver by hap uses BSD-3-Clause and its backlight layout uses CC0-1.0. The shared native library includes GPL components. Cartridge program, melody where applicable and LCD mask are user imports. Evan-Amos placed the HeadGear photograph in the public domain. [Device and source references](checks/2026-11-28-rzone.md). |
| Tiger LCD (optional private ARM64 build) | The pinned libretro/MAME SM511 driver credits hap and Henrik Algestam under BSD-3-Clause. The complete subset also includes GPL code. The Batman program, melody and LCD segments come from the user's set. The optional background scan by Sean Riddle and layout by hap are imported separately. The local launcher now uses an [original vector](../engines/gameking/bridge/src/main/res/drawable/sticker_tigerlcd.xml) under GPL-3.0-only. The earlier cabinet photograph stays outside the source and packaging paths. |
| Game & Watch MGW simulators (optional private ARM64 build) | GW-Libretro, gwlua, gwrom and RetroLuxury use zlib-style notices. The module includes these notices and those for Lua and bzip2. The cabinet images come from the user's game files. The Donkey Kong II sticker uses a CC BY-SA 4.0 photograph. [Build, changes and pin](../engines/gamewatch/README.md) · [Photograph attribution](../design-concepts/platform-stickers/README.md). |
| Tamagotchi P1 / P2 (optional private ARM64 build) | TamaLIB CPU and hardware by Jean-Christophe Rona, GPL-2.0-or-later per the source headers. The native module carries the license. The cropped device photograph by Tomasz Sienicki is CC BY-SA 3.0. Pet programs are user-supplied. [Pin and verification](checks/2026-11-28-tamagotchi.md). |
| Brick Game (optional private ARM64 build) | Uses the GameKing MAME subset with adapted BSD-3-Clause Holtek audio. The device illustration and sound mask values come from the CC0 BrickEmuPy project. The user supplies the program, melody and segment artwork at import. [Source pins](checks/2026-11-28-brick-game.md). |
| Microvision (optional private ARM64 build) | Uses the GameKing MAME subset, BSD-3-Clause Microvision driver and CC0-1.0 software list. Evan-Amos supplied the public-domain device photograph. The APK contains no test cartridge. [Pins and checks](checks/2026-11-28-microvision.md). |
| Standalone GameKing, Hartung, Epoch, Microvision and Brick Game (local debug source) | [Input manifest](../engines/gameking/portable/inputs.sha256) and [notices](../engines/gameking/portable/NOTICE.txt). Uses vrEmu6502 under MIT, GMaestro's GPL-2.0-or-later machine, BSD-3-Clause hardware and CPU code, and individually identified MAME sources. GPL-2.0-or-later code is used under GPLv3. The LCD cores use [BSD hardware references](../engines/gameking/portable/MICROVISION.txt), the CC0 Microvision software list, [individual HT1190 inputs](../engines/gameking/portable/BRICK.txt) and [LunaSVG, PlutoVG, stb and FreeType notices](../engines/gameking/portable/SEGMENTS.txt). Keep the separate [art credits](../engines/gameking/bridge/src/portable/assets/licenses/gameking-art.txt). The portable selection excludes the aggregate MAME core, other private art, firmware and games. The dual tester still contains the aggregate. [Link inputs and remaining verification](checks/2026-12-26-standalone-handhelds.md). |
| GameKing, Hartung Game Master and Epoch Game Pocket Computer (optional ARM64 private debug build) | Pinned libretro/MAME subset including the GM-218/GM-220 driver by Peter Trauner and AJR and the Game Master driver (GPL-2.0-or-later) by Peter Trauner and hap. The Epoch driver by Wilbert Pol and hap is BSD-3-Clause. Upstream COPYING specifies GPL version 2 for MAME as a whole. The native build includes upstream notices and license texts. The launcher sticker derives from Sickertus’s CC BY-SA 3.0 photograph. Achitchcock supplied the Game Master photograph under CC BY-SA 4.0. The Epoch sticker uses Evan-Amos’s public-domain photograph. Firmware and cartridges are supplied separately. [Build and sources](../engines/gameking/README.md). |
| Gamate (optional ARM64 debug integration) | Unmodified [floooh/chips 6502 and AY core](https://github.com/floooh/chips/tree/7ef8776f637a6424ac615da64de6b968b06de791), zlib. LCD and cartridge behavior adapted from the [MAME drivers](https://github.com/mamedev/mame/tree/ce8812e6a1dcafc97fbafc6d48b0c8184984845f/src/mame/bitcorp), BSD-3-Clause for LCD and cartridge, GPL-2.0-or-later for the board driver. The platform sticker derives from Miguel Durán’s CC BY-SA 2.5 photograph. [Packaged notices](../engines/gamate/bridge/src/main/assets/licenses). AbyssME supplies its own [GPL-3.0-only cartridge bootstrap](../engines/gamate/boot/cartridge.s). Its text renderer uses [public-domain font8x8 glyphs](https://github.com/dhepper/font8x8/tree/8e279d2d864e79128e96188a6b9526cfa3fbfef9). Games and optional factory firmware are user-supplied. |
| Ruffle (optional Flash Lite debug integration) | [Ruffle 0.8.0 source](https://github.com/ruffle-rs/ruffle/tree/cd4cb8f45f144d5a9209f496ee09b60ad136b5b3), MIT or Apache-2.0. The build uses the integrity-checked self-hosted npm package, its license texts and the [upstream dependency notices and photograph credit](../engines/flash/bridge/src/main/assets/licenses). |
| Dragonfruit (optional Cybiko ARM64 debug integration) | [Pinned H8 and Cybiko core](https://github.com/SovGVD/Dragonfruit-JC4827W543-esp32/tree/f142c9287f156b559de8d98b0030d2432b938e48), MIT, with upstream MAME and ReBiko notices. The CyOS archive and DataFlash format references come from [cybiko-web-emulator](https://github.com/SovGVD/cybiko-web-emulator/tree/ee1f2bcc9c7f541863c5da333cb802a32a3b5676), MIT. The Classic device photograph is CC BY 2.5. [Packaged notices](../engines/cybiko/bridge/src/main/assets/licenses). The app does not bundle boot ROMs, CyOS or games. |
| GP32 standalone candidate (local debug source) | [MIT SkyEmu interpreter](../engines/arm/sky/prepare.py), GPL-3.0-only AbyssME adapters and [BSD-3-Clause hardware references](../engines/gp32/portable/NOTICE.txt). The optional selection excludes GP32emu. Keep the existing CC BY-SA 3.0 illustration, its credit and the compiled notice with the matching input and source trees. No guest image is supplied. [Evidence and limits](checks/2026-12-26-gp32-portable.md). |
| GP32emu (optional ARM64 debug integration) | [Pinned upstream revision](https://github.com/gameblabla/gp32emu/tree/6e5091f115fb1976f128a9696f59b2e421eb62b0). The core metadata lists BSD-3-Clause and MIT. The interpreter build links the ARM/SoC core, card and package loaders, ZIP/miniz, audio resampler, video effects and libretro glue. [Notices and sticker attribution](../engines/gp32/bridge/src/main/assets/licenses). No top-level license covers all linked units explicitly. Scope clarification remains open before public distribution. Firmware and games are user-supplied. |
| DingooEmu (optional ARM64 debug integration) | [0.3.0 upstream source](https://github.com/AloysHF/DingooEmu/tree/f57c9339e6021cd37c4bd694c14b0813a9b5ee72), BSD-3-Clause. The pinned Android binary includes Cranelift/Wasmtime support crates (Apache-2.0 with LLVM exception) and region (MIT). [Core and asset notices](../engines/dingoo/bridge/src/main/assets/licenses). |
| Experimental FSR 1.0 shaders | AMD FidelityFX-FSR `a21ffb8f6c13233ba336352bdff293894c706575`, MIT; GLES2 EASU/RCAS adaptation, [provenance and modifications](EXPERIMENTAL_ENHANCEMENTS.md), [retained notice](../app/src/main/assets/licenses/FSR-MIT.txt) |
| xBRZ / CRT EasyMode shaders | Libretro GLSL `cba01a48b0974a1232bea68d999a7c21bc4c233e`; xBRZ has retained Hyllian MIT and Zenju GPLv3 notices, with an AbyssME two-pass adaptation preserving the single-pass reference and defaults. EasyMode is unchanged and declares GPL without a version, with GPLv3 selected under [section 14](https://www.gnu.org/licenses/gpl-3.0.en.html#section14). Original notices and [modification provenance](../app/src/main/assets/licenses/RETRO-SHADERS.txt) included; opt-in GLES2 integration for Java and Mophun |
| MicroEmulator portions | Existing Apache-2.0 alternative selected where the headers offer Apache/LGPL alternatives |
| Library UI icons | Seven Lucide icons at `7faf87628a1ad6175975bc595344337ce14a7db4`, ISC with retained Feather MIT notices for inherited icons; SVG converted to Android VectorDrawable with host palette tint. [Bundled notices](../app/src/main/assets/licenses/LUCIDE.txt) |

The root GPL scope does not remove Apache notices. The
[ASF compatibility explanation](https://www.apache.org/licenses/GPL-compatibility.html)
describes inclusion of Apache-2.0 code in a GPLv3 work. Filepicker's MPL-2.0
source remains MPL-2.0 and is additionally available under GPLv3 as part of this
larger work under MPL section 3.3; see the
[Mozilla FAQ](https://www.mozilla.org/en-US/MPL/2.0/FAQ/).

The platform launcher uses hardware illustrations derived from reference photographs. [Bundled credits](../app/src/main/assets/licenses/DEVICE-STICKERS.txt) identify each launcher illustration. The [design catalog](../design-concepts/platform-stickers/README.md) records the reference and attribution for each reserve sticker.

## Upstream Permission History

[Wolphun issue #1](https://github.com/jamisson2006/wolphun-a-Mophun-emulator/issues/1)
contains the author's positive response and GPLv3 clarification. The reply was
rechecked on 2026-10-13. We do **not** attribute an EPL linking exception or a
new license to that reply. Removing the EPL implementations, not stretching
the permission's wording, is the selected integration path.

## Dependency Materials

The multiplayer components described below are included in `0.6.0-beta.1`,
with their existing terms unchanged. "Unreleased" in the original checkpoint
descriptions below refers to their introduction before this release. The peer
corresponding-source archive is included inside the dependency source bundle;
Symbian sources remain a separate bundle. No games, firmware or credentials are
included. See [0.6 verification](releases/v0.6.0-beta.1-checks.md).

The multiplayer temporary-contact actor is a Java adaptation of the
owner's GPLv3 TrainerOS implementation at `d69e50dc`, not a Qt library linked into
Android. The adaptation retains a GPL-3.0-only source header and its protocol/
modification provenance in [MULTIPLAYER](MULTIPLAYER.md). It introduces no new
binary dependency, credentials, bundled service or license change.

The directory reader also adapts TrainerOS's directory/community flow
reviewed at `e7b24ba6`, with automatic admission, strict v2 product/capability
filtering and bounded Android lifecycle handling. It reuses public service IDs,
not bot credentials. [Directory provenance and limits](LOBBY_DIRECTORY.md) records
the separate GPLv3 shared-service extension. No Qt code is linked into Android.

The room workflow continues that GPL-3.0-only Java adaptation: host
admission, expiring invitations, incarnation fencing and generation-bound Ready.
It uses an isolated AbyssME message namespace, not TrainerOS cross-play. See
[room provenance, modifications and verification](LOBBY_ROOMS.md). The companion service rollout is recorded in the
[October 24 deployment checkpoint](FLUXER_PUBLIC_DIRECTORY_CHECKPOINT.md);
that record does not establish current live-service health.

The subsequent [room-contact integration](LOBBY_CONTACTS.md) also adapts the
TrainerOS manual-friend ownership boundary, with an Android asynchronous lease.
It has the same GPL-3.0-only scope and introduces no binary dependency.

The [virtual Java Bluetooth adapter](VIRTUAL_BLUETOOTH.md) is original
GPL-3.0-only code. It delegates from inherited Apache-2.0 JSR-82 wrappers without
removing their headers. Its first checkpoint introduced no transport dependency.

The [secure peer core](SECURE_PEER_TRANSPORT.md) adds
libdatachannel/libjuice (MPL-2.0), usrsctp (BSD-3-Clause), plog (MIT) and Mbed TLS
(Apache-2.0 selected from its dual license). Upstream source files are unmodified;
the original JNI/Java wrapper is GPL-3.0-only. Exact revisions, retained notices,
build configuration and the corresponding-source task are documented in
[engines/peer](../engines/peer/README.md). APK component license assets and the
additional source archive remain required for releases containing this core.

`tools/release-inventory.gradle` inventories the actual resolved release graph,
records artifact hashes and POM declarations, and collects available source JARs.
POM declarations alone are not a license audit: inherited/missing declarations,
native source and additional notices are reviewed separately. Release preparation
must include matching dependency materials, without commercial games, saved
games, signing keys or private diagnostics.

MobileFFmpeg's compact AAR is pinned to upstream commit
`963b4eea110250811f4f4fc7d59c1a86d9dd6b2c`; its hash and codec configuration match
the recorded upstream prebuilt. It uses LGPLv3-or-later, without GPL/nonfree
codec switches. The source bundle must include its source, build scripts and
native dependency provenance. This does not claim a bit-for-bit reproduction of
every upstream third-party binary.

The direct-MIDI/ADPCM bridge, released in 0.7.0 Beta 1, calls these existing pinned native
libraries; it introduces no replacement synthesizer, bank or prebuilt codec.
Public EAS/FFmpeg headers retain their Apache/LGPL notices and original contents,
except an original Android public-header configuration file. The original bridge
is GPL-3.0-only. [Header provenance and ABI requirements](../app/src/main/cpp/audio/README.md)
and `assets/licenses/AUDIO-BRIDGE.txt` identify the corresponding sources already
included in the dependency bundle. Inherited component terms remain unchanged.

APK assets retain full GPL, LGPL, Apache, MPL and component notices. Source and
build materials allow installing a modified version with a user's own signing
key. Maintainer signing keys are never shipped.

## Release Boundary

An updated LICENSE or a successful source build is not itself a published beta.
See [PROJECT_STATUS](PROJECT_STATUS.md) and the dated release report for the
actual distribution state, hashes and checks. New APKs belong in GitHub Releases,
not in the Git tree. GitHub Actions remains disabled.

EKA2L1 / Symbian / N-Gage was not included in 0.2.0-beta.1. The 0.3 combined
build uses `-PsymbianRelease=true`, curated upstream assets and matching pinned
dependency sources. The root GPL scope is unchanged. See the
[distribution inventory and sound-bank terms](../engines/symbian/DISTRIBUTION.md),
and PROJECT_STATUS for actual release availability. Original upstream SF2/HSB
banks, optional shader packs and Lua scripts are not shipped in the combined APK.
Games and firmware are not covered by AbyssME's license and must be supplied
separately.


## Early iPhone OS host

The Android ARM64 platform edition uses [touchHLE v0.3.0](https://github.com/touchHLE/touchHLE/releases/tag/v0.3.0). Its emulator source and local Rust changes use MPL-2.0. The complete upstream distribution includes GPL and other third-party components. The staging tool carries the upstream distribution license, SDL notice and guest library/font notices into the APK. The optional importer uses dd-plist 1.28 (MIT). The repository contains integration code and patches. Commercial IPA files and native release binaries stay local. The 0.8.0 Beta 1 source package includes the pinned engine, SDL and other native sources, and the GNU guest library source archives. See the [public platform selection](releases/v0.8.0-beta.1.md).

## Qualcomm BREW and Zeebo hosts

The private Android shelf builds its ARM64 runtime from Brew2Droid 1.1 and carries the upstream licenses, third-party and font notices. The RAR reader uses libarchive and unarr. The APK includes their license files and the unarr author credits. The HTC Smart sticker carries its photographer credit and CC BY-SA 3.0 notice. Game modules and accompanying resources are user-supplied. Build inputs and the local bitmap patch are listed in the [handset host instructions](../engines/brew/README.md).

The Zeebo shelf selects the console backend in the same pinned sources. Its sticker uses CrazySpy’s public-domain photograph. The Android bridge includes the [image credit](../engines/brew/assets/licenses/brew-art.txt).

## Standalone GamePark handhelds

The GP2X, Wiz and Caanoo debug alternative uses AbyssME GPL-3.0-only
implementations of the ARM program loader, Linux and SDL services, guest
devices, mixer and storage. The [five-file allowlist](../engines/gp2x/portable/prepare.py)
covers SkyEmu and stb at reviewed revisions. Their MIT notices and the
three existing device image credits accompany the library.
[Source and game provenance](checks/2026-12-29-gamepark-portable.md)
distinguishes local fixtures from redistributable inputs. This path does
not package QEMU, Linux, SDL, a vendor SDK, a game, a BIOS or a player card.

## Siemens and BenQ-Siemens standalone source option

The [input ledger](checks/2026-12-29-pmb-portable.md) and
[notice](../engines/pmb887x/portable/NOTICE.txt) record the four pinned
trees, separate QEMU executable, MIT board data, keymap and TOML license
files and the CC BY-SA 2.5 device adaptation. The GPL-3.0-only host and
parent communicate with the QEMU process. The file-backed ROM reader in
that process carries GPL-2.0-or-later terms. The builder omits the embedded
ROM tables, launcher profile and handset files. The player must provide
the authorized fullflash and matching boot and DSP companions.

The [builder record](checks/2026-12-30-pmb-integration.md) links the
installed Debian package versions to the staged libraries and notices.
It does not provide the Debian sources. Retain the exact packages,
matching source, modifications, build scripts and parent relink inputs.
Review the resolved dependencies and terms after an actual server link.
This option is confined to a separate debug target.

## Standalone Nokia Communicator

The [local debug candidate](checks/2026-12-30-geos-integration.md) uses the
[reviewed DOSBox selection](checks/2026-12-29-geos-portable.md#source-and-rights-review)
and original display, keyboard, storage, boot and application code. The
[notice](../engines/nokiageos/portable/NOTICE.txt) lists the GPL-2.0-or-later
DOSBox files, the individual libretro-common terms and LLVM runtime credits.
The generated notice appends the selected grant texts, acknowledgements
and GPLv3. Keep the modified files, manifests, source selection and build
recipe with the matching source. The tracked device sticker adapts
[textlad's photograph](https://commons.wikimedia.org/wiki/File:Nokia_Communicator_9000_Opened_01.jpg)
under CC BY 2.0. The optional standalone build excludes the previous
FreeDOS template, Syslinux MBR, mtools, vendor software, installed phone
disks and games. Targets and any DOS files come from the user. No release
or Android binary review is implied by the Linux checks.

## Standalone Nokia and Motorola applications

The optional debug players share the GamePark code and source allowlist.
The [Maemo and MeeGo player](checks/2026-12-29-nokia-linux.md) uses original
AbyssME ARM and SDL compatibility code under GPL-3.0-only and the MIT option
for stb. The [MotoEZX and MotoMAGX player](checks/2026-12-29-moto-portable.md)
also uses the pinned SkyEmu interpreter under MIT. Both rely on system zlib.
The [Nokia notice](../engines/gp2x/mobile/NOTICE.txt) credits N900 and N9
adaptations under CC BY-SA 4.0 and 3.0 respectively. The
[Motorola notice](../engines/gp2x/motorola-portable/NOTICE.txt) includes the
Z6 credit under CC BY-SA 2.5. The generated file appends the
[E6 credit](../engines/gp2x/bridge/src/main/assets/licenses/MotoEZX.txt)
under CC BY-SA 4.0. Each adaptation retains its corresponding license.
Player packages, saves, firmware, vendor libraries and the private guest
images are excluded. The public release selection has not changed.

## Original GP2X private host

The optional GP2X build stages a QEMU ARM system and its Alpine dependencies, a Linux guest and a Debian BusyBox binary. The build uses project-written GP2X device code. The kernel device driver is GPL-2.0-only. Before binary distribution, record the exact source and license for each staged binary and provide the corresponding sources and notices required for that build. The current check covers a private install. [Build inputs](../engines/gp2x/README.md)

The GP2X sticker adapts Kozuch’s photograph under CC BY-SA 3.0. The app includes the author, source, license and modification credit. Xump was downloaded separately from Retroguru for the device check. [Sticker credit](../engines/gp2x/bridge/src/main/assets/licenses/GP2X-device-art.txt) · [Game download](https://www.retroguru.com/xump/)

## GP2X Wiz private host

The private Wiz image adds the ARM loader, SDL 1.2 libraries, codecs and other shared objects staged from the GPH SDK and Wiz firmware. These have individual upstream licenses. The private build has no clearance for public distribution of the staged set. Games are installed separately from author downloads. The Wiz sticker uses vxv’s public domain photograph. [Image credit](../engines/gp2x/bridge/src/main/assets/licenses/Wiz-device-art.txt) · [Build inputs](../engines/gp2x/README.md)

## Caanoo private host

The private Caanoo overlay uses the loader, SDL and other shared libraries from GPH firmware 1.6.1. Redistribution clearance for the assembled overlay remains unverified. The game archive is a separate author download. The Caanoo sticker adapts Elvis untot’s photograph under CC BY-SA 3.0. [Image credit](../engines/gp2x/bridge/src/main/assets/licenses/Caanoo-device-art.txt)

## GVM / GNEX

The ARM64 build packages Reunion’s MIT emulator worker with the GPL-2.0 Unicorn.js engine. It exchanges serialized commands, complete frames, save records and encoded media with the presentation context. The Apache-2.0 SMAF renderer loads only in that presentation context. The release supplement includes upstream inputs, the Unicorn.js and Unicorn Engine sources, WebAssembly monitor source and the SMAF renderer sources and patches. The user supplies Kingston firmware, games and any optional Swerve module separately. The upstream provenance record identifies corresponding source revisions and modifications. The preparation script records the Android keypad and WebView compatibility adaptations. [Upstream component notices](https://github.com/ALEXGREENCH/KPEX100-Reunion/blob/fa0e366ddbd57c60e2875f4967e7195febabffcd/THIRD_PARTY.md) · [Build inputs](../engines/gnex/README.md)

## Samsung bada native OSP option (local debug source)

The optional standalone path uses the [GPLv3 bada-hle release](https://github.com/mariotaku/bada-hle/pull/2), 0BSD Dynarmic, Boost and the pinned supporting libraries. The Wave sticker retains CC BY-SA 3.0. The [component review](checks/2026-12-26-bada-osp.md) identifies selected files, changes, license texts, excluded code, source inputs and outstanding checks. This path takes no Badanaut source, vendor runtime or SDK binary. The separate two-engine tester still has the private Marmalade dependencies.

## Samsung bada Marmalade (private ARM64 build)

The adapter uses VectorVita's MIT host, Android builds of CPython, Unicorn and Capstone, miniaudio, and the existing libarchive/unarr importer. The private staging step collects the packaged library notices. The Wave sticker retains its CC BY-SA 3.0 attribution. Game packages remain user-supplied. Public binary distribution of this combination remains unreviewed. [Build inputs](../engines/bada/README.md) · [Sticker credit](../design-concepts/platform-stickers/README.md)

The [November Badanaut assessment](checks/2026-11-30-badanaut.md#integration-decision) predates the new upstream GPLv3 grant and [maintainer response](https://github.com/j92580498-max/Badanaut/issues/24#issuecomment-7735116563). The Badanaut launcher and its third-party components have separate terms. Neither is used in the Marmalade build.

## Danger Hiptop / Sidekick

The private shelf uses AbyssME's GPL-3.0-only Android host, package reader and handset ABI adapter. Its separate system pack is built locally from the pinned Re:Danger websim host, Danger SDK libraries/link maps and provisioned Java runtime. Danger's SDK and archived software have separate terms. Upstream host redistribution and binary provenance remain unresolved. The public source and APK packaging exclude the system pack and games. See the [component and input inventory](checks/2026-11-30-hiptop.md).

## Pimoroni PicoSystem

The alternative [portable build](../engines/picosystem/portable/build.sh) uses the [pico-emulator MIT grant](https://github.com/danish9661/pico-emulator/blob/b83786f856eafee9158300234145747169643dec/LICENSE), a local patch, an original vector sticker and the GPL-3.0-only AbyssME adapter. Its Android build script stages the upstream grant and [notice](../engines/picosystem/portable/NOTICE.txt) separately from the RP2040 guest and its source archive. The candidate has [host tests](checks/2026-12-26-board-runtimes.md) only. It has no public build selection.

The default private ARM64 build uses a separately supplied DERP core. A project-wide redistribution grant for the tested revision remains unverified. The public build excludes the core. The combined tester supplies the separate, source-built RP2040 guest ROM described above. Users supply the game UF2 and can override the boot ROM. [Adapter and component revisions](../engines/picosystem/README.md)

## SnowFish / STEP

The optional private module uses the BSD-3-Clause SnowFishEmu core with an AbyssME compatibility patch. The Unifont Rust wrapper is MIT. The font data, archive codecs, transitive dependencies and emulator artwork require a full binary-distribution review. Games are user-supplied. [Module and locked build inputs](../engines/snowfish/README.md)

## Mythroad / Sky-Mobi MRP

The private build uses the standalone MIT-licensed [SkyEngine core](https://github.com/open-skyengine/skyengine-v2/tree/d91245b4c2743dbe539908d4912067f64377b62f). Its notice accompanies the adapter. The binary dependency inventory and separate rights to the upstream UC2 fonts require review before public distribution. Original games and optional plug-ins are supplied at import. [Private build inputs](../engines/mythroad/README.md)

## Coolbar / CBE

The private module links the BSD-3-Clause CoolbarEmu v0.2.0 ARM64 core. Its notice accompanies the adapter. The core uses armv4t_emu, Symphonia, Unifont, image decoding and serialization dependencies. The release binary's transitive notices and embedded font terms still require reconciliation before public APK distribution. The launcher uses a generated handset illustration. Original CBE games are imported separately. [Source revision and build recipe](../engines/coolbar/README.md)

## In-Fusio ExEn

The optional [independent ExEn player](checks/2026-12-29-exen-runtime.md) builds the repository's GPL-3.0-only C++ sources with Android system zlib and AAudio. The isolated ARM64 debug recipe excludes Handyplay and the simulator, framework, EEPROM, fonts and games. Players supply their own files. See the [notice and artwork attribution](../engines/exen/portable/notice.txt) and the [input provenance record](checks/2026-12-29-exen-runtime.md#inputs-and-scope). There is no change to the public package in this work.

The public RC 11 ARM64 package and private module use the [Handyplay VM at 460b1493](https://github.com/mohamedahmed166e/my-mre-emulator/tree/460b149302e9a52523bc314a37efabbee9f3d666) with the [AbyssME modifications and build instructions](../engines/exen/README.md). Its AGPLv3 text is packaged under `assets/licenses/exen/`. The modified VM uses AGPLv3 and the Android frontend uses GPLv3. Preserve both licenses and the corresponding source for any future distribution. Framework and font bytes are read from the owner's simulator at runtime. The game and simulator are external inputs.

The [offline source path](../engines/exen/prepare_sources.py) checks the prior public source tarball and the selected VM inputs. [Platform restoration](checks/2026-12-26-platform-restoration.md) keeps the audio fix from RC 11. The [independent host prototype](checks/2026-12-27-platform-handoff.md) for [#161](https://github.com/EriArk/JavaEmulator/issues/161) stays outside the Android build. Keep the simulator, game, EEPROM and extracted data outside the repository and distribution.

[ExEn Reloaded](https://github.com/zdiemer/exen-reloaded) was tested as a separate executable and is outside the APK. The [upstream request](https://github.com/zdiemer/exen-reloaded/issues/54) asks about permission to integrate that backend.

## Wenquxing NC1020

The optional private ARM64 module builds [WQXEmu](https://github.com/AloysHF/WQXEmu/tree/285211bb4fe1e9a23e16c49d06151012c7de7628) under GPL-3.0-or-later. The source patches, dependency lock and Android host are in the [build directory](../engines/wqx/README.md). The APK includes the upstream notice and generated dependency notices. Players supply the NC1020 ROM and flash image separately.

## LavaX

The optional private ARM64 module builds [LavaXEmu](https://github.com/AloysHF/LavaXEmu/tree/14d4295101c68be1db6abd7188d4c9aa02b15885) from pinned GPL-2.0-or-later source, using GPLv3 with the Android host. The upstream reference VM image is omitted. The build creates replacement glyph tables from GNU Unifont and Fusion Pixel. The module includes their notices, the upstream keyboard/icon notice and license texts for the resolved Rust dependencies. Games are user inputs. [Build inputs and notices](../engines/lavax/README.md)

## Letcool N350JP / SPMP8000

The private ARM64 adapter builds the pinned BSD-3-Clause SPMP8000Emu source with local patches. Its notice is packaged in the optional module. The fallback ASCII glyphs use Daniel Hepper’s public-domain [font8x8 basic table](https://github.com/dhepper/font8x8/blob/master/font8x8_basic.h), credited in the source patch. Games and the optional firmware instrument bank are user inputs. The shelf illustration was generated using the handheld as a reference. See the [source and build recipe](../engines/spmp8000/README.md).

### Revised public Beta 2 (build 329)

Mythroad uses a source build of the pinned SkyEngine FFI, the locked dependency
sources and two generated GNU Unifont tables. Newton uses source-built Einstein
and SDL, an original Android support layer, and a reduced ROM extension. The
APK carries the component notices and photo attribution. The two build recipes
and the release source supplement identify the exact sources and modifications.
[Mythroad](../engines/mythroad/README.md) · [Newton](../engines/newton/README.md)

## December 4 public ARM64 additions

The Beta 5 source release selects BBKEmu and WQXEmu (GPL-3.0-or-later), Firebird (GPLv3), emuCasioCalc (MIT with separate font notices), Dorado (.NET and XNA runtime notices), the existing Ruffle player, and original BlackBerry WebWorks and Explorer adapters. The matching native source supplement includes the Rust dependency archives, Firebird and gif-h, calculator sources and fonts, and the added Maven sources. The Android source ZIP contains the integrations, patches and build recipes. Firmware, dictionaries and commercial games are user imports. The [release notes](releases/v0.9.0-beta.5.md) describe supported formats.

## Unreleased Archive game packages

The offline catalogue contains the unmodified [Sudoku J2ME 0.1 JAR and its original MIT notice](../test-games/sudoku-j2me/README.md). [Pocket Lights](../archive/games/pocket-lights) is original MIT-licensed KaiOS homebrew. Its ZIP contains its source and notice and can be rebuilt with the accompanying Python script. The catalogue records each exact artifact digest and license text. The signed firmware inventory describes assets already reviewed for their respective engines. An inventory record grants no new rights to redistribute an engine, firmware or user override. [Package review and signing](../archive/packages/README.md)
