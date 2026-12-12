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
