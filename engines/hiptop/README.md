# Danger Hiptop / Sidekick

The optional private Android shelf runs local Danger SDK applications on a 240 × 160 simulator. Enable it in a debug build with `-PhiptopProbe=true`. The APK contains AbyssME's library, controls and WebView player. The simulator, SDK classes, Java runtime, SDK maps and games are separately provisioned.

## Install and play

1. Select **Danger Hiptop / Sidekick** on the platform grid. On an empty shelf use **Install system files**. The library menu offers the same action after games have been added. Select the system ZIP prepared below.
2. Add a handset `.bndl`, a simulator JAR containing a root `application.dat`, or a ZIP wrapping a single game. The installed package is identified by content. The importer reads its title, icon and splash from the J4FF resources when available. The game screen supplies a preview for packages without artwork.
3. Use the D-pad to move. A clicks the trackball, B is Done, X is Menu and Y is Cancel. L1/R1 are the shoulders and L2/R2 roll the trackball up/down. The shared physical mapping and touch profiles allow changes. On the game menu **Sidekick keyboard** enters text. The shared controls settings can show the touch deck while a controller is connected.
4. Guest files persist under the game's `hiptop/data` directory. The library backup includes the installed original, game settings, saves and Hiptop system pack. The FPS overlay counts simulator frames delivered to the player. A stationary display can read zero.

## Prepare the system pack locally

Use the pinned websim source and SDK/JRE inputs listed in the [device check](../../docs/checks/2026-11-30-hiptop.md). The vendor directory needs the two stock SDK 3.4 JARs, the websim shim, runtime pack and runtime chunks, JRE data and clean seed files. Use esbuild 0.24.2. Compile the pack once for the compatible runtime version. The installer checks the compiled worker before accepting a replacement.

```sh
python3 engines/hiptop/system_pack.py /path/to/websim /path/to/vendor hiptop-system.zip \
    /path/to/t-mobile_1.1_color.link /path/to/t-mobile_1.1_gray.link --esbuild /path/to/esbuild
node engines/hiptop/test_bundle.mjs
python3 -m unittest discover -s engines/hiptop
```

The system pack can contain several LINK 1.3 maps. The handset loader uses the system ID embedded in the game to select its map and decodes V1.d bytecode directly. Simulator games use their Java classes and resource bundle. This host covers offline SDK applications. Other handset bytecodes, retail firmware and applications requiring the original online services need separate compatibility work.
