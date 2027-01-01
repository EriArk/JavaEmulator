# ARMv7 iPhone OS guest on Android ARM64, 1 January 2027

## Scope

The diagnostic runs used a Retroid Pocket Classic running Android 14,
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
| ES 1.1 client arrays | `420e6959e4e95f581a4c2f03d0ce859fc00328adf7c5819d62af5b266fc2fd2d` | dev13 |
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

## Checkpoints, input and exit

* dev20 added an Android provider bridge for one-shot AES calls. The
  game wrote a nonempty checkpoint, then stopped on a bundle resource
  lookup. With that lookup implemented, dev21 resumed at the next
  bloodline. Dodging and swiping worked in the bridge encounter.
* On exit, the library came back but the guest's termination callback
  continued running. Reopening the card produced a black screen.
  dev22 allowed 2.5 seconds for those callbacks after preferences were
  synchronized in the dedicated Android iPhone process. The deadline
  is checked between guest slices. It cannot stop a blocked host call.
  The process ended, the library stayed open and a new process resumed
  the same bridge checkpoint. The save digest matched across the exit.
* Blocking, parrying and swiping defeated the bridge opponent. The
  reward screen reported 251 XP and 119 gold. After continuing to the
  castle path, the game wrote a 15,353-byte checkpoint. An in-place
  update to optimized dev23 preserved its SHA-256. The game resumed at
  **Look Around** with 360/540 health and 119 gold. The inventory showed
  51/540 XP for the steel sword. Camera drag, collecting a potion,
  entering the next area and toggling the Marrow Fiend information worked.
  After the provider and orientation changes, dev26 loaded the Marrow
  Fiend encounter with the same gold, health and one potion. See
  `dev26-ib-load` and `dev26-ib-stats`.
* The HUD now counts successful visible EAGL submissions once a guest
  starts presenting. UIKit-only apps retain the window counter. Single
  **Look Around** samples were 6 FPS in dev22 and 13 FPS in dev23.
  These are separate builds and point readings, not a performance range.

Private records include `phone-dev22-quit.log`, `dev22r-bridge2`,
`dev22r-flurry0`, `dev22r-rewards`, `dev22r-location`, `dev23-first`,
`dev23-potion`, `dev23-items`, `dev23-toggle` and the per-file digest
lists for `dev22r-afterquit` and `dev23-installed`.

## Four additional original ARMv7 probes

Run from `engines/iphone/tests` and put the generated files outside the
checkout. Each script invocation starts with a fresh generator.

```sh
python3 -B cccrypt.py "$OUT/CCCryptCheck.ipa"
python3 -B save_files.py "$OUT/SaveFiles.ipa"
python3 -B es2_triangle.py --mode landscape-left "$OUT/ES2-left.ipa"
python3 -B es2_triangle.py --mode landscape-right "$OUT/ES2-right.ipa"
```

| Test | IPA SHA-256 | Retroid check |
| --- | --- | --- |
| [CommonCrypto](../../engines/iphone/tests/cccrypt.py) | `35146f94cceb41325ced7bdf2bd67360679ef84ebdc16a408aa0a6f62c8809e0` | dev25 |
| [Save files](../../engines/iphone/tests/save_files.py) | `88c04c953b9bc39330b57917248e2deca8e4add5304e4303953d1a9e5fdaaf1e` | dev25 |
| Legacy controller, left | `667a810ee0a082f0bc798fc4b50156f46b2fd2e8e8a7b9e8e303522648890b73` | dev26 |
| Root controller, right | `acd8cf8e7e8196953bb304e199c7975ea19b600950d1e08a1e5c10c8cae7f921` | dev26 |

