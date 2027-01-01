# iPhone OS touch paths on Android, 2 January 2027

These private ARM64 checks used a physical Retroid Pocket Classic on
Android 14 in a temporary user. ADB supplied input. The diagnostic player
kept its guest files in app storage. No retail game or save is distributed.
RC 16 predates these fixes.

## Reproduction

From the repository root with JDK 17 and Python 3, run

```sh
java engines/iphone/tests/TouchHistoryCheck.java
python3 -B engines/iphone/tests/es2_triangle.py --mode touch-path /tmp/TouchPath.ipa
```

The Java test runs the actual router and iPhone sender with test doubles.
It checks both history policies, changing pointer indices, control and
border exclusion, cancel, final coordinates and independent controller
zones. The generated 4,804-byte ARMv7 guest logs the coordinate the view
received and UIKit's tap count. It uses no Apple SDK. IPA SHA-256
`57fab3420edb74292e1a4dad2827abbc83305609ff734640413905f5bc80ea5d`.
The six existing GL guests stayed byte-identical.

For the controlled trial only, include [TouchPathCheck.java](../../engines/iphone/tests/TouchPathCheck.java)
in a disposable host as described in its class comment. Import the guest
through the normal library, open it in landscape and press F7, F8, F9
and F10 more than a second apart. Inspect `ABYSS PATH` in the guest's
`touchHLE_log.txt`. The beginning, movement and end phases are 0, 1 and 2.
The hotkey hook was removed for the final endpoint and game tests.

| Input, followed by another tap | Moves before | Moves after | Second tap count before → after |
|---|---:|---:|---|
| F7, one Android move with seven older positions | 0 | 8 | 2 → 1 |
| F8, same points in a tight loop | 2 | 8 | 1 → 1 |
| F9, points 12 ms apart | 8 | 8 | 1 → 1 |
| F10, two stationary taps with no moves | 0 | 0 | 2 → 2 |

Each row is one trial per build. Burst loss depends on timing. All three
fixed paths started at (122, 89) and delivered the following view points
in order on the 1,240 × 1,080 display.

```text
(122,128) (122,205) (199,205) (282,205) (341,205) (341,114) (341,89) (122,89)
```

The original host took only the latest coordinate of a batched move.
Then the SDL event pump grouped contacts by timestamp and could overwrite
an earlier coordinate for the same contact. The stationary endpoint alone
looked like a tap. The fix retains the existing UIKit drag threshold.
Only the iPhone player opts into Android history.

## Release position

With the test guest open, use two consecutive Android input commands.

```sh
adb shell 'input touchscreen motionevent DOWN 315 357 && input touchscreen motionevent UP 881 656'
```

The pinned SDL2 event code in `src/events/SDL_touch.c` uses the last known
point for finger up. Even after the two path fixes, the guest received
both events at (122, 89). The final host supplied the changed coordinate
before lifting an active contact. The guest now reports one move and a
release at (341, 205). Two stationary Android taps still have no moves and
counts 1 then 2. A 142 ms Android swipe from (324, 356) to (900, 742)
ended at (348, 238). Android can vary the number of intermediate samples.

## Infinity Blade 1.4.3

The prior second Bloodline save and preferences matched byte for byte
before launch. The game reopened the level 5 character with 1,411 gold,
attack 17 and maximum health 480. Swiping the inventory moved from the
Steel Sword to the Wooden Shield and then the Titanium Horn. We took the
castle gate route to the level 7 Feral Troll. During the fight, tracing
the U for Heal 1 raised health from 68 to 418. After defeat, **Load Last
Checkpoint** restored the encounter. Exiting the player and launching
again restored the same enemy, 368/480 health, 1,411 gold and one potion.
Private evidence includes `dev43-char`, `dev43-heal-troll-b`,
`dev43-fight-troll5`, `dev43-troll-checkpoint` and `dev43-troll-restart`.

The FPS overlay showed 34–36 in several combat captures. These are spot
readings. They cannot isolate the hardware's contribution to performance.
Physical finger input, sound by ear and complete playthrough remain open.

## Build evidence

| Diagnostic APK | SHA-256 |
|---|---|
| Original paths and test hook, dev41 | `a1ba6d5683ae7f1baeb660c8b651d32211d2cd1639e05fa192f62997b05df88d` |
| Ordered moves and test hook, dev42 | `2949ff3170bca17a2ef56f953ed82716a5376621d1f94d9ba9293a0b25616f88` |
| Ordered moves and lift, no hook, dev43 | `019c2dd616cd6b9137c9e0011078f2d2220da4195ee052395484d17052631e0f` |

Only `src/window.rs` differed from the RC 16 native tree after restoring
6,720 files with the new [patch](../../engines/iphone/display.patch).
The new [builder pins](../../tools/remote-build/iphone_candidate.py)
cover the checkout and 19 recipe files. The incremental Android core
had 16 KiB load alignment. The host type check, frame cache test,
touch history check and 22 platform preparation tests passed. A clean
release build, signed APK updates and delivery are separate checks.
