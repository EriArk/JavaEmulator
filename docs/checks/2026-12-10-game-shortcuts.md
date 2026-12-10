# Pinning an installed game on Android

Hold an installed game in the library, open **More → Add shortcut** and confirm in the Android launcher. Tap the resulting home-screen icon to play with the game's existing settings. The action appears on launchers that support pinned shortcuts.

![Frozen Bubble's More menu, Android confirmation and game opened from the shortcut](../../screenshots/development/2026-12-10-game-shortcuts/shortcuts.jpg)

## Retroid Pocket Classic, December 10, 2026

The combined ARM64 tester was updated in place. The installed APK matched the local artifact (SHA-256 `85fad44508f538cac3f21dbb69c5b7e42eaeb59b4953ab152dcf8d4e87edba37`). The default Retroid game launcher hid the action. With Android Launcher3 selected on the same device, the following shortcuts were created from their respective game menus and opened by tapping the actual home-screen icons.

| Shelf | Game | Result |
| --- | --- | --- |
| Symbian | Frozen Bubble | Opened its game menu after force-stopping AbyssME |
| Java ME | g2048 | Opened the game board |
| Mophun | Boulder-Dash | Opened through the managed Mophun game activity |
| N-Gage | Snakes | Reached the Nokia startup screen in the Symbian activity |
| WIPI / SKVM | Metal-Slug | Started the WIPI game activity |

The Java ME, Mophun, N-Gage and WIPI launches were performed in succession, including with a previous game in the background. Cancelling the launcher prompt for Xump returned to the library. An unresolved shortcut carrying an extra file URI stayed in the library and showed the missing-application message. The original Retroid launcher was restored.

The five Android instrumentation tests covered shortcut identity, unavailable items and the existing Symbian launcher-link parser. Identity checks included equal titles, different shelves, virtual phone identities, app variants, renames and replacement editions. Those cases used test records. All 8,041 existing library files were still present and eleven sampled save files retained their hashes. These checks exercised game startup on five shelves. They did not measure gameplay compatibility across the catalogue or repeat the tests on a physically swapped SD card.

**Availability.** Source and local combined ARM64 tester. The shared tester and public release APKs were not replaced for this change.
