# Leapster Explorer on Retroid, December 4, 2026

The private combined ARM64 build includes a shelf for the original Leapster Explorer. The test title was the English Pet Pad 1.1.2.0 by Frima Studio, distributed with the handheld. Its own manifest identifies `Device="LeapsterExplorer"` and launches `loader.swf`. Its main movie, mini-games, English strings, package icon and firmware resources ran from player-supplied files. This check covers the Flash application runtime. Native ARM games and other Leapster models need separate verification.

## Media and storage

LeapFrog Connect's English Explorer manifest identifies Pet Pad as `LST3-0x00180009-000000` and the original Firmware Base as `LST3-0x00170029-000000`. The Pet Pad LF2 SHA-256 was `be7f4c56ec940a626641b328bc81ad9f5536e4b8c7bd9421bbd5ad967cec23bc`. The factory LFP SHA-256 was `0e95c17da789d7ed54077e42c264dd56137b00778ec0bedda80a02068db8b6ba`.

On the Retroid Pocket Classic, the device test imported the manufacturer's firmware LFP, identified it as system software, installed both the original game LF2 and an extracted game ZIP, and found one Pet Pad card. The backup test restored the game and system resources to an isolated library. Independently comparing the factory reader with ubi-reader matched every byte of all 1,611 extracted resource files. No game or firmware data is in the repository or APK.

## Runtime

Pet Pad checks the LeapFrog platform API before it shows its title screen. It uses AVM1 shared objects, per-player text files and shared animation libraries. Explorer resolves the exported symbols that games attach by name and supplies the firmware's vector parts to the animation clips that instantiate them. Long audio loops run in bounded batches. The files in the installed game archive retain their original contents.

The Retroid showed the named pet, the care meters and the Treats activity. Touch selected items, placed food and operated the game's confirmation dialogs. The shared frame overlay displayed 24 FPS. Android output measured −19.7 dB mean during the item dialogs and −15.6 dB mean during Flingo in the final installed APK. This verifies audio output in the recorded sequence. Cold launch resumed past the first-run item dialogs. Completing all activities, finishing the game, and checking every cartridge remain outside this run.

The [Pet Pad room](../../screenshots/development/2026-12-04-leapster-explorer/pet-pad.png) shows the pet and the saved profile. The [Flingo session](../../screenshots/development/2026-12-04-leapster-explorer/flingo.png) reached the animated beach game after selecting the slingshot. The stylus bridge sends the touch position before the press so AVM1 hit tests use the current target. On the Retroid controller event device, injected X, Select and A reached the guest as Hint, Home and A. Hint opened the game's tutorial. The controller path was exercised with injected Linux input events.

The server build updated the existing signed Retroid package in place. The final in-place update preserved all 7,166 inventoried file paths and the hashes of 187 monitored Java ME/Zeebo save files. The installed APK SHA-256 was `9ac05e2f511d849816e27a7ea8f08a53a6a31fd89af027763b10525b9dda8f62`. Platform history validation passed for 79 cards across eight languages.
