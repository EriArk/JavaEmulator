# ESPboy and Thumby Color native firmware on Retroid

Date: 2026-12-10. Scope: the local combined ARM64 tester on Retroid Pocket Classic. The existing ESPboy and Thumby Color shelves import and run the two unmodified [Formula 1 v1.0 release binaries](https://github.com/joyrider3774/formula1_embedded/releases/tag/v1.0). The public release and shared tester downloads were not replaced in this check.

| Shelf | Original input | SHA-256 |
| --- | --- | --- |
| ESPboy | ESPboy_Formula1.bin | `0c9f0241b17bf094cb194a65a2518b2d6c078a5bb35556b09f46b16bf401747d` |
| Thumby Color | ThumbyColor_Formula1.uf2 | `3bf377eccf459dbe1c05dd75eb36a0cd603d06cd368a052ce98a281ea7c940fb` |

## What changed

The ESP8266 executes from 4 MiB of flash and uses the player-installed silicon ROM. Its MCP23017 input expander, SPI display and GPIO buzzer connect to the Android game host. The RP2350 runs both cores, drives the GC9107 display and samples the amplified PWM output. Formula 1 uses a peer-core SIO doorbell while writing its EEPROM. Mapping that interrupt and the board's full 16 MiB flash let the save complete.

Both paths use an offline worker, a per-card origin and atomic flash-sector files. They share the existing game menu, controls and settings. The board clocks are approximations; these checks do not establish cycle accuracy. [Reproducible build and source pins](../../engines/boards/README.md) · [Original desktop probes](2026-12-05-formula-shift.md)

## Verification

- Android instrumentation covered native import and duplicate identity, malformed or wrong-family input, and regression cases for packed/raw LGE and MicroPython ZIP routing. All three test methods passed.
- In a host run of the staged modules both original games changed the screen, produced nonconstant speaker samples and wrote flash. Formula 1 used sector 1019 on ESPboy and sector 4094 on Thumby Color. Host runs restored the changed sectors into fresh board instances and compared the bytes. Physical speaker output was muted throughout Retroid testing.
- A second upstream title, [Blockdude](https://github.com/joyrider3774/blockdude_embedded), produced multiple LCD updates and audio on the ESPboy host core. The Thumby Color host core produced an initial frame. Gameplay and audio for that second UF2 remain unverified.
- The final tester updated the existing application ID in place. The installed APK matched the signed artifact (SHA-256 `69b1c10feaa02619fa94bce30025994c3fa9b54d3bf095685768fcc25f816d00`). All 8,020 pre-update file paths remained present and all 11 sampled saves retained their checksums. Android media volume was 0/15. The temporary instrumentation package was removed.
- On ESPboy the touch deck started a race and moved the car to the right lane. At game over, the game wrote a score of 50 and a valid CRC. After force-stopping the app, a new race showed a high score of 50 beside a current score of 0.
- On Thumby Color the game completed a race and wrote a score of 20 with a valid CRC. After the application process was stopped, opening the original UF2 again showed a high score of 20 and a score of 0 for the new race. Both shelves kept their original game card on reimport.

- Retroid controller-device events were injected into the Android input device over USB. The board input handler received A and left press/release pairs on ESPboy, and left, right and A on Thumby Color. These were automated controller-path checks; there was no hands-on button or speaker test.

![Formula 1 after a cold launch on Retroid, showing ESPboy high score 50 and Thumby Color high score 20](../../screenshots/development/2026-12-10-native-boards/formula1-retroid.jpg)
