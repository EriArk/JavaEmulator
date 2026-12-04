# iPod Click Wheel · Mini Golf on Retroid (December 4, 2026)

The standalone Mini Golf v1.0.1 Android port cold-started on the Retroid Pocket Classic. Gameplay verification is pending an original copy matching the port. The private AbyssME launcher remains at 90 of 93 platforms. [Platform issue](https://github.com/EriArk/JavaEmulator/issues/120) · [Upstream Android distribution](https://github.com/DogParty/iPodClickWheelRecomps/releases/tag/v1.0.1)

## Checks performed

| Check | Result |
| --- | --- |
| Distribution integrity | The Android ZIP matched upstream SHA-256 `617c1bcc2bc64691f10e0bafcdc3ec3893ce6c429c096da9a7af5e06b438dd53`. |
| ARM64 startup | Android reported a cold start of `org.ipodrecomp.minigolf/org.libsdl.app.SDLActivity`. Without game data the native runtime reported the missing executable. With a five-byte dummy at the expected path it reported the file as damaged. The temporary upstream app was removed after the check. |
| Host runtime | Built the headless port from revision `8a7afced6b30ff9dd3ef71aeebf620f34ced5317` on the Linux build server. All 13 upstream unit tests passed, including input bindings, graphics, audio and save storage. |
| Game media | Searched local game collections, uploads, download and archive folders, Retroid game/download paths and server build storage. The Mini Golf titles found locally were Java ME or Symbian software. |
| In-game coverage | Import into AbyssME, a playable hole, guest audio, wheel input, the shared FPS overlay and cold restoration of a saved round remain unverified. |

## Resuming with an original copy

Check the complete game directory, a ZIP of it, or an original IPG against the 169 size and CRC entries expected by the Android port. The retail executable for this build is `Executables/Minigolf_1_1_2563296.bin`. The checker reads the archive in place and reports the first incompatible entry per candidate folder. The upstream build contains its runtime and requires the player’s game files. [Upstream manifest at the tested revision](https://github.com/DogParty/iPodClickWheelRecomps/blob/8a7afced6b30ff9dd3ef71aeebf620f34ced5317/Mini%20Golf/src/gamedata/manifest_data.cpp)

```sh
python3 tools/ipod-click-wheel/check_minigolf.py /path/to/iPodClickWheelRecomps "/path/to/Mini Golf.ipg"
```

Use the `v1.0.1` checkout. For an extracted copy, pass the game directory containing `Executables/`. The preservation catalogue also lists another Mini Golf bundle ID, 88908. Compatibility of that version is unknown. [Preservation catalogue](https://github.com/Olsro/ipodclickwheelgamespreservationproject)

The alternative fliwheel runtime documents support for extracted, decrypted game folders. Its desktop launcher and separate compatibility matrix would require an independent Android integration. [Runtime documentation](https://github.com/xXJSONDeruloXx/fliwheel)
