# Platform work paused, 27 December 2026

**Local working tree on main.** No new APK, signing, publication or Retroid installation. The builder and Retroid were unavailable. Release state and hardware were not rechecked on 27 December. Keep the existing public and private defaults.

## Independent ExEn host prototype

[C++20 implementation](../../engines/exen/portable/) and [host tests](../../tools/exen-probe/) for [#161](https://github.com/EriArk/JavaEmulator/issues/161). Format references are the [container description](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/FORMAT.md) and [class, instruction, codec and native API notes](https://github.com/zdiemer/exen-reloaded/tree/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/re). The [three external fixture hashes](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/vendor/gensimu/PROVENANCE.md) matched. The simulator was read as data. Its framework and font stay external.

The [smoke test](../../tools/exen-probe/smoke.cpp) used GCC, zlib and the external simulator directory. Crazy Cobra loaded 54 framework and nine game classes. The initial LCD and melody data were present. A simulated 5 key changed the screen. A 242,527-byte checkpoint restored identically and reproduced the next tick. A changed checksum was rejected without changing live state. This covers the VM at event boundaries. It does not cover generated sound, Android, file persistence, previous VM snapshots or complete gameplay.

To resume, repeat the same host test with a private fixture directory containing `gensimu.exe`, `flash/download1.exn` and `flash/eeprom.dat`.

```sh
c++ -std=c++20 -O0 -Iengines/exen/portable engines/exen/portable/*.cpp \
  tools/exen-probe/smoke.cpp -lz -o build/exen-smoke
build/exen-smoke /path/to/private/simulator
```

The longer diagnostic run sent 5 down at steps 10 and 34 and released at 13. The next transition stopped at native 101. Implement and test DialogBox line wrapping and rendering (101 and 102) before advancing the fixture. Review the unfinished per-file tests. Keep the current Handyplay frontend and saves untouched. No Android selection or distribution path uses the prototype.

## Board regression to investigate

[RC 11 ARM64 packaging diagnosis and controlled worker checks](2026-12-26-board-runtimes.md). Five importer tests passed. The Java validator and Wasm loader agreed on 19 UF2 cases. Direct and ZIP imports kept the same ID for each Formula 1 edition.

On desktop Linux the staged browser files ran with a local prompt adapter and muted audio output. Both boards reached the race, generated changing PCM and paused and resumed. A longer Color run stopped updating after 328 frames at 60 points. PCM continued and no score sector arrived before the 20-minute cutoff. A second ESPboy run stayed on the starting display despite scripted keys. It was stopped early. Recheck guest timing and key delivery under load before claiming a browser save round trip. The earlier deterministic Node score restores still stand. The exact cause of the browser behavior remains open.

## Repeated packaging checks

- [Public inputs](2026-12-26-platform-restoration.md) matched all 2,484 files and 1,766 source entries when replayed from 14 pinned archives. The final PowerShell launcher passed 20 command-line and 76 batch cases on Linux with offline stubs. Windows and real SSH were not exercised.
- The [five-module host rehearsal](2026-12-26-portable-packaging.md) rebuilt from the 123-source kit with three guest inputs and re-exported identical source bytes. The trimmed Dynarmic graph matched 131 ARM64 and 164 host commands in the configuration comparison. The Linux JNI build compiled 165 units and exported six methods. The [bada checks](2026-12-26-bada-osp.md) repeated four probe tests and five Java tests in each of three selections. The direct and JNI BadaDoom runs matched the reference frames and preserved the same 25,350-byte save through reload.
- Android compilation, signed package and source inspection, physical controls, audio, shared Show FPS, existing library and save checks on Retroid remain open. Do not enable these development configurations in a release based on the host results.
