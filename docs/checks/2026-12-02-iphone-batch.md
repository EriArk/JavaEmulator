# Early iPhone OS game checks on Retroid Pocket Classic

Tested all eight newly supplied IPAs and the previously supplied Castle Smasher through the existing private AbyssME installation on Android 14. Each game was cold-launched from its managed library copy. Input in this batch was injected over USB. The results below describe the points reached during testing.

| Game and version | Device evidence |
| --- | --- |
| Duck Hunt Crazy 1.6 (#131) | With the game's original options, the full landscape Start menu, promotional skip arrow, mode and level selectors were accessible. Round 1 rendered the targets and HUD. Five taps reduced ammunition from 13 to 8. A 12.04-second Android playback capture of the round measured −16.8 dB mean. |
| Adventures of Veronica Wright 3.0.1 (#131) | New Game and the illustrated intro led to the farmhouse. Tapping the kitchen scale opened its combination puzzle again. [Earlier audio and inventory checks](2026-12-02-veronica.md) |
| Aeon Racer 1.1.0 (#128) | Selected level 1 and saw the ship and a progressing score. |
| Pac-Man Remix 1.0.3 (#130) | Selected New Game and entered the first maze. [Earlier scoring and playback check](2026-12-02-iphone-compatibility.md) |
| Dinosaur Slayer 1.0 (#132) | New Game reached Stage 1 with the castle, health and weapon HUD. |
| Ernie Els Golf 2008 1.0.1 (#133) | Reopened the golf club and its navigation help. The [prior test](2026-12-02-iphone-compatibility.md) entered the 3D course tutorial. |
| Potty Racers 1.8 | Passed the previous startup crash and loaded the bundled AddictingGames promotional carousel offline. Taps did not advance to the racing game. The remaining blocker is the transition from the carousel to gameplay. |
| Castle Smasher 2.01 | Opened the interactive main menu. |
| Angry Birds Space 2.2.13 (#131) | The supplied executable contains only ARM64. Its bundle specifies iOS 13.0. The on-device dialog now explains that an early 32-bit ARM build is required. |

## Remaining title checks

The reported builds of Anna's Dress Up, Fast & Furious Adrenaline, Potty Racers 2 and a 32-bit Angry Birds Space were unavailable. The [guest test](../../engines/iphone/tests/compatibility.m) covers their reported Objective-C method lookup, UTF-16 buffer ownership, finite and infinite image animation and concurrent once-token initialization. The original Potty Racers 1.8 supplied alongside the other IPAs has bundle ID `com.mtvn.pottyracer`. It exercises a different Unity startup path from the sequel in #140.

## Runtime changes

Legacy games can choose landscape in their view controller when their bundle omits orientation metadata. UIKit sends status bar notifications with the old or new orientation as appropriate, coalesces pending layout and dispatches delayed zero-argument methods even when the caller supplies a placeholder argument. Core Animation renders axial color gradients and can retarget an interrupted UIView animation from its displayed value. UIKit image contexts support nested snapshots and top-left drawing coordinates.

Foundation handles local resource requests while offline, hexadecimal scanning, combined string comparison flags and synchronous operations on guest worker threads. Operation queues support suspension, cancellation and observation of executing, finished and cancelled states. The fixture checks initial, prior and final values and the context pointer. [Apple's observing API](https://developer.apple.com/library/archive/documentation/Cocoa/Conceptual/KeyValueObserving/Articles/KVOBasics.html)

The runtime changes apply across games. No game-specific patches or replacement game assets were installed. The checks do not cover complete playthroughs, all input methods or speaker listening.

## Private build and evidence

The games were checked on successive private builds on December 2. The batch including the eight other games used ARM64 core SHA-256 `2d3627aecd4ad80d2801fcf7f8cb6fdc61e7d68bf3c55830c362b754399646e0`. The final build added the view controller's orientation getter. The guest regression test and the original Potty Racers were rerun on that build.

The installed private APK and local copy both have SHA-256 `b9054a1021645a8301c2462353bd76793a4fe54d811590a44fa067b57d1dce0e`. Its embedded core has SHA-256 `1287ad10c60edc8853e1d28ec3a9e91faf02c808354b42c522c133895bd182e6`. The in-place update preserved the inventory of 4,537 file paths and the hashes of 166 sampled save/data files. The guest log ends with `ABYSS COMPATIBILITY PASS`. After removing generated test entries, all nine game IPAs were still present in the library. The private APK, screenshots, audio and logs are archived locally under `build/checks/2026-12-02-iphone-batch/`.
