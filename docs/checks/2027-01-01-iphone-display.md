# iPhone OS frame delivery on Android, 1 January 2027

## Device and method

We left the second [Bloodline](2027-01-01-iphone-armv7.md#bloodline-2-on-the-handheld)
on the bridge in a local test copy of Infinity Blade 1.4.3 on a Retroid
Pocket Classic running Android 14. Each of three private diagnostic APKs
ran one comparison within a single game process. We alternated two paths
in the order A B B A B A A B, about 12 seconds per window, without input.
Each result below divides total guest presentations by the four windows'
total time, about 48 seconds per path. Compare A with B **within a row**.
The phone model, scene and game were fixed. CPU frequency, thermal state
and background activity were not controlled across runs.

| Change tested | A, guest FPS | B, guest FPS | What changed |
|---|---:|---:|---|
| Host checks SDL swaps before PixelCopy | 11.96 | 12.09 | SDL was still swapping 60 times per second on both paths. |
| Cache GLES entry points per context | 13.46 | 27.57 | Average time loading GL entry points per guest frame fell from 49.88 to 0.16 ms. |
| Reuse a matching opaque frame with the cache on | 35.00 | 34.95 | Successful host copies per second went from 59.99 to 35.04. |

* The lookup comparison's A windows measured 13.65, 13.57, 13.32 and
  13.32 FPS. B measured 27.63, 34.54, 26.55 and 21.55. The wide range
  matters. This does not establish a sustained frame rate for combat,
  the whole game or other Android devices.
* With opaque frame reuse, total process CPU time dropped from 1,236
  to 1,152 ms per second and UI thread time from 165 to 135. Multiple
  threads can consume more than one second of CPU time per second.
  Neither side reported a PixelCopy error. The purpose of reuse is
  to reduce redundant work when a submitted picture stays on screen.
* The initial diagnostic recorded 6,048 SurfaceFlinger presentation
  timestamps in 100.78 seconds. An Android surface presenting at 60 Hz
  was quite consistent with the game producing about 12 FPS.

## Implementation boundaries

* [SDL documents context-specific function addresses](https://wiki.libsdl.org/SDL2/SDL_GL_GetProcAddress).
  Each Android GL context owns its lookup cache. Reinstalling the
  generated dispatch tables on every switch preserves ES1 extension
  names and ES2 core aliases. There is no cross-context address cache.
* Only one unmodified opaque EAGL image in a plain tree can skip a
  composite. We still run display callbacks and the event loop.
  Animations, auxiliary content, cursors, forced redraws, changed
  geometry and new pixels use the ordinary path. Static content
  gets a full redraw at the first scheduled opportunity after 100 ms.
  The final source times this interval on the host clock.
* [PixelCopy](https://developer.android.com/reference/android/view/PixelCopy)
  copies from the most recent queued buffer. The host acknowledges only
  the SDL serial requested at the start of a successful copy. A swap
  during the request remains pending. A surface change invalidates late
  callbacks. A resize also discards old dimensions. A moving or hidden
  gamepad cursor can redraw from the last image. Cores without the
  counter keep requesting copies. Show FPS counts guest presentations.

These measurements use private counters and switches. Neither a game
file nor measurement controls are part of the distribution recipe.

## Second bloodline on the uninstrumented core

The dev40 diagnostic APK ran on the same handheld with a private save
directory, the production Java frame path and an incremental release
build of the native library. The APK digest was
`72038141c34c4df0cf9b45e00456b747d5fdf7116e08151b8900de8e71f8f70a`.
The native digest was
`6aa45be754d1b922a3e47c51deeaeb46723ec4d91f7d01f051a2320432d6c37b`.
This was a development package, separate from the two distribution APKs.

1. The saved game's digest matched the previous diagnostic after the
   upgrade. The bridge reopened with 453 gold. A held direction moved
   the crosshair. A touch hid it. Visiting Android Settings and going
   back restored the image and controls in the same player process.
2. The first fight in Bloodline 2 registered swipes and parries. Selected
   combat screenshots showed 34 or 35 FPS. The reward was 391 gold.
   The character reached level 5 and used three points on attack.
3. After quitting via the player menu and launching from the same
   library card in a new player process, the game resumed past the
   bridge. Character showed level 5, 17 attack, 844 gold and no unspent
   points. The test used ADB input. It does not verify physical controls,
   audio quality or all game paths. Private saves and captures stay local.

## Source and regression checks

* Rebuilt the source tree from the reviewed supplement. Four of 6,720
  files changed from the audio revision. All four matched the tested
  sources. Checkout SHA-256
  `8493f541258d89b606524cd8203cc4b972b0e5b3c83551fb7337a29a176c6241`.
  The 19-file recipe SHA-256 is
  `e32dc65a2b5f8683662b5141d88daf4f194d455333abda0a2f80ca306cd7d4b0`.
* The [host regression](../../engines/iphone/tests/SdlHostCheck.java)
  compiled the actual activity against staged SDL and shared declarations
  and ran the frame cache with overlapping copies, failure and retry,
  surface invalidation, resize, cursor redraw and the legacy counter.
  Platform preparation passed 22 tests, source review 10 and offline
  iPhone staging 3. The server snapshot includes the display patch.

## Other display paths on Retroid

We opened five independent guests generated by
[es2_triangle.py](../../engines/iphone/tests/es2_triangle.py)
in dev40, then quit each via the game menu. Cyan at launch changed
to yellow on touch. Each draw logged a black corner, the corresponding
center color, zero GL error and a successful presentation.

| Fixture | Observed on the handheld |
|---|---|
| ES1.1 Arrays | 320×480. Held D-pad input moved the cursor on the static frame. Touch hid it. A restored cyan. Three passes. |
| ES2 MSAA | 320×480, two samples. The yellow frame survived a trip to Android Settings and back in the same player process. A restored cyan. Three passes. |
| ES2 RGB565 | 320×480. The ES1 → ES2 → ES1 capabilities check passed. Two color passes. |
| GL Landscape Left | 480×320. Android (273, 384) mapped to window (100, 374) and view (106, 100). Two passes. |
| GL Landscape Right | 480×320. The same point mapped to window (220, 106) and view (106, 100). Two passes. |

These are test programs. ADB delivered button and touch events. Local
evidence includes the five `qa40-*.log` files and the matching handheld
captures. No physical controller or device rotation claim.

## Clean ARM64 rebuild

An offline one-worker build in the [isolated builder](../REMOTE_BUILDS.md)
restored the source and compiled both libraries independently of dev40.
The source snapshot came from `9790e115f872c436a55d821a701c47e17d5e1826`
and had SHA-256
`8ae1743327776f914df720954d9276324fd4c40035706e39af3f97bf820c9c88`.
The clean stage passed the native link check, the actual SDL declaration
check, the compiled frame cache regression, GLES registry review and the
five source notice checks. The two compiled libraries are separate from
the incremental diagnostic. Build paths include unique SDL working
directories. Matching source does not imply a byte-identical library.

| File | SHA-256 |
|---|---|
| libtouchHLE.so | `71a7ad6e088ab08dc939d9c789a7869fe54327859b99fb9c2939984ac3216f7d` |
| libSDL2.so | `b28791fea7304cdc7632fa40a656d12b76111a0a1bf36059bef12c844e407fbd` |
| Intermediate platform inputs, 2,489 entries | `3f0bb6a77eadd152c5b31737865693e4498bb465b03dd5e3dfefcd211109128e` |
| Intermediate platform sources, 1,926 entries | `1e7a78df53ef5f8d648dfa8c7a1eecc9a48e9375e0fc4222368fee9825ab5030` |

The last two digests select the pair for the joint source export. The
downloadable platform supplement also contains portable sources and has
its own release checksum.