The first two probes report via NSLog and have no graphical interface.
In dev23 the first provider call failed with -4306. A diagnostic build
isolated the failure to `Cipher.getInstance`. Calling JNI on the parent
thread stack in dev25 passed all nine operations, including the CBC and
ECB examples from [NIST SP 800-38A](https://nvlpubs.nist.gov/nistpubs/Legacy/SP/nistspecialpublication800-38a.pdf),
padding round trips and a short buffer. The entire log sequence matched
the expected values. This covers the exercised subset of
[CCCrypt](https://developer.apple.com/library/archive/documentation/System/Conceptual/ManPages_iPhoneOS/man3/CCCrypt.3cc.html).

The save probe replaced a longer binary record with a shorter one,
checked same-name and missing-source renames and rejected a write to
the read-only bundle. After menu exit and a fresh process, it read back
the second record. Separate host tests covered write, sync and rename
failures. A file sync and a same-directory rename do not guarantee
recovery after a power loss.

Both landscape probes reported orientation 1 and a black picture in
dev25. In dev26 the view completed initial layout before the controller's
appearance callback allocated the drawable. Both rendered an upright
480 × 320 triangle. The same off-center tap landed at view (120, 80),
with window coordinates (80, 360) on the left and (240, 120) on the
right. Both accepted (0, 0), reported (475, 311) for the drag start
and ignored a tap in the top bar. The center changed color on contact.
The host screen stayed at 1240 × 1080 throughout.

Private records include `fx-dev25-cc`, `fx-dev25-save1`,
`fx-dev25-save2`, `fx-dev26-rzero` and `fx-dev26-ltap`. The dev25
and dev26 diagnostic package SHA-256 values were
`34b1315bbbfae3aa21065cd088214db92686ac3a3f10941b367accf486ca03e3`
and `a31f9af8e9c212c350328d102e75aa84c1bf6b567fc523eeafbd7ef52cd802eb`.

## Two fights, equipment and settings

The optimized dev27 stopped copying the EAGL color buffer for Core
Animation geometry queries. The two-sample readback still passed on
three frames with two touches. After a cold start the game resumed at
the Marrow Fiend. A potion restored 540 health. Directional parries,
blocks and swipes reached the finishing bonus and level 2. The HUD
showed 16–20 FPS at several points during this encounter. Those are
spot readings, not a sustained rate. Spending two skill points raised
attack from 5 to 7. At the castle gates the wallet showed 317 gold.

In dev29 a cold start restored the gates and matched the previous
`SwordSave.bin` digest. Character showed level 2, attack 3 + 4 and
317 gold. Inventory showed 103 XP on the steel sword. Store and Options
opened. The player enlarged the dodge controls, opened the chest and
equipped a bronze axe. After updating the diagnostic APK again, dev30
restored the same game record, kept the new slider position and showed
the axe equipped. Private records include `dev27-upgrade`,
`dev27-confirm`, `dev29-char`, `dev29-inventory`, `dev29-equipped`,
`dev30-dodge` and `dev30-bronze2`.

## Four more original probes

From [engines/iphone/tests](../../engines/iphone/tests), create each
guest in a separate Python process. Use a fresh sandbox for the first
save run and keep the same installation for the second.

```sh
python3 es2_triangle.py --mode rgb565 ES2RGB565.ipa
python3 save_edges.py SaveEdges.ipa
python3 quit_save.py QuitSave.ipa
python3 wide_values.py WideValues.ipa
```

| Guest | IPA SHA-256 | Retroid |
| --- | --- | --- |
| RGB565 | `09f7e4062c80a71f4df8856839c6ad83a17f315d098db11aae34b22fe8f76fd6` | dev28 |
| Save Edges | `aae552f93a517f39a98f38adb8955c368dd86dc5efe2aeb1e7e2ebd8f580c460` | dev29 |
| Quit Save | `6edbfc61e8462bc22905c0a8d8c144a4dcfa35ade4b95770f54e4bc0cbbf4046` | dev30 |
| Wide Values | `04f5e0bf8d00297586357d5d0bb13bc288656f705c28d47857d3e80c0c359866` | dev30 |

* RGB565 caught an incorrect multisampling advertisement in dev27.
  In dev28 the ES 1.1 → ES 2.0 → ES 1.1 checks passed. The indexed
  resolve presented cyan and then yellow with a black corner and no GL
  error. See the [binding input review](2027-01-01-iphone-gles20.md).
* Save Edges matched all 14 log messages. Atomic replacement of a
  timestamped filename kept an open handle readable. POSIX rename
  replaced an existing file. A Foundation move to an existing name
  returned an NSError and preserved both files. Two invalid removal
  paths preserved their directories. A nonempty directory kept its
  child, returned Darwin error 66 and supplied a description.
* Quit Save opened and truncated its own file after a requested
  2,050 ms delay in the termination delegate. It waited a further 650 ms,
  wrote and closed the new record and requested a ten-second sleep.
  The runtime logged the idle timeout and returned to the shelf. A fresh
  process verified all 15 bytes, printed PASS and took the quick exit.
  These are programmed delays. The logs did not measure wall time.
  Only the isolated Android iPhone process has the 2.5 second scheduler
  deadline, with a one-second grace period for recent writes up to four
  seconds total. This cannot protect arbitrary non-atomic saves or
  interrupt a blocking host call.
* Wide Values read 4096 before the comma in `4096,LODBias=1` and
  reported 16 guest bytes consumed. Negative overflow returned the
  unsigned maximum and error 34. The signed hexadecimal zero, both wide
  scan counts and seven UTF-32LE cases passed. The latter include a
  length query, bounded buffers, a surrogate pair, a split pair and
  an embedded NUL. No texture quality comparison follows from this test.

The retained diagnostics include `fx-dev28-tap`, `fx-dev29-edges`,
`fx-dev30-quit-exited`, `fx-dev30-quit-again` and `fx-dev30-wide`.
The dev30 APK SHA-256 was
`e344f9842f758f6cc6b02238feb3097d7fd29dddbd1d160c4e8cb3556e52043c`.
The probe generators are original 0BSD test sources. The authorized
game, screenshots and saves are excluded from distribution.

## Dungeon and a clean native rebuild

In dev30 the player took the lower path, triggered the Warden's super
attack tutorial and won the third fight. The game awarded 272 XP and
384 gold. The balance became 701. `dev30-super1`, `dev30-supercut`,
`warden-v19` and `dev30-rewards` are private records. This incremental
diagnostic ran slowly, including spot readings of 4–7 FPS during combat.

In dev31 a diagnostic APK with both libraries from the [clean
rebuild](2027-01-01-iphone-gles20.md#clean-android-arm64-rebuild)
reopened the checkpoint facing the next opponent. The previous file
digest still matched. The second dungeon fight showed 18–21 FPS at
several points and dipped during the super attack. These are different
encounters. Drawing the Ice 1 gesture in the magic tutorial lit the
on-screen symbol. The fourth victory raised the character to level 3
with 1,179 gold. Two attack points and one health point produced an
attack total of 9 and maximum health of 600. The player reached the
next room. Private records include `dev31-return`, `dev31-rival`,
`dev31-magic`, `dev31-ice`, `dev31-confirm` and `dev31-after4b`.
Diagnostic APK SHA-256
`0dadf66c474191e529403ffa76427579c500258b0fbf0f3520d4476741938280`.
This package used the diagnostic host and does not show release upgrade
compatibility.

## Independent checks and limits

[HyperHLE-Reborn](https://github.com/KlugKlugTG/HyperHLE-Reborn/tree/95550db8d34721506edba87ff43b574bf75eb5c1)
lists the title as playable. Its [landscape change](https://github.com/KlugKlugTG/HyperHLE-Reborn/commit/f721a8c925f36e396ff0a30b442168ac69fdd881)
and [numeric prefix handling](https://github.com/KlugKlugTG/HyperHLE-Reborn/commit/09fc811e441d485b8287a4c47c749a0abe19b2fd)
identify useful checks for drawable geometry and texture selection. The
results above come from the AbyssME host and its own touchHLE changes.

No complete playthrough, physical button test or listening check. A
SurfaceFlinger presentation rate measures Android composition. It does not
establish the frame rate of the guest game.

## From the dungeon to the tower

The same dev31 session reached a fifth victory, with 303 XP shown and a
balance of 1,486 gold. Equipping the Rusty Ring with in-game gold brought
magic to 5. Against the level 5 Iron Golem, the healing gesture lit the
on-screen symbol and health rose from 35 to 405. The sixth victory brought
the character to level 4 with 1,553 gold. Two attack points raised the
displayed total from 9 to 11. At the spiral stairs, the save digest matched
before and after a normal exit from the player. Retained private checks
include `dev31-xp5`, `dev31-heal3`, `dev31-supersix`, `dev31-sixrewards`,
`dev31-stats6` and `ib-dev31-spire-exit.sha`. A fourth-level save was
kept separately from the release packages.

## Signed RC 15 on the same handheld

The [separate package checks](2027-01-01-rc15-candidates.md#retroid-pocket-classic)
start with the old library cards in Public RC 14 and Tester RC 13. Both
signed RC 15 packages ran the same tutorial. In Tester we also won the
bridge fight and reloaded the checkpoint at the gate, with one potion.
The six victories above describe a separate diagnostic installation.

## Bloodline 2 on the handheld

After RC 15, dev33 resumed the diagnostic save at the spiral stairs
on a Retroid Pocket Classic. ADB taps and swipes opened the chest and
reached the lift and throne room. The seventh victory included parries,
a healing cast and a super attack. The guard awarded 1,512 gold, bringing
the balance to 3,303. Equipping the Titanium Horn and buying Slither for
2,850 earned gold left 453. The player also found FireBrand. These were
in-game rewards and purchases with earned currency.

The level 50 God King defeated the player. The cutscene, time jump and
Start Bloodline 2 led to the next character on the bridge. After a normal
exit and complete player process restart the character still had the horn,
Slither equipped, 453 gold, level 4, attack 14, health 480, shield 10 and
magic 5. The SwordSave.bin digest matched at exit, after relaunch and on
upgrading the same diagnostic installation to dev34. This confirms
succession after defeat. Defeating the king, alternate endings, the entire
campaign, physical input and audible sound remain unverified here.

Private evidence includes `dev33-ib-{throne,guard-won,slither,king0,born,b2waiting}`,
`dev33-ib2-{ready,stat,slither}`, `dev34-b2` and the three corresponding
save digest records. See [playback checks and build identifiers](2027-01-01-iphone-audio.md).
No game data or saves are part of these test sources.
