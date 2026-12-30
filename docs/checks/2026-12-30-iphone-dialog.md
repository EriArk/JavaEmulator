# iPhone component notices in About, 30 December 2026

**Private Android 13 x86-64 dialog check for #161.** In **About → Licenses**,
scroll past “App icon made by Nokia64”. When an optional player supplies
notices, the dialog displays the SDL conversion, OpenAL Soft, Khronos and
two gl-rs credits in that order. Each title includes the platform name.
Each original text is plain UTF-8, including the two gl-rs comment blocks.

The [fragment](../../app/src/main/java/ru/playsoftware/j2meloader/info/LicensesDialogFragment.java)
keeps the [base HTML](../../app/src/main/assets/licenses.html) and the
standard menu dialog. It reads only the five named assets present under
`licenses/iphone/`. An absent directory leaves the base text and its spans
alone. An unreadable optional file is logged and skipped. The package
assembler still checks [all five names and digests](2026-12-30-iphone-five.md)
when the option is selected.

## What ran

The [isolated activity](../../tools/iphone-probe/android/NoticeProbe.java)
opened the app's actual About fragment, menu builder and palette. Only the
host activity and its empty background belong to the test. The activity
cannot run under a normal app ID. It checked the displayed message against
the HTML and each staged source file, in order, exactly once. A separate
call with Android's system assets returned the original spanned object.
That last check exercised the empty-directory case without another APK.

| Viewport at 320 dpi | Mode | Input and visual check | Lines |
| --- | --- | --- | ---: |
| 720 × 720 | Modern, AMOLED | D-pad focused Licenses, A opened the dialog. End and Up reached the final gl-rs heading. B dismissed it. | 412 |
| 640 × 1200 | Modern, AMOLED | Tap and swipes reached the boundary between the original text and SDL. | 412 |
| 1200 × 640 | Modern, AMOLED | Tap opened Licenses. End and Up showed the final heading and the developers' names. | 362 |
| 720 × 720 | Classic | Tap opened the platform dialog. End and Up showed the final heading and wrapped text. | 450 |

All four cold launches passed. I inspected the original headings, the new
credit text, contrast, wrapping, scroll position and controller focus in
the captures. The title remained fixed while the message scrolled. Standard
About links and external destinations were left unopened. Navigation used
injected Android key and touch events.

## Reproduction and local evidence

Use a disposable test-only AppCompat host with application ID
`io.github.eriark.abyssme.notices.test` and the regular app resources.
The private launcher requires `android.permission.DUMP`. Package only the
base HTML and the [five pinned files](2026-12-30-iphone-five.md#selection-and-verification)
as assets. Use the normal screenshot settings provider for palette lookup.
Start `ru.playsoftware.j2meloader.info.NoticeProbe` with boolean extra
`classic` for the last row. Open Licenses, check each `NoticeProbe` line
and compare the original files with the APK members. Stop the test app
between profiles. Remove it and reset display overrides afterwards.

The local Linux scripts under `build/continuation-1229/credits-android/`
used `tools/remote-build/test-build.py`. Private run directories under
`build/test-runs/` were as follows.

* `20261230-185607-sq_l3la8` compiled the dialog host with the original
  resources and resource IDs. An order difference between path and string
  sorting stopped the initial manifest comparison. All six asset hashes
  matched when sorted.
* `20261230-185807-fl0brmz9` reused those DEX and resource bytes. The
  aligned, test-signed APK had SHA-256
  `a38d78ae39c8f570c48a2094e2761c30a76d6bde76680c8edac267653e414bec`.
  The archive contained exactly the six checked assets and no native library.
* `20261230-185844-eq_04i4n/evidence` holds `combined.log`,
  `ui/index.html` with 14 captures, the initial and restored display values,
  and the empty application list after removal.

The five texts came from the two local native files and three checked
extractions. This host isolated the user interface from the iPhone native
engine. A two-file APK, full assembled platform pair, Android ARM64,
Retroid, game launch, upgrade, release packaging and redistribution approval
remain outside this result.
