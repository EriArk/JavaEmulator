# Saving an identical touch layout copy, 30 December 2026

Local Linux host work on `main` for #190 and #194. This follows the
[page-level check](2026-12-30-touch-lifecycle.md) and covers the nested
editor's **Layouts → Use as template** confirmation and layout-only save.
The original `GameEdits.java` and `SharedProfileDialog.java` matched
`f17875a967` byte for byte.

## Result

**One host scenario failed before the change and passed afterward.**
The two runs used byte-identical, generated `ActionProfile.abysslayout`
files. No reporter file, game, firmware or download was used.

1. Encode and decode a phone Gamepad with opacity 59 and the bottom
   button mapped to 3. Save it as the global default. Leave one phone
   game unassigned and explicitly link a second game to that same profile.
   Bind a third game to GP32. Save a feedback override in each game.
2. In each phone game's nested editor, confirm a copy identical to its
   inherited layout. In GP32, change only button size to 2. Leave a
   pending Show FPS edit on each parent page. Check `dirty` and call
   `GameEdits.save(Scope.LAYOUT, editor)` even when it reports no change.
3. Change the source opacity to 77, map the bottom button to 4 and
   enable the compact toolbar. Reopen all three games from disk.

| Game | Before (draft, opacity, mapping) | After (draft, opacity, mapping) |
| --- | --- | --- |
| Global phone | Clean, 77, digit 4 | Dirty, 59, digit 3 |
| Linked phone | Clean, 77, digit 4 | Dirty, 59, digit 3 |
| GP32 size edit | Dirty, 77, A (−5) | Dirty, 77, A (−5) |

Both phone copies retained the original assignment state. Their saved
overrides included an explicit JSON null for extra buttons. The GP32 file
contained just feedback and size overrides. All three inherited the toolbar
change and kept feedback enabled. Show FPS stayed on the parent drafts only.

[SharedProfileDialog](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java)
now uses the same explicit template application as the game page.
[GameEdits](../../app/src/main/java/ru/playsoftware/j2meloader/config/GameEdits.java)
keeps newly explicit layout fields from the nested draft, using their final
edited values. Toolbar fields remain outside the layout save. A routine
edit with no new overrides still follows the original change detection.
**Two [JUnit cases](../../app/src/test/java/ru/playsoftware/j2meloader/config/TouchLayoutCopyTest.java)
passed** for an identical linked copy and a size edit with pending feedback.

## Recreating the editor draft

The layout dialog saved its draft as JSON but restored only positions,
bindings and appearance. This discarded the decision to keep an identical
copy. I also tested that separate boundary using the actual Gson adapter
for explicit nulls and the layout copy method from
[TouchLayoutEditor](../../app/src/main/java/ru/playsoftware/j2meloader/input/TouchLayoutEditor.java).
The previous restoration lost the dirty state. On the corrected path
the editor retained the explicit empty extra-button override after the
JSON round trip. A later size edit survived a base change. The draft
inherited the toolbar and did not copy an unrelated feedback override.

The original two tests and this third case passed together in
[TouchLayoutCopyTest](../../app/src/test/java/ru/playsoftware/j2meloader/config/TouchLayoutCopyTest.java).
The isolated output is in
`build/continuation-copy-life/recreate/check.log`. The baseline called the
old `copyLayout` restoration with an identical deserialized draft. The
current layout dialog and save operation both call
`GameEdits.restoreLayoutDraft`. This checks the Java state transfer only.
Android window recreation and the Save control still need a device test.

## Local reproduction and limits

Run each command separately from the repository root. The ignored helper
extracts the confirmed action from each dialog source. It checks the lab's
copy of `TouchLayoutEditor.copyLayout`, the game config methods of
`ProfilesManager`, `SharedProfiles`, `SharedValuesAdapter`, `ProfileModel`
and the original `GameEdits`. The first `run` exits with status 1.

```sh
w=build/continuation-copy-life
p=ru/playsoftware/j2meloader/config
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" before probe
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" before run
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" after probe
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" after classes "app/src/main/java/$p/GameEdits.java" "app/src/test/java/$p/TouchLayoutCopyTest.java"
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" after run
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" after test
```

The first runs are in `before/run.wnqsF9` and `after/run.hGv0OP` under
`build/continuation-copy-life`. Each stage has its own logs. The
[read-only lab](2026-12-30-touch-transfer.md) supplies
`build/continuation-touch-transfer/fixed` and `classes`. Put
`build/continuation-copy-life/after` first for the updated `GameEdits`.
The helper uses OpenJDK 17, `javac -proc:none --release 11`, Gson 2.9.0,
JUnit 4.13.2, Hamcrest Core 1.3, one JVM processor, Serial GC and a 150 MiB
heap. The nice 18 wrapper uses the common CPU lock, starts or resumes below
73.5 °C, checks for a pause at 77 °C and allows four seconds of active
slices per command within 40 minutes.

Each run reopened files in one JVM. Gson streaming replaced Android's JSON
reader. Android storage, sparse arrays and controller defaults used stand-ins.
Only the copy action ran from the dialog. No full Android compilation,
picker, rendering, input events, activity recreation, process restart,
gameplay, device, Gradle, SDK, APK or release check was performed.
