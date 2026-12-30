# GamePark GP32 on Android

Choose the GamePark GP32 sticker in the platform launcher, then use **Add game** in its library tab.

- For a retail SmartMedia game, import the console BIOS (`.bin`) and the card image (`.smc`). Both can be imported directly from single-image ZIPs. Open the game card, then select **Play** in the stock BIOS. The most recently imported firmware becomes the default. Open the firmware's own library card to boot it independently.
- Homebrew can be imported as an FXE executable or a GP Manager FPK package. A ZIP with a single FXE and supporting files retains the files with their guest paths. Direct boot without a BIOS works with some homebrew. An extracted retail game directory alone lacks the original card layout.
- The touch deck, physical controller mappings, graphics profiles and game area use the common handheld settings. The in-game menu has **Save state** and **Load state**. When the guest writes to SmartMedia, the emulator keeps a writable card for that game and preserves the imported image.

## Homebrew save card in the local portable build

For a GXB or compatible raw FXE that needs writable media, open its
library card and choose **More → Create SmartMedia card**. Review the
game name and confirm to create an empty 4 MB card just for this game.
Start the game to use it. Ordinary launch leaves this choice to you.

The action needs accessible storage and an empty save directory. It
stays hidden when a card, checkpoint or other save already exists.
Keep your existing progress. The action cannot replace it or add a
card to an existing checkpoint. No BIOS or game is included.
[Setup checks](../../docs/checks/2026-12-30-gp32-setup.md).

## Optional ARM64 debug build

On the Android builder with the NDK installed, run:

```sh
git clone https://github.com/gameblabla/gp32emu.git /path/to/gp32emu
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
bash engines/gp32/build-native.sh /path/to/gp32emu
bash gradlew -Pgp32Probe=true :app:assembleFdroidDebug
```

The build script extracts the pinned revision into the local build directory and links the portable ARM interpreter and libretro frontend to the Android handheld host. The user supplies firmware and games. See the [device checks](../../docs/checks/2026-11-20-gp32.md) and [licensing record](../../docs/LICENSING.md).

## Standalone debug core

The [standalone implementation](portable/) uses the MIT SkyEmu ARM interpreter and an AbyssME S3C2400 board. It supports firmware boot, 4–128 MiB SmartMedia images with 512+16 byte pages, and direct boot of standalone raw GXB homebrew. A single-file ZIP is accepted. A raw executable named `.fxe` is also accepted. Packaged FXE/FPK applications, extracted directories and flat FAT card images still need other software. The card path boots the user's own firmware. Neither this project nor the build downloads BIOS or card images.

A Linux host with a C11 compiler, Python 3 and zlib development files can run the generated test programs.

```sh
bash engines/gp32/portable/build.sh host
python3 tools/gp32-probe/test.py
# Optional, with the two unmodified homebrew files listed in the check record
python3 tools/gp32-probe/test.py --external /path/to/fw.bin /path/to/yAnl.gxb
```

[prepare.py](../arm/sky/prepare.py) fetches only the two pinned SkyEmu files. Set `ABYSSME_SKYEMU_SOURCES` to an existing root with `src/arm7.h` and `LICENSE` for an offline build. Keep the verified two-file tree in `build/gp32-portable/sources` for source delivery. Retain the [notice](portable/NOTICE.txt), the SkyEmu license, the GP32 artwork credit and the project sources.

For a separate debug test on the build server use NDK 28.2.13676358 and run the following steps in the standard remote build process. Keep the existing combined package ID and signing key on Retroid.

```sh
bash engines/gp32/portable/build.sh android
bash gradlew -Pgp32Probe=true -Pgp32Core=portable :app:assembleFdroidDebug
```

The selected core uses `slot.gp32portable`. It leaves `slot.gp32st` available to the default `gp32emu` build. On first card use the new core reads a compatible existing `card.smc` if present. Changes go to `card.portable.smc` in the same game directory. Once this file exists the two copies evolve independently. Back up both before switching cores. A state saved against a different firmware or card revision is refused. See [host evidence and remaining device checks](../../docs/checks/2026-12-26-gp32-portable.md).
