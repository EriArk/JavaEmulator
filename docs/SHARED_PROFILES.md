# Graphics profiles, control profiles and extra buttons

**Released in 0.7.0 Beta 7 (November 14, 2026):** graphics and controls now have separate
catalogs, global defaults, named profiles and assignments. Published Beta 6 still
has the earlier combined touch/LCD profiles. This separation requires a newer
build; install Beta 7 over the official app.
[Release verification](releases/v0.7.0-beta.7-checks.md).
[Implementation checks](checks/2026-11-14-graphics-profiles.md).

## One default layout for all platforms

**Local development only, 30 December 2026.** In the touch layout editor open **Layouts → Save as new profile**. Give the layout a name. To import an existing file, open **Settings → Global profiles → Touch controls → Import layout**, review it and choose **Save as…**. For a new set from scratch, add a profile in Touch controls, select the original platform, edit the buttons and save the profile.

Choose **Use as default for all platforms** after saving or open the profile later in Touch controls. Confirm the choice. If an older profile has several possible sources, choose the system it was designed for. Use **Default for all platforms → Restore previous defaults** to remove the selection without deleting the profile.

The next time you open a game it uses the current version of that profile unless you assigned a different one. Individual settings still win. To resume inheritance, choose the global base for that game and reset only the fields you want to follow it. Saving a profile is independent of saving local game edits. **Preview only** starts a temporary trial. Choose **Save** to keep ordinary game edits.

Check portrait and landscape separately. The same button set keeps its assignments. Other platforms use matching controls and their own gamepad actions. Incompatible keypads retain their buttons. To tune a single game, use a template copy and save it in game settings.

<a id="touch-layout-templates-local-development-build-december-19"></a>
## Touch layout templates

RC 8 introduced templates. Automatic platform detection and the preview fixes below
are available in RC 9.

To reuse a layout for one game, open **Controls → Touch control profiles → Use as template**.
Choose a saved layout or **Import layout**. The editor opens on **Buttons**.
Tap a control in the preview to pick its action, or select it from **On-screen button**
and change **Sends**. Orange outlines and hollow circles indicate unassigned buttons.
Use **123** to reach the numeric layer. Try both orientations in **Preview**.
Use **Position → Single button** to move, resize or recover a hidden key.
In the Modern editor, **Add control** opens shape and behavior options. Choose
**Round**, **Square** or **Wide**, then **While pressed** or **Toggle**. Confirm
and tap keys on the device diagram. Tap a selected key again to deselect it.
**×** clears the selection. **Apply** creates one button. Cancel either prompt
to discard the addition. Gamepad also offers left and right sticks.

For example, hold a button mapped to **A + B** to press both keys. Releasing the
button releases both unless another touch is holding one of them. In Toggle mode,
tap once to hold and again to release. Cancelling input clears latched keys.
Drag to reposition with the current snap setting. Hold a button to edit its
properties. A short tap opens the diagram again. **Layouts** offers saved
templates, import, export, sharing and saving a new profile. These operations
use the editor draft. The Legacy keypad keeps its own editor.

**Done** applies the copy to the game's draft. Confirm replacement when prompted.
Cancel to retain the previous settings. Use the game's existing **Try**, **Keep** and
**Undo** controls to test changes. **Base profile** still links a game to a shared
profile. A template keeps that link and overrides the copied touch settings locally.
Changes to the copy never edit the original or the other games using it.

- **Export a game layout.** In **Touch control profiles**, choose **Export layout**
  or **Share layout**. The file includes the current combination of inherited
  values and game overrides. The full editor also offers both actions on **Layout**.
- **Share a named layout.** Open **Settings → Global profiles → Touch controls**,
  select a profile and choose **Templates and sharing**. Pick **Export layout**,
  **Share layout** or **Edit a copy**. RC 9 uses the saved
  control set, or identifies older layouts by their platform-specific controls.
  A virtual stick alone does not identify a platform. If asked **Which platform
  was this layout made for?**, choose the original platform, even if the receiving
  game uses a different one. The action continues immediately. Back cancels the
  choice. Neither choice changes the saved source profile.
- **Receive a layout.** Open the attachment with AbyssME where Android offers it,
  or use **Import layout** in the same settings page. No installed game is required.
  Inspect the preview and choose **Done** to name a new profile. Back returns to the
  file options. **Save as new profile** saves the original. Duplicate names get a
  suggested suffix and cannot overwrite an existing profile.

