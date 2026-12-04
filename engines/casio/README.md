# Casio fx-9860G add-ins

Shelf 85 runs monochrome SH3/SH4 calculator games on the fx-9860GII hardware profile. Select a G1A or a ZIP with one add-in and its data files alongside it. The library reads the menu name and 30 × 17 icon from the G1A header. The program hash identifies each installation. A raw add-in and a ZIP with the same program share one game card.

The Android adapter links the hardware and high-level OS portions of [emuCasioCalc](https://github.com/joserodpt/emuCasioCalc/tree/63e325708e9eea53eb4769b9c057082614ebd919). The calculator matrix and blocking OS keyboard calls both receive input. The worker presents the original 128 × 64 display and plays the optional link-port audio through Android. The game menu supplies display settings, controller profiles, playtime and the frame-rate overlay. Games save into their own emulated storage and main memory under `casio/data/<id>`. Reimport adds missing companion files and preserves existing files.

## Private build

Check out the pinned upstream revision outside the project. In the Android NDK builder run the following commands from the AbyssME root.

```sh
bash engines/casio/build-native.sh /path/to/emuCasioCalc
./gradlew -PcasioProbe=true :app:assembleFdroidDebug
```

The linked engine uses the MIT license. Spleen and GNU Unifont provide the high-level OS fonts. Their notices and the device photograph attribution are packaged with the bridge. The add-in runtime boots without a Casio OS image. Native sources, build flags and current game coverage are recorded for the optional ARM64 tester build. [Retroid checks](../../docs/checks/2026-12-04-casio-fx9860g.md)
