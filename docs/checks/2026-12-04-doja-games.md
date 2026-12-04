# DoJa startup and EZplus live display checks

## Futari Tennis and Zuma Quick for GREE

Tested the supplied JAM/JAR pairs on the Retroid Pocket Classic (Android 14). For Zuma the original 320-byte scratchpad file was also imported. Before the update Tennis failed on `com.nttdocomo.util.TimerListener` and Zuma failed on `Graphics.setPictoColorEnabled(boolean)`.

| Game | Result after updating the private combined build |
| --- | --- |
| Futari Tennis (`tennis2.jar`, 4,339 bytes) | The court, both players and score appeared. USB-injected input dismissed the instructions and started a serve. The ball changed position between captures as the guest timer advanced. [Court](../../screenshots/development/2026-12-04-doja/tennis.webp) |
| Zuma Quick for GREE (archive labelled Zuma Blitz, 1.0.1) | Initialized the graphics context, loaded the game's artwork and showed its Japanese connection-error dialog. Retry returned to the prompt and the selection responded to controller input. No playable round was reached. [Guest connection prompt](../../screenshots/development/2026-12-04-doja/zuma-gree.webp) |

Zuma's JAM names `api_auth.php` and `api_close.php` in AppParam. Its PackageURL is relative (`release/zuma.jar`), and the supplied JAM has no server hostname or WebParam. A successful GREE session has not been verified.

The DoJa changes cover guest timer callbacks, canvas background clearing, pictograph text mode, font measurements, byte-array image loading, affine image drawing, launch arguments and the optional primitive graphics calls used during Zuma startup. Textured gameplay after authentication remains unverified.

The updated APK was installed over the existing private combined build. SHA-256: `0a4394f93b228e67274686ecb078bda0a6b59202826c37c9de73c682e62b0a6a`. Installed Java library and data directory names remained present after the update.


## KDDI EZplus display changes

On the Retroid, NS-SHAFT accepted picture presets and 90° image rotation during a live session. Booby Reversi Mobile also returned to its running options screen after previewing a filter and choosing Undo.

A separate Android 11 phone emulator ran the published ARM64 Beta 4 APK with NS-SHAFT. The in-game Display panel applied all six picture presets, Stretch and 90° rotation. Keep and Resume returned to the game. The advanced display menu also accepted a trial change from 240 × 320 to 128 × 128. During a run, CRT preview, Undo and Resume returned to the scrolling platforms. [Public Beta 4 after the display changes](../../screenshots/development/2026-12-04-doja/ezplus-beta4.webp). The MIDlet process kept the same PID, and the Android crash buffer stayed empty. The reported crash remains unconfirmed for the reporter's game, device and display setting.