In RC 9 the preview uses the measured game surface when available.
For a standalone preview, select the same orientation and toolbar configuration as
the game. Use the keypad action for the compact toolbar or **123** on the regular
Gamepad to compare the same button layer. The editor scales the entire playing
area to fit. No conversion of existing layout files is required.

In local development builds, the game hides Gamepad buttons with no matching
action when adapting the default to another system. If the whole digit layer
is empty, **123** is hidden too. Open the editor to see all the buttons.
You can bind a missing button or explicitly leave it unbound to keep a
placeholder. Existing layouts with intentionally empty buttons keep them.

The editor reads versions 1, 2 and 3 of `.abysslayout`. It still writes version
2 for ordinary layouts. Version 3 preserves automatically hidden buttons and
the original screen proportions when you move a soft key into a clear gap.
This allows the key to fit beside its neighbour on a narrower screen.
Only layouts needing either hint use version 3. A recipient with an older
build will need an update to open those files. Old files keep their original
offsets. To opt in, move the key into a clear gap and save the layout again.

The size limit is 128 KiB. A file carries one touch
configuration, its source control set and bindings. It excludes games, paths, saves,
physical controllers, vibration, video settings and other profiles. Sharing grants
read access to a temporary copy. Import only files from sources you trust.

Matching controls retain bindings. Across different sets, Gamepad keeps the layout
with ambiguous actions unassigned. Check digital stick directions, both button
layers and extra keys before playing. Native layouts use the target's controls
and copy individual positions only for shared roles. An incompatible keypad can
be saved separately. Legacy uses the Legacy editor. Changes in screen shape can
still require manual adjustment, particularly near the Split layout breakpoint.
[Verification and limits](checks/2026-12-19-touch-templates.md).

## Physical controller profiles (local source, November 16)

An unreleased third category is available in **Settings → Physical controller
profiles** and **Controls → Physical controller profiles**. Global defaults and
named profiles include physical buttons, D-pad and both sticks. Edit through
**Edit physical buttons / sticks**, select **Use mapping**, then **Save shared
settings**. Game assignments and overrides follow the same independent model
as graphics and touch controls. Existing games keep their mappings; use an
explicit reset or the bulk reset option to inherit a shared physical profile.
Backups carry `physical-profiles.json` and portable per-game definitions.
[Availability and checks](checks/2026-11-16-physical-profiles-mophun.md).

## Independent global defaults and named profiles

Open **Settings → Graphics profiles** or **Settings → Control profiles**. Each
category has its own **Global default**, named profiles and bulk assignment.
A game can use, for example, graphics profile **CRT** and control profile
**Standard Gamepad**, or global defaults for either category independently.
Editing, selecting, deleting or resetting one category does not alter the other.

In a game's **Display → Graphics profiles** or **Controls → Control profiles**,
choose a base and inspect where each setting comes from. Resolution order is:

1. That category's global defaults.
2. The assigned named profile, for fields it defines.
3. Explicit game overrides.

Profiles can be edited, renamed, duplicated, deleted, or created from a game's
settings. Assignments remain linked; shared edits apply on reopening a game.
Game edits create overrides and retain Try / Keep / Undo. A live picture preview
keeps or undoes only graphics, including its selected profile, without saving a
pending control trial. Shared-definition edits have their own Save confirmation.

**Assign profiles to games** supports prepared games in bulk. Assignment retains
overrides unless **Also reset graphics game overrides** or **Also reset control
game overrides** is explicitly enabled. Failed/unprocessed selections remain for
retry. Deleting a named profile falls back to that category's global defaults,
retaining game overrides.

## Graphics contents and engine support

Graphics profiles include picture sizing, scale percentage, position, rotation,
orientation, background color, smoothing, built-in xBRZ/CRT shaders, FSR and its
sharpness, frame interpolation, LCD filter/intensity, screenshot filtering and
Mophun's original/enhanced capture preference.

- Java GPU and Mophun support the built-in xBRZ/CRT, FSR and interpolation options.
  Retro shaders use their own filtering; FSR, interpolation and LCD overlays are
  inactive while a retro shader is selected.
- Java software/custom-renderer paths retain their existing capability limits.
  A profile never switches the renderer to enable an unsupported effect.
- Scale percentage, position and background color apply to Java.
- Symbian uses supported host size, rotation, orientation and LCD settings.
  Integer scaling falls back to Fit. It does not gain Java/Mophun GPU shaders.

