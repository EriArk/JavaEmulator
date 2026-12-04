# BREW and BlackBerry startup reports

## Mario Andretti Racing 3D v342

The supplied ZIP contains the game MOD, its MIF, two BARs, settings and a signature. On Retroid the original MOD requested class `0x0102EBDA` through `IShell::CreateInstance`. The call returned `0x14`, followed by the game's own diagnostic, `Failed to create SWERVE_ENGINE instance`, and cleanup before the first game screen.

The handset collection contained the corresponding Swerve 2.2.422 RGB565 MOD and MIF in both `avp.zip` and `cpd.zip`. Either can be imported through **Qualcomm BREW → Add games**. The loader now searches the BREW library's per-package content directories for providers of classes declared by the game's MIF. The current package takes precedence. Opening this edition without its required renderer gives installation instructions. Games and extensions remain player-supplied.

On a Retroid Pocket Classic the reporter's original ZIP ran unmodified. Already-installed games provided Swerve. The sound prompt, main menu, Quick Race, starting lights, race clock and car appeared. Injected directional input moved the car. On an Android emulator, opening the same ZIP without the provider displayed the missing-extension prompt. After importing `avp.zip`, reopening the installed game reached the sound prompt. [Retroid race screenshot](../../screenshots/development/2026-12-04-andretti-blackberry/andretti-retroid.jpg)

## Mega Man Rush Marine for BlackBerry Storm

Opening the original ZIP in the published Beta 4 ARM64 APK reproduced the reported `waitForGame` AttributeError. Its DEX contained none of the six original Android callback names used by the Python host on `BlackBerryActivity`. The release shrinker now retains those six method signatures. The rebuilt minified APK contains all six. The supplied COD ran from its original ZIP under ARM64 translation on an Android emulator. The sound prompt accepted input and the game reached Dr. Light's laboratory. [Minified build screenshot](../../screenshots/development/2026-12-04-andretti-blackberry/rush-marine-android.jpg)

These are startup and short gameplay checks. The separate intermittent Storm guest exception reported in Fang Island remains open. [Earlier gameplay evidence](2026-11-29-blackberry.md#fang-island-and-guest-exception-reporting)

## Availability

Both Android variants used for these checks were built on the maintainer build server. The combined tester updated in place on Retroid with the existing application ID and signing certificate. All 7,180 inventoried file paths and 187 sampled save-file checksums matched across the final update. The installed tester APK has SHA-256 `351511717168316b2de26a4e797f8c865e972237942f06158f02a1b09f3a4c49`. The public release assets have not been replaced.
