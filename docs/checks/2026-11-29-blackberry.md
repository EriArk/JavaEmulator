# Classic BlackBerry game packages on 2026-11-29

Compared three user-supplied game editions. The two COD games contain RIM bytecode. Castlevania ships as an ordinary Java ME MIDlet. The private ARM64 installation on Retroid Pocket Classic still has 59 platforms. The existing Java ME runtime handled Castlevania.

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

On Retroid the game created RMS stores `Cfg` and `HiS` and wrote one record to `HiS`. Confirming the language on Linux reached an unimplemented `java.lang.String` constructor. The first playable level, sound, physical and touch controls, and in-app COD import remain open. Assassin's Creed II has package and linker checks only. The separate Castlevania JAR ran through the installed app.

The local inspector reads module and class-reference tables directly, reconciles sibling names, and reports external references separately. Repacking preserves the literal hyphen in each sibling filename. All 17 recovered filenames and payloads were compared with the original entries. A deliberately damaged member was rejected in a separate test. [Inspector and source provenance](../../engines/blackberry/README.md)

| Private test input | SHA-256 |
| --- | --- |
| Assassin Creed 2.zip | `037376eb34fe9467facc38bfdff6afdfab3e4bf6cc4ec1f690d2e423dcd0f9b8` |
| ArkanoidDX28352x416_s60v329.cod | `99b293177da50c1916c29bc9a5f023049ca2fb72227484720d02d7c3c00a3d38` |
| Castlevaniaorderofshadows_v0_0_5_BBos6.jar | `c110571a98594694875368c5c8e306e2f3a556dcf1bbe3a948f6245f97032782` |
