# DoJa / i-mode

The optional Android debug flag `-PdojaProbe=true` enables the DoJa library shelf. Open a JAM with the matching JAR beside it, or import a ZIP with both files in the same directory. If the file provider grants access only to the descriptor, the installer can ask for the JAR. A JAR without a JAM can be recognized by a unique concrete class derived directly from IApplication. Use the original JAM to retain Japanese titles, display size, scratchpad allocation and application parameters. No firmware or desktop SDK is required.

The Android implementation adapts IApplication, canvases, soft keys, event and polled keypad input, buffered 2D graphics, images and fonts to the shared Java host. Touch layouts, controller mapping, display profiles and the FPS overlay are available in the usual game settings. The scratchpad connector supports bounded areas, position and length. A matching .sp can initialize a game's first save, including a seed with the SDK's 64-byte area header. Later launches retain the writable copy.

MLD scores use the public-domain Keitai Wiki sequencer and sine sampler from [openDoJa revision 840abe1](https://github.com/GrenderG/openDoJa/tree/840abe17785505e2219085fc7a61c61c9308f6f9/src/main/java/opendoja/audio/mld/ma3). AudioTrack receives 22,050 Hz stereo PCM. Instrument timbres are approximate. [Audio notice and sticker credit](assets/licenses/).

## Retroid checks on November 28, 2026

- [1942 Clone for i-mode](https://github.com/hectormoralespiloni/DoJa-1942/tree/4b9a58a8c9b529ee3a2dfec9903e5746a1bbef5a/bin) launched from its original JAM. The Play soft key started flight with moving enemies and a score. The game contains no soundtrack.
- The publisher's DoJa 5.1 edition of chapter 8, ActionGame (Treasure Getter), imported from its original Shift-JIS JAM and JAR together in a ZIP. The Retroid rendered the tile map, gems, player and soft-key labels. Injected controller hat events moved the player right and made the player jump. A touch on the left control moved the player back. The game's 100 ms frame loop showed 10 FPS. A nine-second recording of its MLD playback measured −21.8 dBFS mean and −13.6 dBFS peak. The numeric GIFs in this game are individual tiles. The JAM declares its target handsets and 240×240 drawing area but has no ProfileVer field. [Publisher's downloads](https://book.mynavi.jp/files/user/support/pc/star/).
- A separate save fixture initialized scratchpad data from a packaged .sp, advanced the stored counter from 40 to 41, and read 41 on cold reopening after an in-place APK update. A fresh zero-initialized save was also checked. The temporary fixture was removed from the device.

Device screenshots (local device capture). Original game packages, SDK files and recorded audio are external test inputs. These games exercise part of the DoJa 2D API.


## Star FullApps and additional DoJa checks

The private debug build also recognizes Star FullApp descriptors and standalone JARs with a unique direct StarApplication subclass. Star has its own shelf, descriptor identity, API adapters and per-game scratchpad. Open a JAM beside its JAR or select a ZIP with both files. The original Star release of Treasure Getter reached gameplay on Retroid. Three further DoJa shooters exercised textured primitives, image scaling and simultaneous music and sampled sound. [Checks and limits](../../docs/checks/2026-11-29-i-appli.md)
