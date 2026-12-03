# Classic BlackBerry game packages on 2026-11-29

Compared three user-supplied game editions. The two COD games contain RIM bytecode. Castlevania ships as an ordinary Java ME MIDlet. The initial package checks used the 59-platform build. The existing Java ME runtime handled Castlevania.

| Package | Verified result |
| --- | --- |
| Assassin's Creed II 2.2.2, Bold 9000 | The outer ZIP ends inside a redundant nested ZIP. The main COD and siblings 1 through 16 were recovered from earlier, complete entries. All 17 passed their local ZIP CRCs. Repacking and rereading the result produced identical package metadata. Format 78 contains 41 classes. The external module tables name net_rim_cldc, net_rim_os, net_rim_bbapi_browser and net_rim_bbapi_invoke. API references include Keypad, TrackwheelListener, DeviceInfo and Browser. |
| Arkanoid DX 1.7.4 | The supplied COD is a valid ZIP envelope containing four COD siblings. Format 80 contains 16 classes. The sole external module is net_rim_cldc, and the only explicitly imported net.rim class is net.rim.device.resources.Resource. This is the smaller execution target. |
| Castlevania: Order of Shadows 0.0.5 | The manifest declares MIDP 2.0 and CLDC 1.1. Imported the original JAR through AbyssME on Retroid. Navigated the English menus, entered the opening level, opened the pause/options menu and loaded the level again after force-stopping the app. Input was injected with ADB. [Gameplay screenshot](../../screenshots/development/2026-11-29-blackberry/castlevania.png) |

Castlevania includes 28 resources with standard MIDI headers. With Music selected, Android registered a 22.05 kHz stereo player from the game. The system playback recordings yielded silence, so audible sound in the running game remains unconfirmed. In a separate on-device test, original MIDI resource 168 produced −64.50 dB RMS through the Java ME audio player and −64.54 dB through Android's reference player. The temporary test APK was removed and the original media volume was restored.

Both COD main modules resolve their loader entry to `javax.microedition.midlet.MIDletMain.main` in `net_rim_cldc`. The game MIDlet classes are `Init` and `GloftASC2`. Arkanoid's four original modules ran in a standalone Python process on Linux and on the USB-connected Retroid Pocket Classic (Android ARM64). The interpreter executed the game's resource initializer, MIDlet constructor, `startApp`, game thread and GameCanvas paint callbacks. It loaded 40 game resources. Each frame was captured from the guest framebuffer. The existing AbyssME APK and its game library were left in place.

| Guest action on Retroid | Captured result |
| --- | --- |
| Cold start at 352 × 416 | [Original TAITO splash](../../screenshots/development/2026-11-29-blackberry/arkanoid-taito.png). The RGB pixels matched Linux byte for byte. |
| Wait until presentation 125 | [Language menu with English selected](../../screenshots/development/2026-11-29-blackberry/arkanoid-language.png). |
| Inject MIDP Down at presentation 120, release on the next frame | [Deutsch selected at presentation 125](../../screenshots/development/2026-11-29-blackberry/arkanoid-language-down.png). The changed frame also matched Linux. |

During the standalone check the game created RMS stores `Cfg` and `HiS` and wrote one record to `HiS`. Confirming the language on Linux reached an unimplemented `java.lang.String` constructor. The first playable level, sound, physical and touch controls, and in-app COD import were open at this point. Assassin's Creed II initially had package and linker checks only. The separate Castlevania JAR ran through the installed app.

The local inspector reads module and class-reference tables directly, reconciles sibling names, and reports external references separately. Repacking preserves the literal hyphen in each sibling filename. All 17 recovered filenames and payloads were compared with the original entries. A deliberately damaged member was rejected in a separate test. [Inspector and source provenance](../../engines/blackberry/README.md)

| Private test input | SHA-256 |
| --- | --- |
| Assassin Creed 2.zip | `037376eb34fe9467facc38bfdff6afdfab3e4bf6cc4ec1f690d2e423dcd0f9b8` |
| ArkanoidDX28352x416_s60v329.cod | `99b293177da50c1916c29bc9a5f023049ca2fb72227484720d02d7c3c00a3d38` |
| Castlevaniaorderofshadows_v0_0_5_BBos6.jar | `c110571a98594694875368c5c8e306e2f3a556dcf1bbe3a948f6245f97032782` |

## Installed Android library

The combined private ARM64 APK was updated in place on the USB-connected Retroid Pocket Classic. It uses the same application ID and signing identity. BlackBerry OS is shelf 60. The old library inventory matched after the update: all 179 Java ME database entries, 376 earlier package cards, and hashes for 736 existing files under managed data directories (BREW excluded from the hash inventory).

* Imported the original Arkanoid DX COD through Android file routing. Reimporting identical content from another path kept the existing card and its RMS directory. Cold launch restored the game's language choice and the saved display profile.
* Selected New Game with an injected controller event, launched the ball with the touch deck and reached 100 points. Show FPS counted guest frame submissions. Its readout was 12 FPS in the pictured round. Physical controller feel and a complete playthrough remain unverified. [Round one on Retroid](../../screenshots/development/2026-11-29-blackberry/arkanoid-retroid-play.png)
* Captured 22 seconds of Android device playback with the game running. Peak was −27.5 dBFS and mean level −50.6 dBFS. Separate runtime tracing recorded the guest starting original MIDI and WAV resources.
* Imported the recovered Assassin's Creed II ZIP as a second game. The loader reassembles split resources by their byte offsets. The original game passed the Gameloft and Ubisoft screens, selected a difficulty, loaded Venice, displayed the mission dialogue and accepted injected Right to move the player and scroll the dock. [Venice gameplay on Retroid](../../screenshots/development/2026-11-29-blackberry/assassins-creed-retroid-play.png)
* With Yes selected in Assassin's Creed II's sound prompt, Android registered a 22.05 kHz stereo player. An 18-second playback capture measured −17.3 dBFS mean and 0.0 dBFS peak. The original system media volume was restored. Both game cards had icons from their own packages.
* The isolated on-device backup test compared the installed COD, per-game records and configuration with the restored copies. The temporary instrumentation package was removed. The source-level tests also cover conflict handling when merging sibling modules, split game resources and RMS data.

