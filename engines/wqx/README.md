# Wenquxing NC1020

This ARM64 development module runs native dictionary software from an NC1020 NOR flash image. Enable it with `-PwqxProbe=true` after staging both native libraries. The launcher uses shelf 77. The ROM, flash image and guest software are supplied by the player.

## Build

Use the project Android build server with Rust, the Android ARM64 target, Cargo, Python and the configured Android NDK. The build reads the pinned revision from a [WQXEmu checkout](https://github.com/AloysHF/WQXEmu/tree/285211bb4fe1e9a23e16c49d06151012c7de7628). It applies the NC1020 runtime patches and uses the checked-in dependency lock.

```sh
bash engines/wqx/build-core.sh /path/to/WQXEmu /tmp/wqx-build
bash engines/wqx/build-native.sh /tmp/wqx-build/libwqxemu.so
```

## Playing

In the Wenquxing library, use **Install system files** to select the 24 MiB NC1020 ROM or a ZIP containing `obj_lu.bin`. Use **Add games** for a 1 MiB `.fls` image or a ZIP containing flash images. A library card represents the full image. Its software appears in the dictionary’s menus. A second image gets its own storage. Reimporting the same bytes keeps the existing card and checkpoints.

**Games** opens the firmware games menu. **Apps** opens installed flash software. Use Enter to choose an item and Esc to go back. The in-game **More → NC1020 keyboard** provides text input and twelve function keys. Save state and Load state include the CPU, memory mapping, LCD, clock and writable flash.

The runtime license and dependency notices ship with the optional module. [Integration evidence](../../docs/checks/2026-12-04-wqx.md)
