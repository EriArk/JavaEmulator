# ARMv7 iPhone OS guest on Android ARM64, 1 January 2027

## Scope

Private development builds on a Retroid Pocket Classic running Android 14,
in a separate Android user. Input came from ADB. The emulator ran the
original app's ARMv7 slice with an ES 2.0 context. The installed diagnostic
package had its own sandbox, a debug signature and a subset of platforms.
Neither signed RC 14 edition contains the changes below.

## Three original rendering probes

The [generator](../../engines/iphone/tests/es2_triangle.py) creates independent
ARMv7 guests using Python's standard library. Run each command in a fresh
directory. Use the iPhone OS shelf to install the resulting files.

```sh
python3 es2_triangle.py --mode es1 ES1Arrays.ipa
python3 es2_triangle.py --mode es2 Triangle.ipa
python3 es2_triangle.py --mode msaa ES2MSAA.ipa
```

| Test | IPA SHA-256 | Private check |
| --- | --- | --- |
| ES 1.1 indexed arrays | `420e6959e4e95f581a4c2f03d0ce859fc00328adf7c5819d62af5b266fc2fd2d` | dev13 |
| ES 2.0 triangle | `6e9564a9018edb8f223bc3774091e4ab99f98bd1274ab67ba703f941d66eb083` | dev01 |
| ES 2.0 multisample resolve | `0ae92cdb203d87d53e18adb4bb2f755fd240ba5c0f33588ad53e0abd48453b0f` | dev13 |

In each program the center changed from cyan to yellow and back to cyan
on two separate taps. The corner stayed black. All nine readbacks had
zero GL error and a successful present. The multisample test used two
samples on a driver reporting a maximum of four. The menu exit returned
to the shelf. The two dev13 guests were installed in one selection.

Retained local records include `triangle-test2.log`, `gl-es1-final.log` and
`gl-msaa-final.log`. The dev13 diagnostic APK SHA-256 was
`8b7823938c626028f8764df224b5233968b45dee79836463772bad2e79249a5b`.

## Infinity Blade 1.4.3

The owner authorized a closed compatibility test of build 7982.136.
No game files, screenshots, saves or download links are included here.

* The earlier Public RC 14 and Tester RC 13 imports stopped during launch.
  The first native failure was an unaligned access to a 32-bit halt flag.
* The private core reached the title screen after changes to ARMv7 startup,
  object and block lifetimes, dispatch and wide strings. It then ran the
  introduction with subtitles and entered the shield tutorial.
* In dev18, holding the shield twice reduced its counter from 23 to 21
  with health still at 1440. Blocking a chain enabled the attack prompt.
  Swipes triggered a hit and the opponent's health fell from 500 to 456.
  The story continued. A missing file manager method stopped the first save.
* In dev19, three blocks at full health enabled the same prompt. The
  subsequent save attempt created an empty file before encountering a
  missing CommonCrypto call. A file's existence alone cannot show recovery.

The dev18 APK SHA-256 was
`f4aa9311cda98ed58264e4badccbd3d2ce86982d86de213b88116d6f4af968d7`.
Retained diagnostic captures include `dev18scene4`, `dev18-tut4b`,
`dev18-strike` and `dev19-strikes`. The two failure records are
`phone-dev18-end.log` and `phone-dev19-save.log`.

## Independent checks and limits

[HyperHLE-Reborn](https://github.com/KlugKlugTG/HyperHLE-Reborn/tree/95550db8d34721506edba87ff43b574bf75eb5c1)
lists the title as playable. Its [landscape change](https://github.com/KlugKlugTG/HyperHLE-Reborn/commit/f721a8c925f36e396ff0a30b442168ac69fdd881)
and [numeric prefix handling](https://github.com/KlugKlugTG/HyperHLE-Reborn/commit/09fc811e441d485b8287a4c47c749a0abe19b2fd)
identify useful checks for drawable geometry and texture selection. The
results above come from the AbyssME host and its own touchHLE changes.

No complete playthrough, physical button test or listening check. A
SurfaceFlinger presentation rate measures Android composition. It does not
establish the frame rate of the guest game.
