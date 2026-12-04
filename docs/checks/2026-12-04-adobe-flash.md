# Browser Flash games on Retroid, December 4, 2026

The Adobe Flash shelf runs desktop SWFs through the existing offline Ruffle 0.8.0 player. Both Flash shelves share package identities, captured artwork, per-game settings, local origins and SharedObject backups. Classification is explicit because a phone game and a browser game can have the same SWF version. [Issue #139](https://github.com/EriArk/JavaEmulator/issues/139)

| Game | Physical Retroid Pocket Classic, Android 14, WebView 113 |
| --- | --- |
| [FlyGuy](https://ruffle.rs/demo/?file=swfs/flyguy.swf), AVM1 | Tapping the stage started the game. Holding Up through the Retroid controller input device lifted the character above the bus stop. The shared overlay showed 32 FPS during flight and remained enabled on a cold start. [Flying above the clouds](../../screenshots/development/2026-12-04-adobe-flash/flyguy.png) |
| [Canabalt](https://adamatomic.com/canabalt/), AVM2 | The X action started a run and jumped. The distance counter advanced and the game-over screen recorded 101 m. Android output captured eight seconds of sound at −14 dB mean. The original SWF stage kept its wide aspect ratio. [Rooftop run](../../screenshots/development/2026-12-04-adobe-flash/canabalt.png) |
| Balloonatroid, Flash Lite | Reopened the existing mobile title from its multi-file ZIP. The regression suite checked its selected starting movie and opened Level13 from the package. MicroInvaders retained a single card across loose and ZIP imports. |

## Rendering and input

Canabalt's first test reached its SWF but the Canvas backend reported that it could not draw into BitmapData. The desktop player uses Ruffle's WebGL-backed wgpu renderer for this operation. The same file also reached a run in the [standalone native Android build tagged 0.261130](https://github.com/ruffle-rs/ruffle-android/releases/tag/0.261130) on the same Retroid. That comparison app was removed after the run. The existing Lite and Leapster Explorer renderer settings are preserved.

An original AVM1 diagnostic counted touch press/drag, the controller's Space key (32), and mouse clicks. Select enabled the visible cursor. Holding the mapped click button while moving the D-pad produced 35 drag events. Its SharedObject launch counter advanced across process restarts. Android touch and controller events were injected through ADB. Physical USB mouse and keyboard hardware were not connected for this check.

## Import and storage

Open With offers both shelves. A shelf-specific import selects the corresponding layout and updates the existing card in place. A ZIP with multiple starting candidates prompts for the entry and remembers it on reimport. The runtime serves packaged companions from a per-game local origin, with external networking disabled. Absolute Flashpoint URL aliases and remote services are outside the verified coverage. Game files, proprietary player software and the comparison APK are not distributed with the integration.

The Android regression suite checked shelf reassignment, stable IDs, an ambiguous two-SWF ZIP, companion loading, duplicate prevention and Flash backup restoration to an isolated directory. [Runtime sources and controls](../../engines/flash/README.md)

The final package also opened an LZMA-compressed diagnostic SWF. Four Android tests passed, including a check that oversized LZMA dictionaries are rejected. All 7,335 inventoried application files and 187 monitored save hashes matched across the final in-place update. The instrumentation package and the two temporary diagnostic games were removed. The private APK SHA-256 is `9a6029d1692fa8551f3e9b9844924bac1b6afd358ab55c9daa4bb7288efbc7cd`. Both original desktop games remain installed.