Guest resolution, engine/compatibility settings, custom external shader files,
frame-rate limits, emulation speed and CPU budgets remain per game.

## Control contents and upgrade preservation

Under **Controls → Compact game toolbar**, Java ME, Mophun and Symbian support **Off**, **Overlay** and **Dock above game**. The dock gives the keypad, screenshot and game menu a separate row. Older profiles with the toolbar enabled use Overlay. You can also set the placement in the global or a named controls profile.

In **Controls → Edit touch layout → Style**, choose **Default** or **Minimal** under **Button style**. Minimal draws the key legends directly on the control surface or game image. It gives the optional compact toolbar a common background for its icons. The theme selector controls the light or dark palette separately. Named control profiles and the global default also have this style choice. The original Legacy keypad uses its own appearance settings.

In **Controls → Edit touch layout → Position → Individual button**, choose a button or tap it in the preview. Drag it or use the arrows to move it, adjust its width and height independently, or turn off **Show button**. The selector includes hidden buttons so you can bring them back. Position and dimensions are separate for portrait and landscape. Platform controls keep their own labels, input actions and specialized gestures such as the Playdate crank. The existing Style, Mapping and Extra tabs still apply.

For a Java game using its original Legacy keypad, open **Control profiles → Save Legacy keypad as profile**. This copies all key anchors and offsets, visibility, six pairs of group dimensions and the keypad appearance. The original per-game file stays in place. Select the named base in another game. If the game has a local layout override, choose **Use keypad from base profile**, then use Try / Keep. Edit the named copy from **Manage shared profiles → Edit profile → Edit shared Legacy keypad**. Moving a key and resizing a group use the original editor's snap and drag gestures.

Java ME, Mophun, Symbian and keypad-based handheld hosts can use the copied keypad. Buttons are filtered by the host's available actions. The Sony Ericsson A/B gaming keys are Java-specific. Devices with their own button sets use the editable platform layout; their profiles retain the phone keypad for linked phone games. Shared controls include individual button geometry alongside visibility, mappings, extra buttons and feedback. Graphics and physical bindings have separate catalogs.

The first migration splits Beta 6's combined named profiles and global defaults:
LCD values move to graphics, while touch values remain in controls. Existing LCD
inheritance and exceptions are preserved. Other existing graphics settings become
explicit game overrides, so migration does not silently change the picture.
The two assignments can then be changed independently. Pre-profile game settings
remain overrides; new games inherit both global defaults.

## Extra Gamepad buttons

Open **Controls → Edit touch layout → Extra**. RC 8
also supports new buttons on Phone, Split and native layouts.
Use **Add control**, choose the guest keys, and drag in the preview or use the
movement arrows. Each button has its own label, opacity, size and position.
Position and size are independent for portrait and landscape. Up to twelve
buttons can coexist with the built-in controls, including in 123/Actions mode.

Phone controls include directions, OK/Fire, soft keys, digits 0–9, `*` and `#`.
Other control sets use their own guest keys.
Press/release/repeat and simultaneous touches share the existing guest input
path. Layout rebuilds and cancellation release held keys. Extra buttons do not
change physical-controller mappings or move the built-in controls.

**Use layout** accepts the editor draft; the game's Try / Keep flow confirms it.
Cancel leaves the previous layout intact. Remove one button or reset the Extra
tab to remove the added controls. Shared profiles can carry these buttons too.

## Backups and storage

Java/Mophun library backups include both catalogs, including unassigned
named profiles in each category. Each backed-up game config also carries its current resolved
base definition, assignment and explicit overrides. Export resolves the current
profile without rewriting the source game settings. Symbian phone backups use
the same portable per-game definition through the host's backup callback.

Restore preserves destination definitions and saves. Matching identities and
values reuse a profile; conflicting identities receive a new ID and conflicting
names receive a suffix. Distinct named profiles remain distinct even if their
settings happen to match. Imported global defaults become a named profile when
needed, rather than replacing defaults for unrelated destination games.

The library's `shared-profiles.json` (controls) and `graphics-profiles.json`
(graphics) are written atomically. The LCD catalog is persisted before a
controls-only write replaces a Beta 6 combined catalog. Field names and
profile/button identities are stable; explicit null overrides remain distinct
from absent inherited fields. Unknown profile fields are excluded. Each catalog
is bounded to 200 profiles / 1 MiB and each layout to twelve extra buttons.

[Actual device UI captures](../screenshots/development/2026-11-14-profiles/README.md).
