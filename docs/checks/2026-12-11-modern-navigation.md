# Modern navigation on Retroid Pocket Classic

The [approved design](../../design-concepts/abyssme-museum-approved-reference.webp) and [Museum issue](https://github.com/EriArk/JavaEmulator/issues/184) give Library, Museum and Archive distinct jobs. Library opens games from the owner's collection. Museum opens an authored visit, hall or device exhibit. Both reach the same Archive catalogue and download queue.

## Library

- The quick strip shows up to six installed platforms. It sums recorded game launches per platform, with the latest play, number of installed games, then shelf ID breaking ties. An older game with a last-played timestamp and no count contributes one launch. The complete platform list remains available through Platforms.
- A platform opens its existing game shelf. Recent launches a game directly and All opens the complete recent list across platforms. Favorites also spans platforms. On the owner's installation this included 2048 and NetHack for Sailfish OS and Gravity Defied for Java ME.
- Home, Platforms, Favorites and Archive form the bottom bar. Modern uses flat toolbar controls and a single-row platform strip. The OLED setting keeps the main background black.

## The historical browsing route

The timeline uses the dated collection to place representative exhibits on a continuous decade rail. Touch can scroll the rail and D-pad focus follows the selected decade. On Retroid the rail showed six decades from the 1970s to the 2020s. Advancing to 2010–2019 scrolled the rail, A opened 25 exhibits, and A opened Caanoo. A catalogue edition also links back to its device. Donut Clicker opened Original Thumby, B returned to the edition, and Play launched the installed game. [Timeline, edition and linked exhibit](../../screenshots/development/2026-12-11-archive/modern-exhibit-routes.webp)

## Controller paths and device verification

Android gamepad events were sent over USB to the installed tester on the Retroid Pocket Classic. The tests exercised the running application. They did not involve a person pressing the physical buttons.

- From Library, R2 opened Museum. From Archive, R2 reached Museum and L2 returned to the existing Library activity. These shortcuts accept digital triggers and the corresponding Android trigger axes. Only digital events were exercised on this device.
- Starting at the Japanese-phone banner, Right selected Mobile phones. A opened the hall and B restored focus to its card. R1 changed the tour and L1 brought the Japanese tour back. A opened its actual six-stop itinerary. Moving down through the gallery reached the bottom bar. Right selected Archive and A opened it.
- The complete recent list included installed games from Thumby, Java ME, iPhone OS, Gamate and PicoSystem. A opened Donut Clicker in the Thumby engine. Returning to Library preserved the collection. The Java ME strip shortcut opened the existing game grid. Archive opened both from Favorites and from that shelf.
- Eleven sampled save files retained their SHA-256 digests after the in-place tester update. The Museum kept all nine halls and its document width matched the viewport at 400 × 752, 480 × 432 and 640 × 432 CSS pixels. The existing display resolution and rotation settings were restored.

[Library and Museum screen captures](../../screenshots/development/2026-12-11-archive/modern-controller.webp)

The private tester APK has SHA-256 `743a0d402a2e897d1b7f9d4ab114016e28ae6e37ca430428ded807e606b6f813`. It was built on the build server, packaged on Data and installed with the existing tester ID and signing key. The earlier signed public candidates predate these changes. The wider #184 exhibit and historical-material coverage remains tracked separately.
