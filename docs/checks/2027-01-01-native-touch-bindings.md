# Playdate bindings under a GP32 touch default, 1 January 2027

Local source on `main` at `442d66fd` plus this change.
[#194](https://github.com/EriArk/JavaEmulator/issues/194) and
[#190](https://github.com/EriArk/JavaEmulator/issues/190).
The [native phone check](2026-12-30-touch-import-review.md) covered keypads.
This check uses two different native handheld control sets.

## Reproduction

1. In the underlying touch defaults, set Playdate A to B + A in that order
   and leave Dock explicitly unbound. Open a Playdate game with no named
   assignment or local mapping override. Confirm both choices.
2. Export a generated native GP32 layout with A mapped to Select and its
   landscape width set to 0.80. Import the file as a named profile and
   select **Default for all platforms**. Reopen Playdate and tap A and Dock.
3. Map A to Menu for this game, save and reopen. Reset only the platform
   button mappings, save, reopen and export the Playdate layout.

The host probe pressed the center of each key at 360 × 780, 480 × 480 and
800 × 400, density 1. All three sizes agreed. Every release cleared the
held keys.

| Playdate state | Before, A / Dock | After, A / Dock |
| --- | --- | --- |
| Original defaults | B + A / unbound | B + A / unbound |
| GP32 selected | A / Dock | B + A / unbound |
| Game edit reopened | Menu / Dock | Menu / unbound |
| Mapping reset and reopened | A / Dock | B + A / unbound |

Before the fix the adapted and reset exports contained an empty native
mapping table and lost the chord. After reimport they now retain both
bindings and the chord. Playdate inherited the 0.80 width in both runs.
GP32 kept A → Select. The catalog bytes stayed unchanged through game
edits, resets and exports in each run.

## Change and checks

[SharedProfiles.Store.projected](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java)
previously overlaid a filtered mapping table that had dropped the target's
own slots. That removed the first key of the chord and reactivated Dock.
A default from another control set now omits `platformTouchMappings` from
the overlay. The underlying target table remains in effect and game
overrides still apply last. The settings inspector reports the underlying
default for that field. Manual template copies, the editor and file
formats are unchanged. This does not reconstruct bindings missing from
previously exported files.

The new [TouchInheritanceTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchInheritanceTest.java)
method `foreignNativeDefaultKeepsTargetBindingsAfterGameReset` failed on
the original code with A alone (−5) instead of B + A (−7, −5). The same
compiled method passed after recompiling only SharedProfiles, one test
and zero skips. It also edits Dock independently and checks the exported
copy after reset. A separate 16-case check passed for GP32 and Playdate,
each with a live or stored control set and an explicit null, empty table,
unbound action or remap. Reset restored the correct base in each case.

## Scope

Local scratch under `build/continue-0101/native-touch-bindings` contains
`probe-before.log`, `probe-after.log`, `junit-before.log`, `junit-after.log`
and `overrides.log`. OpenJDK 17 targeted Java 11 with JUnit 4.13.2, a
128 MiB heap, Serial GC, one active processor, nice 19 and the shared
CPU lock. JVM starts were below 77 °C. Only generated data was used.
The [host setup](2026-12-30-touch-visibility.md) uses Gson streaming,
plain file I/O and Android stand-ins. The deck's native layout, key
resolution and held-key methods matched the checkout. Reopens used
fresh models in the same JVM.

No Android run, APK build, release check or hardware acceptance. On
Retroid, verify existing games and saves after the update, repeat the
import and reset through the UI, then cold-launch both games. Check
touch press and release, controller navigation and the Playdate crank.
