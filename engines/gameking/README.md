# TimeTop GameKing, Hartung Game Master, Epoch Game Pocket Computer, Microvision and Brick Game

The optional ARM64 F-Droid debug integration runs the GM-218 and GM-220 in the GameKing tab. Add the matching BIOS through the normal import action. Opening a BIOS card starts its built-in software. A cartridge can be a raw BIN, a GK file or an individual game ZIP. To index a collection containing game ZIPs, extract the outer archive into a folder and add that folder to the library. The GM-218 and GM-220 firmware files can coexist.

The cartridge header selects the color model. Installed files, per-game profiles, save states and firmware are included by the shared handheld backup system. The launcher uses the common virtual controls, physical mappings, graphics settings, game area and artwork capture. The default private core uses the libretro interface for input and checkpoints. Each title has its own state directory.

## Hartung Game Master

The same build adds a separate Game Master tile and library. Import `gmaster.zip` or the 4 KiB MCU ROM `d78c11agf_e19.u1` once. Open an individual game ZIP, raw BIN, ROM or GM cartridge. For a collection distributed as a 7z archive of game ZIPs, unpack the outer archive first. The original 61 × 64 display, D-pad, A, B, Start and Select use the common handheld settings. The global two-button profile is available for physical controller mapping. The library captures game artwork from the running screen and keeps a separate save-state slot for each cartridge. [Retroid check](../../docs/checks/2026-11-22-hartung.md).

## Epoch Game Pocket Computer

Import `gamepock.zip` or `egpcboot.bin` once. Opening its library card runs the built-in graphics editor and sliding puzzle without a cartridge. Import cartridge BIN, ROM or EGPC files, or an individual game ZIP. A cartridge uses the installed system ROM and its own profile and save-state directory. The touch layout and physical mapping editor expose the D-pad, four numbered buttons, Select and Start. The global profile editor includes the Epoch button set. [Retroid verification](../../docs/checks/2026-11-22-epoch.md).

## Standalone core candidate

For an isolated ARM64 debug build on the Linux builder with NDK r28c, set `ANDROID_NDK_HOME`.
The Brick and Tiger LCD renderer needs the unmodified component ZIP from the
[locked Symbian source bundle](../symbian/source-lock.json). Use either
`LUNASVG_ARCHIVE` as below or the complete offline input tree.

```sh
export LUNASVG_ARCHIVE="$SYMBIAN_BUNDLE/27-src_external_lunasvg.zip"
bash engines/gameking/portable/build.sh android
bash gradlew -PgamekingProbe=true -PgamekingCore=portable :app:assembleFdroidDebug
```

Use the [maintainer workflow](../../docs/REMOTE_BUILDS.md) for APKs. The commands above describe the module preparation and Gradle selector. The [input list](portable/inputs.sha256) and [generator](portable/prepare.py) pin all 24 inputs. For an offline build set `ABYSSME_POCKET_SOURCES` to the extracted `portable/gameking` directory or a verified copy of `build/gameking-portable/sources`. It must include the LunaSVG ZIP. The standalone selection includes one ARM64 library, its notices, the CC0 Microvision list, the V.Smile cartridge CRC list and nine [credited stickers](bridge/src/portable/assets/licenses/gameking-art.txt). The old MAME staging root is unused.

| `gamekingCore` | Debug selection |
| --- | --- |
| `mame` (default) | Existing private MAME group, Ball support and TamaLIB. |
| `portable` | GameKing (both models), Hartung Game Master, Epoch, Microvision, Brick Game, Tiger LCD, Tiger R-Zone, Tiger Game.com, experimental V.Smile Pocket and Leapster (both generations). |
| `both` | Prepare both sets of libraries. V.Smile and Leapster use the standalone core only when the title has a portable slot for the selected model. On the preceding eight shelves a title with only a previous MAME slot stays on MAME. Other sessions on those eight shelves use the standalone core. All other machines retain their existing cores. |

