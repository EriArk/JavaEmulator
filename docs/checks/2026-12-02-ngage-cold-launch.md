# N-Gage 2.0 direct launch and LCD presets on Nokia N95

On a Retroid Pocket Classic running Android 14, a cold launch of the installed Asphalt 3 v1.2.7 from its AbyssME card intermittently left a white guest screen with Original selected. Back still opened the game menu. Other cold launches of the same card reached the language screen. The tested virtual phone was an N95 RM-320 with N-Gage 2.0.

## What happened in the guest

An isolated copy of the same phone allowed inspection after startup. In a white-screen run the game's primary thread had stopped with exit code `-1000002`. Its DSA sync thread was still waiting on a semaphore. There was no focused guest window. The old host waited for process exit, so it missed this failure. The code alone does not identify why Nokia's game runtime rejected that launch.

AbyssME now observes the actual primary thread returned when starting a platform-only game. If it exits with an error while other threads survive, the host closes that session and opens the installed Nokia launcher on the same phone. Select the game in Nokia's UI. A long press on an N-Gage 2.0 library card also offers **Open N-Gage 2.0 launcher**. Opening the launcher does not require an installer or a new phone. The launcher uses its own controls and display profile.

## Device checks

- On the private candidate, separate direct card launches reached the Nokia recovery launcher (native PID 31480) and the game itself (31792). The recovery screen matched the manually opened Nokia launcher. [Recovered launcher](../../screenshots/development/2026-12-02-ngage-launch/recovered-launcher.png)
- A direct session accepted English after LCD Soft → Keep → Resume. LCD Classic → Keep → Resume reached Instant Play. Original → Undo retained Classic and the game loaded a race. Original → Keep returned to the race. On the final APK the saved effect values after Soft/Keep, Classic/Keep, Original/Undo and Original/Keep were 1, 2, 2 and 0. The race advanced from countdown to 69 km/h. Gamepad events were injected over USB. [Classic after Undo](../../screenshots/development/2026-12-02-ngage-launch/lcd-classic-race.png) · [Original after Keep](../../screenshots/development/2026-12-02-ngage-launch/original-race.png)
- The independent moving-frame test entered a race, passed its initial sampling and failed its motion threshold after an ordinary Resume, before it changed a preset. The controlled input and scene transitions above were checked separately.
- Two fresh N-Gage launcher sessions from the card action reached the game's language screen after selecting Start Game. The private tester was updated in place. The final APK SHA-256 was `6f158aa4c8636f8f0e00cbf9fc30269b990a169cd7d0618c9c2a2b1d0c045753`. Across the final install, the external game-file inventory (4,419 paths) and 166 sampled data/save hashes matched.
- This check covers one game edition. The reporter did not supply the affected title, build or device. The original LCD complaint remains open. No public APK or Nextcloud asset was replaced.

[Issue #48](https://github.com/EriArk/JavaEmulator/issues/48)

## December 3 cold launches on N95

Tested the existing private combined ARM64 APK on a Retroid Pocket Classic over USB. Its SHA-256 was `bde660115b3dfbf6b3a19f29d066a96d4f8fc89b8b05fe2aa1628a8d4c12172c`. Before each library cold launch, AbyssME was force-stopped and the absence of its Symbian process was checked. Gamepad events were injected over USB.

| Game | Launch and live preset checks |
| --- | --- |
| Frozen Bubble, portrait 240 × 320, Symbian | Opened its library card on the existing N95 RM-320. With Soft kept, entered level 1 and fired a bubble. Kept Classic and fired again. Previewed Original and used Undo, then fired with Classic still visible. Kept Original, resumed and fired again. [Board after Undo and a shot](../../screenshots/development/2026-12-03-n95-lcd/undo-shot.png) |
| Age of Empires III, N-Gage 2.0 trial 1.5.2 | Installed the [trial](2026-12-02-ngage-platform-uninstall.md) through the Nokia launcher on a disposable copy of the N95. After a force-stop, opened the installed game's AbyssME card and selected Try Game. Soft → Keep → Resume advanced from the title to Play. Classic → Keep → Resume opened Campaign. Original → Undo retained Classic (saved effect 2) and the game loaded the first Malta mission. Original → Keep → Resume restored effect 0. Input advanced the briefing to the wood-gathering objective and the Town Center controls. [First mission in Classic](../../screenshots/development/2026-12-03-n95-lcd/aoe-classic-game.png) · [Town Center in Original](../../screenshots/development/2026-12-03-n95-lcd/aoe-original-map.png) |
| Xump, Symbian | Two fresh processes, one started by the fixture and one from the library, failed before the first preset change. Both logged a read at `0xC9263000` in the Xump thread and the guest reported `KERN-EXEC 3`. This startup failure is reproducible separately from the LCD report. |

After testing, the original N95 was active with its three indexed games. The disposable phone, its library entries and the temporary instrumentation package were removed. The two playable games did not reproduce the freeze. The title and firmware used in the original report are still unknown.
