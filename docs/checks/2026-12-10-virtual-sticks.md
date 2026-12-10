# Gamepad virtual joysticks

The implementation for [#175](https://github.com/EriArk/JavaEmulator/issues/175) is on the development branch and installed in the local combined ARM64 tester on Retroid. Public release and shared tester downloads have not been updated for this change.

## Setting up a game

In **Controls**, choose the **Gamepad** touch layout. Set **Direction control** to **Circular joystick** for the left thumb, or keep the D-pad. Enable **Right virtual joystick** independently. Its directions start unbound. The editor lets you assign cardinal and diagonal actions, adjust each stick's dead zone and place each stick as a single control. For example, the left stick can move a player while the right sends keypad 2, 4, 6 and 8. An independent OK button remains available with the left stick.

Mapped keys are the default output. The editor also offers **Native axes** for both sticks on Zeebo and the left stick on Caanoo and Tapwave Zodiac. Releasing a touch stick restores the most recent physical position for that pair. The settings travel with reusable touch profiles. **Tactile feedback** controls pulses on entering or changing direction. Android's system haptic preference still applies.

## Verification on December 10

- Updated the installed combined tester in place. The SHA-256 of its installed base APK was `73ad46f711329e3e722c7b77f41777f88582edc6c0f1a1120f244d9576d7c376`.
- On Retroid Pocket Classic, exercised the original D-pad and the dual-stick layout in 2005 Real Football, used the mapped right stick in the menu and reached the pitch. In Mophun V-Rally 2, selected a car and steered during Time Attack. Touch input was injected through Android. Media volume stayed at zero.
- On the Android 11 emulator with the Phone build, reached active Real Football play with the stick deflected at 13:00. Nine touch and feedback instrumentation tests passed there.
- Launched Snakes (N-Gage), Metal Slug (WIPI) and Galaxy on Fire (Zeebo) with the new layout on Retroid. Also opened the Caanoo and Zodiac hosts with native output selected. These checks covered launch and control presentation. The two native pairs and restoration of physical values were checked with an instrumented Android sink. Physical dual-stick hardware and guest-side proportional motion were not independently measured.
- Thirty-two Retroid input tests passed, covering stick capture, simultaneous stick and button holds, shared guest keys, neutral release, angular and radial thresholds, native pairs and tactile transitions. Android vibration history recorded a completed request with feedback enabled and a request ignored for system settings when system haptics were off. No additional request appeared across the Mophun check with per-game tactile feedback off. Motor feel was not evaluated.
- Another 37 Retroid profile and preview tests passed, including a dual-stick profile restored from a portable backup after undoing a per-game change. Both dead zones and the custom right direction binding survived.
- All 8,041 baseline library file paths remained present. Eleven sampled save files retained their hashes. Restored the seven titles' original test configurations byte for byte and removed the instrumentation package.

Top row shows the same Real Football prompt on Retroid with the D-pad and both sticks. Bottom row shows steering in V-Rally 2 on Retroid and Real Football gameplay in the Phone build.

![Gamepad layouts and touch input in two games](../../screenshots/development/2026-12-10-virtual-sticks/gamepad.jpg)
