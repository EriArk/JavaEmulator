# OpenPandora and companion media checks, December 4, 2026

## Raptor on a Linux PC

The supplied `Raptor_orig_v3.pnd` (SHA-256 `3cd37eace1a2368763acca59cf9a71647a43860903f62858fd6aced73e599450`) contains a SquashFS, PXML, an ARMv7 executable and the original game data. PXML identifies Farox's Pandora port of *Raptor: Call of the Shadows* as 1.2.0 build 3. The launcher selects Pandora's omapdss SDL driver. The host test used the extracted executable and assets with AbyssME's SDL driver inside its ARM Linux guest on an x86-64 PC.

A user-mode QEMU probe stopped with SIGBUS at an unaligned address during the intro. The full-system probe used the project's phone kernel, BusyBox and ARM libraries on QEMU's virt board with guest alignment fixups enabled. The game played its intro and reached a scrolling flight scene. Keyboard events were injected, including the game's demo shortcut. The capture establishes game execution and rendering. Manual flight, saves, Android import and handheld performance remain open.

The game requests a 320 × 200, 8-bit SDL hardware palette. The old guest display showed a bright magenta landscape. Making the dummy driver allocate an RGB surface for this request lets SDL use the game's current palette during conversion. Rebuilding SDL 1.2.15 with the updated Linux-phone preparation script produced the brown landscape and grey aircraft in a second full-system run of the original executable. The guest audio stream carried nonzero 11,025 Hz mono signed 16-bit PCM. [Flight scene on the Linux host](../../screenshots/development/2026-12-04-pandora/raptor-linux.png)

The game and firmware remain private. The platform still needs Android library integration and the catalogue review in [issue #126](https://github.com/EriArk/JavaEmulator/issues/126).

## Other supplied files

- The Click Wheel 7z integrity check passed for Bomberman, Monopoly, Peggle, Sonic the Hedgehog and Tetris. The preservation-project ZIP contains Phase.ipg and a catalogue reference to Mini Golf. Neither archive contains Mini Golf game data. [Required edition and media check](2026-12-04-ipod-click-wheel.md)
- The RockIt Twist ZIP contains six firmware LFPs and 30 LF3 installers. All six firmware SHA-1 values and the US Included Games 1.5.3.45 LF3 matched the included archive metadata. The ZIP has no installed Bundle directories. [Required files from a configured device](2026-12-04-rockit-twist.md#game-verification-input)
- The supplied `sign_pss_linux64` is an x86-64 Linux signing tool. The shared folder contained no PSM framework assemblies or managed game. [PSM runtime inputs](https://github.com/EriArk/JavaEmulator/issues/119)