The standalone Arkanoid run also completed 1,500 guest presentations after testing signed long division and remainder. Five host regressions passed, including Java arithmetic overflow. The platform history validator checked 60 cards in eight languages.

The final installed APK has SHA-256 `0a5405c0157530419b8e11b6d4e9faca78dfeb8280edbe3a07d4bb88c7dcbcf0`. The opt-in APK uses the existing local incremental development build cache. Public release builds and distributed APKs were not updated.

## Mega Man Rush Marine for BlackBerry Storm (2026-12-03)

The submitted ZIP contains an ALX describing version 3.0.0 and a nested COD with 23 sibling modules. The central directory offsets in that COD are all 2,581,416 bytes ahead of the actual local headers. All 23 local filenames, payload sizes and CRCs match the central directory. The importer now checks these values when it encounters invalid offsets and accepts the original ZIP. The regression test also checks that a mismatched CRC is rejected.

The initial package-recovery build on Retroid imported the original ZIP and entered the game's own Application.main. This edition constructs a native RIM UiApplication. The runtime reported the missing UI service before the first game frame. The native screen implementation below supersedes this startup result. A host regression run of the Arkanoid DX MIDlet presented its first guest frame at 352 × 416. Six interpreter/import tests passed. [Private APK and device update checks](2026-11-29-brew.md#submitted-rush-marine-zip-with-an-opaque-mif)

### Native Storm gameplay

On the Retroid Pocket Classic, the original 3.0.0 ZIP launched from its existing library entry. The game displayed its sound prompt, Capcom Mobile logo, title, menu, Dr. Light's laboratory and the first playable sea stage, Pandora's Coast. The native screen supplies the Storm touch press, click, drag, unclick and release callbacks. The guest draws the landscape playfield into a portrait bitmap. Presentation reverses that rotation, and touch input uses the inverse transform, including for cards previously imported at 480 × 320.

Injected touches selected sound, started the game and advanced the dialogue. The moving level showed Mega Man, enemies, mines, clouds and terrain. A host run of the same COD held left and right in sequence and moved the character across the playfield. The host also issued the game's native fire-button touch. Android playback capture over the introduction and opening stage measured −36.6 dBFS mean and −18.4 dBFS peak over 70 seconds. The guest created, prefetched and started three original MMAPI players during the host replay. The check covers the opening stage. [Retroid screenshot](../../screenshots/development/2026-12-03-marine-native/blackberry-pandoras-coast.png)

The same interpreter presented Arkanoid DX's first frame at 352 × 416. Eight host tests passed, including native rotation/touch coordinates and clipped bitmap transparency. No game code or assets were patched. [Combined build and BREW sound verification](2026-11-29-brew.md#rush-marine-handset-audio-mode)

### Rush Marine exit and progress

The Storm game calls its own save routine before `java.lang.System.exit(1)`. The host now ends the guest session on that call. On Retroid, tapping **Exit** and confirming **Yes** returned to the AbyssME library. The private APK includes the Palm keyboard update. The in-place install preserved the 4,657 inventoried library paths and 187 sampled save/data hashes. APK SHA-256: `4fb28a1571c860b074af088920615d7a784eb190bc985a9222a81f4065a45b55`.

In an isolated host test of the submitted 3.0.0 COD, the harness advanced the running game to its stage-exit animation. The guest then set the first completion flag, wrote its 42-byte RMS record through its exit routine and requested shutdown. A fresh interpreter loaded the flag. A cold run with that progress opened the stage map from Start. The harness did not edit the record or flag. [Stage selection after restart](../../screenshots/development/2026-12-03-rush-marine-progress/storm-stage-select.png)

A separate automated play session with ordinary input stopped after about 7,500 presentations with a guest exception reporting index 3 during repaint. Shorter runs through the stage map did not reproduce the exception. An uninterrupted first-stage clear on device remains unverified. Eight interpreter tests passed.

### Fang Island and guest exception reporting

The last saved frame before the intermittent index 3 failure shows the Fang Island introduction. Selected Fang Island on Retroid using the submitted COD, the existing 480 × 320 library profile and a temporary copy of the game's own stage-unlocked save. The submarine entered gameplay and enemies appeared. Restored the owner's original RMS database and compared its SHA-256. [Fang Island on Retroid](../../screenshots/development/2026-12-03-rush-marine-progress/storm-fang-island.png)

Host checks also entered Fang Island from a cold launch and from Pandora's Coast in the same process. A sweep rendered the introduction at 1,120 game-clock positions. A separate automated play session passed 13,000 frames without the original exception. These checks have not isolated the cause of that intermittent failure.

The COD interpreter now preserves the guest throwable object and its original bytecode location through catch-all cleanup handlers. The Android failure message includes the guest exception type and the first routine and offset when available. Nine interpreter tests passed, including a rethrow from a simulated cleanup handler.