The old per-title `slot.gamekingstate` requires MAME. A portable-only session preserves that file and uses `slot.pocketstate` in the same data directory. Loading checks the format, model, firmware, cartridge and state checksum. Both files can coexist. Back up the library before testing an upgrade.

[Host test instructions](../../tools/gameking-probe/README.md) · [Input review, evidence and device gaps](../../docs/checks/2026-12-26-standalone-handhelds.md). Microvision, Brick Game and all three Tiger importers are shared by the two implementations. The [standalone Tiger checks](../../docs/checks/2026-12-29-tiger-portable.md) cover generated programs only. The optional Tiger LCD background is fitted to the screen without executing the layout file. The historical Retroid results below cover the original test build.

## Milton Bradley Microvision

The same optional module runs the cartridge MCU and 16 × 16 display without a console BIOS. Import an individual cartridge ZIP or raw image. The supplied Super Blockbuster archive uses labeled Speed and Go controls and a rotary paddle. [Import formats, source pins and device verification](../../docs/checks/2026-11-28-microvision.md).

## Brick Game

Import the complete E-23 Plus Mark II set from the Brick Game shelf. Its program, melody ROM and LCD artwork supply everything needed to play. The build script backports Holtek audio support and applies the E-23 melody and noise settings. [Device verification and sources](../../docs/checks/2026-11-28-brick-game.md).

## Tamagotchi P1 / P2

The same optional build packages a separate TamaLIB-based native library for the two original pets. Import either generation’s program, or a ROM ZIP. Each pet persists independently. To enable Android care notifications for a pet, open **Game menu → More → Turn on pet alerts**. [Implementation and Retroid checks](../../docs/checks/2026-11-28-tamagotchi.md).

## Legacy MAME build

Start with libretro/mame at commit `5f5a07748ce5c239c4118463ce8e6473743d4859`. Rebuild the native libraries when updating an older GameKing checkout. The MAME subset includes drivers for GameKing, Game Master, Epoch Game Pocket Computer, Microvision, Brick Game and the SM5xx handhelds. The Game & Watch shelf uses the SM5A driver for [original Ball](../../docs/checks/2026-11-28-ball.md). The libretro core uses the software renderer. The native build needs GNU Make, Python 3, the host tools required by MAME and the Android NDK (validated with r28c on Linux).

```sh
git -C /path/to/mame checkout 5f5a07748ce5c239c4118463ce8e6473743d4859
engines/gameking/build-native.sh /path/to/mame
./gradlew -PgamekingProbe=true :app:assembleFdroidDebug
```

