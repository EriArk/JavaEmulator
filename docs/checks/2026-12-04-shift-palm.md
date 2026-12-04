# Palm session recovery and racing-game checks

## Reset a stuck Palm OS session

Open **More → Reset Palm OS state**, then confirm **Reset and restart**. This erases the current emulated machine’s session, including changes and saves inside it. Its imported ROM and application files remain available. Resetting an application also skips its prepared ROM checkpoint on cold start. If the checkpoint cannot be opened, the startup error offers the same action.

On a Retroid Pocket Classic, a controlled damaged m505 checkpoint produced the startup error. Confirming the reset reached the original Palm OS stylus setup. All five pre-existing session files retained their SHA-256 hashes. The exact HotSync freeze in the report was not reproduced. [Reset confirmation](../../screenshots/development/2026-12-04-shift-palm/palm-reset-confirmation.jpg) · [Palm setup after reboot](../../screenshots/development/2026-12-04-shift-palm/palm-cold-boot.jpg)

## Mario Andretti Racing 3D v342 for BREW

The attached ZIP matched the previously diagnosed package byte for byte. It requires the Swerve 2.2.422 RGB565 extension, absent from this distribution. With the provider installed, the game accepted the sound prompt, opened Quick Race and reached lap 1 of 3 on Greenhill on the Retroid. [Race screenshot](../../screenshots/development/2026-12-04-shift-palm/andretti-greenhill.jpg) · [Extension installation and missing-provider check](2026-12-04-andretti-blackberry.md)

## Need for Speed SHIFT for BlackBerry

The original OS7 RAR contains 71 COD modules for version 15.0.38. The Storm 9550 ZIP contains 55 for version 15.0.20. Both use the same MIDlet entry point but have separate versioned library cards and RMS records. The SHA-256 digests of the original archives are `2fe46ee79d0ac656f2ddd989ee324f2f8b9d175d4a1837bd93caf7e24fabf7cc` and `57dc53de3ab398e28ebd5b50bf44c563d95b6a43ab496de430846cb615bed0d5` respectively.

Both games previously stopped on a RIM floating-point instruction before displaying their menus. Their own 3D engine uses EGL and GLES 1.x. The interpreter now handles the required number formats, typed client buffers and class dispatch across sibling COD files. The renderer preserves texture transparency on devices lacking ATC support. The input host supplies touchscreen messages and motion samples. A sleeping sensor thread now returns control to the renderer between samples. [BlackBerry accelerometer API](https://nikita36078.github.io/J2ME_Docs/docs/BlackBerry_API_7_1_0/net/rim/device/api/system/AccelerometerSensor.html)

On the host both editions drove the BMW M3 GT2 in Quick Race. On the Pocket Classic, the OS7 distribution imported directly from its RAR. A controller button event sent over USB selected Quick Race and the car. Its on-screen speed changed from 0 to 61 and then 80 on lap 1. Tapping Pause opened the game's own menu. A nine-second Android playback capture during this run measured −20.9 dBFS mean and −1.8 dBFS peak. [OS7 race on Retroid](../../screenshots/development/2026-12-04-shift-palm/shift-os7-race.jpg) · [Touch pause](../../screenshots/development/2026-12-04-shift-palm/shift-os7-pause.jpg)

The original 9550 ZIP also opened on the Pocket Classic. Touch input selected Quick Race and confirmed the BMW. The lap counter, changing speed, cars and track remained visible after the start. An earlier tester stopped when a collision requested vibration. The final build handled that request and continued driving alongside the other cars. The nine-second playback capture measured −21.8 dBFS mean and −2.4 dBFS peak. These are first-lap checks. A complete race, sustained frame rate and steering by physically tilting the device were not measured. [Storm 9550 race on Retroid](../../screenshots/development/2026-12-04-shift-palm/shift-9550-race.jpg)

## Availability and regression checks

The ARM64 combined tester was built on the maintainer server and installed over the existing Retroid package with the same ID and signing certificate. Its installed APK SHA-256 is `4daeb44ca80a9838e97e83e9864da71093b05e09bd9bfcdc7d2c13c0c91907e8`. This change did not publish or replace a public release.

All 18 BlackBerry host tests passed. They cover default switch branches, wide fields, floating-point arithmetic, optimized matrix multiplication with aliasing, compressed textures, vertex bounds, sensor-thread scheduling and RMS persistence. As a regression check, the original BlackBerry Mega Man Rush Marine also presented its second frame, pixel-identical to the earlier capture.
