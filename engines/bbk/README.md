# BBK A-Series

Shelf 76 runs BBK native GAM games on the A4980 or A4988 using BBKEmu. Enable it in a combined ARM64 development build with `-PbbkProbe=true`. The app chooses BBK or Gamate for a loose GAM file by its header. From the BBK shelf, add a GAM or a ZIP containing a game. In the library menu, open **Install system files**, select the model and import its pair of 2 MiB images. A4980 uses `8.BIN` and `E.BIN`. The A4988 font and OS can also be named `4988.font` and `0E00.DAT`. Both loose files and single-model ZIPs are accepted. Installing a complete pair selects that model. Game checkpoints and writable runtime data are separate for each title and model.

## Server build

Use a checkout of [BBKEmu](https://github.com/AloysHF/BBKEmu/tree/f478c3d829059ef6d3c27c812da4abf5826abe1b), the Android NDK and Rust's `aarch64-linux-android` target. From the AbyssME root run:

```sh
bash engines/bbk/build-core.sh /path/to/BBKEmu build/bbk/core
bash engines/bbk/build-native.sh build/bbk/core/libbbkemu.so
```

The build pins the Rust dependency graph, fixes the upstream libretro variable command numbers and stages the dependency notices. Firmware and games are user imports. [Tested titles and limitations](../../docs/checks/2026-12-03-bbk-wqx.md)