The native build copies upstream COPYING and legal texts into the APK. The source checkout, user firmware, games and compiled libraries stay outside Git. The GameKing driver flags imperfect sound on GM-218 and GM-220. [Pinned source and terms](https://github.com/libretro/mame/tree/5f5a07748ce5c239c4118463ce8e6473743d4859) · [GameKing driver](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/handheld/gameking.cpp) · [Game Master driver](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/handheld/gmaster.cpp) · [Epoch driver](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/epoch/gamepock.cpp) · [Sticker attribution](bridge/src/main/assets/licenses/gameking-art.txt).

## Tiger LCD

The Tiger LCD shelf recognizes the three regions of Batman: The Animated Series (Tiger 72-505, `tbatmana`) inside a ZIP. Import the ROM ZIP with **Add games**. To add the printed city behind the LCD segments, choose **Install system files** on the Tiger LCD shelf and select the separate artwork ZIP containing `bg.jpg` and `default.lay`. The original controls, reversible checkpoints and game previews use the shared handheld frontend. [Retroid check](../../docs/checks/2026-11-28-tiger-lcd.md).

## Tiger R-Zone

Choose **Add games** on the R-Zone shelf and select a cartridge ZIP. Toshinden and Indy 500 use a program and an LCD segment SVG. Batman Forever also needs its cartridge melody. The built-in HeadGear layout supplies the red backlight. The four face buttons map to A, B, C and D. Start, Select, Pause, Sound and both power buttons are available in the touch deck and controller mapper. [Retroid cartridge check](../../docs/checks/2026-11-28-rzone.md).

## Tiger Game.com

Choose **Install system files** for the original Game.com's 4 KiB `internal.bin` and 256 KiB `external.bin`, individually or together in a ZIP. A new library card opens the built-in applications. Use **Add games** for loose BIN or TGC cartridges, cartridge ZIPs, or a ZIP collection with individual cartridge ZIPs inside. A collection can install the firmware and games together. The library extracts each available cartridge label for the game list.

With `gamekingCore=portable`, the [SM8521 adapter](portable/gamecom.cpp) uses the original Game.com files and the same installed cards. It saves 8 KiB of battery memory in `gamecom.sram` next to `slot.pocketstate`. A second cartridge selects `pairs/<second-card-id>/` inside the first card's data directory. Removing that cartridge returns to the first card's own files. No MAME state or NVRAM is converted. The [standalone checks](../../docs/checks/2026-12-29-gamecom-portable.md) use generated programs.

Open a cartridge, then select **Cartridge** on the firmware desktop. For two games, open **Game menu → More → Cartridge slot 2**, choose another installed cartridge and select it on the original firmware screen. Choose **Empty slot** to return to the single-cartridge game and its checkpoint. Each cartridge pairing keeps separate state. The common controls page supports hardware button mapping and controller touch zones. [Retroid check](../../docs/checks/2026-11-28-gamecom.md).

## V.Smile Pocket

The [standalone unSP and SPG2xx implementation](portable/vsmile/) is experimental.
The [Linux host checks](../../docs/checks/2026-12-29-vsmile-portable.md) use original
generated programs. Compatibility with player firmware and games is unknown.
An unsupported instruction stops the session and reports its word address and opcode.
The earlier Retroid result below covers the private MAME core.

Use the V.Smile Pocket shelf to add a cartridge BIN, U1, U3, VSMILE or ZIP. Its system file action accepts the V.Smile 1.00, 1.02 and 1.03 firmware and recognizes the byte-swapped 1.03 dump. If several revisions are installed, the runtime selects the newest supported revision. The common game menu provides controller mapping, touch layout, display settings and a checkpoint for each game. [Retroid check](../../docs/checks/2026-11-29-vsmile.md)

## LeapFrog Leapster

The [standalone board](portable/leapster/) and [Linux checks](../../docs/checks/2026-12-29-leapster-portable.md)
use generated diagnostics. This option reuses the same model selector,
game library and firmware storage. It has no bundled console firmware.
Real software, calibration and performance still need verification.

The optional combined ARM64 build runs original Leapster cartridges from raw BIN files or individual game ZIPs. Install the original console BIOS once through the Leapster shelf. At first boot tap the five targets to calibrate the stylus. Exiting the game saves console settings for the next cartridge. Each game retains its own cartridge EEPROM and checkpoint. The common controls page provides A, B, the D-pad, Pause, Hint, Home, physical remapping and controller touch zones.

Leapster 2 uses the same shelf and cartridges. Import a BIOS BIN or ZIP through the shelf and use **Game menu → More → Console model** to select the hardware for each game. A new Leapster 2 comes with virtual-panel calibration. The model selection persists and each game keeps separate checkpoints for each model. [Leapster 2 checks](../../docs/checks/2026-11-29-leapster2.md)

The native patch backports Alice Shelton and David Haywood’s Leapster driver, cartridge bus, sound and ARC CPU changes from MAME. Local changes connect the Android stylus, allow factory calibration on a blank system, select the EEPROM board for raw images and adapt LCD configuration to the pinned libretro core. Upstream license and copyright headers are retained. [Upstream revision](https://github.com/mamedev/mame/tree/b3e964c2f12e78b6ab250a69f21bca74beec4f3a) · [Retroid check](../../docs/checks/2026-11-29-leapster.md)
