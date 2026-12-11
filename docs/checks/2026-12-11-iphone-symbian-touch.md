# iPhone OS and Symbian touchscreen checks, December 11, 2026

The local combined ARM64 tester was updated in place on the Retroid Pocket Classic. Android inputs were injected by ADB or instrumentation. Media volume was zero. The public APK and the shared tester download were not replaced.

## iPhone OS

* UNO Free 1.0.5 (`com.gameloft.UNOFree`, IPA SHA-256 `ca0a43f51f43b9576b6ac8aa8fde05400928200c8bd25ba248347f738509f4d7`) accepted 20 alternating Q/Delete taps in the name editor. The expected text region changed on every tap, both before and after the fixes. A swipe moved the icon picker. The original intermittent single-tap complaint was not reproduced with these settings.
* The card tutorial explicitly offers double tap to play. Previously UIKit returned 1 for every tap. The guest test view received began/ended counts of 1/1, 1/1, 1/1 before the fix and 1/1, 2/2, 3/3 after it. Changing location reset the count. A long press and a drag did not seed another multi-tap. Single taps are dispatched immediately.
* The guest fixture received all 20 timed presses. Android shell command submission to the guest's began callback took 40–59 ms (median 46 ms), including injection overhead. Separately, submission to a verified USB screenshot of UNO's response took 561–654 ms (median 611 ms), including capture, transfer and decoding. Neither measurement isolates display latency or a player's finger-to-photon time.
* Quick Play previously aborted in the socket APIs while offline. With the fix the game accepted difficulty selection, opened the tutorial and showed the table. No cards appeared during the observed wait. Playing a card and completing a round remain unverified. Internet access stayed at its default.
* In Duck Hunt Crazy, individual taps opened a round and one shot reduced the displayed ammunition from 13 to 12.

To build the guest probe, run `sh engines/iphone/tests/build.sh TOUCHHLE_CHECKOUT COMMON_SDK TapCheck.ipa touch`. Import the IPA, tap the same point three times quickly, then tap elsewhere. The guest output is in the game's `touchHLE_log.txt`. The source patches were applied to pinned touchHLE revision `8eb3418b3343bc1e3d1a330b55cb1d708a015721` with the arguments patch first.

## Symbian and shared controls

* Symbian now maps the release position from the final Android event using the same captured viewport as the press. A gesture with no intermediate move can finish at a different point. Cancellation releases the last tracked position.
* On a copy of the Nokia 5800 RM-356, an Android tap changed the native Calculator result in all four orientations. Fruitaholic accepted guest touch to choose a language and reach its 640 × 360 board.
* The shared legacy keypad now uses its visibility at press time to decide whether it owns a contact. Revealing the keypad no longer consumes the initial game press or intercepts its drag. The touch-deck and Symbian regression suites passed all 19 cases on Retroid.
* All 8,068 pre-existing external app file paths were still present after the update and the 11 sampled save hashes matched. The temporary instrumentation APK was removed.

Local captures, before/after guest logs and device test reports are under `build/checks/20261211-touch/`. Final tester APK SHA-256: `8b6d915a65c537f1e9ad3b9a7cf209504bda1099fa7df6d57f21a37f2544cce5`.


## Touch rate, short slides and simultaneous contacts

On the same Retroid running Android 14, input was injected through its touchscreen event device. Each burst used a fixed cadence with a contact held for 40% of each period unless specified. This exercises Android dispatch and the guest, but bypasses the panel's physical sensing. No sensitivity or timing settings were changed.

* In a guest UIKit view, 40 taps each at 5, 10, 15 and 20 taps/s yielded 160 began/ended pairs in order. In a slow slide the first 2 physical-coordinate pixels moved the guest by one point at this scale. All eight steps arrived. Two simultaneous contacts kept separate identifiers and paths throughout the stroke; the second continued moving after the first lifted.
* On UNO Free 1.0.5's actual keyboard, the six-key sequence QWERTY was complete at 5 and 8 taps/s in the repeated runs. At 10 taps/s with a 40 ms hold, results varied between QERTY and QWERTY. Holding each key for 70 ms at the same rate left only Q in both trials. With the input stream established before the first touch, the 5, 8, 10 and 15 taps/s runs with a 40% hold entered the full word. At 10 taps/s with a 70% hold, only Q appeared. At 20 taps/s with a 40% hold, the result was QTY. The icon picker responded to a swipe. The UIKit results alone do not establish that a game processes every touch. Whether the losses originate in the guest game loop or in the timing of guest callbacks remains open.
* In the Nokia 5800 Calculator, separate clean entries produced `123456` at 5, 10 and 15 taps/s. At 20 taps/s two independent runs displayed `1456` and `13456`. Sliding from 1 across to 3 canceled the calculator key; it did not type the intervening keys. Holding 1 and 3 with two contacts and lifting them separately entered only 1. This does not establish two-finger support for other Symbian programs.
* One exploratory instrumented run aborted in OpenSL audio stream destruction during shutdown. The subsequent isolated entry and gesture runs completed. This teardown failure was not counted as a missed tap.

The expanded guest probe logs the coordinates and identity of every moved, pressed or released contact. The local raw traces and in-game screenshots are in `build/checks/20261211-touch-rate/`.

## UNO Free rapid-entry fix

UNO Free's `CTouchScreen::TouchEnded` marks a pending release. The first subsequent `CTouchScreen::Update` marks it for cleanup; the second calls `ClearTouchData`. A new press inside that interval can be lost even when UIKit delivers it. Guest-frame traces from the name editor showed a release and the following press in the same presentation interval or only one interval apart. Spacing the two by a single frame still lost letters.

The local combined tester enables frame-sampled input through the bundled profile for `com.gameloft.UNOFree`. A press and release can each be observed by the guest, with the two required updates between a release and the next press by that finger. Other bundles keep normal dispatch. First presses do not wait for a frame. Touch events retain FIFO order; slow or paused rendering and a prolonged burst cannot impose indefinite waits.

| Retroid check | Result |
| --- | --- |
| UNO Free 1.0.5, six distinct keys at 10 taps/s, 70 ms down / 30 ms up | Baseline entered Q or QERTY. One-frame spacing entered Q. The two-update profile entered QWERTY in both traced runs and all six repeat runs with the shipped default and the original user settings (36/36 letters). |
| Six-key bursts at 15 and 20 taps/s, 40% hold | Each burst entered QWERTY. Sustained typing at 20 taps/s was not measured. |
| UNO icon picker | A finger swipe scrolled the available icons. |
| UIKit probe with the ordinary profile | The guest received all 40 press/release pairs at 20 taps/s. A drag and two simultaneous moving contacts retained their coordinates and identities. Releasing the first finger allowed the second to continue. An injected controller A press generated one guest press and release. |
| Duck Hunt Crazy 1.6, ordinary profile | Entered Round 1 and fired one shot. Ammunition changed from 13 to 12. |
| Overlay and host rotation | Opened the menu while holding a guest contact; after resuming the guest received a release and accepted a fresh tap. A center tap reached the center of the guest in both host orientations. Restored the Retroid's original free rotation setting. |

The test used the existing ARM64 tester installation with USB-injected input and muted media. The guest patch was checked against the pinned revision after the arguments patch. Build SHA-256: `687327b648a3604e09cf12e25f51562c05023c7b4df6df8e30886db661b35a66`. The public release and shared tester APK were not republished. Logs, traces and screenshots: `build/checks/20261211-uno-frames/`. This build addressed touchscreen responsiveness. A subsequent [offline Quick Play check](2026-12-11-uno-quick-play.md) verified the deal and a player turn.
