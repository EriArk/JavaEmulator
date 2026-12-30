# Crazy Cobra V2 from a copied handset record on Android, 30 December 2026

**Private Android 13 x86-64 check for #60 and #161.** A new process
restored level 002 partway through a turn. The restored display and the
next 11 distinct observed ARGB checksums matched the first run and
the [Linux trace](2026-12-30-exen-level.md) at 9,625–12,375 guest ms.
The snake collected three pills in total. [Arena and EXP1 recovery](2026-12-30-exen-math.md)
were tested separately on Linux. The Android player included that fix.

## Procedure

The [private activity](../../tools/exen-probe/android/ExnCard.java) supplied
a fresh library. It used the production ExEn installer, artwork provider,
system file importer, settings, card launch, player, keypad, controller
mapping, pause and save dialogs. The test entry point replaced the library
browser. It required a test-only package and the portable debug selector.
The [observer](../../tools/handheld-frame-probe/android/CardScreen.java)
read already presented frames. It did not advance the guest or alter input.

1. Stage the [three verified local inputs](2026-12-29-exen-runtime.md#inputs-and-scope)
   in the isolated external files directory. The player reads `gensimu.exe`
   as data only. The fourth input, `prior.dat`, is the 2,048-byte payload
   of the [level 002 EEP1](2026-12-30-exen-level.md#starting-card) with
   SHA-256 starting `df0c0c0e`. Verify its identity fields and checksum
   before taking bytes 12 through 2059 inclusive. This is a guest-written
   record in the previous file layout, not an upgrade of a Handyplay app.
2. Use phases `prepare` and `install`. The game imported as **Crazy Cobra**
   on shelf 73 with zero plays and a 132 × 176 PNG. The expected missing
   system file cleared after importing the simulator. Mark the game as a
   favorite and enable Show FPS and the phone keypad. Preserve the old
   file on the fresh card. Use `play`. The copy notice appeared on launch.
3. Tap 5 at Play and use controller A for Continue. Check level 002, then
   OK and 5 for the field. Use Back → More → Save state after the first
   pickup. On the lower right edge press Up, then pause. Choose Exit game
   → Leave without saving to retain the earlier slot. The `inspect` phase
   reported one play.
4. Stop both processes. A second `play` verified the same card hash, icon,
   favorite, FPS setting, old file, system files and manual slot. Navigate
   to More → Load state with D-pad focus and A. Repeat Up and pause.

| Evidence | Result |
| --- | --- |
| Main / player PID | 17708 / 17812 → 18225 / 18250 |
| Old `eeprom.dat` | 2,048 bytes, SHA-256 `ac2c221aeb5e3856f2be0f480c03c9c6d3e3a9da65febdebd9f087a61d8ceba6` |
| Player `portable/eeprom.bin` | 2,064 bytes, SHA-256 `d551570ef0f32e8dfd837b12338f446aad3bd642b0ddecf9d42aa5d79bc3948a` |
| Manual `portable/slot.exnstate` | 281,995 bytes, SHA-256 `e37ed99c7dcd9451f9226f6f08f209578d3290172b8d4d9604017711a18abd55` |
| First and last matching ARGB CRC32 | `6d043045` and `07f18160` |
| Presentation | 720 × 720 at 320 dpi, 132 × 176 LCD, shared 8 FPS reading in each process |
| AAudio | Seven successful opens and closes. Output quality was not evaluated. |

The app measured its own private file hashes. Waydroid denied direct shell
access to the portable directory and did not support `run-as`. No files
were changed to grant access. The isolated app was removed and display
overrides reset. No Retroid, ARM64, production signing, physical controls,
full game, speaker or in-place upgrade check.

## Build and evidence

The local scripts under `build/continuation-1229/exen-android/` used
`tools/remote-build/test-build.py`. The x86-64 test link used the
[Android 29 inputs](2026-12-30-gp32-pair.md) and Clang 20. The C++ subset
came from [AOSP clang-r547379](https://android.googlesource.com/platform/prebuilts/clang/host/linux-x86/+/70a12c4fe88940ab2b0e6d763492dffa2f07e15a/clang-r547379/).
The header and NDK x86-64 library Git trees matched
`6ac56266fada7daaebd5f0b676cb65040c58cc2e` and
`0357838ad8ddd679193b7ba11b98f4c61db4e4f3`. The Android `__config_site`
selected `__ndk1`. The single shared object used static libc++, libc++abi,
unwind and builtins. All 11 JNI methods and 16 KiB ELF load alignment
were checked. The package carried the player and toolchain notices.
This was a targeted test link, outside the ARM64 release recipe.

Local run IDs under `build/test-runs/`, each with an `evidence/` directory:

- `20261230-184134-uph52cqf` contains the C++ input ledger and tree checks.
- `20261230-190436-ek_dbrbe` contains the final linked objects, two
  updated units, the previously verified remaining objects and DEX.
- `20261230-190646-b5bllzfk` reused the same code after separating a
  directory and receipt path. The isolated APK SHA-256 was
  `306e1fe91a5345d9d42cf665acb8eb8e4c57fc64dec97f7aa6d9e8a5b292b212`.
  Its member check found no game, simulator, EEPROM or slot.
- `20261230-190831-id31xsxp` holds `final.log`, `comparison`, `ui/index.html`
  with 13 private captures, input receipts, uninstall and display reset.
