# One touch profile across platforms, 28 December 2026

**Local source only.** Follow-up to [game saving #190](https://github.com/EriArk/JavaEmulator/issues/190) and [layout exchange #194](https://github.com/EriArk/JavaEmulator/issues/194). The original report described an imported ActionProfile. The shared editor previously had a separate editable global base and no way to select an existing named layout as that base. No reporter file was used.

## Behavior

- [SharedProfileDialog](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java) offers the selection after saving and from profile settings. The chooser can restore the underlying defaults. Saving from a nested editor rereads the catalog before updating the edited entry. New profiles enter the catalog on save.
- [SharedProfiles](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java) stores a control profile ID. The fallback remains editable. A game with a named base keeps it. Other games inherit the selected layout followed by explicit game fields. Legacy configs with pinned values stay pinned. Existing graphics, physical mappings and vibration remain independent. Selecting the default writes the catalog without bulk editing games.
- [TouchTemplate](../../app/src/main/java/ru/playsoftware/j2meloader/config/TouchTemplate.java) resolves the original layout on its own control set. Across sets it maps shared native roles or builds gamepad actions from the target controller map. Foreign combinations and unsupported extras are omitted. Incompatible keypads keep their buttons and share appearance and reach. Manual template copies retain their separate remapping flow. Library and runtime hosts bind controls after loading the common config.
- A saved layout can be selected immediately. The selection applies at the next game load. A one-game template still needs Save in game settings. The optional preview has a separate label. Protected trials retain their original flow.

## Evidence and limits

Four [TouchDefaultTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchDefaultTest.java) cases passed in a local JDK 17 harness with JUnit 4.13.2 and Gson 2.9.0. The harness used the profile model, catalog, template, file codec, target controls and game config read/write methods. It used temporary directories, Android stand-ins including file I/O and sparse arrays, the controller button subset of the key map and Gson streaming in place of Android JSON reading. It did not exercise Android atomic recovery or rendering.

1. Encoded and decoded a generated ActionProfile, selected it, opened phone, ESPboy and Thumby Color game configs, checked target A/B, Select, Start/Menu and shoulders, portrait/landscape placement, tall/wide geometry, save and reload. A named assignment and field exceptions survived a rename, shared opacity change and removal of the default.
2. Saved a local copy, replaced the shared selection, then merged catalogs with a name collision. The copy and destination selection survived.
3. Checked GP32 to Thumby Color native button geometry and fallback after deletion.
4. Checked a split phone keypad against ESPboy and restored a catalog into an empty directory.

JDK syntax parsing covered 16 affected Java sources. The default string resources parsed with 14 unique new names. No Android type check, APK build, installation, actual game launch, on-device restart, rendered UI, controller or save acceptance. No release or public platform list change. Live release state was not rechecked.

## Resume on Android

Run TouchDefaultTest, [SharedProfileUiTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/SharedProfileUiTest.java), [TouchTemplateTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchTemplateTest.java) and the affected SetupPagesTest case. The new menu selection and three-aspect-ratio deck tests are unrun. Check touch and controller focus at 360×780, 480×480 and 800×400. On Retroid update the combined build in place, confirm existing titles and saves, import a layout and also save a new one. Select a default, play two installed platforms, change one game, restart, then clear the default. Check the separate [board runtime issues](2026-12-27-platform-handoff.md#board-regression-to-investigate) before using those boards for acceptance.
