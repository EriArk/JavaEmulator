# AbyssME Changelog

User-facing development history, reconstructed from commits, release notes and
local/private build records through **2027-01-02**. This is not a claim that all
listed work is in a public APK. See [current status](docs/PROJECT_STATUS.md) for
availability, verification, known limits and screenshot guidance.

Labels: **Public source** means implemented on `main` but unreleased unless
stated otherwise. **Experimental** in older checkpoints means local/private
combined builds; released experimental features are explicitly identified.
**Released** means an actual GitHub release asset.


## 2027-01-02 — AbyssME 1.0.0 RC 19 for ARM64

**Released.** [Public RC 19](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.19) · [Device and save checks](docs/checks/2027-01-02-rc19-wiz.md) · [Release notes](docs/releases/v1.0.0-rc.19.md)

Build 362 is available through **Archive → ⋮ → App updates** on Public
(89 platforms) and Tester (90 platforms). ARMv7 remains on RC 11.

- Fix an ARM guest memory error on the first button press in Sqrxz 3 v1.05
  for GP2X Wiz. Press Up when the game asks. Sqrxz 4 still uses Down.
- Preserve the existing checkpoint layout while correcting the event size
  used by the portable GamePark runtime.

## 2027-01-02 — AbyssME 1.0.0 RC 18 for ARM64

**Released.** [Public RC 18](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.18) · [GP2X Wiz checks on Retroid](docs/checks/2027-01-02-rc18-wiz.md) · [Release notes](docs/releases/v1.0.0-rc.18.md)

Build 361 was available through **Archive → ⋮ → App updates** for Public
(89 platforms) and Tester (90 platforms). ARMv7 remains on RC 11.

- Read literal program names from more GP2X launch scripts without executing
  the script. Use matching Wiz menu titles and icons on import.
- Support additional ARM Linux and SDL calls for file access, configuration,
  game threads, input and audio.
- Explain which PC files Albion and Warcraft need before installation.
  Neither supplied archive contains those files. Gameplay is unverified.
- Document how to pass the opening notices in Sqrxz 4. This worked on RC 17
  too. On RC 18, Xump reached level 02 and Sqrxz 4 registered a pickup.

## 2027-01-02 — AbyssME 1.0.0 RC 17 for ARM64

**Released.** [Public RC 17](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.17)
and the private Tester offered build 360 through **Archive → ⋮ → App updates**.
Public retains 89 platforms. Tester retains all 90 and uses the same
download link. ARMv7 stays on RC 11.

Quick iPhone OS swipes keep their turns. Short clips can replay after
completion, and waiting for a detached worker no longer stalls the
game. Renamed IPAs can show a title and icon in folder previews.
Custom touch switches stay held between taps. Both RC 16 installs
kept their game cards on Retroid. The [delivery report](docs/checks/2027-01-02-rc17-candidates.md#live-delivery)
covers the signed feeds, Tester in-app upgrade, website and development
post. These results supersede the earlier preparation notes below.

## 2027-01-02 — Prepare Android version 1.0.0 RC 17

**Local source only.** Selected version code 360 for both ARM64 editions.
[Source handoff](docs/checks/2027-01-02-rc17-source.md) lists the focused
checks and remaining build and delivery work.

## 2027-01-02 — Preview iPhone OS games in a folder

**Local development after RC 16.** The scanner can look up the app
name and icon without copying the whole IPA. The importer also
recognizes primary icon lists and Retina images. [Checks and limits](docs/checks/2027-01-02-ipa-previews.md).

## 2027-01-02 — Keep a custom touch button held between taps

**Local development after RC 16.** Fixed an immediate release in the
handheld and Symbian controls. Other buttons can be tapped while a
switch stays on. No edits to saved layouts are needed.
[Reproduction and limits](docs/checks/2027-01-02-touch-switches.md).

## 2027-01-02 — Short audio clips and iPhone OS character slots

**Local development after RC 16.** The player now tracks queued sound
through to completion and lets the game replay it from a callback.
[Device evidence](docs/checks/2027-01-02-iphone-player.md) covers
immediate replay and switching between two saved Infinity Blade characters.
A detached iPhone worker now retains its status so a later join can
return an error immediately. The delayed replay and thread changes
are awaiting device tests.

## 2027-01-02 — Keep turns and endpoints in iPhone OS swipes

**Source after RC 16.** Quick strokes can return to their starting point
without turning the next tap into a double tap. The iPhone player now
keeps batched motion, repeated points in the same millisecond and a
changed release position. [Retroid checks](docs/checks/2027-01-02-iphone-gestures.md)
covered an original test app, the Infinity Blade inventory, healing and
restoring a checkpoint.

## 2027-01-02 — AbyssME 1.0.0 RC 16 for ARM64

**Released.** [Public RC 16](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.16)
reduces iPhone OS rendering work, pauses audio with the game menu and
refreshes the open updates page after a scheduled check. On Retroid we
[updated RC 15 through the app](docs/checks/2027-01-02-rc16-candidates.md#public-delivery)
and reopened the existing Infinity Blade 1.4.3 checkpoint. All ten
website languages link to the new ARM64 APK. ARMv7 remains on RC 11.
The [Tester feed](docs/checks/2027-01-02-rc16-candidates.md#tester-delivery)
still offered RC 13 at 02:04 UTC on 2 January. The signed RC 16 Tester
includes the portable Siemens runtime. Its firmware boot remains unverified.

## 2027-01-02 — Verify both signed RC 16 candidates on Retroid

**Local builds.** Public and Tester upgraded from RC 15 in place.
[Retroid checks](docs/checks/2027-01-02-rc16-candidates.md) covered
existing saves, restarting the iPhone player and the scheduled update
job. Both APKs retained their previous platform sets and license files.
The museum coverage report now points at the published RC 15 version.

## 2027-01-01 — Prepare RC 16 for ARM64

**Local source.** Select Android version code 359 for the next update.
Five [Retroid display checks](docs/checks/2027-01-01-iphone-display.md#other-display-paths-on-retroid)
covered older iPhone OS graphics paths alongside Infinity Blade.
The platform source exporter now uses the clean iPhone rebuild with the
two playback patches and the display patch.

## 2027-01-01 — Reduce iPhone OS rendering overhead on Android

**Unreleased.** The iPhone player reuses OpenGL functions within a
context and avoids copying the same surface repeatedly. A moving cursor
or new game image still redraws. [Retroid tests](docs/checks/2027-01-01-iphone-display.md)
covered the bridge in Infinity Blade 1.4.3, a switch to Android Settings
and back, a fight in Bloodline 2 and a restart at level 5.

## 2027-01-01 — Pause iPhone playback with the player and release audio queues

**Unreleased.** Opening the menu pauses iPhone audio without advancing
the sample clock. Leaving the player lets the game finish saving with
the audio output still paused. Repeated AudioQueue disposal frees
the associated sources and buffers. [Five original test guests](docs/checks/2027-01-01-iphone-audio.md)
cover output, guest pause and 800 disposal cycles. A Retroid diagnostic
build [started Bloodline 2](docs/checks/2027-01-01-iphone-armv7.md#bloodline-2-on-the-handheld)
after the first defeat by the king and reloaded the inherited inventory.
The server snapshot and the source export now include both playback patches.

## 2027-01-01 — Refresh App updates when a scheduled check finishes

**Unreleased.** An open update page can now pick up a completed check
without leaving and returning. The D-pad reaches the first action after
a touch launch in Modern. The download icon follows the text color.
[Checks](docs/checks/2027-01-01-live-archive.md) cover Retroid focus and
check times and simulated Public and Tester offers.

## 2027-01-01 — Check both Public ARM64 download links

**Maintainer tooling.** The [catalogue check](tools/platform_catalogue.py)
rejects a missing or outdated APK link in the README or current release
guide. The older ARMv7 channel keeps its own version. No APK change.

## 2027-01-01 — AbyssME 1.0.0 RC 15 for ARM64

**Released.** [Public RC 15](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.15)
retains all 89 platforms. Update from public RC 13 or RC 14 through
**Archive → App updates**. On Retroid Pocket Classic the live RC 13
upgrade kept the library and resumed Infinity Blade 1.4.3 on the bridge.
ARMv7 stays on RC 11. The separate 90-platform Tester is staged.
The [Discord report](docs/checks/2027-01-01-rc15-candidates.md#development-thread-1-january-at-2126-utc)
includes both downloads. Tester still served RC 13 at posting time.

The [clean iPhone OS rebuild](docs/checks/2027-01-01-iphone-gles20.md#clean-android-arm64-rebuild)
combines the ARMv7 guest changes with matching SDL and 16 KiB native
alignment. A Retroid diagnostic reopened the dungeon checkpoint in
Infinity Blade 1.4.3 and reached level 3 after a fourth fight. The
platform supplement now includes the rebuild recipe and corresponding
source inputs. The same diagnostic reached level 4 after six victories.
[Signed install checks](docs/checks/2027-01-01-rc15-candidates.md)
covered Public RC 14 and Tester RC 13 upgrades. Both played the tutorial
and Tester reloaded the gate checkpoint. No games are bundled.

## 2027-01-01 — iPhone OS rendering, input and saves

**RC 15.** [Retroid checks](docs/checks/2027-01-01-iphone-armv7.md)
now cover both landscape directions, save replacement and reopening,
and nine CommonCrypto calls through Android. A private build resumed
Infinity Blade 1.4.3 after winning the bridge fight. The iPhone OS
FPS overlay counts guest submissions when rendering with EAGL.
Exiting a game stuck in a termination callback now releases the guest
process at a scheduler boundary. The next private build kept level 2,
equipment and the dodge button setting after another fight. Further
fixes cover RGB565 framebuffers, wide number parsing, Foundation move
conflicts and a bounded grace period for saves during exit. The
[offline recipe](docs/checks/2027-01-01-iphone-gles20.md) includes
the source patches and a check of the two final Android links.

## 2027-01-01 — AbyssME 1.0.0 RC 14 for ARM64

**Released.** [Public RC 14](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.14)
retains all 89 platforms and restores the ordinary update path from public
RC 13. Use **Archive → App updates** and confirm installation in Android.
The [Retroid checks](docs/checks/2027-01-01-rc14-candidates.md) covered
the live public update and separate installations over populated RC 13
libraries in both editions. ARMv7 remains on RC 11.

## 2027-01-01 — Retry unfinished folder installations

**RC 14.** After stopping a batch, you can retry one game in
Review and still use **Retry remaining files** for the others. Successful
installs are skipped. [Host checks and limits](docs/checks/2027-01-01-folder-retry.md).

## 2027-01-01 — PicoSystem instruction timing

**RC 14.** The portable engine skips a full SysTick dispatch when
the current core's counter is disabled or cannot expire in this instruction.
[Host comparisons](docs/checks/2027-01-01-picosystem-systick.md) covered
two cores, timer boundaries, Formula 1, InkTide and OrbitStop. Device
performance has yet to be measured with this change.

## 2027-01-01 — Rotate GP32 previews with the game

**RC 14.** Continue playing and generated shelf artwork now follow
the GP32 display rotation. Imported artwork and explicit overrides take
priority. The [host report](docs/checks/2027-01-01-gp32-preview.md)
covers old pictures, custom covers and save isolation.

## 2027-01-01 — Keep native bindings under shared touch layouts

**RC 14.** Choosing a GP32 layout as the default now preserves
Playdate combinations and deliberately unbound buttons. An edit or reset
for one game leaves the saved layout intact. [Checks and limits](docs/checks/2027-01-01-native-touch-bindings.md).

## 2027-01-01 — Check the Thumby and Thumby Color shared notice

**Local tooling.** The [re1.5 check](docs/checks/2027-01-01-thumby-re15.md)
rejects a missing or changed notice even if the checkout and staged copy
are identical. The original license text and RC 13 artifacts are unchanged.

## 2027-01-01 — Explain compatible update channels

**RC 14.** App updates names the channel for the installed edition
and explains when a separate install is needed. Check now continues after
the first tester address is entered. Changing the address clears its old
check time. [Retroid reproduction and host checks](docs/checks/2027-01-01-update-channels.md).

## 2027-01-01 — Show ExEn titles during folder indexing

**RC 14.** Supported ExEn V2 packages can show their internal name
in the library and Review before installation. [Title checks](docs/checks/2027-01-01-exen-folder-title.md)
cover existing labels, malformed input, ZIP limits and cancellation.

## 2027-01-01 — Verify the joint ARM64 build after RC 13

**Local tools and private debug APK.** Repaired the false 30-platform
shortfall in the build checks. Verified the existing APK, including 81
provider classes and 48 Symbian assets. [Matrix and on-device test results](docs/checks/2027-01-01-arm64-matrix.md).

## 2027-01-01 — Check the first Tester refresh on a handheld

**Private ARM64 build.** A single confirmation of the feed address reached
the signed catalogue. Selecting the other edition displayed the required
channel after restart. [Retroid screens, scheduling and test limits](docs/checks/2027-01-01-update-channels.md#changed-apk-on-retroid).

## 2027-01-01 — Count system requirements by selected engine

**Local tooling.** Separate the RC 13 engines from earlier and additional
private routes when reporting required files. The audit checks exactly
one decision per platform in each edition. [Results and limitations](docs/checks/2027-01-01-resource-routes.md).

## 2027-01-01 — Verify the optional WASI source

**Local tooling.** The [source export check](docs/checks/2027-01-01-joint-wasi.md)
now recognizes the exact WASI archive name required by the planned iPhone
runtime rebuild. A full new source bundle and 16 KiB support remain pending.

## 2027-01-01 — Recover GamePark saves when opening a game

**RC 14.** Caanoo, GP2X and Wiz can [read supported pending
saves](docs/checks/2027-01-01-gamepark-recovery.md) without changing the
virtual card. If there are no in-game saves, choose whether to go back or
start a new game. Only the previous engine can resume a QEMU checkpoint.
A [private Retroid run](docs/checks/2027-01-01-gamepark-recovery.md#first-retroid-run)
confirmed the recovered value after reopening. The follow-up uses the
same dialog for an unreadable journal and hides the waiting indicator.

## 2027-01-01 — Supply the initial update address in the combined tester

**Private candidate.** The [tester packaging option](docs/checks/2027-01-01-update-channels.md#initial-tester-address)
lets a new Tester installation use the usual app updates screen without
pasting a private address. Public updates and existing settings are unchanged.

## 2027-01-01 — Retroid save, library and update checks

**Private development build.** The [Caanoo dialogs](docs/checks/2027-01-01-gamepark-recovery.md#retroid-follow-up)
kept the safe return action visible on all three display shapes.
[Tester setup](docs/checks/2027-01-01-update-channels.md#retroid-address-check)
respected manual address choices. [Retroid checks](docs/checks/2027-01-01-retroid-library.md)
covered restored Java progress and controls, profile names and EXN folder
review. Separate RC 13 Public runs restored Calculator and Crazy Cobra.

## 2026-12-31 — AbyssME 1.0.0 RC 13 for ARM64

**Released.** [Public RC 13](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.13) and the separate Nextcloud tester are available for testing. The [ARM64 builds](docs/checks/2026-12-31-rc13-candidates.md)
retain all 59 public platform IDs and add 30. The tester includes Siemens
as its 90th platform. Both packages restore the missing Symbian assets.
The public upgrade on Retroid kept a Java ME save, favorite and custom
controls. Two games installed from a folder without starting. GP32
restored a position and PicoSystem retained a score. The separate tester
imported the same RC 12 backup and loaded the saved move.

**Source after signing.** Fixed a restore issue that could copy the
default touch profile and detach a game when button coordinates used
fractional values. The library menu now counts installed folder games
once. The Siemens import hint explains how to include boot and DSP files.
These fixes still need a device check in the next build.

**Distribution.** The ten language pages now link to ARM64 RC 13 and
ARMv7 RC 11. [Download checks](docs/checks/2026-12-31-rc13-candidates.md#publication-and-download-verification)
verified the APKs and both signed feeds. Download manually this time.
Back up the old app before transferring data.
The [Discord announcement](https://discord.com/channels/1479953345388089457/1479953346453573696/1588113893304180737) shows four Retroid screenshots.
The [development post](https://discord.com/channels/1479953345388089457/1557414047144738926/1588111591696760936) includes both ARM64 downloads.

## 2026-12-31 — Board checks for the combined tester

**Local packaging.** The [tester checks](docs/checks/2026-12-30-tester-inventory.md#board-checks-on-31-december)
now reject missing or changed ESPboy and Thumby Color modules, notices
and shared scripts before and after signing. No tester was distributed.

## 2026-12-31 — First joint ARM64 debug APK

**Private build.** The [completed package](docs/checks/2026-12-31-joint-apk.md)
has 89 configured platform IDs and all 48 reviewed Symbian runtime assets.
The build passed 532 JVM tests. Source staging verified 3,403 entries.
On a Retroid Pocket Classic, GP32 Gtris restored a saved position and
PicoSystem Formula 1 retained its high score across cold launches.
Siemens remains separate. No public or tester release was made.

## 2026-12-31 — Replacement tester and catalogue keys

**Local preparation.** [New signing identities](docs/checks/2026-12-31-signing.md)
and a signed revision 27 baseline are ready for the next APKs. Previous
installations cannot discover this transition through in-app updates.
The public RC 12 signing identity remains unchanged. No new APK or feed
was published.

## 2026-12-31 — Samsung bada and Gizmondo on ARM64

**Local development.** The [Android native builds](docs/checks/2026-12-31-joint-native.md)
of the OSP runtime and both Windows CE adapters passed their target checks.
Gizmondo no longer exports ten unrelated Pocket PC presentation methods.
These checks do not demonstrate gameplay or change the public selection.

## 2026-12-31 — App update channels

**Local release tooling.** [Signing checks](docs/checks/2026-12-31-app-updates.md)
reject mixed channels, wrong APK certificates and a catalogue key that
installed clients would reject. The public endpoint still serves revision 26.
No update was offered to RC 12. The RC 7 tester on Retroid retrieved
revision 21 and downloaded the existing 90-platform RC 11 tester. The APK
matched the signed offer. No installation or new feed publication followed.

## 2026-12-30 — Combined tester checks and ARM64 compilation

**Local development.** [Tester packaging](docs/checks/2026-12-30-tester-inventory.md)
now checks all 90 platform IDs, installer classes and Symbian files before
signing. Motorola builds against the shared GamePark formatter again.
The Zaurus interpreter no longer needs a JIT header or Palm UI inspection.
Zaurus and Didj linked for ARM64 and passed the binary and notice checks.
These are build results only. The public APK and private tester are unchanged.

## 2026-12-30 — Symbian asset recovery after RC 12

**Local fix.** A [comparison of both signed APKs](docs/checks/2026-12-30-symbian-runtime.md)
found missing Symbian patches, compatibility settings and shaders in RC 12.
Keep RC 11 for Symbian and N-Gage. Both Gradle curation tasks restored
the 48 reviewed files from source. New checks cover the merged APK.
The published RC 12 file has not changed.

## 2026-12-30 — Joint ARM64 build preparation

**Local tooling.** The [Linux client](docs/REMOTE_BUILDS.md#committed-preview-from-linux)
can reuse an operator's dedicated SSH connection across builds and downloads.
Five focused local checks covered batch mode, socket selection and rejection,
simulated transfer and download recovery. All three [input hashes](docs/checks/2026-12-30-joint-stage.md#reviewed-input-set)
matched. No live transfer, new APK or tester update was verified in this step.

## 2026-12-30 — AbyssME 1.0.0 RC 12 for ARM64

**Released.** [Download build 355](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.12). **Keep RC 11 installed.** The signing key changed. RC 12 installs alongside RC 11 and requires [manual library transfer](docs/LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12). ARMv7 stays on RC 11.

- Save an imported layout as the default for all platforms. Games with individual layouts keep their settings.
- See names and icons during folder scanning. Install selected games or all compatible entries without recording plays. Forgetting a source keeps installed games, original files and saves.
- Run native ESPboy and Thumby Color games with the restored runtimes. Native ESPboy BIN games require a player-supplied silicon ROM.

[Release notes](docs/releases/v1.0.0-rc.12.md) · [Checksums](docs/releases/v1.0.0-rc.12/SHA256SUMS) · [Build and publication checks](docs/checks/2026-12-30-rc12-signed.md)

Verified the [manual RC 11 transfer on Retroid](docs/checks/2026-12-30-rc12-retroid.md) with a saved move, favorite, individual layout and shared profile. Formula 1 ran on both ESPboy and Thumby Color. Donut Clicker kept its progress on original Thumby.

## 2026-12-30 — Signed ARM64 RC 12 candidate, private

**Private candidate.** Signed ARM64 RC 12 with the replacement identity and verified the [APK and corresponding sources](docs/checks/2026-12-30-rc12-signed.md). Retained the 59 platform entries, all prior notice paths and both board modules. This preceded the [Retroid checks](docs/checks/2026-12-30-rc12-retroid.md).

## 2026-12-30 — RC 12 side-by-side installation, source only

**Unreleased.** Prepared a separate Android package for RC 12 so RC 11 can remain installed. Documented [backup and restore](docs/LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12), including separate phone backups. No automatic migration or in-place upgrade from RC 11 is available.

## 2026-12-30 — RC 12 unsigned ARM64 package, private

**Private build.** Produced an [unsigned ARM64 RC 12 APK](docs/checks/2026-12-30-rc12-unsigned.md) (355). Backups now check for a profile file or its recovery copy before opening Android atomic storage. All 532 tests passed, including the previously failing firmware and Zaurus cases. Verified both ESPboy and Thumby Color modules and staged the matching sources. RC 11 remains the signed release.

## 2026-12-30 — ARM64 RC 12 reached the server build

**Unreleased.** Fixed the missing Tiger LCD credit that blocked Museum generation. The [isolated ARM64 run](docs/checks/2026-12-30-rc12-builder.md) verified the release configuration and passed Java compilation. Kept the same version code 355 and the same public platform selection.

## 2026-12-30 — RC 12 source candidate, local only

**Local source only.** Prepared [1.0.0 RC 12](docs/releases/v1.0.0-rc.12.md) with the existing Android package ID and version code 355. Preserved the RC 11 public platform selection, verified the incremental source backup and checked the two staging archive hashes. [Release checks and pending steps](docs/checks/2026-12-30-rc12.md) distinguish the component tests from a signed in-place update. No new APK or tag.

## 2026-12-30 — ExEn restored a Crazy Cobra turn on Android (#60, #161)

Checked Crazy Cobra with the [production installer and game activity in a private host](docs/checks/2026-12-30-exen-android.md). Verified earlier progress stayed intact, A and Up worked, Show FPS appeared, and the manual slot survived exit and a cold launch. Inputs were injected on Android x86-64.

## 2026-12-30 — Crazy Cobra Arena checkpoint recovery (#60, #161)

Fixed valid EXP1 and EXP2 checkpoints containing the ExEn Math period and random accumulator. [A focused test](docs/checks/2026-12-30-exen-math.md) covered their absence, the next random values, ten invalid layouts and a real [Crazy Cobra continuation](docs/checks/2026-12-30-exen-level.md). No save format or public backend change.

## 2026-12-30 — bada OSP second game save (#75, #161)

Recorded a [two-contact movement and shooting case](docs/checks/2026-12-30-bada-storage.md#partial-game-check-on-the-same-day) and creation of a second save on a disposable card. A second process has yet to open that file.

## 2026-12-30 — Xump progress and settings on GP2X Wiz (#88, #161)

Added a [Wiz check](docs/checks/2026-12-30-gamepark-progress.md) comparing a previously empty configuration with the corrected 344-byte file and a shorter rewrite. All 31 occupied cells matched when Continue opened level 03 without a checkpoint. The portable engine was unchanged.

## 2026-12-30 — iPhone notices in About → Licenses (#161)

Added the optional SDL, OpenAL Soft, Khronos and gl-rs notices to the existing Licenses dialog when present. A [private Android check](docs/checks/2026-12-30-iphone-dialog.md) verified the exact text, the unchanged base when optional assets are missing, and controller navigation. Release and device checks remain open.

## 2026-12-30 — AntiAir scoring during a GameKing effect (#94, #161)

Added an [AntiAir replay and control](docs/checks/2026-12-30-gameking-effect.md) covering a second fire command while the previous effect is busy. The test records requests and scores. PCM is still silent with the local launcher. No firmware or game was added.

## 2026-12-30 — Five optional iPhone component credits (#161)

Included verified binding notices from two pinned Cargo archives when the maintainer requests iPhone credits. [Seven focused tests and a source comparison](docs/checks/2026-12-30-iphone-five.md) checked the optional input and source archives. No binary was released.

## 2026-12-30 — MRE input at a paused save (#58, #161)

Delivered queued MRE key and pen releases before a paused snapshot. Kept subsequent taps in order and left the save format alone. The [guest probe and worker cases](docs/checks/2026-12-30-mre-held.md) cover a fresh process, held and interleaved input and the previous slot. Tested on Linux only.

## 2026-12-30 — MRE game state, per-game controls and narrow FPS margins (#58, #161)

Kept the FPS label clear of the guest title when a two-line caption fits the side margin. Verified all three layouts and a per-game keypad change with [the private MRE Android player](docs/checks/2026-12-30-mre-cards.md). A new launcher and log reader cover three separate VXP cards, process stops, machine state and guest storage. The [Calculator animation comparison](docs/checks/2026-12-30-mre-digits.md) traced the early frame differences to button highlights. No public package change.

## 2026-12-30 — iPhone graphics binding credits (#161)

Added an offline extractor for the Khronos GL Registry and two distinct gl-rs headers. [Five focused tests](docs/checks/2026-12-30-iphone-bindings.md) passed. The three private outputs matched their original source ranges. No third-party text was added to Git.

## 2026-12-30 — GP32 tracker controls with a card inserted (#87, #161)

Documented the GP32 yAnl tracker route with SmartMedia inserted. The [130-frame Linux check](docs/checks/2026-12-30-gp32-tracker.md) covers navigation, channel mute, pause and recovery. The darker FLU− colours and rotation follow the guest drawing code. Actual hardware colours remain unverified.

## 2026-12-30 — MRE key and pen releases under load (#58, #161)

Fixed lost MRE button and stylus releases at queue capacity. The adapter still coalesces consecutive moves and limits ordinary input to 64 events. [The focused test](docs/checks/2026-12-30-mre-queue.md) checked callback order and queue resets on Linux. No public build change.

## 2026-12-30 — Optional native credits in the iPhone build inputs (#161)

Added an opt-in `--iphone-credits` input to the iPhone candidate path. Both license texts and the two source tools are tracked through the written ZIP inventory. [Fixture results](docs/checks/2026-12-30-iphone-stage-credits.md) cover offline preparation only. No APK or public release.

## 2026-12-30 — Xump configuration and cold Continue on Caanoo (#88, #161)

Fixed Caanoo's empty Xump configuration on exit. The bounded guest formatter now writes complete supported records, including signed values with leading zeros. A [Linux test](docs/checks/2026-12-30-caanoo-level.md) crossed level 02, reached 03 and reloaded both the password and the new high score. The final width correction matched the prior fixed save and exit replay. Private work only.

## 2026-12-30 — OpenQuest inventory on Tapwave Zodiac (#85, #161)

**Local check.** Recovered two new OpenQuest items on Zodiac, verified the previous saves and used the card on the scanner. No Android or device result. [Host sequence](docs/checks/2026-12-30-zodiac-playthrough.md).

## 2026-12-30 — Native credits for the iPhone source build (#161)

**Local tooling.** Prepare the two missing third-party credit files from the reviewed iPhone checkout. Five focused tests passed. The tool writes a separate bundle and leaves existing stages intact. [Checks](docs/checks/2026-12-30-iphone-credits.md).

## 2026-12-30 — GP32 paired checkpoints and shared audio pause (#87, #161)

**Local source and private tests.** Wait for output pause and flush to complete before resuming handheld audio. Recover a failed transition on the next start. Checked eight host cases and the Android stream sequence. Separately loaded two independent GP32 checkpoints after cross-extension reimports. [Audio](docs/checks/2026-12-30-handheld-audio.md) · [GP32](docs/checks/2026-12-30-gp32-pair.md).

## 2026-12-30 — iPhone player notice inventory (#161)

**Local tooling.** Compare pinned Rust archives and native notice inputs against the iPhone player's staged text assets. Twelve focused checks passed. No staged binaries or license texts changed. [Findings](docs/checks/2026-12-30-iphone-notices.md).

## 2026-12-30 — Thumby game saves and the FPS label (#113, #161)

**Local source and test APKs.** Keep the FPS label clear of the Thumby counter when the side margins are too small. Checked 13 placements, three screen sizes and two independent game saves on Waydroid. [Android sessions](docs/checks/2026-12-30-thumby-cards.md).

## 2026-12-30 — Siemens PMB887x link commands (#81, #161)

**Local tooling.** Capture the Siemens linker arguments hidden in Ninja response files and check them against compiler output records. Four Ninja tests and 13 rejection cases covered the new evidence. No Siemens platform was enabled. [Checks](docs/checks/2026-12-30-pmb-lifecycle.md).

## 2026-12-30 — Gizmondo Reborn key-state dispatcher

**Local check.** Resolved the offline dependency gap and type-checked both Reborn key-state dispatch paths. No emulator was linked and no game was rerun. [Scope and compiler inputs](docs/checks/2026-12-30-reborn-kernel.md).

## 2026-12-30 — Crazy Cobra score after a guest quit (#60, #161)

Extended [Crazy Cobra V2 gameplay coverage](docs/checks/2026-12-30-exen-outcome.md) to include confirming a quit and recording a score. The Linux replay verified the guest menu, on-disk write and cold score table, using separate save directories.

## 2026-12-30 — Offline Reborn dependency inventory (#84, #161)

Recorded the [offline dependencies for checking the updated Gizmondo kernel](docs/checks/2026-12-30-reborn-meta.md). The existing cache lacks part of the required compression feature set. No library or packaged source was changed.

## 2026-12-30 — Hartung homebrew level and cold restore (#110, #161)

Added a [playable Hartung test level](docs/checks/2026-12-30-master-play.md) with a tide gate, three bells, undo, reset and a 32-move limit. Tested victory and a separate route on the existing portable Linux core. The cartridge and reset code are generated locally from original source. No public packaging change.

## 2026-12-30 — MRE pet progress in LittleDues (#58, #161)

Added a [four-visit check](docs/checks/2026-12-30-mre-title.md) for the portable MRE player. The last visit recovered both remaining items and all 153,600 inventory bytes from the guest's save. The test controls wall time locally. No guest or runtime modification.

## 2026-12-30 — WinCE key states on ARM (#66, #84, #161)

Fixed signed return values from GetAsyncKeyState and GetKeyState on the two portable WinCE paths. The [local game test](docs/checks/2026-12-30-wince-title.md) went from no movement to 56 matching frames, including the three solutions and return to level one. [Kernel coverage and limits](docs/checks/2026-12-30-wince-kernel.md) distinguish Pocket PC from the partial Gizmondo check.

## 2026-12-30 — ESPboy race and unobstructed frame-rate label

Prevented Show FPS from obscuring scores on handhelds with unused side margins. Checked custom controls, rotation and an Android immersive-mode inset. The [ESPboy session](docs/checks/2026-12-30-esp-race.md) kept the high score and launch history across a cold start on Waydroid. All guest inputs stayed outside the APK.

## 2026-12-30 — Epoch sliding puzzle after a cold checkpoint

Added a [guest-board check](docs/checks/2026-12-30-epoch-puzzle.md) for the built-in Game Pocket Computer sliding puzzle. It verifies each tile and the empty cell through a cold restore, two reverse moves, replay and completion of one shuffle. No engine or firmware change.

## 2026-12-30 — Caanoo analog controls in Xump

Added two-axis holds and release to the [GamePark host replay](docs/checks/2026-12-30-linux-play.md). Six Xump comparisons matched displayed frames and PCM over 183 replay ticks. These are emulator checkpoints, with no in-game file save verified.

## 2026-12-30 — Samsung bada OSP package consistency

Checked all six OSP native declarations and six required host classes in [standalone debug packages](docs/checks/2026-12-30-osp-package.md). Reproduced 13 previously missed cases. No release build or device test.

## 2026-12-30 — MRE karaoke timestamp overlap

Added [MRE host probes](docs/checks/2026-12-30-mre-type.md) that compare requested widths against live glyph advances and inspect the player layer before and after each draw. One overlap remains on the current font. No device or packaging change.

## 2026-12-30 — GameKing transfer timing and saves (#94, #161)

Fixed missed GameKing button changes and skipped audio values during memory transfers. Kept v1 slot size and marked unfinished transfers so old builds refuse them. [GM-218 and GM-220 host checks](docs/checks/2026-12-30-pocket-io.md).

## 2026-12-30 — Second GP32 direct-boot program (#87, #161)

Added a [GP32 input, video and audio probe](docs/checks/2026-12-30-gp32-gpem.md) that uses a locally compiled GPem target. The guest sources and compiled GXB stay outside the repository. No change to shipped games or the core.

## 2026-12-30 — WP7 game menu, controller input and cold restore (#77, #161, #190)

WP7 uses the shared game menu and its palette. Fixed unmapped direction pairs and joystick moves, removed ineffective keypad targets from the WP7 mapper and preserved saved profiles. [XAP and controller workflows in Waydroid](docs/checks/2026-12-30-wp7-card.md).

## 2026-12-30 — MRE companion files and signed offsets (#58, #161)

Fixed case matching for reads of MRE companion files and formatting of signed timing values. Existing writes keep their exact paths. [ABookPlayer host playback and cold restore](docs/checks/2026-12-30-mre-mobile.md).

## 2026-12-30 — Two contacts in the bada OSP player (#75, #161)

Kept two separate contacts through OSP position updates, release and cancellation. The portable symbol audit now expects `OspCore_finger`. [Five host checks and integration boundary](docs/checks/2026-12-30-osp-routing.md). Marmalade remains on its existing pen path.

## 2026-12-30 — PicoSystem Formula 1 cold race (#112, #161)

Added a [cold-start steering sequence and flash check](docs/checks/2026-12-30-picosystem-session.md) for Formula 1 using an existing local save and the source-built boot image. No new game or firmware files.

## 2026-12-30 — Two independent native OSP contacts

Separated OSP point IDs and coordinates for two contacts. The [22-frame
Linux comparison](docs/checks/2026-12-30-osp-session.md) reproduced the
old selection error and checked the fix. No Marmalade change or device test.

## 2026-12-30 — A scored Gtris line and cold continuation

Recorded a [GP32 line clear, near miss and cold continuation](docs/checks/2026-12-30-gp32-gameplay.md).
The Linux runs used one homebrew with separate save roots. No firmware or device checks.

## 2026-12-30 — Background MRE startup and session handoff

MRE now serializes startup, checkpoints and shutdown on a worker.
A replaced activity discards late results. [JVM lifecycle checks](docs/checks/2026-12-30-mre-startup.md)
passed with simulated native calls. No interface or save format change.

## 2026-12-30 — ExEn in-game exit prompt and restore

Recorded [an ExEn guest exit prompt and cold restore](docs/checks/2026-12-30-exen-session.md).
Sixteen frames and 384,000 bytes of PCM matched on Linux. No Android or hardware check.

## 2026-12-30 — First world generation and cold play in MRE

The portable MRE entry point can continue while it writes new data.
Normal callback limits are unchanged. [mtmine64 on Linux](docs/checks/2026-12-30-mre-world.md)
generated a fresh world and retained harvested items after restart. Local only.

## 2026-12-30 — Native link records for Bada and WinCE

Added Bada OSP, Pocket PC and Gizmondo to the portable link inventory.
The launcher checks temporary Rust archive members before cleanup.
[Local host checks](docs/checks/2026-12-30-ndk-indirect.md) only. No APK
or change in public availability.

## 2026-12-30 — Siemens device list agreement (#161)

**Local tooling.** The [PMB configuration check](docs/checks/2026-12-30-pmb-delta.md) rejects a stale or inconsistent generated device header before building. No firmware, emulator build or device check.

## 2026-12-30 — Windows Phone touch order (#77, #161)

**Unreleased.** Fixed lost double taps and accidental two-finger input after a delayed WP7 update. [PongTwo and Signal Dock](docs/checks/2026-12-30-wp7-guest.md) used unchanged guest code. Verified on the Linux JVM.

## 2026-12-30 — GameKing homebrew startup timing (#94, #161)

**Local test.** The [GM-218 homebrew launcher](docs/checks/2026-12-30-gameking-guest.md) models waiting for the start effect in two author games. No change to production firmware or game audio.

## 2026-12-30 — Shared ARM audio calculation (#161)

**Unreleased.** Extended the signed halfword accumulator correction to the shared and Motorola ARM players. [Two targeted instruction runs and an older GP32 slot](docs/checks/2026-12-30-arm-mixer.md) matched on Linux.

## 2026-12-30 — PCM calculation on Pocket PC and Gizmondo (#66, #161)

**Unreleased.** Corrected five inverted samples in a four-voice [WinCE mixing test](docs/checks/2026-12-30-wince-guest.md). Three focused checks passed for each Linux profile. Actual playback and hardware remain unverified.

## 2026-12-30 — MediaTek MRE filenames (#58, #161)

**Unreleased.** The independent MRE player now lists and opens [non-ASCII folders and filenames](docs/checks/2026-12-30-mre-guest.md). Verified ABookPlayer playback, cold restore and file operations on Linux. No Android playback check.

## 2026-12-30 — Move persistence in a separate MIDlet

**Local test.** Verified [one move across a cold start](docs/checks/2026-12-30-folder-recovery.md#one-move-in-a-separate-midlet) with a separate MIDlet and real RMS classes. No changes to Sudoku or the app’s storage behavior.

## 2026-12-30 — Portable source sample coverage (#161)

**Local tooling.** Included missing build and test inputs in the portable source sample. Checked all 14 iPhone recipe files, the archived recipe digest and the [committed GP32 folder pair](docs/checks/2026-12-30-archive-delta.md#after-integration). No source package was published.

## 2026-12-30 — Combined instrumentation inventory (#161)

**Local integration.** Verified the expanded [Android test DEX](docs/checks/2026-12-30-joint-test-classes.md#expanded-selection-after-folder-touch-and-gp32-work) after folder, GP32 and touch edits. All 50 class inputs and 213 JUnit methods were retained. The app and generated bindings still need a complete build.

## 2026-12-30 — Restore access to remembered folders (#196)

**Unreleased.** Restore a remembered folder without accidentally adding another one. Keep the original path through the Android picker after process loss. Reviewed [phone, landscape and Classic screens](docs/checks/2026-12-30-folder-recovery.md) and verified a Sudoku-created save across removal and reconnection.

## 2026-12-30 — GP32 folder installs and concurrent reimports (#196, #161)

**Unreleased.** Allow validated standalone GXB packages in portable GP32 folder installs. Preserve interactive FXE cards, metadata and saves during a competing import. Verified [host interleavings and a separate Android installation](docs/checks/2026-12-30-folder-gp32.md) with generated files.

## 2026-12-30 — Backup export constructor selection

**Unreleased.** Fixed an ambiguous archive constructor during backup export. Verified the selected Android context overload and 13 class files from three sources in a [targeted compiler check](docs/checks/2026-12-30-joint-transfer-java.md).

## 2026-12-30 — Folder installation after a system picker grant (#196)

Verified [the system folder picker and offline removal](docs/checks/2026-12-30-folder-manager.md) across the phone and Classic handheld screens. No installation added play history. The local test package was removed. Real removable media and Retroid remain open.

## 2026-12-30 — Android 10 source review for the combined preview

Expanded the [local API screen](docs/checks/2026-12-30-joint-android-api.md) to cover the recent installer, profile and host changes. Reviewed the candidate calls and verified the recorded manifests. No new APK or Android 10 device result.

## 2026-12-30 — Provider checks with optional GP32 support

Updated the Thumby and Leapster host check instructions to supply the current package provider and feature flags. [Reproduction](docs/checks/2026-12-30-folder-builds.md#provider-addendum-30-december-2026).

## 2026-12-30 — Soft key spacing after a layout transfer

Fixed LFT and RGT colliding when a square layout was shared and used on a narrower screen. Version 3 retains the gap when the editor recorded one. Other unmarked files still use version 2. [Local checks](docs/checks/2026-12-30-board-touch.md).

## 2026-12-30 — Loading a Donut Clicker save on the original Thumby

Added a local Thumby regression check that reads the counter after a cold restart using generated flash sectors. [Evidence and limitations](docs/checks/2026-12-30-thumby-donut.md).

## 2026-12-30 — GP32 save card setup and paired restore

Added explicit SmartMedia creation for compatible GP32 homebrew. Blocked concurrent writes and prevented a restore from combining unrelated GP32 cards and checkpoints. [Generated inputs, cancellation and restart](docs/checks/2026-12-30-gp32-setup.md) and [restore limits](docs/checks/2026-12-30-gp32-restore.md).

## 2026-12-30 — Sharing adapted touch layouts

Fixed the return of a blank number layer after copying or sharing a Gamepad layout adapted to another system. Existing layouts keep their explicit empty buttons. [Version compatibility](docs/SHARED_PROFILES.md#touch-layout-templates) and [Android checks](docs/checks/2026-12-30-touch-visibility.md#saving-and-sharing-an-adapted-gamepad).

## 2026-12-30 — Game folders in Settings and Mophun on Android

Verified Settings entry, remembered-folder counts and removal by controller in a private Android harness. All ten focused Mophun store checks passed. The picker was simulated. [Local evidence](docs/checks/2026-12-30-folder-manager.md#entering-from-settings-and-reopening-a-source).

## 2026-12-30 — Validate the Epoch speaker timer on restore (#100, #161)

Prevent a damaged Epoch slot from leaving the speaker permanently high. [Host comparison](docs/checks/2026-12-30-early-restore.md) used a synthetic program. No game, JNI, physical device or release check.

## 2026-12-30 — Original Thumby inputs for Donut Clicker (#113, #161)

Recorded [local Thumby evidence](docs/checks/2026-12-30-thumby-inputs.md) for 846 selected source files, the boot archive contents and rejection of a stale same-size UF2. No new firmware download, guest execution or release.

## 2026-12-30 — Editing one button on a shared touch layout

Fixed the empty number layer returning after an individual binding, kept old custom tables intact and corrected directional focus in text confirmations. [Waydroid evidence](docs/checks/2026-12-30-touch-visibility.md#partial-game-edits-and-controller-confirmation) includes a saved LB + RB chord on Thumby Color and an unaffected ESPboy default. Local control test only.

## 2026-12-30 — Blank SmartMedia for GP32 homebrew (#87, #161)

Added a source-built, per-game GP32 homebrew card and [host checks](docs/checks/2026-12-30-gp32-blank.md) for FAT12, NAND geometry, refusing existing saves and reopening a new song. The generator has no caller in this change. Local only.

## 2026-12-30 — Filter unused buttons on inherited touch layouts

Filter unused buttons and the empty digit layer on adapted defaults. [Checks and local edit limit](docs/checks/2026-12-30-touch-visibility.md) cover 41 host tests, 40 byte comparisons and 27 Android probe tests. Local only.

## 2026-12-30 — GP32 homebrew access to SmartMedia (#87, #161)

Added [GP32 direct-boot SmartMedia callbacks](docs/checks/2026-12-30-gp32-song.md) locally. yAnl reopened an edited song from a separate generated card. The test required no system firmware. Existing no-card states were checked independently.

## 2026-12-30 — Isolated provider checks after #196

Updated [host reproduction instructions](docs/checks/2026-12-30-folder-builds.md) for the new package provider contract. Verified the affected classes with both older test environments.

## 2026-12-30 — Library folder workflow on Android (#196)

Added a shared [Game folders manager](docs/checks/2026-12-30-folder-manager.md) and eight resource sets locally. Tested controller and touch menus, queue interruption and retry, simulated offline removal and direct installation via the surviving grant across processes. The test-only APK did not run games or update a user installation.

## 2026-12-30 — Folder installs on managed shelves (#196)

Added [guarded batch imports for managed games](docs/checks/2026-12-30-folder-platforms.md) locally. The worker reserves a new destination and publishes the card last. It leaves incomplete and occupied folders for review.

## 2026-12-30 — Mophun folder installation (#196)

Added a [Mophun worker](docs/checks/2026-12-30-folder-mophun.md) for local scans. It checks the selected entry again, retains an edited card and defers conflicts. The checks used the host store with framework substitutes.

## 2026-12-30 — Installing indexed Java packages (#196)

Added local [Java folder installation](docs/checks/2026-12-30-folder-install.md) for loose and paired packages and supported single-game archives. Separate copies require consent tied to the reviewed documents. An isolated Android run exercised real conversion and database writes.

## 2026-12-30 — Remembered folder links and migration (#196)

Added [folder membership and reconnect support](docs/checks/2026-12-30-folder-catalog.md) locally. A removal count is checked again at confirmation and shared cards retain a URI through a remaining source. The previous schema and user files are preserved during migration.

## 2026-12-30 — Prebuilt images for the private ARM64 preview

Added an opt-in [image check for joint builds](docs/checks/2026-12-30-joint-warm.md) so a shared builder can decline a cold build before upload. No production job or release was started.

## 2026-12-30 — GameKing ADPCM host check (#94, #161)

Added a local [GM-218 decoding and DAC test](docs/checks/2026-12-30-gameking-service.md) using generated sounds and tables. Guest audio, Android and hardware are unverified.

## 2026-12-30 — Game folder metadata before first play (#196)

Added scan-time titles and cached thumbnails for supported Java packages. Keep indexed artwork during startup and preserve installed rows when storage cannot be listed. [Baseline reproduction, host checks and limits](docs/checks/2026-12-30-folder-preview.md).

## 2026-12-30 — Indexed draws in Samsung bada OSP

**Local only.** The standalone OSP renderer accepts indexed vertices and validates their source ranges. [Generated guest checks](docs/checks/2026-12-30-osp-guest.md) passed on Linux.

## 2026-12-30 — GP32 music editor replay

**Local checks.** Added a [GP32 yAnl editing and playback replay](docs/checks/2026-12-30-gp32-play.md) with a pitch control. Nine PCM blocks changed when pitch changed. The input is separate from the repository.

## 2026-12-30 — GameKing timer reloads

**Local only.** GameKing timer 1 keeps the running interval when software updates its next count. [Diagnostics and save checks](docs/checks/2026-12-30-gameking-mix.md) passed. The homebrew audio command trace does not establish playable sound.

## 2026-12-30 — Portrait controls across screen shapes

**Local only.** Newly placed gamepad soft keys can adapt to a narrower screen without changing their saved position. The placement hint stays local. [Android tests and a comparison with the RC11 reader](docs/checks/2026-12-30-touch-gaps.md#file-exchange-and-android-follow-up) verified inheritance and file compatibility on generated layouts.

## 2026-12-30 — BBK setup at Play

**Local only.** BBK Play and Try changes offer a model choice when the required files are missing. A cancelled picker leaves the prior retry intact. [Checks](docs/checks/2026-12-30-bbk-setup.md#play-and-trial-follow-up) used generated files and intercepted the final Android launches. No firmware or games were included.

## 2026-12-30 — Separate iPhone build inputs

**Local tooling.** Added an opt-in iPhone stage and source inventory for a future private platform pair. [Ten host tests](docs/checks/2026-12-30-sdl-candidate.md) passed, including rejection of mixed outputs and missing sources. No production pair or APK changed.

## 2026-12-30 — ExEn row and column effects

**Local only.** The portable ExEn interpreter can execute horizontal and vertical image shifts on 8-bit targets. [Generated effects and the Crazy Cobra regression](docs/checks/2026-12-30-exen-followup.md) ran on Linux. The game checked scrolling only. No device or release check.

## 2026-12-30 — Distinguish the new touch draft from a saved profile

**Local source** — Clarified the new touch profile flow and removed a second confirmation for an unlinked draft. [Android checks](docs/checks/2026-12-30-touch-android.md#create-a-new-touch-profile-from-scratch) moved a button, selected the default, reopened it on another screen and exercised both board mappings. The checks used isolated Android UI and generated settings.

## 2026-12-30 — Seek and resume longer WAV tracks in MRE

**Local source** — MRE can play longer PCM WAVs up to 2,822,388 bytes of source samples. [Host checks](docs/checks/2026-12-30-mre-followup.md) compared the samples across a seek, pause, restore and track change. MP3 playback retains the 16-second limit.

## 2026-12-30 — Retain original Thumby flash across reimports

**Local source** — A matching original Thumby reimport can now restore its game ZIP when card metadata survives. [The script and ZIP regression](docs/checks/2026-12-30-thumby-saves.md) preserved saved flash across a JVM restart and kept a different same-name game separate.

## 2026-12-30 — Review Tamagotchi and webOS files with the source sample

**Local tooling** — Included the TamaLIB license, Tamagotchi notice and two webOS inputs in the source sample. [The #161 checks](docs/checks/2026-12-30-source-handoff.md) reject wrong notice paths and changed content. The complete archive and APK remain separate checks.

## 2026-12-30 — Keep Thumb register loads intact on the shared ARM engine

**Local source** — The shared ARM adapter keeps pointers loaded into the Thumb base register. Both [CPU variants](docs/checks/2026-12-30-thumb-shared.md) passed host execution and resume checks after the correction.

## 2026-12-30 — Stop Windows Phone catch-up steps on pause

**Local source** — Avoided extra simulation steps, a second sound and an extra frame on pause in the portable WP7 player. [The timing tests](docs/checks/2026-12-30-wp7-lifecycle.md) used generated Meter code and controlled Android stand-ins on the host.

## 2026-12-30 — Preserve Thumb function pointers on Pocket PC and Gizmondo

**Local source** — Fixed a Thumb table load that could stop portable Pocket PC and Gizmondo execution. The [regression](docs/checks/2026-12-30-wince-runtime.md) now returns through the loaded function pointer on both host profiles.

## 2026-12-30 — Restore missing webOS launch files

**Local source** — Rebuild a partial webOS application cache from the installed IPK when its manifest or start file goes missing. [Cold launch and ZIP reimport checks](docs/checks/2026-12-30-webos-life.md) used generated data on Linux.

## 2026-12-30 — Private ARM64 previews on a shared builder

**Local build tooling** — Reduced CPU use for private joint compilations, applied restrictive file creation permissions and rejected redirected working and output paths. [The transport checks](docs/checks/2026-12-30-joint-transfer.md#private-preview-on-a-shared-builder) used local fixtures. The shared builder and merged APK remain unverified.

## 2026-12-30 — Keep the profile name visible above the keyboard

**Local source** — Fixed a clipped name field on square screens when saving touch profiles. Verified [square, portrait and landscape prompts](docs/checks/2026-12-30-touch-android.md#naming-a-profile-with-the-keyboard-visible) in isolated Android tests including save and cancel. Physical hardware remains untested.

## 2026-12-30 — Keep BBK game data with its firmware model

**Local source** — BBK rejects ZIPs mixing model folders and retains the previous model during incomplete installs. The [host check](docs/checks/2026-12-30-bbk-setup.md) also repaired two damaged cartridge copies without losing the card or either model's saves. No firmware, Android boot or physical device was tested.

## 2026-12-30 — Game.com saved-data prompt after restore

Fixed skipped or repeated Game.com saved-data prompts after loading a checkpoint. [Generated two-slot cases](docs/checks/2026-12-30-gamecom-slots.md) cover SRAM, input, LCD and PCM across process restart. Older saves still load and allow the next prompt.

## 2026-12-30 — Windows Phone XNA on Android ART

Ran [Tide Lights and Chimes](docs/checks/2026-12-30-wp7-android.md) on the Android XNA player in three separate processes. The saved puzzle reopened, solved and restarted. Mono and right-panned playback were accepted. The private test used Android 13 x86_64.

## 2026-12-30 — GameKing DAC timing on both models

Corrected fractional DAC reload timing on both GameKing models and retained the v1 save size. [Linux checks](docs/checks/2026-12-30-gameking-audio.md) matched ten generated sequences and four earlier saves. No real firmware or hardware check.

## 2026-12-30 — Verify webOS bridge files in the joint package

Added checks for missing, duplicate and changed webOS bridge files and a desktop applet that must stay out of the APK. The [local comparison](docs/checks/2026-12-30-joint-contents.md) passed on those assets in RC 11.

## 2026-12-30 — Apply an imported touch profile immediately

A saved touch layout can be used as the default directly from import. The editor compares fractional positions as they are stored and still rejects actual edits. [Waydroid checks](docs/checks/2026-12-30-touch-android.md) cover Android Open and Share, local exceptions, duplicate names, restoring previous defaults and relaunch.

## 2026-12-30 — ESPboy and Thumby checks in Android WebView

Added [Android WebView regression checks](docs/checks/2026-12-30-boards-android.md) for the RC 11 board error, a missing ESP8266 ROM, diagnostic pixels, held and short inputs, and reopening flash data. Four suites passed using generated data in Waydroid.

## 2026-12-30 — Handheld audio through rapid pause and resume

Fixed dropped PCM samples after short writes and stale audio after a quick resume on the shared Palm, Zodiac, Didj and Zaurus process path. [Host checks](docs/checks/2026-12-30-handheld-process.md) covered both audio modes, duplicate pause requests, save replies and exit.

## 2026-12-30 — Check the Thumby and PicoSystem resource paths

The system resource audit now checks both the composed RP2040 guest paths and the directly included Thumby firmware against their providers and archive records. [Source checks](docs/checks/2026-12-30-board-resources.md) include missing notices and wrong sizes, names and digests.

## 2026-12-30 — TI-Nspire Play checks the selected calculator

TI-Nspire now checks the selected game’s boot ROM, writable NAND and document before starting. Reusing a prepared session no longer depends on shared seed files. An OS update is still conditional on guest setup. [Generated-file checks and limits](docs/checks/2026-12-30-nspire-setup.md) cover Play, trial, history and saved data on the host.

## 2026-12-30 — Windows Phone stereo pan

Fixed games ending on a panned Windows Phone XNA sound. Added linear stereo attenuation and kept centered playback mono. [Generated XAP and host audio tests](docs/checks/2026-12-30-wp7-audio.md)

## 2026-12-30 — Java GLES Smooth during frame interpolation

Restored Smooth filtering on Java ME when interpolation is active, including frames reused under load. [#191 software GLES comparisons](docs/checks/2026-12-30-gles-smooth.md)

## 2026-12-30 — iPhone source build and page alignment

Repaired OpenAL configuration for the retained touchHLE source archive. Wired the offline Cargo home into the builder instructions and requested 16 KiB alignment at the Rust link. [Host plan and limits](docs/checks/2026-12-30-iphone-audio-build.md)

## 2026-12-30 — R-Zone HeadGear backlight

Applied the R-Zone backlight to fixed marks when caching the LCD image. Verified 256 Sharp outputs, 320 Brick Game outputs and four generated input and restore sequences. [Evidence](docs/checks/2026-12-30-lcd-controls.md)

## 2026-12-30 — ARM preloads on the shared interpreter

Stopped ARM preloads in the shared and Motorola interpreters from reading guest memory or branching to byte values. Existing load, multimedia, state and Thumb controls passed on Linux. [Evidence](docs/checks/2026-12-30-arm-hints.md)

## 2026-12-30 — LCD effect at low intensity

Fixed the lowest positive LCD intensity values losing all opacity when the grid faded out. Off, zero, the default and full strength keep their existing behavior. [Paint checks for #191](docs/checks/2026-12-30-graphics-effects.md)

## 2026-12-30 — Joint Android test compilation

Checked all 145 annotated methods in the selected joint Android test DEX against the source declarations. This local build check covers import, storage, profiles, boards and four engine test directories. [Limits](docs/checks/2026-12-30-joint-test-classes.md)

## 2026-12-30 — Pocket PC and Gizmondo preloads

Fixed a Pocket PC and Gizmondo ARM preload that could stop an end-of-page copy or jump into Thumb code. Both host CPU profiles passed the generated guest and the ordinary load controls. [Evidence](docs/checks/2026-12-30-wince-execution.md)

## 2026-12-30 — bada OSP progress on game completion

Fixed missed saves when an OSP game finished its worker before the host closed. Existing storage formats and the Marmalade path are unchanged. [Linux and JNI checks](docs/checks/2026-12-30-bada-storage.md)

## 2026-12-30 — iPhone dependency graph for ARM64

Added an opt-in archive cache and offline Cargo graph check for the retained iPhone source. Verified all 132 locked crates, the rust-sdl2 revision, two clean resolutions and six negative checks. The APK inputs are unchanged. [Evidence](docs/checks/2026-12-30-iphone-cargo.md)

## 2026-12-30 — GP32 audio stop and restart

Stopped GP32 playback now returns silence, including after restoring a stopped game. Starting a new DMA stream clears the old sample without discarding a manually preloaded FIFO. [Linux checks](docs/checks/2026-12-30-gp32-audio.md)

## 2026-12-30 — Retry a completed joint APK transfer without rebuilding

Added a download-only retry for the private Linux ARM64 preview. A network interruption after successful completion no longer requires another build. [Instructions](docs/REMOTE_BUILDS.md#committed-preview-from-linux) and [local tests](docs/checks/2026-12-30-joint-transfer.md)

## 2026-12-30 — Restore iPhone build sources from the locked supplement

Added isolated iPhone source and resource preparation for the 16 KiB rebuild. Fixed missing compile-time texts and prevented an archive under the app checkout from taking the app's Git version. Three staging tests passed. [Offline checks and remaining build work](docs/checks/2026-12-30-iphone-offline.md)

## 2026-12-30 — Keep Leapster video transfers working across mirrored RAM

Fixed a second-frame stop when Leapster video crossed a RAM mirror. The original and second-generation models retain their existing save layout. [Focused host checks](docs/checks/2026-12-30-leapster-play.md)

## 2026-12-30 — Keep FPS timings aligned with delayed frame reads

Fixed a 21 then 19 FPS display for a steady 20 FPS when a frame counter read stalled after resume. The HUD samples elapsed time consistently. [Reproduction](docs/checks/2026-12-30-fps-review.md)

## 2026-12-30 — Check the selected Hiptop game before starting its player

Hiptop Play now catches missing maps and invalid system packs before counting a game as played. The preflight reads the installed game header even on older cards. [Synthetic checks](docs/checks/2026-12-30-systems-play.md)

## 2026-12-30 — Keep keypad sizes when importing a shared phone layout

Fixed numeric keys reverting to their original size when a shared touch profile crossed native phone layouts. Kept the target's remapped actions and special keys. A manual copy retains its own editing rules. [Checks for #190 and #194](docs/checks/2026-12-30-touch-import-review.md)

## 2026-12-30 — Wrap V.Smile Pocket pointer accesses at the selected address width

Fixed a V.Smile Pocket palette read that crossed from RAM into cartridge space on pointer overflow. [Generated guest and save check](docs/checks/2026-12-30-vsmile-play.md)

## 2026-12-30 — Read Tiny Arcade button states at byte and halfword offsets

Corrected false A and B presses in software that polls Tiny Arcade's input pins one byte at a time. A 16-frame generated guest checked 32-, 16- and 8-bit reads. [Evidence](docs/checks/2026-12-30-samd21-play.md)

## 2026-12-30 — Check Android launch classes against the compiled manifest

The ARM64 preview now checks the Thumby and ESPboy process assignments and Android layout exchange. It compares the registered platform classes with the program definitions across DEX files. The host probe verified 158 classes together and rejected a missing player. [Checks and boundaries](docs/checks/2026-12-30-joint-providers.md#compiled-manifest-to-dex)

## 2026-12-30 — Sample scaled Windows Phone sprites at pixel centers

Fixed shifted texels and edges when scaling, mirroring and clipping XNA sprites. The Linux PongTwo comparison went from 150 differing pixels per frame to zero in two sampled frames. [Reference and limits](docs/checks/2026-12-30-wp7-rendering.md)

## 2026-12-30 — Recover interrupted board saves before play

Fixed missing board saves after interrupted writes and stopped acknowledging failed flash changes. Existing paths and sector numbers are preserved. [Linux tests and limitations](docs/checks/2026-12-30-board-storage.md)

## 2026-12-30 — Keep the final ExEn instruction line visible

The independent ExEn V2 player now uses the last complete glyph row once a titled dialog has reached the bottom. The scroll indicator keeps its original space on earlier pages. Verified with generated text and local game data on Linux. [Evidence](docs/checks/2026-12-30-exen-play.md)

## 2026-12-30 — MRE track transitions within an audio block

Fixed a 26.3 ms gap at a tested ABookPlayer transition. The [host tests](docs/checks/2026-12-30-mre-playback.md) cover next track, repeat, pause, stop and cold restore. At most four EOF callbacks run per block. Streaming, MIDI and device audio remain untested.

## 2026-12-30 — Joint debug provider definitions

Added joint DEX checks for the package loaders behind 81 shelf IDs, including the shared Dingoo and Gemei implementation. [Five focused tests and an Android 34 compilation](docs/checks/2026-12-30-joint-providers.md) passed with the stated classpath limits. Actual merged app verification is pending.

## 2026-12-30 — Export of inherited button combinations

Improved .abysslayout export for implicitly assigned first keys, including platform-specific diagonals. [Reimport and storage probes](docs/checks/2026-12-30-layout-storage.md) checked the active actions and existing overrides. Incoming file validation and format versions are unchanged.

## 2026-12-30 — Samsung bada OSP drawing overhead

Reduced repeated OSP shader calls and allocation of unused diagnostic strings. [A generated ARM program](docs/checks/2026-12-30-osp-playback.md) matched 1,920,000 pixels, and the BadaDoom title and menu checks retained their frame CRCs. No measured FPS claim, audio implementation, Marmalade or release change.

## 2026-12-30 — Early handheld slot preservation

New saves for the four early handheld models validate the old portable slot without loading it and write to a unique temporary file. [Generated checks](docs/checks/2026-12-30-early-handheld-saves.md) preserved the original data on failure. The shared header keeps the previous default behavior for other engines.

## 2026-12-30 — WP7 and AndroidX manifest priority

The fdroid debug app now selects its component factory explicitly so AndroidX cannot conflict with WP7 during manifest merging. [Two merge orders, the comparison without WP7 and a binary XML check](docs/checks/2026-12-30-manifest-order.md) passed locally. This did not assemble an APK.

## 2026-12-30 — Siemens pause and audio queue

Fixed delayed taps reaching a paused Siemens session and stale audio carrying over into the menu. A failed audio output stays muted for that session while LCD reads continue. [JVM tests](docs/checks/2026-12-30-pmb-pause.md) preserved the initial ONLINE input and rapid-tap intervals. No firmware, APK or device was used.

## 2026-12-30 — Joint preview minimum API review

Checked selected launch and importer overloads against [Android 10 public signatures](docs/checks/2026-12-30-joint-android-api.md). All 19 controls passed on Linux. No app, packaging or release change.

## 2026-12-30 — Board workers in a Linux browser

Added a [loopback browser check](docs/checks/2026-12-30-boards-browser.md) for the production board page, workers and canvas using generated inputs. Three modes passed on Linux. Android ROM checks, installed data and distribution remain unchanged.

## 2026-12-30 — ESPboy generated display check

Added a [standalone ESPboy display diagnostic](docs/checks/2026-12-30-esp-display.md). The guest drove GPIO16 and HSPI, completing four bands after 33 slices. No game, silicon firmware, Android or physical device was tested in this check.

## 2026-12-30 — Switch Game.com audio clips at the requested cycle

Game.com now mixes the elapsed portion of a frame before starting or replacing a clip. [Audio timing and checkpoint results for #93 and #161](docs/checks/2026-12-30-gamecom-compat.md).

## 2026-12-30 — Save MRE sessions while Peanut keeps its log open

MRE can checkpoint Peanut 2.3.0 with its startup log still open. These slots use v2 and require a matching live stream. Closed-file v1 slots stay compatible. [Host evidence for #58 and #161](docs/checks/2026-12-30-mre-gameplay.md).

## 2026-12-30 — Resume the held direction on Nokia Communicator

Nokia Communicator resumes held directions with the guest's repeat delay after another key is released. [Eight host checks for #103 and #161](docs/checks/2026-12-30-geos-interaction.md).

## 2026-12-30 — Require the WP7 session and close receiver in DEX

WP7 package checks now reject references without the session or exit receiver implementation. [Real D8 output, host substitutions and tests](docs/checks/2026-12-30-wp7-dex.md).

## 2026-12-30 — Protect Motorola save transfers at launch

Limit MAGX installer comparisons to ordinary files and directories when transferring legacy saves. [Launch and reopen results for #117 and #161](docs/checks/2026-12-30-gp2x-phone-launch.md).

## 2026-12-30 — Carry native phone button positions into the Java default

Fixed the WIPI to Java direction for a global phone layout. Keep shared button sizes and placement while ignoring unsupported keys, remapped captions and native bindings. [Generated ActionProfile and restart checks for #190 and #194](docs/checks/2026-12-30-touch-rotation.md).

## 2026-12-30 — Restore the locked Symbian tree for the joint preview

Verified all 49 component archives and the restored Symbian patch inputs against RC 11. [Local Linux source evidence](docs/checks/2026-12-30-joint-sources.md#separate-symbian-source-check).

## 2026-12-30 — Keep Zodiac audio in sync across buffer boundaries

Fixed a one-sample timing loss when converting Zodiac audio from 48 to 44.1 kHz across refills. [Generated guest regressions for #85 and #161](docs/checks/2026-12-30-zodiac-gameplay.md).

## 2026-12-30 — Silence stopped Didj tracks immediately

Didj now stops mixing an old track as soon as the guest stops it. A replacement can play before cleanup without hearing both. [WAV and pause checks for #148 and #161](docs/checks/2026-12-30-didj-playback.md).

## 2026-12-30 — Check the iPhone SDL host and the scope of a rebuild

Added Java and native checks for the iPhone SDL rebuild. The current library still fails the 16 KiB check. [Host tests, replacement limits and build steps](docs/checks/2026-12-30-sdl-stage.md).

## 2026-12-30 — Check WP7 startup and exit registrations in the joint package

Check the WP7 factory, launcher, player and close receiver when accepting a joint APK. [Binary resource test and limitations](docs/checks/2026-12-30-joint-preview.md#wp7-manifest-and-process-check).

## 2026-12-30 — Assemble the joint ARM64 source supplement for review

Combined both reviewed source archives and removed only the superseded ExEn VM. Seven fixture tests and one full local export passed. [Source pins, result and limits for #161](docs/checks/2026-12-30-joint-sources.md).

## 2026-12-30 — Keep WP7 movement and frame time in sync

WP7 games changing TargetElapsedTime during Update now receive the new interval from the next step. [Host movement and touch test for #77 and #161](docs/checks/2026-12-30-wp7-gameplay.md).

## 2026-12-30 — Reset PicoSystem wake timing on restart

PicoSystem now starts the boot notification and sleep intervals afresh on reopen. [Host regression and patch evidence for #112 and #161](docs/checks/2026-12-30-picosystem-followup.md).

## 2026-12-30 — Verify the public RAR importer before native compilation

Reject a missing or substituted public BlackBerry RAR library while preparing a joint preview. [Real library comparison and staging tests](docs/checks/2026-12-30-joint-stage.md#blackberry-rar-importer).

## 2026-12-30 — Select the public Tamagotchi bridge variant for the debug preview

The combined debug selection requests the release Tamagotchi library while retaining its RC 11 digest check. [Local configuration test and remaining AGP checks](docs/checks/2026-12-30-joint-preview.md#tamagotchi-variant).

## 2026-12-30 — Verify the joint ARM64 inputs and downloaded libraries

Verified the fresh public and joint stages for #161. Added independent checks of the native link inventory and the 14 downloaded library hashes. [Real inputs, simulated archive, Git and limitations](docs/checks/2026-12-30-joint-stage.md).

## 2026-12-30 — Keep diagnostic evidence for rejected NDK links

Retained a short diagnostic for rejected native link inventories. [Tests and disclosure limits](docs/checks/2026-12-30-ndk-diagnostics.md).

## 2026-12-30 — Save an independent copy from the nested layout editor

A copied layout now remains independent when saved from the nested editor. Its explicit overrides survive draft restoration. [Tests and limits](docs/checks/2026-12-30-touch-copy.md).

## 2026-12-30 — Keep explicit empty touch overrides across default changes

Added a regression test for disabling and restoring an imported touch default with a linked exception. [Host evidence](docs/checks/2026-12-30-touch-lifecycle.md).

## 2026-12-30 — Gamebuino Classic controller defaults

Kept Gamebuino Classic Start and Select mapped to B and C in the pre-launch editor. [Four baseline failures and six passing checks](docs/checks/2026-12-30-gamebuino-controls.md).

## 2026-12-30 — Recover missing native ESPboy and Thumby Color images

Fixed native board reimport for incomplete ESPboy and Thumby Color cards. [Host checks](docs/checks/2026-12-30-board-life.md) covered direct and ZIP recovery with saved data intact.

## 2026-12-30 — Export a clean sample of the integration sources

Added an isolated sample export for portable build checks and confirmed the Android checker and Linux transfer client load from it. [Selections and limitations](docs/checks/2026-12-30-distribution-review.md).

## 2026-12-30 — Windows Phone controls after launch and resume

Fixed a first-use controller crash and stale WP7 mappings after profile changes. [Seven JVM cases](docs/checks/2026-12-30-wp7-controls.md) passed with generated input.

## 2026-12-30 — Reset the GP32 display limit on full mode changes

Fixed GP32 screen wrapping after switching display modes. [Tests and Gtris comparison](docs/checks/2026-12-30-gp32-select.md) cover 11 frames, 11 PCM blocks and four end states on Linux.

## 2026-12-30 — Explain separated ExEn histories

Added guidance for existing Handyplay progress in the portable ExEn player. Verified 11 JNI exports and five host-side cold starts. [Evidence](docs/checks/2026-12-30-exen-progress.md).

## 2026-12-30 — Joint ARM64 debug selection

Added an opt-in joint ARM64 debug target and input and package checks for the public and portable sets. The public selection is unchanged. [Host evidence and limits](docs/checks/2026-12-30-joint-preview.md).

## 2026-12-30 — Zodiac controls before first launch

Editing a Zodiac controller profile before first launch now keeps the platform defaults for the other buttons. Both [JVM regressions](docs/checks/2026-12-30-zodiac-controls.md) passed. Local source only.

## 2026-12-30 — Keep Sailfish RPM routing consistent

Sailfish now checks which GamePark engine is available before accepting terminal games and reopening native cards. [Host route checks](docs/checks/2026-12-30-sailfish-preview.md) passed for all four combinations. Unreleased.

## 2026-12-30 — Protect earlier Communicator disks

The optional GEOS player warns when a game has only a previous private disk. It keeps that disk and does not silently start a new one. [Linux host check](docs/checks/2026-12-30-geos-saves.md) only.

## 2026-12-30 — Check the shared RP2040 guest explicitly

Local verification tools can check a shared [PicoSystem and Thumby archive](engines/boards/test_kit.py) while keeping the public checks strict. Seven focused fixture tests passed. No release change.

## 2026-12-30 — Preserve per-card ExEn progress

The optional ExEn player can start from an existing compatible plain handset image without overwriting the old card or importing it twice. [Host storage tests](docs/checks/2026-12-30-exen-progress.md) passed. Unreleased.

## 2026-12-30 — Offline ExEn gamelet services

The opt-in ExEn player handles local SMS blocks and reports unavailable delivery without sending anything. [Linux checks](docs/checks/2026-12-30-exen-compat.md) included a generated gamelet and stage 001 in a local Crazy Cobra copy. Unreleased.

## 2026-12-30 — Windows Phone save choice

Portable Windows Phone players can cancel or start separately when a game has WPR data only. A [targeted JVM check](docs/checks/2026-12-30-wp7-saves.md) exercised both choices and save isolation. Local source only.

## 2026-12-30 — Record selected NDK archives and keep standalone notices

Added per-library archive and object evidence to the portable debug build. Retained the four LLVM grants in smaller NDK selections. [Host LLD and fixture checks](docs/checks/2026-12-30-ndk-links.md) passed. No APK or release.

## 2026-12-30 — Keep GP32 checkpoints independent of the old SmartMedia file

Fixed GP32 checkpoints that became unreadable after GP32emu changed the inherited SmartMedia file. [Linux regression checks](docs/checks/2026-12-30-gp32-card.md) used generated media. Older snapshots cannot recreate an already lost card revision.

## 2026-12-30 — Export touch layouts after remapping a shared button

Fixed a failed `.abysslayout` export after a game overrode the first key of an inherited combination. The [host comparison](docs/checks/2026-12-30-touch-transfer.md) covers number keys, GP32 and extra buttons. Local source only.

## 2026-12-30 — Play setup for ESPboy and Apple Newton

Added Play setup for [native ESPboy](docs/checks/2026-12-30-espboy-setup.md) and [Newton](docs/checks/2026-12-30-newton-setup.md), preserving the LGE path, existing flash and separate ROM sessions. Verified local host callbacks and eleven resource checks. Android UI and gameplay still need testing.

## 2026-12-30 — bada OSP touch release across pauses

Fixed repeated presses and stale movements after an OSP pause. Verified callback order, text input and worker shutdown with a [generated ARM guest on Linux](docs/checks/2026-12-30-bada-input.md). Local source only.

## 2026-12-30 — Keep portable checkout inputs byte-stable

Set LF checkout rules for byte-checked notices, device data, patches and WinCE lock files. [Isolated checkout comparison](docs/checks/2026-12-30-portable-checkout.md).

## 2026-12-30 — Keep Classic BlackBerry RAR import available beside bada OSP

Corrected the Classic BlackBerry RAR decoder and notice selection for builds with only the OSP variant of Samsung bada. [Local selection tests](docs/checks/2026-12-30-blackberry-rar.md).

## 2026-12-30 — Run original PongTwo game code in the Windows Phone player

The local Windows Phone player can now run the original PongTwo code with generated test content. It handles bounded finally clauses, touch gestures, SpriteFont and more SpriteBatch operations. [Linux replay and limitations](docs/checks/2026-12-30-wp7-original.md).

## 2026-12-30 — Respect short GP32 LCD buffers

Corrected repeated short GP32 LCD buffers in the local portable core. The game’s own note display in Gtris is preserved. [Host checks](docs/checks/2026-12-30-gp32-glyphs.md).

## 2026-12-30 — Pin the missing Wine sources and check Gizmondo font selection

The local Gizmondo recipe carries the Wine font generator and attribution, checks the font sources before compiling, and verifies the staged notice. Rebuild older portable kits. [Checks and remaining work](docs/checks/2026-12-30-wince-fonts.md).

## 2026-12-30 — Check Didj components before Play

Didj now offers system setup before launch and checks the selected files again before resuming. Importing the same file can repair a damaged extraction. [Local checks](docs/checks/2026-12-30-didj-setup.md).

## 2026-12-30 — Keep restored Zaurus disks and checkpoints together

Local builds can transfer a Sharp Zaurus disk and its session without mixing in files from a different save. Restoring over an existing machine leaves the local state intact. [Checks and limits](docs/checks/2026-12-30-zaurus-backup.md).

## 2026-12-30 — Zodiac battery polling and OpenQuest saves

Local Zodiac changes keep ScummVM running across periodic power queries. [Host checks](docs/checks/2026-12-30-zodiac-compat.md) exercised OpenQuest input, PCM, a real save and recovery after interrupted writes.

## 2026-12-30 — Sharp Zaurus disk reuse and safe exit

Sharp Zaurus reopens a game disk without repeating HDD1 setup and refuses to regenerate a broken session. Save and exit writes once and permits retry on failure. [Local startup, recovery and exit checks](docs/checks/2026-12-30-zaurus-start.md) use generated packages.

## 2026-12-30 — Fresh frames after handheld checkpoint loads

The shared handheld player drops stale frames after loading a save and preserves a redraw from the restored core. [Linux checks](docs/checks/2026-12-30-checkpoint-frames.md) cover both slot formats and early handheld regressions. No checkpoint format change.

## 2026-12-30 — Communicator setup follows the active game disk

Local Communicator setup returns to the selected game after a corrected target import. Existing disks can reopen without their base. Invalid saves stop for recovery. [Host evidence](docs/checks/2026-12-30-geos-setup.md) includes independent disks, backup and cold open.

## 2026-12-30 — Four handheld models retain their saved sessions

Local cartridge adapters fix GameKing timer rewrites, Hartung mirroring, Epoch page selection and pending frames after load. [Eight host cases](docs/checks/2026-12-30-early-handhelds.md) checked input, saves, resume and cold starts without changing the release gates.

## 2026-12-30 — Board flash recovery and complete Thumby terms

Local source protects ESPboy and Color flash during incompatible launches and retries. The Thumby source kit and app retain the scheduler terms. [Host checks](docs/checks/2026-12-30-board-followup.md) include rejection of stale terms in a platform merge. No Android rollout.

## 2026-12-30 — Private firmware recovery for three handhelds

Library transfer warns about unencrypted games, saves and firmware. A new [private backup path](docs/checks/2026-12-30-firmware-backup.md) checks three firmware directories and selected models, stops conflicting restores and leaves existing choices intact. Local source only.

## 2026-12-30 — System requirements by launch route and four more setup checks

Added [launch checks](docs/checks/2026-12-30-resource-preflight.md) for GNEX, Hiptop, ExEn and Wenquxing NC1020. Added a [machine-readable resource audit](docs/checks/2026-12-30-resource-audit.md) with separate shared and Siemens launch routes. Host tests used generated inputs.

## 2026-12-30 — Siemens PMB887x isolated debug build and source inventory

Added a [separate Siemens debug workflow](docs/checks/2026-12-30-pmb-integration.md) that requires user-supplied phone files. It preserves the previous flash and records sources, package versions and the Linux-to-Android handoff. The source matrix covers all 31 additional shelves across two targets. Input and simulated packaging tests passed. QEMU has not been cross-linked or released.

## 2026-12-30 — Windows Phone 7 input, elapsed time and sound

Improved simultaneous touch, fixed-step timing and overlapping sounds in the WP7 player. [Host tests](docs/checks/2026-12-30-wp7-compat.md) exercised original diagnostics and an adapted PongTwo. The unmodified C# build still stopped at its first unsupported exception region in this run.

## 2026-12-30 — GP32 8-bit system palette and Gtris Select

Made the Gtris tracker visible on a fresh GP32 launch by initializing the default palette. The [Linux comparison](docs/checks/2026-12-30-gp32-exit.md) retained earlier saved palettes and game frame checksums. Some coloured glyphs remain after returning.

## 2026-12-30 — Restore required artwork and patch grants in Git source archives

Corrected 15 device artwork exclusions in source archives. The [export test](docs/checks/2026-12-30-distribution-review.md) now checks the actual Git tar and three accompanying patch licenses. No APK or publication.

## 2026-12-30 — Nokia Communicator standalone runner and 18-module builder kit

Added the standalone Communicator runner to the [ARM64 debug workflow](docs/checks/2026-12-30-geos-integration.md). Its system and game disks stay separate from the earlier private files. Verified host linking, generated boot tests, source and package checks and a clean restore of all 18 modules' inputs. No firmware or games were added.

## 2026-12-30 — Samsung bada OSP file and keyboard compatibility

Corrected read-only resource case matching and DoomGeneric keyboard input in the standalone bada OSP player. [Local checks](docs/checks/2026-12-30-bada-compatibility.md) covered BadaDoom startup, exit and reopening an earlier save. No Android or release test.

## 2026-12-30 — Preserve Linux phone game saves across player changes

Added [one-time file transfer and protected restore](docs/checks/2026-12-30-phone-saves.md) for the four standalone Linux phone players. Conflicting cards stop launch and missing QEMU checkpoints explain the limitation. The original disk stays intact. Host checks used generated progress and four local packages.

## 2026-12-30 — PicoSystem colour output for two homebrew games

Fixed a stalled RGB444 transfer and kept incomplete PicoSystem frames off screen. [Two local MIT game checks](docs/checks/2026-12-30-picosystem-compatibility.md) verified moves, scoring and restarts on Linux. No device or release check.

## 2026-12-30 — Standalone Windows Phone 7 XNA subset

- Added an opt-in Java CIL and XNA player for Windows Phone 7 without the private engine APK. [Host tests](docs/checks/2026-12-29-wp7-portable.md) cover generated games, controller mapping, sound, cold resume and restoration over existing progress. The isolated build checks DEX definitions. No release selection change.

## 2026-12-30 — Standalone GP32 memory access

- Reduced CPU work in GP32 RAM reads and writes without changing the guest clock or save format. [Gtris on Linux](docs/checks/2026-12-30-gp32-compatibility.md) matched the previous frames and audio. The existing black screen after Select is still under investigation.

## 2026-12-30 — Standalone MRE file search, graphics and playback

- Improved file discovery, short WAV and MP3 playback, string operations and RGB565 drawing in the [standalone MRE player](docs/checks/2026-12-30-mre-compatibility.md). Checked an older checkpoint, graphics and audio continuation on a host. No games or SDKs added.

## 2026-12-30 — Pending handheld launch and exit

- Fixed early close and overlapping launches for Didj and Zodiac. Retain errors reported at exit and avoid a blank saved preview on a Zodiac resolution change. [Host regressions](docs/checks/2026-12-30-handheld-exit.md) passed. Device testing remains open.

## 2026-12-30 — Standalone Nokia and Motorola Linux games

- Connected the [Nokia](docs/checks/2026-12-29-nokia-linux.md) and [Motorola](docs/checks/2026-12-29-moto-portable.md) application players to the optional GamePark host, imported cards, profiles, game saves, checkpoints and shared FPS path. Recognize EZX packages with a .pkg extension even when Newton is off.
- Checked host gameplay in four applications, cross-process replay and the isolated packaging rules. Local source candidates reached 28 of 31. No production change or Android acceptance.

## 2026-12-30 — Shared pause, input, audio and FPS handling

[Shared handheld controls](docs/checks/2026-12-30-handheld-lifecycle.md) release held keys on rotation and avoid duplicate pauses. Undo updates the FPS label immediately. Native sessions can keep delivering frames and save replies after an audio output error. Local JVM tests only.

## 2026-12-30 — GamePark in-game saves and backup protection

The standalone [GamePark host](docs/checks/2026-12-30-gamepark-saves.md) can import game files from compatible legacy cards. Backup restore preserves newer local progress and rejects inconsistent save sets. Keep the original virtual card for QEMU checkpoints. Local tests used generated data only.

## 2026-12-30 — Tapwave Zodiac without Palm firmware

Added an experimental [Tapwave Zodiac runner](docs/checks/2026-12-29-zodiac-portable.md) for selected native PRCs and ZIPs. Verified an OpenQuest save and cold load on Linux. Unrelated Palm PRCs retain their old route. No game, SDK or ROM is packaged.

## 2026-12-30 — Standalone Leapster and Leapster 2 routing

The local [Leapster alternative](docs/checks/2026-12-29-leapster-portable.md) works with both console choices and keeps their storage separate. Direct imports and ZIPs reach the existing shelf without MAME. Checked generated programs, JNI, input, sound and save recovery on Linux. No release or real game acceptance.

## 2026-12-29 — Pocket PC and Gizmondo opt-in CPU replacements

Added an isolated ARM64 debug option for [Pocket PC and Gizmondo](docs/checks/2026-12-29-wince-portable.md) with a replacement ARM CPU. Checked generated guests and both Java bridge variants on Linux. The portable builder now checks its generated shelf selection. No APK or device result.

## 2026-12-29 — GP2X F100 in-level checkpoint

The standalone F100 host resumed a real [Xump level](docs/checks/2026-12-29-gamepark-portable.md) with matching video and audio. The replay tool can branch from an earlier run without changing it. No APK was built.

## 2026-12-29 — GP2X, Wiz and Caanoo source selections

- Added optional standalone GP2X, GP2X Wiz and Caanoo debug paths.
  Xump reached the first level on three native binaries on Linux.
  [Reproduction and licensing](docs/checks/2026-12-29-gamepark-portable.md)
  cover source inputs, audio scheduling, import, saves and device limits.
  The new matrix keeps public shelves separate from replacement engines
  and local candidates. Public package contents have not changed.

## 2026-12-29 — Touch layout inheritance and recovery

- Kept the shared touch default portable across target platforms without
  losing explicit game overrides or the other orientation. Fixed GP32
  Select and guarded settings, layouts and legacy bindings against failed
  reads. [Host tests](docs/checks/2026-12-29-touch-inheritance.md) cover
  interrupted reads and game exceptions. Unreleased source.

## 2026-12-29 — Game.com audio after a checkpoint

- Preserved the Game.com mixer's playback position across new checkpoints,
  including cartridge switches. [Linux regression checks](docs/checks/2026-12-29-gamecom-restore.md)
  cover generated programs and old state compatibility. Local candidate only.

## 2026-12-29 — Portable V.Smile Pocket selection

- Added an optional standalone V.Smile Pocket board with separate cartridge
  routing and firmware installation. Host tests with generated software covered
  controls, video, sound and restore. [Provenance and limits](docs/checks/2026-12-29-vsmile-portable.md)
  record the remaining firmware and device work. Local sources only.

## 2026-12-29 — Thumby Color and ESPboy input and restart checks

- Kept short inputs and pending writes across board worker startup and pause.
  Fixed RP2350 floating-point context switching. The Linux Color fixture
  now saves and restores its score. [Checks](docs/checks/2026-12-29-board-execution.md)
  cover ESPboy and Thumby Color at host level only. No published APK changed.

## 2026-12-29 — Standalone Sharp Zaurus and LeapFrog Didj

**Local, unreleased.** The Zaurus test build can prepare its interpreter from source. The Didj option replaces Unicorn with the shared ARM interpreter. The isolated server recipe checks both runners, notices and input files. [Linux checks and limits](docs/checks/2026-12-29-linux-portable.md).

## 2026-12-29 — Independent ExEn player and persistent progress

**Local, unreleased.** The optional ExEn player supports playfields, dialogs, timers, sound and per-game saves. Crazy Cobra reached level 002 from a cold start on Linux. The isolated debug build recipe selects this player without bundling the simulator or game files. [Checks and limits](docs/checks/2026-12-29-exen-runtime.md).

## 2026-12-29 — Software reset on the standalone SAMD21 boards

**Local, unreleased.** Gamebuino META and Tiny Arcade can restart under program control while retaining completed card and flash writes. Host replays confirmed the Jumprope high score after a cold start. The tested Gruniożerca META release can overwrite an earlier record after a relaunch. [Evidence and limits](docs/checks/2026-12-29-samd21-score.md).

## 2026-12-29 — Standalone Tiger Game.com

**Local, unreleased.** The optional handheld core can run Game.com with both player-supplied system files and up to two cartridges. The importer recognizes cartridges after ZIP metadata and checks compressed firmware sizes. Each cartridge pair keeps its own battery memory and checkpoint. Earlier MAME states remain available to the original core. [Generated diagnostics, import checks and device limits](docs/checks/2026-12-29-gamecom-portable.md).

## 2026-12-29 — Standalone Gamebuino META and Tiny Arcade

**Local, unreleased.** The two optional debug shelves can run without gm0. Their new SAMD21 implementation keeps ZIP resources and the per-game SD and flash paths. On Linux, Jumprope retained a new high score across launches. Gruniożerca META wrote its score and played music but still showed zero on the next zero-point round. [Checks and device work](docs/checks/2026-12-29-samd21-portable.md). No new APK.

## 2026-12-29 — Standalone Tiger LCD and R-Zone

**Local, unreleased.** The optional handheld core now accepts the existing Tiger LCD and R-Zone ZIP formats without the shared MAME binary. It keeps earlier saves separate and replaces the private Tiger photo with original launcher art. [Four synthetic machine checks and remaining device work](docs/checks/2026-12-29-tiger-portable.md).

## 2026-12-29 — Touch profile import and settings

**Local, unreleased.** Saving a layout opened from a file now returns to the caller. Discarding an editor draft keeps separately saved profiles visible. Game settings identify which fields actually follow the selected profile. The new actions and messages are available in all eight supported languages. The isolated test APK remains uninstalled pending USB debugging approval on the Retroid. [Verification and Retroid status](docs/checks/2026-12-29-touch-retroid.md).

## 2026-12-28 — One touch layout across platforms

**Local, unreleased.** Choose a saved or imported touch profile as the default for all platforms and restore the previous defaults later. Games keep their own profile assignments and overrides. Compatible actions adapt to the target controls. The editor distinguishes saving a profile, applying a copy and previewing game settings. [Four host checks and remaining Android tests](docs/checks/2026-12-28-touch-default.md).

## 2026-12-27 — Local platform checks and ExEn prototype

**Local, unreleased.** The independent ExEn host player started Crazy Cobra, changed screens on input and replayed a checkpoint. Support stops before the next dialog. A clean Linux build of the five optional modules repeated the bada save check. ESPboy and Thumby Color reached a race in browser tests. Longer runs exposed unresolved input and display issues. [Checks and restart notes](docs/checks/2026-12-27-platform-handoff.md). No public selection or Android installation changed.

## 2026-12-26 — Board runtime preparation and save compatibility

**Local, unreleased.** The public RC 11 ARM64 package lacks the native ESPboy and Thumby Color modules. Platform builds now check for both modules before assembly and verify their contents in the release output. Launch errors identify the missing runtime separately from the player-supplied ESP8266 ROM. The original Thumby runtime now builds from pinned TypeScript and keeps the earlier flash layout without bundling the two editor logos. Formula 1 and Donut Clicker restored progress in host tests. The [board kit](docs/checks/2026-12-26-board-runtimes.md#offline-distribution-rehearsal) reproduced all 120 staged files and checked the LGE and Color Python save paths.

The optional PicoSystem probe now has a second core built from MIT-licensed pico-emulator and the AbyssME hardware adapter. Invader, Match 3, PiKart and Formula 1 ran on the desktop probe. The default private build still selects DERP. No platform was added to the public edition. [Checks, source inventory and remaining device work](docs/checks/2026-12-26-board-runtimes.md).

**Local, unreleased.** The [standalone handheld option](docs/checks/2026-12-26-standalone-handhelds.md) covers GameKing, Hartung Game Master, Epoch Game Pocket Computer, Microvision and Brick Game. Dual mode retains MAME sessions. Eight host cases replayed in a new process. Microvision and Brick Game have synthetic CPU, display and save checks only. Real GameKing and Game Master firmware and Android hardware checks are outstanding.

**Local, unreleased.** The [server preparation tools](docs/checks/2026-12-26-platform-restoration.md) restore the public ARM64 inputs, retain the ExEn audio fix and compare the staged assets and libraries with the built package. A separate [debug-only target](docs/checks/2026-12-26-portable-packaging.md) prepares five replacement modules from a reviewed source kit. The workflows have local checks only. No new Android package was issued.

**Local, unreleased.** A [GP32 debug option](docs/checks/2026-12-26-gp32-portable.md) replaces the GP32emu dependency with SkyEmu and a standalone board. Firmware and direct GXB runs restored Gtris on Linux. This core keeps its own states and writable cards. It cannot open GP32emu states or packaged FXE/FPK games. No retail game or Android device acceptance followed.

**Local, unreleased.** An [independent MediaTek MRE option](docs/checks/2026-12-26-mre-portable.md) replaces Handyplay and Unicorn for a subset of VXP applications. Linux checks covered four programs, pen and key input, audio and persistence. The old virtual drives and states stay available through the previous engine. Crossfire and device checks remain open.

**Local, unreleased.** The [Samsung bada OSP option](docs/checks/2026-12-26-bada-osp.md) uses Dynarmic and selected GPLv3 bada-hle code on the existing shelf. BadaDoom reached gameplay and recovered an in-game save on Linux. Mixed packages keep the Marmalade route. The OSP option is silent and experimental. No Android acceptance or public addition followed.

## 2026-12-20 — Museum histories, tours and games

**Published website and Archive content.** The [museum](https://abysstail.art/en/campaigns/abyssme)
now tells 90 platform and device stories in ten languages. From an exhibit
visitors can read on, follow a source for an individual chapter or propose
a correction. All 216 stops in 36 tours have their own narration and evidence.
Catalogue 25 refreshes 45 downloadable game descriptions and the Playdate
note. The game packages remain separate downloads.

**[1.0.0 RC 11](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.11) (build 354).** The eight-language reader now ships on public ARM64 and
ARMv7 and in the separate experimental ARM64 build. It keeps the short
article, adds 428 chapters and returns visitors to their place on a tour.
RC 10 can download the short readings. Upgrade for the full chapters
and sources. Catalogue 26 offers both public APKs.
[Release checks](docs/checks/2026-12-20-rc11.md) · [Checks and availability](docs/checks/2026-12-20-museum.md) ·
[Research and earlier checkpoints](archive/editorial/PROGRESS.md).

## 2026-12-19 — Save controls from the editor

**[1.0.0 RC 10](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.10) (build 353).** A game’s layout can be saved from its
Library card without starting the game. The pause shortcuts save and resume.
Changed game drafts prompt on exit. Routine control tests can be played
without a countdown in the Java ME and shared handheld hosts. A new search
result can open the default Java screen picker or a specific shared control
setting. Reopening an interrupted Library draft applies only pending fields to the current settings. [RC 10 distribution](docs/checks/2026-12-19-rc10.md) and [checks and remaining limits](docs/checks/2026-12-19-game-edits.md).

## 2026-12-19 — Touch layout templates

- **[RC 9](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.9) (build 352).** Recognize saved control sets before sharing or
  copying layouts. Ask about the source only when it cannot be identified.
  Align the editor with the game surface, including compact and docked keypads.
  [Android checks and measurements](docs/checks/2026-12-19-touch-alignment.md) and [release verification](docs/checks/2026-12-19-rc9.md).

- **[RC 8](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.8).** Choose the shape and behavior of an extra button,
  then tap the guest keys it should press together. The Modern preview supports
  tap to remap, drag to move and long press to edit. Added a layouts shortcut,
  extra buttons on Phone and Split, and version 2 files with version 1 import.
  The Legacy keypad retains its own editor.

- **RC 8.** Start from a saved touch profile or a single `.abysslayout` file,
  tap buttons to assign actions and review unbound controls before applying an
  independent copy. Keep existing linked profiles available separately.
- Export and share a layout without games, saves or physical mappings. Preview an
  incoming file and give the copy a new name. [Instructions](docs/SHARED_PROFILES.md)
  and [emulator checks](docs/checks/2026-12-19-touch-templates.md).

## 2026-12-16 — AbyssME 1.0.0 RC 7

- **Released.** Align touch controls with a 16 dp grid and visible guides. The editor remembers the toggle. With snapping off, dragging is free and arrow adjustments use 8 dp steps.
- **Fixed.** Dragged buttons move away from the screen edge as soon as you reverse direction.
- **Distribution.** Both public APKs and the separate tester use build 350. [Release notes](docs/releases/v1.0.0-rc.7.md) · [Upgrade checks](docs/checks/2026-12-16-rc7.md)

## 2026-12-16 — GP2X and Caanoo display startup

- **Private tester RC 6.1 (349).** Avoided a startup probe that can terminate QEMU with status 159 before it opens the display. Verified both Xump editions on Retroid and added a check for stale native dependencies when packaging a combined tester. [Checks](docs/checks/2026-12-16-xump159.md)

## 2026-12-16 — AbyssME 1.0.0 RC 6

- **Released.** Optional daily checks can alert you through Android when a compatible build becomes available. Tap to review the update in Archive.
- **Released.** Library, Museum, Archive and settings backgrounds extend around the camera cutout. Interactive controls keep their clearance.
- **Distribution.** Both public APKs and the separate combined tester use build 348. [Release notes](docs/releases/v1.0.0-rc.6.md) · [Upgrade checks](docs/checks/2026-12-16-rc6.md)

## 2026-12-15 — AbyssME 1.0.0 RC 5

- **Released.** Removed a camera-side inset that could still shrink games in RC 4. Game area calibration and touch controls use the same window bounds as the renderer. Fit keeps the original aspect ratio and Stretch fills the selected area.
- **Released.** Fixed the navigation bar reappearing while game settings dropdowns had focus.
- **Distribution.** Public ARM64 and ARMv7 APKs and the separate combined tester use build 347. [Release notes](docs/releases/v1.0.0-rc.5.md) · [Checks](docs/checks/2026-12-15-rc5.md)

## 2026-12-15 — AbyssME 1.0.0 RC 4

- **Released.** Fixed the unused strip beside a phone camera cutout in portrait and landscape. Fullscreen windows can use that area without a controller. Menu controls keep a safe inset. AbyssME repeats the fullscreen request when the window attaches.
- **Distribution.** Public ARM64 and ARMv7 APKs and the separate combined tester use build 346. [Release notes](docs/releases/v1.0.0-rc.4.md) · [Checks](docs/checks/2026-12-15-rc4.md)

## 2026-12-15 — Xump compatibility checks

**Local verification only.** Verified GP2X Xump startup, replay and directional input on Retroid with tester 345. Checked the OpenDingux package format separately. No APK or catalogue change. [Evidence](docs/checks/2026-12-15-xump.md)

## 2026-12-15 — Caanoo startup on the combined tester

**Experimental, distributed to testers.** RC 3 build 345 keeps display, audio and monitor sockets reachable on long Android storage paths and allows more time for the first connection. Startup errors distinguish a timeout from an early engine exit. [Retroid and download checks](docs/checks/2026-12-15-caanoo.md)

## 2026-12-14 — AbyssME 1.0.0 RC 3

**Released.** [RC 3](docs/releases/v1.0.0-rc.3.md) brings the Library, Favorites, Museum, Archive and appearance changes below to both public editions. The signed public catalogue and website offer build 344. The separate combined tester uses build 344 and its own update channel. [Release checks](docs/checks/2026-12-14-rc3.md)

## 2026-12-14 — Lighter Modern menus and game collections

**RC 3.** Game tiles use a faint outline on light backgrounds and no idle border in dark mode. In Library and Favorites, missing covers now fall back to icons and missing icons to covers. Games without either show initials on a transparent background. Centered captions and consistent title space keep mixed cover sizes aligned. Pressing or focusing an item reveals a tinted highlight. The Library menu groups actions with fine dividers. Settings, search, Archive and Museum browsing use fewer permanent panels. [Checks](docs/checks/2026-12-14-modern.md#modern-lists-and-game-covers)

## 2026-12-14 — Quieter first launch

**RC 3.** New installations open in Modern with the AMOLED palette, Rain at 18% and subtle lighting. Brightness follows Android. Existing installations keep their previous appearance. The Add game tile uses the theme accent for its plus sign so it stays visible on light surfaces. [Checks](docs/checks/2026-12-14-modern.md#first-launch-appearance)

## 2026-12-14 — Museum navigation and fullscreen browsing

**RC 3.** Museum pages retain Home, Halls, Tours and Archive, with the active section highlighted. The header uses the Library action order and drops button legends. Archive management is in the overflow menu. Home has wider adaptive margins. App windows hide Android system bars and restore immersive mode on focus and keyboard dismissal. [Checks and limits](docs/checks/2026-12-14-modern.md#museum-navigation-and-immersive-windows)

## 2026-12-14 — Favorites on Retroid

**RC 3.** Gallery, grid and list cards in Modern Favorites and Recent now show the platform and mark favorite games with a heart. [Checks and scope](docs/checks/2026-12-14-modern.md#retroid-pocket-classic)

## 2026-12-14 — Modern library and Archive navigation

**RC 3.** Home opens the Museum from its toolbar and puts Continue playing and Recent above Platforms. Favorites and the complete Recent collection use the library's gallery, list, grid, search and game actions across platforms. Genre filtering is in the library collection menu, with a shortcut on wider shelves.

Archive opens on recommended games. The main navigation stays available in the catalogue, game details, Downloads, Installed and App updates. The download button opens the queue, and the overflow menu groups management actions. Older WebViews can render museum and game pages without `replaceChildren`. [Verification](docs/checks/2026-12-14-modern.md)

## 2026-12-13 — AbyssME 1.0.0 RC 2

**Released.** [RC 2](docs/releases/v1.0.0-rc.2.md) includes Library and Archive genre discovery (#189), the Modern pause dock, reversible control changes, per-game settings, setup and recovery improvements (#190). Public builds retain the RC 1 platform sets. The ten localized project pages and signed public catalogue point to build 342.

**Private combined build.** Tester update discovery and installation now use the same signed catalogues. Older testers that reject a completed download need a one-time in-place update using the separate tester APK. [Release evidence and scope](docs/checks/2026-12-13-rc2.md)

## 2026-12-13 — Library restoration and Museum illustrations (#190)

**Public source.** Backup previews show the platform when publisher details are missing and omit the separator for an empty version. Museum halls now use a sticker available in the current edition, including the compact ARMv7 build. English and Brazilian Portuguese install actions use consistent capitalization. [Edition checks and limits](docs/checks/2026-12-13-editions.md)

## 2026-12-13 — Game recovery and handheld trials (#190)

**Public source.** Try recommended Java ME settings from Display or after a failed launch. Shared handheld sessions now pick up a trial from the game card. Missing system files can be supplied before that trial starts. Library help includes shelf-specific file hints and setup actions. Failure details open on demand and copied reports omit raw messages. [Scope and Retroid checks](docs/checks/2026-12-13-recovery.md)

## 2026-12-13 — Java ME screen size, colors and game profiles (#190)

**Public source.** Choose a fallback resolution for new Java ME games in Graphics profiles. Detected dimensions and saved games keep their own settings. Added a visual RGB picker for game backgrounds, keypad colors and the UI accent. Per-game profile menus now separate local editing from shared changes and put individual setting sources behind a details action in both layouts. [Behavior and checks](docs/checks/2026-12-13-phone.md)

## 2026-12-13 — Modern pause and touch layout (#190)

**Public source.** Added shortcuts for the active game, a live-game frame in the layout preview where available, and direct per-control movement, size, opacity and visibility. The Gamepad and Touch zones shortcuts share input detection. Players can position zones with a D-pad and see when a zone takes priority over a key. Advanced mappings, profiles and reversible trials remain available. [Checks and limits](docs/checks/2026-12-13-pause.md)

## 2026-12-13 — Game settings and imports (#190)

**Public source.** Moved display size and orientation up, separated touch appearance from detailed commands in Modern and added direct creation of graphics and controller profiles from a game. Opening the current profile no longer scans every game. Folder scans can be cancelled. Shelf imports can retry failed or pending documents without reinstalling successful ones. GameKing, Game Master, Game Pocket Computer, Game.com and V.Smile can ask for missing firmware at launch and resume the selected game. [Checks and scope](docs/checks/2026-12-13-setup.md)

## 2026-12-13 — Genre search and editing (#189)

**Public source.** Added localized search and multi-select filters across the Library, Archive and Museum games. In Modern and Classic, players can edit a game's genres offline, keep an empty selection or return to automatic suggestions. Library backups preserve the choices. Looking up missing genres across a collection requires confirmation.

**Deployed.** Signed catalogue revision 15 adds genres to 45 editions. The card service reuses confirmed records and cached reviews. See [checks and availability](docs/checks/2026-12-13-genres.md).

## 2026-12-13 — AbyssME 1.0.0 RC 1

**Website.** Shared museum links now show the selected exhibit or tour. Added website illustrations for Tiger LCD, SnowFish, Letcool and LavaX. [Deployment checks](docs/checks/2026-12-13-rc1.md#museum-link-previews)

**Local video.** Prepared a [73-second Reddit cut](docs/checks/2026-12-13-rc1.md#reddit-video) with new Retroid recordings of the game library, Archive and settings. The edit omits gameplay and tutorial captions. No post or release change.

**Website downloads.** Removed the tester download and promotional labels from the website. All 90 exhibits remain available to browse. [Checks](docs/checks/2026-12-13-rc1.md#public-downloads-only)

**Website and tester update.** The project page now shows three devices together. The museum centers artwork and captions on small screens and fits all four controls below search. The 90-platform tester APK and its signed update feed now deliver RC 1 through their existing links. [Verification](docs/checks/2026-12-13-rc1.md#same-link-tester-distribution-and-website-follow-up)

**Website.** The [AbyssME page](https://abysstail.art/en/projects/abyssme) now shows the Library, Museum, Archive and Retro Snake on a handheld preview. It includes the Retroid film and links each of the 59 public ARM64 platforms to its exhibit. Both Android download routes recognize release candidates. In the [museum](https://abysstail.art/en/campaigns/abyssme), choose a guided tour, follow a stop to a device and return to the same passage. Nine halls and edition filters help narrow the collection. [Checks](docs/checks/2026-12-13-rc1.md#website)

**GitHub prerelease.** [Build 341](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.1) brings the illustrated tours, on-demand game downloads, interface themes and controller refinements below to both public editions. Update offers are live in public catalogue revision 14. The 90-platform APK is a separate private build. [Release notes](docs/releases/v1.0.0-rc.1.md) · [Checks](docs/checks/2026-12-13-rc1.md)

## 2026-12-13 — Beta 7 candidates

- **Public source.** Set 0.9.0 Beta 7 (340). Production verification now
  requires the reviewed catalogue and rejects packaged Archive games,
  including the formerly bundled Sudoku MIDlet.
- **Local checks.** Built three APKs, checked updates on Retroid and ran
  Retro Snake from the public ARM64 Archive. [Evidence and limits](docs/checks/2026-12-13-beta7-candidates.md).
  No APK distribution.
- **Video.** Added the [Retroid Pocket Classic walkthrough](screenshots/releases/v0.9.0-beta.7/retroid-pocket-classic-tour.mp4)
  to the repository. It shows the Archive download flow, the 90-platform
  tester library and the Museum. [Recording and music credits](docs/checks/2026-12-13-beta7-candidates.md#local-post-video).

## 2026-12-13 — Archive catalogue 13 online

- **Live service.** Published 45 games across 22 platforms, up from three
  games. The Archive downloads games on request. App update offers remain
  unchanged. No APK release.
- **Private tester.** Verified the in-app refresh from revision 12 to 13
  on Retroid and opened the RubyRush gallery. See [checks and client limits](docs/PROJECT_STATUS.md#public-archive-catalogue-2026-12-13).

## 2026-12-13 — Archive catalogue verification

- **Public source.** Fixed the Museum coverage digest, which had identified
  the last gallery image. Added an optional final APK check for stale
  catalogues and bundled Archive games. The signed catalogue is unchanged.
- **Local check.** Confirmed the Retroid's newer cache masked an older
  embedded catalogue. No reviewed game binaries were found in that tester.
  See [verification details](docs/PROJECT_STATUS.md#archive-package-audit-2026-12-13).
  No release or catalogue publication.

## 2026-12-12 — Modern popups and in-game controls

**Unreleased.** The Library menu, pause menu and shared prompts now follow the Modern palette. Controller focus and selection have separate indicators. Classic keeps its existing menus. [Screens and checks](docs/checks/2026-12-12-modern-popups.md).

## 2026-12-12 — Lavender, Midnight and Porcelain

**Unreleased.** Three new palettes work with both brightness modes. Modern now previews palettes and menu backgrounds before selection. Classic keeps its layout and radio list. Changing layouts refreshes Appearance in place and preserves the selected background and intensity. [Screens and verification](docs/checks/2026-12-12-visual-themes.md).

## 2026-12-12 — Play from the download list

**Unreleased.** Downloads keeps the requested game in view during installation. Start it with Play or the controller A button once it appears in the library. Tap the rest of the row or press X for download actions. [Retroid checks and layouts](docs/checks/2026-12-12-archive-play.md).

## 2026-12-12 — Retroid Archive installation check

**Local verification only.** [Tested the revision 13 Archive](docs/checks/2026-12-12-archive-game-check.md) with two on-device downloads, a restart with saved progress and a separate Java ME launch. The Downloads list still opens at the oldest item. No release or feed change.

## 2026-12-12 — Update Museum material independently of the APK

**Unreleased source and local Retroid tester.** Readers can download changed articles, photographs and tours individually or together through the Archive. Optional daily downloads follow the existing network preference. Invalid updates leave the previous material available offline. Existing tours keep their bookmarked stop identifiers and bundled translations fill gaps. [Checks and screenshots](docs/checks/2026-12-12-museum-sync.md).

## 2026-12-12 — Illustrated routes throughout the Modern Museum

**Unreleased source and local Retroid tester.** All 36 tours now use the illustrated reader from the [Japan pilot](docs/checks/2026-12-12-japan.md). The 35 new panoramas range from Seoul at sunrise to a circuit board workshop. Each of the 216 stops keeps its original text. Devices open individually, including on pages with two or three exhibits. [Screenshots and checks](docs/checks/2026-12-12-tours.md).

## 2026-12-12 — Museum showcase pilot

**Unreleased.** The Japan tour has a connected itinerary and six illustrated stops. Open a device directly from the scene or move through the original stories with a swipe or L1/R1. Other tours retain their existing reader. [Preview and checks](docs/checks/2026-12-12-japan.md).

## 2026-12-12 — A new cover for each Museum tour

**Public source and local combined tester, unreleased.** Replaced all 36 tour covers with individual 3:2 illustrations. The optional guide is now about a third larger on average. Each group shows six different poses and the carousel leaves at least two other slides between repeats. The Museum carousel and tour lists keep captions and progress outside the images. [Contact sheet](design-concepts/museum/generated-tour-covers-v2/contact-sheet.webp) · [Layout checks](docs/checks/2026-12-12-tour-covers.md).

## 2026-12-12 — Empty Museum game lists

**Public source, unreleased.** Empty Games tabs on supported exhibits now say “Coming soon to the Archive” in all eight Archive languages. Personal games remain playable while the catalogue grows. [Verification](docs/PROJECT_STATUS.md#playable-museum-catalogue-2026-12-12).

## 2026-12-12 — Twenty more games for ten Museum platforms

**Public source and local combined tester.** Added two games each for PewPew / Lite, Thumby Color, Palm webOS, Firefox OS, BlackBerry 10, Tizen Mobile, J-SKY, Star i-appli, DoJa and KDDI EZplus. Fixed a lookup error that could hide Play and Install across the Archive when Japanese carrier games were listed. The Museum also recognises installed copies of those games. [Game list and startup checks](docs/checks/2026-12-12-ten-shelves.md). Revision 13 is staged only.

## 2026-12-12 — Museum and Archive games on demand

**Public source and local combined tester.** Games download when selected. Signed catalogue updates can add titles, translations, thumbnails and verified galleries for existing engines without replacing the APK. Returning from Downloads now refreshes Play on handheld game pages and in the list. Added Memory and Space Destroyer for MakeCode Arcade, DockPush and SwitchRail for Gamebuino META, BatBay and GemTrail for Tiny Arcade, and InkTide and OrbitStop for PicoSystem. [Retroid delivery checks](docs/checks/2026-12-12-archive-on-demand.md).

## 2026-12-12 — Ten more games for five Museum exhibits

**Public source and local tester.** Play SkyDrop and StepTower on Arduboy, LampGrid and MoonVault on Gamebuino Classic, PrismPass and PetalPairs on Pokitto, and TideLock and SunDial with the Playdate crank through CrankLab. PicoPad includes PicoRacer and Pico Wing by Maker Class. Each game has two captures and a description in eight languages. Older PicoPad installs now match the signed ZIP by content. PicoPad and Thumby Color declare UTF-8 for their loading screens. [Retroid checks and limits](docs/checks/2026-12-12-portable-arcade.md).

## 2026-12-12 — Four more playable Museum editions

**Public source and local tester.** Install Retro Snake and Lost Keep from Nokia 6230, Beacon Run from Nokia 8110 4G and Tiny Annelid from Original Thumby. Each has a credited gallery and descriptions in eight languages. The signed catalogue can offer an on-demand download alongside bundled games. The shared handheld screen keeps focus when switching from touch to directional input so the first direction reaches the game. See [Retroid checks and coverage limits](docs/checks/2026-12-12-museum-games.md).

## 2026-12-12 — Continue playing, settings search and exhibit game actions

**Unreleased source and local Retroid tester.** Reopen the latest game from Modern Home. Supported sessions add a game-only thumbnail and elapsed time. Search translated settings and preview music or button sounds before saving. Modern menus gain short focus and page transitions, themed alerts and clearer touch-zone labels. Exhibit Games now lists installed games and signed Archive editions directly, with separate details and action targets. [Checks and remaining work](docs/checks/2026-12-12-menu-personalization.md#continue-playing-and-exhibit-games)

## 2026-12-12 — Use a D-pad as a touchscreen joystick

**Unreleased source and local Retroid tester.** Under Controls → Controller touch zones, select “D-pad as joystick” and drag from the stick center to its edge. A change of direction moves the same contact. Releasing the pad lifts it. Individual direction bindings remain available when you unbind the joystick. On Retroid, Tizen 2048 accepted all four directions and a held turn produced one swipe on release. The editor previews the radius and moves its tools beside the game on wide screens. Controller mapping rows adapt to long labels, and profile, button name and pixel dialogs use the selected palette. [Controls and device checks](docs/checks/2026-12-12-menu-personalization.md#d-pad-joystick-and-menu-polish)

## 2026-12-12 — Platform setup, profile assignment and storage in eight languages

**Unreleased source and local Retroid tester.** Import instructions, system file requirements, profile editing, bulk assignment, library moves and recovery now follow the selected app language. Storage actions wrap on narrow screens. The game area editor localizes measurements and keeps its controls reachable when labels run long. Opening the portrait editor from landscape no longer turns an unmeasured draft into a 1 × 1 pixel area. [Resource audit and Retroid checks](docs/checks/2026-12-12-menu-personalization.md#platform-setup-profiles-and-storage)

## 2026-12-12 — Controls and game installation in eight languages

**Unreleased source and local Retroid tester.** The touch layout editor keeps the selected tab in view and gives long captions a separate line. In-game profile actions, button styles, stick directions and controller touch zones use the app language. The installer separates each game filename from its folder in multi-game ZIPs. [Multilingual layouts and checks](docs/checks/2026-12-12-menu-personalization.md#localized-controls-and-installer)

## 2026-12-12 — Adjustable backgrounds and Modern menu refinements

**Unreleased source and local Retroid tester.** Appearance now previews the selected pattern and adjusts its strength from 0 to 100. The default of 50 keeps the previous appearance. Resizing the Library recalculates the platform strip, Archive recommendations share the available row, and short landscape Museum screens give hall names more room. The main profile picker and navigation labels use localized text. [Checks and captures](docs/checks/2026-12-12-menu-personalization.md#intensity-and-layout-review)

## 2026-12-12 — Menu backgrounds, sound and settings

**Unreleased source and local Retroid tester.** Modern menus offer Space, Pocket phones, Mist, Rain, Aurora, Waves and a solid color. Rain respects the Android animation setting. Appearance, Menu audio, Screen layout and Global profiles have separate sections. The new music choices are Quiet Orbit, Midnight Station and Pixel Coast. Glass, Wood and Arcade join the original interface sounds. Existing volume levels and enable switches carry over. [Checks and captures](docs/checks/2026-12-12-menu-personalization.md)

## 2026-12-12 — Museum cover layout and Archive controller focus

**Unreleased source and local Retroid tester.** On Retroid the featured tour card aligns with two rows of Museum halls. The artwork crops to fit, its title has its own space, and the halls below span the full screen. All nine hall buttons have the same width and height within each layout. Narrow phones keep the full cover above the halls. The Modern Archive opens with Games selected when a controller is connected, so the D-pad and A can navigate immediately. [Retroid checks](docs/checks/2026-12-12-museum-archive.md)

## 2026-12-12 — 0.9.0 Beta 6

**Released.** Public ARM64 (59 platforms), ARMv7 (Java ME and Mophun) and the separate private tester (90 platforms) include the new Modern Library, Museum and Archive. This release adds 36 illustrated tours, controller navigation between Library and Museum, edition screenshot galleries and signed in-app update checks. The release notes cover handheld controls, game compatibility and corresponding sources. [Release notes](docs/releases/v0.9.0-beta.6.md) · [Distribution and update checks](docs/checks/2026-12-12-beta6.md)

## 2026-12-11 — Game edition galleries

**Unreleased source and local combined tester.** Modern Archive game cards show offline image galleries for Sudoku J2ME 0.1, Pocket Lights 1.0.0 and Donut Clicker 2.5. Each thumbnail opens an enlarged view with touch and controller paging. The game package digest identifies its gallery. [Frames and device checks](docs/checks/2026-12-11-edition-galleries.md)

## 2026-12-11 — Modern Library and Museum controller navigation

**Unreleased source and local combined tester.** L2 opens Library and R2 opens Museum. On the Museum home the D-pad leaves the featured tour, while the bumpers page through tours. The opening card restores the illustrated Japanese phones. The timeline connects illustrated decades to their devices. A catalogue game edition can open its associated Museum exhibit and return to Play. Library ranks the quick platform strip by launches, opens favorites across shelves and links directly to the shared Archive. Recent games open from the home screen and the full recent list. [Device checks and captures](docs/checks/2026-12-11-modern-navigation.md)

## 2026-12-11 — Signed Beta 6 release candidates

**Local candidates, version code 339.** Prepared the signed public ARM64 and ARMv7 builds, plus the separate 90-platform combined tester. The final ARM64 candidate updated Beta 5 on Retroid. Eleven device tests passed on the combined build. The Beta 5 downloads remain live until publication. [Candidate notes and checks](docs/releases/v0.9.0-beta.6.md)

## 2026-12-11 — Museum collection, Archive editions and menu audio

**Unreleased source and local combined tester.** The Museum includes the LavaX exhibit, the owner's revised histories, regional and decade browsing, seven credited device photographs and an optional guide. Appearance has custom accents, lighting levels and independent menu music and effects. The Archive shows game edition details and recognizes installed Thumby scripts by their original digest. Its signed baseline adds Donut Clicker. Game editions have original game artwork and source links. Guided tours include eight languages and sources for each stop. Daily update checks are optional. [Device checks and screenshots](docs/checks/2026-12-11-release-preparation.md)

## 2026-12-11 — Return to Museum from the final tour stop

**Unreleased source and local Retroid tester.** Readers can finish a guided tour on its last stop and return directly to the Museum home. The same home selection is restored whether the reader entered through the featured banner or the tour directory. [Retroid checks](docs/checks/2026-12-11-archive-museum.md#leaving-a-guided-tour)

## 2026-12-11 — Authored Museum tours and swipeable covers

**Unreleased source and local Retroid tester.** Modern Museum now opens 36 illustrated offline routes with 216 authored stops across six sections. Swipe through six randomly selected covers on the Museum home, or browse by theme. Return from an exhibit or continue reading after restarting. The English and Russian manuscripts ship verbatim. [Artwork](screenshots/development/2026-12-11-archive/guided-tour-covers.webp) · [Device checks](docs/checks/2026-12-11-archive-museum.md#authored-guided-tours)

## 2026-12-11 — Browse Museum halls by device

**Unreleased source and local Retroid tester.** Each Modern Museum hall shows device illustrations and its exhibit count. Open a hall to browse its exhibits in date order, filter the collection, or read the original device history. [Screenshots and device checks](docs/checks/2026-12-11-archive-museum.md#museum-halls-and-device-shelves)

## 2026-12-11 — Illustrated tour selection and itineraries

**Unreleased source and local Retroid tester.** Modern Museum shows the three guided tours with themed covers and visit counts. Each tour opens its ordered list of exhibits. The organizer and calculator covers pair new editorial backgrounds with the credited device illustrations. [Device checks and screenshots](docs/checks/2026-12-11-archive-museum.md#tour-selection-and-itineraries)

## 2026-12-11 — Illustrated device exhibits

**Unreleased source and local Retroid tester.** Modern Museum opens a device exhibit with its original full article, hardware facts, credited illustration and linked games. The Library quick history also opens the exhibit. The game list includes installed titles for that shelf alongside matching Archive entries. [Screenshots and checks](docs/checks/2026-12-11-archive-museum.md#illustrated-device-exhibits)

## 2026-12-11 — Offline Museum gallery with controller navigation

**Unreleased source and local Retroid tester.** Modern Museum opens an illustrated gallery with a portrait and a side-by-side handheld layout. Use the D-pad to select an exhibit, A to open it, and B or an inward edge swipe to return. Controller hints sit to the right of the Museum title. The gallery adapts its banner and hall tiles to wide, 4:3 and square screens. Modern Library shelves, Museum and Archive pages support back navigation without the upper-left arrow. [Screenshots and scope](docs/checks/2026-12-11-archive-museum.md#offline-html-museum)

## 2026-12-11 — Illustrated Museum exhibition and Modern Archive

**Unreleased source and local Retroid tester.** The Modern homes have a joined Library/Museum switch and bottom navigation. The illustrated Japanese mobile games tour leads to three device exhibits. Appearance can hide the guide while keeping the tour available. Archive groups games, system files, Museum material and app updates, with shortcuts to downloads and installed catalogue games. [Retroid screenshots and checks](docs/checks/2026-12-11-archive-museum.md#modern-exhibition-and-archive)

## 2026-12-11 — Choose Classic or Modern in Appearance

**Unreleased source and local Retroid tester.** Modern introduces a paired Library and Museum home. Browse installed platforms and recent games, or open the featured exhibit and illustrated halls. Existing installations keep Classic on upgrade. Both layouts share the same game library and launcher settings. [Device checks and screenshots](docs/checks/2026-12-11-archive-museum.md#modern-home-and-layout-choice)

## 2026-12-11 — Restore Classic library navigation

**Unreleased source and local Retroid tester.** Classic opens the library on a normal launcher start. Its title and original menu actions retain their familiar behavior. Museum and Archive are explicit destinations at the end of the menu. [Device check](docs/checks/2026-12-11-archive-museum.md#classic-library-navigation)

## 2026-12-11 — Download individual Museum exhibit notes

**Unreleased client, live signed catalogue.** Archive and Museum offer exhibit notes through the shared download queue. Read the downloaded note offline alongside the bundled history. The first note covers Playdate’s crank in Root Bear in eight languages. [Retroid check](docs/checks/2026-12-11-archive-museum.md#downloadable-exhibit-notes)

## 2026-12-11 — Resume games and updates from Archive downloads

**Unreleased source and local tester.** Archive → Downloads shows games and app updates together. Transfers continue while browsing the library. Pause a download and resume it after reopening AbyssME. Removing a download keeps the installed game. [Retroid checks](docs/checks/2026-12-11-archive-museum.md#shared-download-queue-on-retroid)

## 2026-12-11 — Continue an Archive update after Android settings

**Unreleased source and local tester.** Archive continues installation after Android grants permission. Returning without permission keeps the verified APK available for later installation, including offline. Verified the public ARMv7 upgrade and a Java ME saved position on Retroid. [Device evidence](docs/checks/2026-12-11-archive-museum.md#in-app-upgrade-on-retroid)

## 2026-12-11 — Museum halls and Archive updates

**Unreleased app changes and live catalogue service.** Browse 89 exhibits in nine offline halls. Archive game rows show whether to install or play. The updates page shows the installed version, checks the signed online catalogue on demand and reports when the last check succeeded. [Checks and availability](docs/checks/2026-12-11-archive-museum.md)

## 2026-12-11 — Offline Museum, package installs and firmware status

**Unreleased source and local combined ARM64 tester.** Archive now installs two licensed games through the library. Museum opens the same installed records and introduces offline device browsing, three themed routes and a local visit journal. Original Thumby and PicoSystem show which firmware is in use, with file checks and sources in a secondary view. [Retroid verification and outstanding work](docs/checks/2026-12-11-archive-museum.md)

## 2026-12-11 — UNO Free deals cards offline on early iPhone OS

**Public source and local combined ARM64 tester.** Single-player games can now exchange TCP messages between clients and listeners in the same emulated device with internet access disabled. UNO Free 1.0.5 dealt a seven-card hand in Quick Play and accepted a drag to the discard pile on Retroid. [Device test and scope](docs/checks/2026-12-11-uno-quick-play.md)

## 2026-12-11 — Touch gestures on early iPhone OS and Symbian

**Public source and local combined ARM64 tester.** Early iPhone OS now reports double and triple taps. Symbian games receive the position where a finger lifts, and a hidden legacy keypad lets the game receive the first touch. Fixed an offline socket crash that prevented UNO Free from opening its table. UNO Free now also preserves rapid key entry by allowing the guest time to clear a release before the next press. [Retroid touch results](docs/checks/2026-12-11-iphone-symbian-touch.md)

## 2026-12-11 — Gamate graphics and timing services

**Public source and local combined ARM64 tester.** Brick Blaster now runs after cartridge import with the built-in BIOS. Existing homebrew checkpoints remain compatible. [Retroid gameplay and verification](docs/checks/2026-12-11-gamate.md)

## 2026-12-10 — Original Thumby runs after game import

**Public source and local combined ARM64 tester.** Added a source-built MicroPython guest alongside the boot ROM. Existing custom firmware and saves remain supported. Verified gameplay and a saved score after restart on Retroid. [Device captures and build details](docs/checks/2026-12-10-thumby-firmware.md)

## 2026-12-10 — RP2040 boot ROM for PicoSystem and original Thumby

**Public source and local combined ARM64 tester.** PicoSystem accepts game UF2s directly. Original Thumby needs the editor’s MicroPython UF2 and uses its own flash-write interface. Both platforms start with the bundled guest boot ROM when no override is present. [Device tests, build and scope](docs/checks/2026-12-10-rp2040.md)

## 2026-12-10 — System-file installation and Gamate cartridge boot

**Public source and local combined ARM64 tester.** Populated libraries now offer their own system-file setup. P/ECE links to Aquaplus’s updater. Gamate homebrew can boot directly, and cartridges that reach an unavailable factory service prompt for the original BIOS. [Retroid results and remaining work](docs/checks/2026-12-10-system-resources.md)

## 2026-12-10 — ExEn audio through the first Banjo-Kazooie mission

**Compatibility testing.** Added a host regression with external game files. Banjo-Kazooie T01.00.09 reached its first reward with zero melody requests. Two control games produced measurable PCM in the same mixer. [Results and reproduction](docs/checks/2026-12-05-exen-audio.md#december-10-mission-and-edition-check)

## 2026-12-10 — Platform catalogue and download guidance

**Documentation.** The README now checks the published and tester catalogues separately during manual release preparation. The setup FAQ points to current downloads, the platform list and the community Discord. [Catalogue maintenance](docs/RELEASING.md#readme-platform-catalogue)

## 2026-12-10 — Two optional virtual joysticks

**Public source and local combined ARM64 tester.** The Gamepad layout now offers a circular movement stick and an optional second stick. Each has eight configurable directions and a separate dead zone. Players can reuse their setup across games through touch profiles. [Controls, screenshots and device checks](docs/checks/2026-12-10-virtual-sticks.md)

## 2026-12-10 — Android home-screen game shortcuts

**Public source and local combined ARM64 tester.** Installed games across the library can request a pinned Android shortcut through **Game actions → More → Add shortcut**. A shortcut opens the matching installed edition with its usual game settings. [Retroid verification](docs/checks/2026-12-10-game-shortcuts.md)

## 2026-12-10 — Flash gameplay verification

**Retroid verification.** Confirmed World 1-1 movement and shooting-range input at the original movies’ frame rates on the current combined tester. Added a reusable ten-second WebGL frame-pacing check. [Device results](docs/checks/2026-12-05-flash-performance.md#december-10-gameplay-recheck)

## 2026-12-10 — Native Formula 1 on ESPboy and Thumby Color

**Public source and local combined ARM64 tester.** Added offline ESP8266 and RP2350 board runtimes, native firmware import and per-game flash storage. The existing LGE and Python game paths passed regression tests. [Device checks and limits](docs/checks/2026-12-10-native-boards.md)

## 2026-12-10 — South Park and ExEn library recovery

**Public source.** Verified South Park gameplay in both ARM64 configurations and cold save-state loading on Retroid. Added a deadline for native icon decoding and validated the complete resource flags table during EXN recognition. [Verification](docs/checks/2026-12-10-exen-south-park.md)

## 2026-12-10 — Library artwork replacement and restore

**Public source and local ARM64 tester.** Shelf-qualified card IDs and targeted refresh keep artwork on the selected game. Resetting a Mophun icon preserves the automatic cover, and duplicate import reconciles saved artwork with the catalog. Gallery, Grid and List now decode only the artwork needed for the visible card. [Retroid checks](docs/checks/2026-12-10-library-artwork.md)

## 2026-12-10 — Sailfish OS native Qt Quick gameplay

**Public source and local ARM64 tester.** Galaxy Attack HD now launches from its original RPM. The optional offline Qt guest connects the game's display, touch controls and sound to AbyssME. Confirmed level one, error recovery and both previously supported Sailfish launch paths on Retroid. [Verification](docs/checks/2026-12-10-sailfish-qt.md)

## 2026-12-10 — PicoPad CircuitPython games

**Public source and local ARM64 tester.** DinoRun and Pixel Snake now run from their original ZIPs. The fast-forward menu command now survives window focus returning to the handheld game. Verified controls, normal and double-speed DinoRun, game audio and Pixel Snake scoring and restart on Retroid. [Checks and screenshots](docs/checks/2026-12-10-picopad-circuitpython.md)

## 2026-12-10 — Mythroad Adventure Island

**Public source and local ARM64 tester.** Fixed Adventure Island's startup allocation fault and a second fault drawing menu text. Verified the first level, controller input, music and relaunch on Retroid. [Checks and screenshot](docs/checks/2026-12-10-mythroad-adventure-island.md)

## 2026-12-10 — J-SKY Kitty Tennis

**Public source and local ARM64 candidates.** Kitty Tennis now starts and plays a match with JOCL handset input, sprite graphics and SMAF phrase tracks. [Retroid capture and sound checks](docs/checks/2026-12-10-jsky-kitty.md)

## 2026-12-10 — Zune HD games and Notes

**Public source and local combined tester.** Alien Blasting responds to repeated taps. Retro Racing displays readable instructions and starts with two fingers. Notes v1.2 loads its keyboard and supports creating, saving and reopening notes. [Retroid checks](docs/checks/2026-12-10-zune.md)

## 2026-12-10 — ExEn South Park, library artwork and System Files

**Public source and local test candidates.** South Park starts on ExEn. Changing a card image now targets the selected game across shelves that share numeric IDs. Mophun remembers custom art. System Files follows the menu orientation. The public ARM64 candidate restores the Newton, BlackBerry 10 and Mythroad stickers. The Sailfish importer explains why Galaxy Attack HD needs native Qt Quick. [Verification and remaining limits](docs/checks/2026-12-10-compatibility.md)

## 2026-12-05 — BlackBerry 3D performance and Formula 1 imports

**Refreshed Beta 5 ARM64 and combined tester.** Need for Speed SHIFT spends less time interpreting COD instructions for 3D geometry. ESPboy and Thumby Color imports explain which game format to choose when given native board firmware. The author's Gamebuino META edition of Formula 1 reached the race on Retroid. [Device measurements, downloads and firmware checks](docs/checks/2026-12-05-formula-shift.md)

## 2026-12-05 — Flash performance and WebGL recovery

**Released** in the refreshed public ARM64 and combined tester APKs. Flash copies the Android surface directly into a bitmap, runs the gamepad cursor only while moving and shows display FPS alongside the authored SWF rate. A failed wgpu shader can reopen the desktop movie with direct WebGL. [Measurements and compatibility checks](docs/checks/2026-12-05-flash-performance.md)

## 2026-12-05 — ExEn compatibility in Beta 5

**Released** in the refreshed public ARM64 and combined tester APKs. Pikubi 2 Rainbow Attack now opens its playable first level with visible platforms and tutorial lettering. The VM preserves 16-bit array values, decodes packed resource arrays and tracks indexed palette changes. [Reproduction and device checks](docs/checks/2026-12-05-exen-pikubi.md)

## 2026-12-05 — ExEn audio in Beta 5

The ARM64 release and combined tester handle ExEn melody duration and tempo changes, retry interrupted audio output and play at a higher default level. Previous save states remain readable. [Game checks and compatibility limits](docs/checks/2026-12-05-exen-audio.md)

## 2026-12-04 — Test build storage

Linux test packaging now uses a private directory on disk for each run and keeps build logs and screenshots through cancellation. Cleaning up previous test APKs released 9.58 GiB from the workstation’s RAM filesystems. [Verification](docs/checks/2026-12-04-apk-workspaces.md)

## 2026-12-04 — Game & Watch cabinet restart

Donkey Kong (Coleco) could run once and then fail when opened again from the library. The simulator now releases the previous cabinet’s sprites, decoded artwork and framebuffer on exit or a failed startup. Four successive launches passed on the Retroid Pocket Classic. [Reproduction and verification](docs/checks/2026-12-04-coleco.md#reopening-an-installed-cabinet)

## 2026-12-04 — 0.9.0 Beta 5, build 338

Nine new public shelves bring ARM64 to 59. ARMv7 includes Java ME and Mophun. The combined tester enables all 90 integrated shelves. This build includes the Palm OS state reset, carrier Java and phone rotation fixes, BlackBerry RAR import, and Game & Watch cabinet repair on repeat import. The tester also fixes Windows Phone 7 XNA assembly resolution for 2150 A.D. [Distribution verification](docs/releases/v0.9.0-beta.5-checks.md) · [Public notes](docs/releases/v0.9.0-beta.5.md) · [Windows Phone](docs/checks/2026-12-04-winphone8.md) · [Game & Watch](docs/checks/2026-12-04-coleco.md)

## 2026-12-04 - Native Windows Phone 8 game startup

**Public source, Linux host probe.** Added a reproducible ARM game check for native XAP, APPX and ARM application bundles. Reaper reached its story through a touch on Start. Runtime changes also advanced two Windows Phone 8.1 XAML games. [Results by package and Android availability](docs/checks/2026-12-04-winphone8.md)

## 2026-12-04 - OpenPandora Raptor host check

The Linux guest display now converts 8-bit hardware-palette requests through an RGB surface. Raptor reached a flight scene with its original colors and emitted audio on a Linux PC. The change is in the guest build recipe. [Host test, media inventory and integration status](docs/checks/2026-12-04-openpandora.md)

## 2026-12-04 - DoJa timers and graphics startup

Futari Tennis now serves and animates the ball on Retroid. Zuma Quick for GREE now reaches its own network prompt, where progress depends on the GREE service. Verified in the private combined build. [Game checks](docs/checks/2026-12-04-doja-games.md)

## 2026-12-04 - Early iPhone OS rotation

The Android host now resizes the game picture and touch area when an iPhone app changes orientation at runtime. Duck Hunt Crazy 1.6 fills the available width in either Android orientation with the default fit setting. Verified in the private Retroid build. [Before and after](docs/checks/2026-12-04-iphone-rotation.md)

## 2026-12-04 - Palm OS recovery and BlackBerry racing games

Added a confirmed cold restart for the active Palm OS session, available from the game menu and checkpoint startup errors. Added GLES 1.x rendering, touchscreen game input and cooperative sensor sampling for the original BlackBerry versions of Need for Speed SHIFT. Rechecked Mario Andretti Racing 3D v342 with its BREW renderer. [Game editions, device checks and screenshots](docs/checks/2026-12-04-shift-palm.md)

## 2026-12-04 - iPod Click Wheel compatibility check

**Local experiment.** Verified startup of the standalone Mini Golf ARM64 port on Retroid and added a read-only check for original game packages. Full gameplay awaits matching media. [Device results and package identification](docs/checks/2026-12-04-ipod-click-wheel.md)

## 2026-12-04 - Microsoft Zune HD

Added a Zune HD XNA homebrew library to the private combined Retroid build. It opens CCGame cabinets and single-game ZIPs, supports touch and controller-to-touch mapping, plays XNA sound effects and keeps game storage in normal library backups. Fixed clipped landscape rendering and transparent sprite backgrounds in XNA Pong. [Tested titles, performance and availability](docs/checks/2026-12-04-zune.md).

## 2026-12-04 - TI-Nspire

**Private ARM64 tester build.** Added a TI-Nspire library for calculator game documents. Import a TNS or single-document ZIP alongside a matching boot ROM and NAND image. The CX II CAS receives the game through its normal USB document service. Its keypad works with touch and remappable controllers, and reopening a game restores its own calculator session. [Retroid checks](docs/checks/2026-12-04-nspire.md#cx-ii-cas-document-games)

## 2026-12-04 - Motorola MotoMAGX

**Private ARM64 tester build.** Added a MotoMAGX library for native Motorola keypad games. MGX, PEP and wrapped packages retain their artwork. Games can use their original SDL button assignments, virtual handset keys and remappable controllers. [Retroid checks](docs/checks/2026-12-04-motomagx.md).

## 2026-12-04 - Motorola MotoEZX

**Private ARM64 tester build.** Import native Motorola EZX SDL games with their packaged artwork. Games have per-title storage, save states, touch input, a handset button layout and controller profiles. [Retroid results](docs/checks/2026-12-04-motoezx.md)

## 2026-12-04 - Casio Prizm / fx-CG

**Private ARM64 tester build.** Color calculator games have their own shelf with original menu icons. Open a G3A or a ZIP containing a game and its data. Each game has separate saves, touch controls and a controller profile. [Device checks](docs/checks/2026-12-04-casio-prizm.md)

## 2026-12-04 - Casio fx-9860G

**Private ARM64 tester build.** Import monochrome Casio add-ins and their data, use the calculator's function keys or a mapped controller, and back up each game's storage with the library. The new shelf includes game icons and the illustrated platform history. [Retroid verification](docs/checks/2026-12-04-casio-fx9860g.md)

## 2026-12-04 - Adobe Flash browser games

**Unreleased, private Retroid build.** Added a separate shelf for browser Flash games with arrow keys, WASD, remappable actions and a controller mouse cursor. Players can choose the starting SWF in a ZIP and move a game between Flash shelves by importing it again. Its save and card ID follow it. [FlyGuy, Canabalt and device checks](docs/checks/2026-12-04-adobe-flash.md)

## 2026-12-04 - TinyCircuits Tiny Arcade

**Unreleased, private Retroid build.** Added a Tiny Arcade shelf for original SD game ZIPs and BINs, including game artwork, the joystick and two action buttons, audio and persistent SD cards. CutieCritters accepted touch and controller input. Jumprope read its stored score and wrote a new record file on a disposable card. [Games and verification](docs/checks/2026-12-04-tinyarcade.md)

## 2026-12-04 - Gamebuino META

**Unreleased, private Retroid build.** Players can import a META game with its SD audio and artwork, use the console’s touch or physical controls, and back up its writable card with the library. Gruniożerca reached a high score on Retroid and Donkey Kong Jr. opened Game A. [Device checks](docs/checks/2026-12-04-gamebuino-meta.md)

## 2026-12-04 - BlackBerry 10 WebWorks

**Unreleased, private Retroid build.** Added installation of BlackBerry 10 WebWorks BAR games with artwork, local saves, controller-to-touch mappings and shared display settings. Yasminoku resumed a saved move after a cold launch. [Game and device checks](docs/checks/2026-12-04-bb10.md)

## 2026-12-04 - RockIt Twist firmware research

**Local research.** Verified six system packages and added a reproducible ARM reset probe. The installed game bundle is still needed to test Nom-Nom. [Findings and media layout](docs/checks/2026-12-04-rockit-twist.md)

## 2026-12-04 - BREW shared extensions and BlackBerry release startup

**Unreleased.** BREW can find a required renderer in another installed handset package. This fixes the black screen in Mario Andretti Racing 3D v342 when Swerve is installed. BlackBerry games retain the Android callbacks for timing, input, frames, artwork and audio in minified builds. [Game checks](docs/checks/2026-12-04-andretti-blackberry.md)

## 2026-12-04 - Leapster Explorer

**Unreleased, private Retroid build.** Added Explorer Flash game and factory firmware import, package artwork, the platform history card, stylus and remappable handheld controls. Pet Pad showed gameplay and audio on Retroid. [Device and storage checks](docs/checks/2026-12-04-leapster-explorer.md)

## 2026-12-04 - LeapFrog Didj

**Unreleased, private ARM64 build.** Added a Didj shelf with game icons from the original packages, installation of system LFPs, and native game execution. JetPack Heroes reached gameplay on Retroid. The game uses the shared overlay, digital controller mapping and per-game data. [Checks and availability](docs/checks/2026-12-04-didj.md)

## 2026-12-04 - Sharp Zaurus SL-C3000

**Unreleased, private Retroid build.** Added native Qtopia game import, a firmware picker, stylus and controller input and per-game resume. Library backups store the occupied areas of the 4 GB Microdrive. Same and zTappy ran on Retroid. [Checks and screenshots](docs/checks/2026-12-04-zaurus.md)

## 2026-12-04 - TI-Nspire CX runtime check

**Local experiment.** Prepared a CX flash image from the official update and ran a serial diagnostic on Retroid with the Android ARM64 Firebird interpreter. Five native game files are ready for the Boot1-dependent gameplay check. [Evidence](docs/checks/2026-12-04-nspire.md)

## 2026-12-04 - Wenquxing NC1020

**Unreleased, private Retroid build.** Added an NC1020 library for native flash images, a shared firmware picker, keyboard, gamepad controls, full-machine checkpoints and an illustrated platform history. Golden Heroes now reaches the world map after character creation. [Checks and coverage](docs/checks/2026-12-04-wqx.md)

## 2026-12-03 - BBK native dictionary games

**Unreleased, private Retroid build.** Added the BBK A-Series library, firmware picker for A4980 and A4988, GAM and ZIP import, model-specific checkpoints and a localized device history. The guest sound path is incomplete. [Verification](docs/checks/2026-12-03-bbk-wqx.md)

## 2026-12-03 - 0.9.0 Beta 4

**Released.** Build 337 packages the Palm game panel and keyboard, Mega Man Rush Marine fixes for BREW and BlackBerry Storm, Symbian screen and Xump fixes, Java ME canvas detection and Letcool xrick and TGEmu support. Public ARM64 includes 50 shelves. Public ARMv7 includes Java ME and Mophun. The entries below record their original development checks. [Release notes](docs/releases/v0.9.0-beta.4.md)

## 2026-12-03 - Palm game buttons

**Unreleased, private Retroid build.** Installed Palm games open with numbered buttons, model-specific navigation and a keyboard shortcut within thumb reach. The original Graffiti panel remains selectable per title and opens by default for device ROMs. [Space Trader and Bejeweled checks](docs/checks/2026-11-21-palm.md#palm-game-buttons)

## 2026-12-03 - BlackBerry error reporting

**Unreleased, private Retroid build.** BlackBerry COD error messages now identify the original guest routine even after a cleanup handler rethrows the error. Verified Fang Island gameplay on Retroid. [Compatibility check](docs/checks/2026-11-29-blackberry.md#fang-island-and-guest-exception-reporting)

## 2026-12-03 - Palm OS control panel

**Unreleased, private Retroid build.** The optional panel below the Palm display brings back the printed Graffiti area, application buttons and hardware navigation for the emulated model. Tap **abc** or **123** for keyboard entry. [Device checks](docs/checks/2026-11-21-palm.md#palm-control-panel)

## 2026-12-03 - Palm OS keyboard input

**Unreleased, private Retroid build.** Focus a Palm field to type with a hardware keyboard, or choose **More → Palm keyboard** to open the Android IME. Both Cloudpilot and native uARM deliver text to the guest application. [Device checks](docs/checks/2026-11-21-palm.md#android-keyboard-input)

## 2026-12-03 - Mega Man Rush Marine on BlackBerry Storm and BREW

**Unreleased, private Retroid build.** Confirming Exit in the Storm edition now returns to the library after the game saves. [Exit and cold-load checks](docs/checks/2026-11-29-blackberry.md#rush-marine-exit-and-progress)

**Unreleased, private Retroid build.** The original BlackBerry Storm edition now reaches Pandora's Coast with touch input, native graphics and game audio. The BREW handset supplies the normal audio mode requested by the LG edition, enabling its original soundtrack. [BlackBerry gameplay](docs/checks/2026-11-29-blackberry.md#native-storm-gameplay) · [BREW audio check](docs/checks/2026-11-29-brew.md#rush-marine-handset-audio-mode)

## 2026-12-03 - Rush Marine package compatibility and 3D Minigolf camera check

**Unreleased, tested on Retroid.** Mega Man Rush Marine can launch from the submitted BREW package with an opaque manifest. The BlackBerry importer can recover a complete set of COD modules whose ZIP offsets are wrong. Rush Marine for BlackBerry Storm still requires native RIM UI support. On the Nokia N95, 3D Minigolf shows the same first tee in both screen modes with different proportions. [BREW](docs/checks/2026-11-29-brew.md#submitted-rush-marine-zip-with-an-opaque-mif) · [BlackBerry](docs/checks/2026-11-29-blackberry.md#mega-man-rush-marine-for-blackberry-storm-2026-12-03) · [N95 screenshots](docs/checks/2026-12-03-symbian-gameplay-geometry.md#3d-minigolf-camera-comparison)

## 2026-12-03 - Xump for Symbian startup

**Unreleased, tested on Retroid.** Updated guest screen drivers correct a scanline read past the end of the N95 framebuffer. The Symbian engine can now read a game’s named resources directly from its ZDA archives. Xump started from its original SISX and accepted directional input in level 1. [Device check and remaining audio limitation](docs/checks/2026-12-03-symbian-xump.md)

## 2026-12-03 - N95 cold launch and LCD verification

**Verified on the private Retroid build.** Frozen Bubble and the Age of Empires III N-Gage trial continued accepting game input after LCD Soft, LCD Classic, Undo and a return to Original. Xump for Symbian failed during startup in two separate processes. [Game editions, screenshots and fault details](docs/checks/2026-12-02-ngage-cold-launch.md#december-3-cold-launches-on-n95)

## 2026-12-03 - Symbian landscape application layout

**Unreleased, tested on Retroid.** Selecting a phone's alternate screen mode also selects its Avkon layout. This restores the right edge of Frozen Bubble's landscape edition and both bottom softkeys in 3D Minigolf on the N95. Fruitaholic opens its playable touch board at 640 × 360 on the Nokia 5800. [Device checks and fixed-resolution editions](docs/checks/2026-12-03-symbian-gameplay-geometry.md#fix-and-device-verification)

## 2026-12-03 - Mega Man Rush Marine sprite transparency

**Unreleased.** The BREW editions for LG AX8600 and CDM2030 now open at their handset sizes and draw the logo, characters and clouds over the scene without magenta boxes. The bitmap background choice takes effect before the game creates its startup graphics. [Retroid checks](docs/checks/2026-11-29-brew.md#december-3-mega-man-rush-marine)

## 2026-12-03 - Symbian screen mode guidance

**Unreleased.** The Symbian display panel now directs players to Original if the game is cropped and to Picture size for scaling. On Retroid, forcing Landscape clipped the cannon in Frozen Bubble and the bottom controls in 3D Minigolf. [Guest modes and gameplay checks](docs/checks/2026-12-03-symbian-gameplay-geometry.md)

## 2026-12-03 - Java ME touch-game profile checks

Verified the existing automatic screen selection on Retroid with Phineas y Ferb (240 × 400) and Wonder Zoo (640 × 360). Repeating the check kept a different saved resolution for each game. The optional device test now checks both the initial choice and persistence. [Results](docs/checks/2026-10-15-source-hints.md#december-3-touch-game-checks)

## 2026-12-03 - Treasure Towers canvas and controls

**Unreleased.** Fresh imports of the Sony Ericsson W810 edition now select the 176 × 220 canvas automatically. On Retroid, the virtual Gamepad steered the first level with the game set to Portrait, in both Android orientations. [Reproduction and settings](docs/checks/2026-10-28-touch-gamepad-mapping.md#december-3-treasure-towers)

## 2026-12-03 - Letcool TGEmu

**Unreleased, tested on Retroid.** TGEmu r163 can now browse PC Engine cartridges, launch the SHMUP homebrew and resume it from an AbyssME checkpoint. [Device and audio checks](docs/checks/2026-11-30-spmp8000.md#december-3-tgemu-r163)

## 2026-12-03 - Letcool xrick homebrew

**Unreleased, tested on Retroid.** The original xrick port opens its game data, displays the first level at 640 × 400, plays sound and restores a saved game after restart. [Device and regression results](docs/checks/2026-11-30-spmp8000.md#december-3-fix-and-android-gameplay)

## 2026-12-02 - 0.9.0 Beta 3

**Released, build 336.** Early iPhone OS games gain startup, audio, drawing and landscape touch fixes. N-Gage 2.0 can verify game removal and recover from a failed launch. Both Android editions support independent libraries on writable microSD cards. The 75-platform tester is available through its existing Nextcloud link. [Release notes](releases/v0.9.0-beta.3.md) · [Verification](releases/v0.9.0-beta.3-checks.md)

## 2026-12-02 - Early iPhone OS landscape games and offline startup

**Shipped in Beta 3.** Fixed landscape selection for games that specify it in a view controller, delayed selector dispatch and several Foundation and Core Animation calls used during Unity startup. Duck Hunt Crazy reached Round 1 on Retroid and responded to taps. The original Potty Racers 1.8 passed its startup crash and reached its promotional screen. ARM64-only IPAs now explain the 32-bit executable requirement. [Per-game checks](docs/checks/2026-12-02-iphone-batch.md)

## 2026-12-02 - Adventures of Veronica Wright on early iPhone OS

**Shipped in Beta 3.** Fixed audio-buffer timestamps, locale and time initialization, bitmap drawing and landscape view resizing used by the Adobe AIR game. On Retroid, New Game opened the intro, touch advanced to the farmhouse and the kitchen scale opened its puzzle. [Device check](docs/checks/2026-12-02-veronica.md)

## 2026-12-02 - Early iPhone OS game startup

**Shipped in Beta 3.** Fixed Core Location availability queries, borrowed audio-file handles, Objective-C method lookup, guest synchronization, status bar geometry, direct image providers, UTF-16 string construction and image-view animation. Added PCM WAV streaming and native OpenGL ES matrix palette support where the Android GPU exposes it. Checked eight supplied IPAs and a regression app on Retroid. [Results by game](docs/checks/2026-12-02-iphone-compatibility.md)

## 2026-12-02 - Swap removable game libraries

**Shipped in Beta 3.** A removable card can hold its own library alongside the original one. Swapping registered cards at the library screen reopens the inserted card's games, saves and virtual phones. [Card setup and checks](docs/checks/2026-12-02-card-swap.md)

## 2026-12-02 - File-manager-visible library folders

**Shipped in Beta 3.** Library storage settings offer shared folders on writable internal storage and removable cards. AbyssME checks each destination before offering it and preserves the current library when its card is missing. [Storage and migration checks](docs/checks/2026-12-02-library-destinations.md)

## 2026-12-02 - Recover a failed N-Gage 2.0 launch

**Shipped in Beta 3.** AbyssME opens the Nokia launcher if a platform game’s main thread fails while its display worker is still alive. The launcher is also available from the game’s library actions. [N95 and LCD checks](docs/checks/2026-12-02-ngage-cold-launch.md)

## 2026-12-02 - Ghost Recon 2 startup verification

**Verification of build 335.** The previously reported black screen did not recur with the original SE 128×160 JAR on either the private Retroid build or the published APK. [Cold launches and Mission 1](docs/checks/2026-12-02-ghost-recon-startup.md)

## 2026-12-02 - Uninstall N-Gage 2.0 games from a virtual phone

**Shipped in Beta 3.** Open the game's removal action to review the selected phone, then confirm deletion in the N-Gage manager. AbyssME checks that the package and its files disappeared and the other games remain before refreshing the library. The installer also resolves the legacy achievement metadata path against the active phone during reinstall. Brothers in Arms 1.2.3 passed removal and reinstall on the Nokia 5320 with another game installed. [5320 and N95 device checks](docs/checks/2026-12-02-ngage-platform-uninstall.md)

## 2026-12-01 - Docked game toolbar and new launcher icon in Beta 2 build 335

**Released on ARM64 and ARMv7.** The compact toolbar can occupy a separate row above the game. The keypad toggle, camera and three-dot menu stay accessible without covering gameplay. Select **Dock above game** in a game's controls or in a shared control profile. The new launcher icon pairs a handheld console with a keypad phone. [Screenshot](screenshots/releases/v0.9.0-beta.2/docked-toolbar-java-portrait.png) · [Build checks](docs/releases/v0.9.0-beta.2-checks.md#public-and-private-build-335)

## 2026-12-01 - Minimal on-screen controls in Beta 2 build 334

**Released on ARM64 and ARMv7.** Minimal shows the legends of idle buttons on the game image or keypad surface. The compact toolbar uses three unframed icons. Choose the style per game or in a control profile, with either light or dark colors. [Portrait comparison](screenshots/releases/v0.9.0-beta.2/minimal-keypad-portrait.png) · [Build and device checks](docs/releases/v0.9.0-beta.2-checks.md#public-and-private-build-334)

## 2026-12-01 - Reusable keypads and individual platform buttons in Beta 2 build 333

**Released on ARM64 and ARMv7.** Save the original Java Legacy keypad as a named control profile. Compatible phones can reuse the key anchors, dimensions, visibility and appearance. The platform control editor can move, resize, hide and restore individual buttons in portrait or landscape, including the Playdate crank. The 75-platform tester is available through its existing share. [Using the editor](docs/SHARED_PROFILES.md#control-contents-and-upgrade-preservation) · [Build and device checks](docs/releases/v0.9.0-beta.2-checks.md#public-and-private-build-333)

## 2026-12-01 - Library migration and hidden keypad in Beta 2 build 332

**Released on ARM64 and ARMv7.** Import J2ME Loader 1.9.1 backup ZIPs with games, RMS saves and compatible settings from Library transfer. The default Java ME Fit profile centers the picture, and disabling the virtual keypad frees its space and touch targets. Java display settings now expose picture position for existing profiles. The 75-platform tester is available through its existing share. [Verification and Retroid screenshots](docs/releases/v0.9.0-beta.2-checks.md#public-and-private-build-332)

## 2026-12-01 - Zeebo 2D display updates

**Released in Beta 2 build 331 (ARM64).** Bejeweled Twist passes the PopCap loading screen and enters Classic mode. Verified gem rotation, sound and a cold checkpoint restore on Retroid. [Device check](docs/checks/2026-11-29-zeebo.md#bejeweled-twist-loading-regression-december-1)

## 2026-12-01 - Symbian package removal

**Released in Beta 2 build 331 (ARM64).** Symbian games such as Dirk Dagger can be uninstalled when their SIS cleanup records name a game folder. AbyssME preserves the folder and unrelated files. Verified removal and reinstall on an isolated Nokia 5320 profile on Retroid. [Verification](docs/PROJECT_STATUS.md#symbian-package-removal-updated-2026-12-01)

## 2026-12-01 - 0.9.0 Beta 2

**Released.** Expanded public ARM64 support from 27 to 47 platforms in build 328. Build 329 adds Mythroad and Apple Newton, bringing the public ARM64 total to 49. Build 330 adds GVM / GNEX as the 50th platform. Import a Kingston K-PEX 100 v2.12 ROM and SGS games from the shelf. Psion includes the EPOC32 player, Sailfish OS runs local web RPMs, and Tamagotchi uses a separate bridge. ARMv7 retains Java ME and Mophun. The December 1 refreshes are recorded above. [Edition contents](docs/releases/v0.9.0-beta.2.md) · [Upgrade and package checks](docs/releases/v0.9.0-beta.2-checks.md)

**Private tester.** Updated the 75-platform ARM64 tester to build 331 on Retroid and on the existing Nextcloud share. [Installation and download checks](docs/releases/v0.9.0-beta.2-checks.md#public-and-private-build-331)

**Video.** The Retroid Pocket Classic tour scrolls through the 75-platform tester library, shows the Letcool history card and game controls, and ends with a pour in Root Bear using the Playdate touch crank. [Watch the video](screenshots/releases/v0.9.0-beta.2/retroid-pocket-classic-tour.mp4)

## 2026-12-01 - 0.9.0 Beta 1

**Released.** Renumbered the platform release to 0.9.0 Beta 1 (Android code 327) and withdrew the brief 0.8.0 Beta 2 listing. The public ARM64 library contains 27 platforms, and the ARMv7 build supports Java ME and Mophun. The separate ARM64 tester was delivered through Nextcloud. [Downloads](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.1) · [Verification](docs/releases/v0.9.0-beta.1-checks.md)

## 2026-12-01 - 0.8.0 Beta 2

**Released.** The official ARM64 APK now has 27 platforms, including Playdate, Tizen Mobile and LavaX. The ARMv7 edition includes Java ME and Mophun. Both signed APKs update Beta 1 in place. [Downloads](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.1) · [Upgrade checks](docs/releases/v0.8.0-beta.2-checks.md)

## 2026-12-01 - Platform history cards

Replaced 29 gallery articles with the owner's approved historical texts and added Letcool N350JP. The gallery now contains 74 exhibits in eight languages. [Editorial and gallery checks](docs/checks/2026-12-01-platform-history.md)

## 2026-11-30 - LavaX games on Wenquxing handhelds

**Unreleased adapter for private ARM64 builds.** Added LAV, PAC and ZIP import, an NC3000 launcher sticker, gameplay previews, keyboard and controller mappings, FPS, guest file persistence, checkpoints and backup. The player runs without a dictionary BIOS. [Retroid checks](docs/checks/2026-11-30-lavax.md)

## 2026-11-30 - Letcool N350JP game library

**Unreleased adapter for private ARM64 builds.** Added native game import, package artwork, on-screen controls, controller profiles, FPS, backups and save states. GoBang played through an exchange of moves and restored its board on Retroid. [Device results](docs/checks/2026-11-30-spmp8000.md)

## 2026-11-30 - SPMP8000 standalone core

**Experimental.** Added a pinned ARM64 build with register-indirect ARM calls and optional user-supplied MIDI instruments. A native diagnostic produced sound on Retroid. xrick still stops before its first game screen. [Device results](docs/checks/2026-11-30-spmp8000.md)

## 2026-11-30 - Samsung Wave game imports

**Unreleased source and private ARM64 build.** The Samsung bada shelf accepts Marmalade archives with the OAP extension. Native OSP archives now show a specific compatibility message. Existing ZIP and RAR games continue to use their original library entries and saves. [Import and standalone engine checks](docs/checks/2026-11-30-badanaut.md)

## 2026-11-30 - In-Fusio ExEn phone games

**Unreleased adapter and private ARM64 build.** Added an ExEn shelf for original gamelets, with system-file import, game artwork, a handset history card and selectable LCD sizes. Fixed animated playfield sprites in the adapted VM. Crazy Cobra reached its first level on Retroid and restored the snake's position after restarting the app. [Device checks](docs/checks/2026-11-30-exen.md)

## 2026-11-30 - Coolbar handset games

**Unreleased adapter and private ARM64 build.** Added Coolbar / CBE with game import, original game icons, touchscreen and keypad controls, save states, a Nicai i9 sticker and a localized history card. Four CBE games were installed on Retroid. Doodle Jump and Whac-a-Mole resumed saved games after a process restart. [On-device checks](docs/checks/2026-11-30-coolbar.md)

## 2026-11-30 - Mythroad handset games

**Unreleased adapter and private ARM64 build.** Added the Mythroad shelf, raw MRP and ZIP import, per-game files, optional plug-ins, the handset controls and the shared FPS overlay. Reversi restored its saved board, and the aircraft shooter 雷电1941 reached its first mission on Retroid. [Device checks](docs/checks/2026-11-30-mythroad.md)

## 2026-11-30 - Portable systems in the Rdx roadmap

Narrowed the proposed expansion to six handheld research tasks. Removed DVD/TV targets and separated Leapster L-MAX from the TV-only Leapster model. [Roadmap decision](https://github.com/EriArk/JavaEmulator/issues/142)

## 2026-11-30 - SnowFish / STEP library and gameplay

**Unreleased source and private combined build.** Added APP/ZIP import, keypad and controller mapping, game artwork, audio and save states. Fixed the black screen in 跳跃涂鸦2 by recognizing an additional ARM service-call sequence. The supplied game reached a scrolling level inside AbyssME on Retroid. [Device results and screenshots](docs/checks/2026-11-30-snowfish.md#installed-android-library)

## 2026-11-30 - SnowFish package inspection and ARM64 check

**Development tools.** Added raw and zipped SFA/TFA package inspection. Verified diagnostic input and state restore on Retroid with the separate ARM64 core. Game-level acceptance is open. [Device results](docs/checks/2026-11-30-snowfish.md)

## 2026-11-30 - PicoSystem library and gameplay

**Unreleased source and private combined build.** Added the PicoSystem shelf, UF2 and ZIP import, RP2040 boot ROM setup, native video and audio, platform controls and persistent flash. Three games ran in the installed Retroid app. PiKart timing remains under investigation. [Device evidence](docs/checks/2026-11-30-picosystem.md#private-android-shelf)

## 2026-11-30 - PicoSystem games on Retroid

**Standalone compatibility check.** Added a reproducible UF2 controller and audio probe. Invader, PiKart and Match 3 reached gameplay on the Retroid. PiKart timing and Android host integration remain open. [Game results and screenshots](docs/checks/2026-11-30-picosystem.md)

## 2026-11-30 - TTPCom WGE identification

**Research.** Identified the native ARM game platform in TTPCom’s engineering presentation, matched games to the Toshiba TS222i and Panasonic EB-G51M manuals, and recovered the vendor catalog and SDK registration page. Handset package inspection and gameplay remain pending. [Research record](docs/checks/2026-11-30-wge.md)

## 2026-11-30 - Danger Hiptop / Sidekick library

**Unreleased source and private combined build.** Added shelf 68 for Danger games, single-game ZIP import, a system-pack picker, native card artwork, shared touch and controller profiles, keyboard input, graphics, FPS and library backup. V1.d games resolve handset calls at runtime using a common SDK map. LED Football and Predictoball ran from original phone packages on the USB Retroid. Train ran from its simulator JAR. [Device evidence](docs/checks/2026-11-30-hiptop.md#private-android-shelf)

## 2026-11-30 - Original Sidekick phone packages on Retroid

**Standalone experiment.** The Hiptop adapter runs V1.d phone packages with their matching SDK linker listings. LED Football reached fourth down and produced recorded sound. Predictoball answered the virtual trackball. Both ran from the handset game code. [Checks and screenshots](docs/checks/2026-11-30-hiptop.md#follow-up-with-original-phone-editions)

## 2026-11-30 - Danger Hiptop games on Retroid

**Standalone experiment.** Added a Hiptop package inspector, a local simulator staging tool and sampled sound playback. LED Football reached gameplay with recorded audio, and Predictoball accepted input. [Device checks](docs/checks/2026-11-30-hiptop.md)

## 2026-11-30 - Samsung bada shelf in the combined build

**Private ARM64 device build, unreleased.** Samsung bada Marmalade games now import from their original ZIP or RAR, with game artwork, history, controller touch zones, FPS and backups. Windows Phone 7 and Samsung bada also appear in the horizontal tab strip, which now picks up new shelves automatically. The Wave platform card is available offline in eight languages. [Retroid checks](docs/checks/2026-11-30-bada.md)

## 2026-11-30 - Samsung bada games on Retroid

**Standalone diagnostic source, private device checks.** Fixed Marmalade configuration selection, filesystem paths and 64-bit file results. Added native rendering, touch input and music and effect playback to the diagnostic runner. Slam Dunk Basketball reached a court, Battle Frogging II reached its first cannon tutorial and Farm Frenzy 2 opened its first level. No APK or game assets were distributed. [Device checks and reproduction](docs/checks/2026-11-30-bada.md)

## 2026-11-30 - Samsung bada game trace

**Public diagnostic tooling and private sample.** Added a Wave profile and case-insensitive game asset lookup for the host-side Marmalade trace. Slam Dunk Basketball submitted graphics commands and a decodable stereo music stream. The native launcher stopped before entering the game on Retroid. [Checks and reproduction](docs/checks/2026-11-30-bada.md)

## 2026-11-30 - Windows Phone 7 XNA in the private combined build

**Private ARM64 device build, unreleased.** Added Windows Phone 7 to the platform grid and library. Original XNA XAPs import with their icon and run with touch, controller touch zones, game-specific storage and the shared FPS counter. Astro Flare reached combat and Moto Trial Racer opened Level 1 with sound on Retroid using the source-built runtime. [Device evidence](docs/checks/2026-11-30-winphone.md)

## 2026-11-30 - Windows Phone game checks

**Host tooling and private device research.** Fixed XNA content staging for original XAPs with Windows asset paths. Astro Flare reached combat with sound in a standalone Android runner. Recorded separate Silverlight and native Windows Phone 8.1 results. [Device checks and capture](docs/checks/2026-11-30-winphone.md)

## 2026-11-30 - BlackBerry 10 package investigation

**Host tooling and private device research.** Added a BAR inspector and checked two native game packages, an Android wrapper and an AIR package. On Retroid, swipes moved and merged tiles in X2048’s packaged web board. Native QNX gameplay remains open. [Device checks](docs/checks/2026-11-30-bb10.md)

## 2026-11-30 - Native Tizen package investigation

**Private device research.** Confirmed original ScummVM TPK installation and window creation on Retroid, and identified a missing OpenGL ES driver in the test guest. Added a host tool for inspecting both generations of native Tizen manifests and their executables. [Device check](docs/checks/2026-11-30-tizen-native.md)

## 2026-11-30 - Native Palm webOS PDK games

**Private combined ARM64 build, adapter source on main.** The Palm webOS shelf imports original native SDL game IPKs, reads their icons and launches them with touchscreen and remappable gamepad controls. Native games have per-game storage and save states. [Device checks](docs/checks/2026-11-30-webos-pdk.md)

## 2026-11-30 - Sailfish OS game packages

**Private combined ARM64 build, adapter source on main.** Added a Jolla Phone shelf with original RPM import, game icons, settings and per-game storage. On Retroid, NetHack ran its native ARM executable and 2048 ran its packaged web game. [Device checks](docs/checks/2026-11-30-sailfish.md)

## 2026-11-30 - Maemo 5 and MeeGo Harmattan SDL games

**Private combined ARM64 build, adapter source on main.** Added separate libraries for N900 and N9 Debian packages, including original artwork, handset controls and per-game disks and checkpoints. Alien Blaster and A Quest Too Far reached gameplay on Retroid. [Checks and screenshots](docs/checks/2026-11-30-linux-phones.md)

## 2026-11-30 - Nokia Communicator GEOS games

**Private combined ARM64 build, adapter source on main.** Added the Nokia Communicator library with system ZIP import, game installation, a writable phone disk per game, and backups. SAME and Geo Raycast ran on Retroid with the Communicator soft keys, shared controller mapping and FPS display. [Device checks and screenshots](docs/checks/2026-11-30-communicator.md)

## 2026-11-30 - Siemens CX70 firmware in AbyssME

**Private combined ARM64 build, adapter source on main.** Import a Siemens fullflash from BIN or ZIP, launch its installed games and keep handset settings across sessions. Siemens 3D Rally reached the track on Retroid with working controls, game audio and the shared FPS overlay. [Device checks and screenshots](docs/checks/2026-11-30-siemens.md)

## 2026-11-29 - Siemens firmware game and Motorola ELF checks

**Reference tests.** Siemens 3D Rally ran with steering and game audio in the CX70 v56 firmware on Retroid using the upstream emulator. An on-device probe identified a Memory64 limitation in the installed Android WebView. Recorded two Motorola native game fixtures for a future ElfPack runtime. [Siemens](docs/checks/2026-11-29-siemens.md) · [Motorola](docs/checks/2026-11-29-p2k.md)

## 2026-11-29 - Playable classic BlackBerry COD games

**Private combined ARM64 build, source on main.** Added the BlackBerry OS library, sibling-module import, game artwork, keyboard and controller mapping, shared display settings and per-game RMS storage. Arkanoid DX played with sound and scored 100 points on Retroid. Assassin’s Creed II reached playable Venice. [Checks and screenshots](docs/checks/2026-11-29-blackberry.md)

## 2026-11-29 - Classic BlackBerry package checks

**Public source, standalone development tool.** Added a COD inspector and interpreter. Original Arkanoid DX bytecode drew the TAITO splash and language menu on Retroid and Linux. A simulated Down press moved the selection to Deutsch. Recovered all 17 Assassin’s Creed II modules with their original filenames from a truncated archive. The separate Castlevania JAR reached gameplay on the existing Java ME shelf. [Checks](docs/checks/2026-11-29-blackberry.md)

## 2026-11-29 - GVM / GNEX

**Private combined ARM64 build.** Added a GVM / GNEX library for Korean phone games with SGS and ZIP import, system-file setup, game artwork and controller profiles. Tested two generations of games on Retroid, captured audio from Chase and verified backup restoration. [Device checks](docs/checks/2026-11-29-gnex.md)

## 2026-11-29 - Caanoo

**Private combined ARM64 build.** Added a Caanoo library with menu-file import, controller profiles, analog input, touchscreen and save states. Retroguru’s Caanoo edition of Xump reached level 01 on Retroid. [Device checks](docs/checks/2026-11-29-caanoo.md)

## 2026-11-29 - GP2X Wiz

**Private combined ARM64 build.** Added a separate Wiz library, game archive routing, a Wiz touch deck and touchscreen input. Xump and The Cheap Game Show: Car ran from the authors’ archives on Retroid. Xump’s checkpoint and an isolated backup of both games restored successfully. [Retroid results](docs/checks/2026-11-29-wiz.md)

## 2026-11-29 - Original GP2X

**Private combined ARM64 build.** Added the GP2X platform tile and game library with ZIP import, package artwork, GP2X controls and per-game virtual SD storage. Xump reached level 01 with stereo music on Retroid. Its save state survived an app update and its library backup restored in isolation. [Retroid checks and screenshots](docs/checks/2026-11-29-gp2x.md)

## 2026-11-29 - Zeebo

**Private combined ARM64 build.** Added a Zeebo platform tile and tab, package routing, console controls, generated gallery artwork and isolated game saves. Galaxy on Fire reached the first flight with recorded audio on Retroid and resumed from a checkpoint after an update. [Retroid checks](docs/checks/2026-11-29-zeebo.md)

## 2026-11-29 - Qualcomm BREW handset shelf

**Private combined ARM64 build.** Added game import from ZIP and RAR packages, a BREW gallery tile, original MIF artwork, shared controls and per-game saves. Pac-Man now draws its maze with a black background and plays its level-start audio through Android. The More menu offers a save state, restore and bitmap background selection. [Retroid results](docs/checks/2026-11-29-brew.md)

## 2026-11-29 - Qualcomm BREW handset research

**Local experiment.** An ARM64 handset runtime reached playable Pac-Man on Retroid. A standalone AbyssME diagnostic loaded Asteroids and rendered input-dependent frames. These initial checks preceded the integrated handset shelf. [Device results and remaining issues](docs/checks/2026-11-29-brew.md)

## 2026-11-29 - Leapster 2

**Private combined ARM64 build.** Added a per-game console choice to the Leapster shelf. The file picker recognizes Leapster 2 BIOS images in combined archives. The second-generation model includes calibrated stylus input, SPI flash and the CIP3 NAND board. Fixed an ARC branch that prevented cartridges from reaching gameplay. [Retroid checks](docs/checks/2026-11-29-leapster2.md)

## 2026-11-29 - Original LeapFrog Leapster

**Private combined ARM64 build.** Added a Leapster tile, cartridge and BIOS import, touchscreen calibration, gamepad mapping and cartridge-specific saves. Cars reached the night drive and Cosmic Math reached its asteroid activity with working pause controls. Both restored checkpoints after reopening. [Retroid evidence and screenshots](docs/checks/2026-11-29-leapster.md)

## 2026-11-29 - V.Smile Pocket

**Private combined ARM64 build.** Added a platform tile, a cartridge library and V.Smile controls with four colored buttons. Import a firmware BIN or ZIP once, then add cartridges from the shelf. The shared library counter now excludes firmware-only cards wherever the platform already identifies them. Dora’s Fix-It Adventure reached gameplay and restored a saved map on Retroid. [Device checks and screenshots](docs/checks/2026-11-29-vsmile.md)

## 2026-11-29 - KDDI EZplus on Retroid

**Private combined ARM64 build.** Added the EZplus shelf, archive selection for KJX games, handset directional keys and QCELP effects. NS-SHAFT, NS-TOWER, Booby Reversi Mobile and Dragon Attack+ F reached gameplay. Uribo3 stops on a missing 3D API. [Retroid checks](docs/checks/2026-11-29-ezplus.md)

## 2026-11-29 - DoJa shooters and Star i-appli

**Private combined ARM64 build.** Three supplied Touhou games now reach their first stages on Retroid. The DoJa adapter handles textured polygons, scaled images, independent sound presenters and sampled MLD effects. A separate Star i-appli shelf runs the Star FullApp edition of Treasure Getter with the shared virtual keypad and controller mapping. [Device checks](docs/checks/2026-11-29-i-appli.md)

## 2026-11-29 - Tapwave Zodiac on Retroid

**Private combined ARM64 build.** Added a Zodiac library shelf, hardware history, PRC and game ZIP detection, firmware updater import, SD-card installation from SimpleInstaller manifests, and a native Ecliptic host with shared controls, guest frames and stereo audio. Verified Spout and Thruster inside AbyssME. The Palm OS shelf also ran the supplied Warfare Incorporated demo with its own assets. [Device checks](docs/checks/2026-11-29-zodiac.md)

## 2026-11-29 - Apple Newton in the combined app

**Private combined ARM64 build.** Added the Apple Newton shelf, platform history, package and firmware import, pen and controller touch zones, audio, per-game flash and session restore. Tested Attaxx on Retroid with MessagePad 2100 firmware. Updating the existing app preserved the previous library and audited save files. [Device check](docs/checks/2026-11-29-newton.md)

## 2026-11-29 - Apple Newton device check

**Local experiment.** Tested the supplied MessagePad 2100 ROM and the freeware Attaxx package on Retroid with upstream Einstein. One-player moves, computer replies and cold session restore worked. The subsequent combined-build check above covers audio output and shared controls. [Device check](docs/checks/2026-11-29-newton.md).

## 2026-11-29 - Series 5mx display and pen

**Private combined ARM64 build.** Psion firmware selection now offers a 16-grey Series 5mx mode. It makes dark game graphics easier to distinguish and keeps its own resume session. Display taps and controller touch zones use the 5mx digitiser offset. The original 4Play SIS shows its upper three rows on the 640 × 240 screen. Series 7 shows all six. [Retroid display check](docs/checks/2026-11-29-psion5.md#series-5mx-grey-levels-and-pen).

## 2026-11-29 - EPOC games on the Psion shelf

**Private combined ARM64 build.** Early Psion SIS installers now share the existing Psion shelf with Series 3 games. Choose a Series 7 or 5mx ROM, install from the virtual card and launch the game through Psion Extras. The host supports stylus input, physical control mappings, sound and per-game resume. Fixed a Series 7 audio timer that could freeze 4Play after the computer’s reply. A restored match reached the win dialog with sound enabled on Retroid. [4Play device check](docs/checks/2026-11-29-psion5.md#combined-app).

## 2026-11-29 - Psion Series 5 compatibility check

**Local experiment.** Original Series 5 and Series 5mx firmware booted on Retroid. Fixed a Series 5mx CompactFlash read that damaged the installed 4Play executable. 4Play now launches on 5mx, where the board stays black. On an emulated Series 7 the same SIS drew the board, accepted a move and responded with a computer turn and captured game audio on Retroid. [Checks and observed errors](docs/checks/2026-11-29-psion5.md).

## 2026-11-29 - Psion Series 3

**Private combined ARM64 build.** Added Series 3 OPL game import, a keyboard-oriented touch deck, controller mappings and per-game storage. Restored the original card and tile artwork by decoding FN1 fonts. Solitaire and Minesweeper are installed on Retroid. [Device checks](docs/checks/2026-11-29-psion.md).

## 2026-11-29 - PicoPad / picogame

**Private combined ARM64 build.** Added a PicoPad shelf with offline Python game import, D-pad and A/B/X/Y controls, game audio and portable NVM. PicoRacer and PicoWing are available on the Retroid. [Checks and screenshots](docs/checks/2026-11-29-picopad.md).

## 2026-11-29 - PewPew / Lite

**Private combined ARM64 build.** Added the PewPew shelf, Python game import, the Lite and standalone LED palettes, and on-screen and physical D-pad, O and X controls. Snake and Lights Out are installed on the Retroid. [Device checks](docs/checks/2026-11-29-pewpew.md).

## 2026-11-28 - Playdate

**Private combined ARM64 build.** Added a Playdate shelf with PDX folder and ZIP import, original game cards, a circular touch crank and access to the game's own system menu. Rotate either analog stick or hold L1/L2 or R1/R2 for steady rotation. The crank stick can be selected per game or in a shared physical profile. Celeste Classic and Root Bear reached gameplay with audio on Retroid. The CrankLab companion supplies the runtime separately. [Device checks and native-game limits](docs/checks/2026-11-28-playdate.md).

## 2026-11-28 - Tiger Game.com

**Private combined ARM64 build.** Added Tiger Game.com with its touchscreen, two cartridge slots, offline history, controller profiles and checkpoints. One collection installed 20 games and the original built-in applications on Retroid. The library reads cartridge artwork directly from each game. [Gameplay and preservation checks](docs/checks/2026-11-28-gamecom.md).

## 2026-11-28 - Tiger R-Zone HeadGear

**Private combined ARM64 build.** Added a dedicated platform for R-Zone cartridges, with the original button layout, automatic game previews, controller mapping and checkpoints. Battle Arena Toshinden reached a timed fight on Retroid with captured audio, and its saved LCD frame matched after cold restore. [Device evidence](docs/checks/2026-11-28-rzone.md).

## 2026-11-28 - Tiger LCD and Batman: The Animated Series

**Private combined ARM64 build.** Added a Tiger LCD shelf, the 72-505 device image, offline history and original button layout. Batman imports from its ROM ZIP and can load the optional printed Gotham background separately. Tested gameplay, audio capture, controller and touch input, checkpoint restore and duplicate import on Retroid Pocket Classic. [Device check](docs/checks/2026-11-28-tiger-lcd.md).

## 2026-11-28 - Nintendo Ball hardware support

**Private Retroid build.** Original AC-01 Ball joins the Game & Watch shelf. Import the program and LCD artwork together in one ZIP. Both game modes, touch and physical mappings, sound and saved-state restore reached the Retroid. [Device checks](docs/checks/2026-11-28-ball.md).

## 2026-11-28 - Game & Watch simulator collection

**Private Retroid build.** The Game & Watch shelf accepts individual MADrigal simulators and ZIP collections. Games show their own cabinet artwork and keep their own records. Older packages now accept touch on cabinet switches, alongside physical and virtual controls. The supplied collection added 58 games. [Retroid check](docs/checks/2026-11-28-gamewatch.md).

## 2026-11-28 - Original Tamagotchi

**Private Retroid build.** Added P1 and P2 imports, three-button touch and controller layouts, buzzer audio and automatic pet checkpoints. Pets age between sessions. Each pet can send Android care alerts from its own attention signal. [Device check](docs/checks/2026-11-28-tamagotchi.md).

## 2026-11-28 - Brick Game 96 in 1

**Private Retroid build.** Added the E-23 Plus Mark II with ZIP import, segmented LCD, buzzer, touch and controller mapping, artwork capture and save states. [Device check](docs/checks/2026-11-28-brick-game.md).

## 2026-11-28 - Milton Bradley Microvision

**Private Retroid build.** Added Microvision cartridge import, the rotary paddle and membrane buttons, per-game save states and cover art. Super Blockbuster is installed on the Retroid. [Device check](docs/checks/2026-11-28-microvision.md).

## 2026-11-28 - MakeCode Arcade

**Private Retroid build.** Added offline MakeCode Arcade project import and playback, with cartridge artwork, controller mapping, touch controls and portable game data. Space Destroyer and Memory are installed on the Retroid. [Device checks](engines/makecode/README.md).

## 2026-11-28 - Map controller inputs to the game screen

**Private Retroid build.** Touch games can now keep per-game bindings between physical buttons and positions on the game screen. Both analog sticks support a movable center and adjustable reach. The editor uses the paused game image. Touch-enabled packaged web games accept simultaneous controller and finger contacts. PacMan and 2048 retained their bindings after updating AbyssME in place. [Device checks and screenshots](docs/PROJECT_STATUS.md#controller-touch-zones-2026-11-28-private-retroid-build).

## 2026-11-28 - Tizen Mobile web games

- **Private Retroid build.** Added a Tizen Mobile shelf with widget import, game artwork and portable saves. 2048 restored its board after a cold launch. PacMan reached gameplay with audio. [Device checks and screenshots](docs/PROJECT_STATUS.md#tizen-mobile-web-games-on-retroid-2026-11-28-private-build).

## 2026-11-28 - Split phone keypad

- **Private Retroid build.** Added a portrait touch layout with a number pad beside eight directions, Fire and soft keys. The D-pad can sit under either thumb, with handedness saved per game or in a shared touch profile. [Screenshots and device check](docs/PROJECT_STATUS.md#split-phone-keypad-2026-11-28-private-retroid-build).

## 2026-11-28 - DoJa / i-mode

- **Private Retroid build.** Added a DoJa shelf, JAM/JAR import, 2D graphics, keypad input, MLD music and persistent scratchpads. Original copies of 1942 Clone for i-mode and Treasure Getter reached gameplay. [Device results and screenshots](docs/PROJECT_STATUS.md#doja--i-mode-on-retroid-2026-11-28-private-build).

## 2026-11-28 - J-SKY

- **Private Retroid build.** Added a J-SKY library tab, J-PHONE key mapping, Sharp sprite drawing and Yamaha SMAF playback. The author’s sprite game and separate audio example run on the handheld. [Device results and screenshots](docs/PROJECT_STATUS.md#j-sky-on-retroid-2026-11-28-private-build).

## 2026-11-28 - Optional in-game toolbar

- **Private Retroid build.** Added an optional compact toolbar for opening the full phone keypad, saving a screenshot and accessing game options. The setting is available per game and in shared touch profiles. [Device checks and screenshots](docs/PROJECT_STATUS.md#compact-game-toolbar-2026-11-28-private-retroid-build).

## 2026-11-27 - Asphalt 3 cold-launch check

The N-Gage edition of Asphalt 3 still showed a blank play area one minute after a fresh launch on the private Retroid build. The host menu responded. [Device check](docs/PROJECT_STATUS.md#asphalt-3-cold-launch-2026-11-27-private-retroid-build).

## 2026-11-27 - On-demand game information

The private Retroid build displays online game cards on request. Players see their local game details immediately, a waiting indicator during lookup, and a retry button after a timeout. The new private APK reaches the shared archive over public HTTPS. When a source describes gameplay, the paragraph can highlight a detail about playing the game. Credits and dates appear in their own fields. Previously fetched cards remain readable offline and open at the description on a handheld. Games with multiple ports can show a separate sourced detail for the selected edition. The public server now also looks up Mophun filename titles in a platform-specific catalog when Wikidata has no matching edition. Approximate title and publisher matching, plus platform evidence from the linked article, resolved the earlier Boulder Dash and Tower Bloxx misses on Retroid. [Availability and Retroid checks](docs/PROJECT_STATUS.md#on-demand-game-cards-2026-11-27-private-retroid-build).

## 2026-11-27 - Offline platform history cards

Added the Gallery design to the private combined build. Long-press a platform or press X on its tile to read about the device in the app's language. The 32 cards include the original archive texts, illustrations, hardware facts and credits. [Retroid screenshots and checks](docs/PROJECT_STATUS.md#platform-history-gallery-2026-11-27-private-retroid-build).

## 2026-11-27 - Shared in-game FPS counter

The private combined build adds an optional FPS readout to the in-game Display menu across all 32 platform shelves. Each game remembers its setting. The counter follows the engine's delivered frames and excludes interpolated frames where interpolation is enabled. [Retroid checks and measurement details](docs/PROJECT_STATUS.md#in-game-fps-counter-2026-11-27-private-retroid-build).

## 2026-11-27 - AMOLED visual style

Added a selectable true-black dark palette and matching light palette. Verified selection, focus and persistence on the owner's Retroid. [Private build and device checks](docs/PROJECT_STATUS.md#amoled-palette-2026-11-27-private-retroid-build).

## 2026-11-27 - Symbian SIS uninstall compatibility

**Unreleased source.** Fixed uninstall rejection for supported cleanup records and added specific diagnostics for unresolved paths. Verified Xump removal and reinstall on a copied Nokia N95 system on Retroid. [Device checks and limits](docs/PROJECT_STATUS.md#symbian-package-removal-updated-2026-12-01).

## 2026-11-22 - Retroid owner test library

Added 53 freeware and homebrew game entries to the owner's Retroid for hands-on testing. [Sample launches and preservation checks](docs/PROJECT_STATUS.md#retroid-owner-game-library-2026-11-22).

## 2026-11-22 - Private phone test build

Prepared the complete 32-platform ARM64 APK for owner testing with the Beta 1 host fixes. [Build identity and verification](docs/PROJECT_STATUS.md#private-phone-test-apk-2026-11-22).

## 2026-11-22 - 0.8.0 Beta 1 released

**Released.** The ARM64 edition packages 24 platform shelves and their shared launcher. Games and system files can be added from an empty shelf. The separate 32-bit edition retains Java ME and Mophun. The build also removes the desktop Enyo Java applet, updates SDL USB receiver registration and preserves Nokia Asha text styles. [Platform list](docs/releases/v0.8.0-beta.1.md) · [Signed release checks](docs/releases/v0.8.0-beta.1-checks.md).

## 2026-11-22 - Watara CPU replacement and Thumby system files

**Unreleased source and private Retroid build.** Watara uses an MIT-licensed 65C02 and opens existing checkpoints. The original Thumby accepts user-supplied firmware and builds its flash filesystem from source. WIPI packages font and Rust dependency notices. The iPhone OS build verifies guest libraries and fonts against upstream. Fixed the ARMv7 guest keypad release lint failure. [Tests and permission requests](docs/checks/2026-11-22-license-remediation.md).

## 2026-11-22 - Platform distribution review

Reviewed components present in the private ARM64 APK for the 0.8.0 Beta 1 release decision. [Findings for the individual engines, bundled firmware and fonts](docs/checks/2026-11-22-platform-distribution.md).

## 2026-11-22 - Empty platform setup

**Unreleased source and private ARM64 build.** Added a checkbox to reveal empty platforms and open their setup directly from the launcher. The setup lists model-specific system files and reuses the existing importers. The handheld document picker now accepts several files in one selection. [Retroid checks](docs/checks/2026-11-22-empty-platforms.md).

## 2026-11-22 - ESPboy Little Game Engine

**Unreleased source and private ARM64 build.** Added an ESPboy platform tile using a photograph of the hardware, offline LGE execution, game and ZIP import, embedded icons, audio, physical and touch controls, and portable game saves. [Retroid results](docs/checks/2026-11-22-espboy.md).

## 2026-11-22 - Thumby Color

**Unreleased source and private ARM64 build.** Added the Color launcher tile and game shelf, offline Tiny Game Engine, four-channel sound, Color button mapping and portable per-game saves. FroggyRoad and BustAThumb ran on Retroid. [Device results](docs/checks/2026-11-22-thumby-color.md).

## 2026-11-22 - Original Thumby

**Unreleased source and private ARM64 build.** Added the Thumby shelf and device sticker, offline MicroPython runtime, script and ZIP import, arcade artwork, shared D-pad and B/A mapping, and per-game flash saves. Three catalog games ran on Retroid. [Device checks](docs/checks/2026-11-22-thumby.md).

## 2026-11-22 - Epoch Game Pocket Computer

**Unreleased source and private ARM64 build.** Added a dedicated platform sticker and tab, automatic firmware and cartridge import, four numbered action buttons, shared controller profiles and per-game checkpoints. The Retroid check covered the built-in puzzle, an external homebrew cartridge and retail Astro Bomber. Astro Bomber reached level 1 with touch and controller input, digital audio and cold checkpoint restoration. [Device check](docs/checks/2026-11-22-epoch.md).

## 2026-11-22 - Hartung Game Master

**Unreleased source and private ARM64 build.** Added a Game Master library, device sticker, MCU firmware and cartridge import, two-button controller mapping and per-game save states. The existing Retroid installation retained its 74 managed cards and gained 18 cartridges plus the BIOS. Hyper Space audio remains unconfirmed. [Device check](docs/checks/2026-11-22-hartung.md).

## 2026-11-22 - Pokitto

**Unreleased source and private ARM64 build.** Added the Pokitto sticker, library tab, BIN and POP import, bundled SD files, writable storage and native controls. On Retroid, MicroCity restored a saved city and Galaxy Fighter played stage one with audio. [Device check](docs/checks/2026-11-22-pokitto.md).

## 2026-11-22 - Gamebuino Classic

**Unreleased source and private ARM64 build.** Added the Classic platform tile and library tab, HEX and ZIP import, D-pad and A/B/C mapping, SD image mounting and per-game EEPROM. Bomber produced gameplay audio on Retroid and the Gamebuino CHIP-8 player loaded BRIX from SD. [Device verification](docs/checks/2026-11-22-gamebuino.md).

## 2026-11-21 - Arduboy and Arduboy FX

**Unreleased source and private ARM64 build.** Added the Arduboy / FX platform, HEX and FX package import, package screenshots, D-pad and A/B mapping, per-game storage and save states. ArduGolf and Dazzle Dash reached gameplay on the Retroid Pocket Classic. [Device verification](docs/checks/2026-11-21-arduboy.md).

## 2026-11-21 - Maker handheld integration priorities

**Roadmap and standalone research.** Arduboy / FX, Gamebuino Classic and Pokitto move ahead of Hartung Game Master after core and game checks. The review covers twelve ecosystems, including native PicoSystem firmware and both Thumby generations. [Candidate matrix and test evidence](docs/checks/2026-11-21-maker-handhelds.md).

## 2026-11-21 - Early iPhone OS games in the combined Android build

**Unreleased source and private ARM64 build.** The platform grid and library gained iPhone OS, IPA installation and original game icons. Games share the display settings, controller mapper and backup flow. In Castle Smasher 2.01 the Retroid fired the catapult with direct touch and a remapped controller button. [Device check](docs/checks/2026-11-21-iphone.md).

## 2026-11-21 - Native button layouts for handheld games

**Unreleased source and private Retroid build.** Console touch controls and physical mapping now use the device's face letters or symbols. GP32 exposes L/R, Dingoo exposes X/Y, and Gizmondo exposes its playback, shoulder and five piano keys. Pocket PC adds four application buttons and Cybiko adds Del, Ins, F1 and F2. Per-game editing and shared profiles support platform touch assignments. WIPI/SKVM adds Call, Clear and End alongside the numeric keypad. [Coverage and verification](docs/checks/2026-11-21-platform-controls.md).

## 2026-11-21 - Gizmondo and Carmageddon on Retroid

Added a Gizmondo library tab, card artwork, SD and flash storage, console button mapping and a private ARM64 PocketHLE Reborn host. Fixed silent playback in games whose WinMM mixer polls a ring buffer the same size as the previous Android read. Carmageddon beta reached racing with captured sound. [Device checks](docs/checks/2026-11-21-gizmondo.md).

## 2026-11-21 - Pocket PC and Age of Empires on Retroid

Added optional native ARM Pocket PC support, CAB and ZIP installation, per-game program selection, stylus and controller input, and FMOD CE tracker and sample playback. Age of Empires reached a random map and restored an in-game save in the private combined build. [Device check and executable details](docs/checks/2026-11-21-pocketpc.md).

## 2026-11-21 - Atari Portfolio on Retroid

Added an optional Atari Portfolio library and DIP-DOS runtime with firmware import, keyboard and controller input, writable game storage and save states. Bomber, Dozen and Cribbage ran in the private Retroid build. [Device checks](docs/checks/2026-11-21-portfolio.md).

## 2026-11-21 - Firefox OS and KaiOS packaged games

Added two library platforms with ZIP import, manifest artwork, per-game storage, shared display and controller settings, and KaiOS soft keys. Updated the private combined Retroid build in place. [Device results](docs/checks/2026-11-21-b2g.md).

## 2026-11-21 - Palm webOS web games on Retroid

Added an optional Palm webOS library with IPK and ZIP import, package artwork, per-game screen size, Mojo and Enyo 1 web game hosting, shared display and controller settings, and portable localStorage saves. The existing combined Retroid installation was updated in place. [Private build verification](docs/checks/2026-11-21-webos.md).

## 2026-11-21 - MediaTek MRE on Retroid

Added an optional ARM64 MediaTek MRE engine with VXP and ZIP import, a platform tile, game previews, shared controls and display settings, per-game data, checkpoints and library backup. Crossfire and Flappy Bird reached gameplay in the private combined build. [Verification](docs/checks/2026-11-21-mre.md).

## 2026-11-21 - Palm OS on Retroid

**Public source, private ARM64 test APK.** Added the Palm OS tile, a ROM and PRC/PDB game library, an offline in-app runtime, stylus and controller input, DragonBall PWM audio and per-game Palm sessions. Verified a purchase in Space Trader after a cold restart using the m515 ROM. A follow-up with a complete Tungsten E2 firmware pair verified Bejeweled gameplay, PCM audio and cold restore on Palm OS 5.4 using the same APK. The Retroid startup comparison found little change when bypassing Android frame presentation. The private combined APK now runs Palm OS 5 through native uARM. Bejeweled opened in about five seconds from Android, restored an existing WebView session, and saved subsequent progress. Palm OS 4 retains its existing runtime. [Checks and current limits](docs/checks/2026-11-21-palm.md).

## 2026-11-21 - TimeTop GameKing and GameKing 3

**Public source, private ARM64 test APK.** Added the GameKing platform tile and tab, automatic model and firmware selection, per-game states and the shared graphics and controller settings. Opening a BIOS card plays its built-in software. The Retroid folder scan added 21 cartridges and both firmware files. Nine device tests passed, including navigation and an isolated backup/restore. [Verification](docs/checks/2026-11-21-gameking.md).

## 2026-11-21 - Indexed handheld game cards

- Fixed duplicate cards when the folder scanner and an Android file manager opened the same document using different URI encodings or folder grants. Existing games, saves and document permissions are preserved. [Retroid library check](docs/checks/2026-11-21-gamate.md#supplied-retail-collection).

## 2026-11-21 - Gamate retail cartridge checks

- Improved library previews by waiting for the game to take over from the BIOS. The 4-in-1 card now shows its game selector.
- Indexed 58 retail games on Retroid, checked all 58 with both BIOS variants on the host, and reached gameplay in Mini Golf, Cube Up and Galaxy Invaders on the handheld. [Measurements and screenshots](docs/checks/2026-11-21-gamate.md#supplied-retail-collection).

## 2026-11-21 - Bit Corporation Gamate

- Added the Gamate launcher tile and tab, cartridge and BIOS import, shared controller and display settings, audio and per-game save states to the optional ARM64 test build.
- On Retroid Classic, XGomoku accepted touch moves and restored a saved board. X-T-Rex responded to a controller jump. Both produced recorded gameplay audio. [Device results](docs/checks/2026-11-21-gamate.md).

## 2026-11-21 - Nokia game and phone keypads

- Added guest-controlled phone and game keypads to the private Asha build, including layout changes, key repeats, canvas sizing and visibility callbacks. Checked the GameCanvas and CustomItem input paths, switching to Gboard and firing in TouchMare on Retroid Classic. [Device results](docs/checks/2026-11-21-asha.md#game-and-phone-keypads).

## 2026-11-21 - Nokia system keyboard visibility

- Asha MIDlets can query the docked Android keyboard's overlap with the game and receive show/hide callbacks. Verified that a guest kept its Save button accessible during text entry on the private Retroid build. [Device results](docs/checks/2026-11-21-asha.md#system-keyboard-visibility).

## 2026-11-21 - Nokia canvas text entry

- Added Nokia `TextEditor` input to the optional Asha build. A guest can edit text directly on the game canvas and receive changes from the Android keyboard. Verified entry, save and return to canvas input on Retroid Classic. [Checks and screenshots](docs/checks/2026-11-21-asha.md#canvas-text-entry).

## 2026-11-21 - Nokia double-tap and pinch in Java ME

- Added double-tap recognition and two-finger pinches to the optional Asha build. Games can read pinch distance, center and movement in canvas coordinates. Verified both gestures with a diagnostic MIDlet on Retroid and checked ordinary controls in TouchMare. [Device results](docs/checks/2026-11-21-asha.md#double-tap-and-pinch).

## 2026-11-21 - Asha 501 game menus and phone keypad

- Added an Asha 501 phone preset, guest Back commands and keypad-command visibility. Fixed a guest softkey menu focus change that could return to the starting screen. Verified a complete Bubblet round and retained score on Retroid. [Checks and screenshots](docs/checks/2026-11-21-asha.md#asha-501-and-bubblet-105).

## 2026-11-21 - Nokia full-touch gestures in Java ME

- Added Nokia gesture zones, an Asha 311 phone preset and optional D-pad/OK gesture controls in the private Retroid debug build. Fixed a guest Thread method conflict on entry to TouchMare battles and a MIDP rendering crash when another game thread removed layers during a frame. [Device checks and remaining APIs](docs/checks/2026-11-21-asha.md).

## 2026-11-21 - Flash Lite

- Added a Flash Lite tile and tab, raw SWF and ZIP import, relative level loading and per-game SharedObject saves to the optional debug build.
- Verified two original phone games on Retroid Classic. The private build uses the existing handheld controller, touch and graphics settings. [Device evidence and compatibility limits](docs/checks/2026-11-21-flash-lite.md).

## 2026-11-20 - Cybiko Classic v1 / Xtreme and handheld library artwork

- Added an optional Cybiko platform with per-game model choice, boot ROM and CyOS import, a guest keyboard, shared controller and graphics settings, audio and portable game volumes.
- Added automatic library art from WIPI carrier packages, GP32 FXE headers, P/ECE applications and CyOS archives. Handheld ZIPs can supply covers and icons. Bare cartridges can acquire a runtime preview.
- The combined ARM64 build was installed privately on Retroid. [Verification, firmware compatibility and screenshots](docs/checks/2026-11-20-cybiko.md).

## 2026-11-20 - Mega Duck / Cougar Boy (private Retroid build)

- Added a Mega Duck tile and library tab, cartridge and ZIP import, folder discovery, shared graphics and controller settings, 48 kHz stereo playback and portable per-game checkpoints.
- Fixed intermittent blank starts in Magic Maze. All 23 intact cartridges in the supplied collection produced changing video and audio in scripted core runs. [Retroid and collection checks](docs/checks/2026-11-20-megaduck.md).

## 2026-11-20 - Watara Supervision with stereo sound (local Retroid build)

- Added the Supervision platform tile and library tab with cartridge and ZIP import, 44.1 kHz game audio, shared controller and graphics profiles, save states and library backup. Crystball and Challenger Tank reached gameplay with captured audio on Retroid Classic. [Device check](docs/checks/2026-11-20-supervision.md).

## 2026-11-20 - Handheld library imports, backup and wider tabs (local Retroid build)

- Added portable backup and selective restoration for WIPI/SKVM, Dingoo, Gemei, P/ECE and GP32. Folder discovery and Android file opening recognize their packages.
- Added ZIP import with companion assets for Dingoo and Gemei, and on-device preparation of P/ECE firmware from the original updater. Platform tabs now scroll at a readable width. [Retroid checks](docs/checks/2026-11-20-platform-lifecycle.md).

## 2026-11-20 - Retroid library recovery and platform audit (local device)

- Restored Java ME, Mophun, WIPI games and two virtual phones in the single combined installation. Fixed the first visit to Display and Controls when a game has no saved profile. Verified both pages on fresh Mophun cards and installed the updated APK over all nine populated platform libraries. [Inventory, setup and outstanding work](docs/checks/2026-11-20-platform-lifecycle.md).

## 2026-11-20 - GamePark GP32 (local ARM64 debug build)

- Added the GP32 launcher sticker and library tab with BIOS, FXE, FPK, SmartMedia and ZIP import. GP32 uses the common controller mapper, touch deck and graphics settings, with per-game save states and writable cards.
- Verified Tomak and GP Fight in gameplay on Retroid with audio and cold state restoration. Recovered the GP Fight card from the supplied archives. [Device results](docs/checks/2026-11-20-gp32.md).

## 2026-11-20 - Aquaplus P/ECE (local ARM64 debug build)

- Added the P/ECE launcher sticker, library tab, flash image and game import. Game packages can include graphics, music and other files named by their PFS manifest. The library keeps separate flash saves for each card.
- Played P.K.O. on Retroid with sound and the shared touch and controller settings. Confirmed guest flash writes survive a cold restart. [Device check](docs/checks/2026-11-20-piece.md).

## 2026-11-20 - Native Dingoo and Gemei games (local ARM64 debug build)

- Open Dingoo A320 and Gemei A330 from their own platform stickers and library tabs. Import native packages, keep favorites and covers, and use the shared display, touch and controller settings.
- Ran Digger and 7 Days Salvation on Retroid Pocket Classic with gameplay and recorded audio. Save state and Load state restored both games after a cold restart. Two Gemei homebrew titles displayed black on Android and on the upstream desktop emulator. [Device results and open checks](docs/checks/2026-11-20-dingoo-gemei.md).

## 2026-11-20 - Platform launcher, device stickers and WIPI library (local)

- Open a platform’s library from the top-level device grid. Each sticker has a platform label and grows slightly with an accent glow when focused. Back returns to the grid, where the header offers search across games, import, social and the library menu. Disable **Show platform launcher** to resume the last library tab. [Retroid screenshot](docs/checks/2026-11-20-platform-launcher.png).
- Added 72 hardware stickers for current and planned platforms. Five are Android resources. The other 67 have individual files in the [roadmap artwork catalog](design-concepts/platform-stickers/README.md).
- In the opt-in WIPI / SKVM build, add carrier ZIPs to the library, then launch, rename, favorite or configure games from their cards. Verified import of Inotia and Metal Slug and launch of Inotia from the library on Retroid Classic.

## 2026-11-20 - WIPI and SKVM commercial game checks (local ARM64 debug build)

- Connected the WIPI/SKVM host to the shared graphics, touch and physical-controller profiles, in-game menu and settings preview. Back opens the game menu.
- Fixed import of carrier ZIPs with legacy Korean directory names and restored audio after output-route changes. The host supplies a MIDI sound bank.
- Reached the village in Inotia and the first combat stage in Metal Slug on Retroid Pocket Classic, recorded audio, exercised touch and controller events, and checked saved display and input settings. [Results and remaining coverage](docs/checks/2026-11-20-wipi-games.md).

## 2026-11-20 - First WIPI / SKVM games in the local Android host

- Open a carrier ZIP from AbyssME settings in the optional ARM64 debug build. The app displays the guest's 240 × 320 framebuffer and forwards keypad events to the wie core.
- Verified KTF Heart Catch and a small SKVM program on Retroid Classic. Both responded to input after launch and relaunch. [Device results and remaining coverage](docs/PROJECT_STATUS.md#wipi-and-skvm-2026-11-20-local-arm64-debug-build).

## 2026-11-20 - Game area calibration (local)

- Draw the visible portion of the screen or enter its exact size and position in pixels. Portrait and landscape each retain a separate calibration for gameplay.
- Verified editor persistence, reset and the resulting screen bounds on Retroid Classic. [Device checks and limits](docs/PROJECT_STATUS.md#game-area-calibration-2026-11-20-local-debug-build).

## 2026-11-20 - 0.8.0 Beta 1 release candidate

- Move installed games, saves and virtual phones between internal and removable app storage under Settings → Library.
- Choose the menu orientation and portrait bottom margin under Settings → Appearance / Layout. Games retain their own display settings.
- [Device verification](docs/PROJECT_STATUS.md).

Fixed the private/cache path change found during local migration testing. An ARM64 Retroid debug check read and updated legacy Java ME files on SD and reopened them after returning to internal storage. [Candidate checks and limits](docs/checks/2026-11-20-storage-layout.md).

## 2026-11-16 - Supplied Gold Rush / V-Rally 2 Follow-up

- Verify both newly supplied games reach gameplay on signed ARM64 Beta 10;
  pass isolated debug lifecycle checks with generated input.
- Confirm V-Rally 2 MIDI effects in an extended race and in a signed-APK audio
  capture. This Gold Rush build has no sound API imports; no emulator audio
  failure was demonstrated for its silence.
- No new runtime change or beta. Full playthroughs, ARMv7 repetition and V-Rally
  add-on packs remain outside this check.
  [Evidence and limits](docs/checks/2026-11-16-goldrush-vrally.md).

## 2026-11-16 - Dual Beta 10 Released

- Add independent global/named physical-controller profiles, game assignments,
  overrides and backup support; preserve legacy imported physical bindings.
- Enable Mophun sound for all games, add BEEP/vBeep synthesis and PCM lifecycle,
  and pace guest execution with an approximate SDK-calibrated phone budget.
- Publish both signed code-324 APKs and matching source/checksum assets. Each
  target passes 439 JVM checks; focused Android and supplied-game checks,
  signed upgrades and public download hashes are recorded in the release report.
- Update website labels and guide links; verify ten localized pages and both
  complete APK downloads. Return Retroid to ARM64 and remove temporary packages.
- Confirm bounded T610 Boulder Dash/Lemtris gameplay/tutorial and captured audio;
  repeat Deep Abyss 1.1/1.4 lifecycle checks. Older T300 Boulder remains
  unaccepted; V-Rally 2 and 1849 Gold Rush were untested at publication
  (see the subsequent supplied-file follow-up above).
  [Release verification](docs/releases/v0.7.0-beta.10-checks.md) ·
  [Implementation and limits](docs/checks/2026-11-16-physical-profiles-mophun.md).

## 2026-11-15 - Dual Beta 9 Released

- Add four right-stick directions and four diagonals to the physical mapper,
  including Identify, explicit Unbound and saved per-game bindings.
- Decode device-reported Z/RZ or RX/RY axes in Java ME, Mophun and Symbian/N-Gage.
  Preserve existing profiles, R3, triggers and held-key ownership.
- Publish signed ARM64 and ARMv7 APKs, code 323. Each optimized target passes
  439 JVM tests and 24 focused Android checks, with the ARMv7 UI-dialog retry
  recorded. Physical dual-stick testing remains pending.
- Verify all six asset digests and complete public APK/checksum downloads;
  update website release labels and verify both download routes.
- Add a silent 23-second real-device demo using virtual joystick input; restore
  temporary game settings/saves and remove test fixtures afterward.
  [Release checks](docs/releases/v0.7.0-beta.9-checks.md) ·
  [Video](screenshots/releases/v0.7.0-beta.9/README.md).

## 2026-11-15 - Dual Beta 8 Released

- Publish ARM64 combined and ARMv7 Java/Mophun APKs, code 322.
- Keep M3G output to MIDP Graphics opaque, fixing Lara's black/striped appearance
  and old text showing through her model in Tomb Raider: Underworld 1.7.1.
- Preserve fragment-alpha blending and RGBA Image2D targets. Pass 88 Retroid
  renderer checks and a bounded first-room movement check.
- Show the original guest exception behind startup reflection wrappers.
  Diagnose the supplied Crash Titans 1.3.7 as inconsistent code/resource data;
  reproduce the same reader failure on host Java without the emulator.
  A follow-up recheck confirms valid ZIP CRCs and the same failure using original
  classes directly from the supplied JAR; no additional beta is needed for this
  code/resource mismatch.
- Verify 427 JVM tests per optimized target, 88 renderer checks per Retroid ABI,
  signed update preservation and all public APK/checksum downloads.
  [Release checks](docs/releases/v0.7.0-beta.8-checks.md).
  [Evidence and limits](docs/checks/2026-11-15-tomb-underworld.md).

## 2026-11-14 - Crash of the Titans Investigation (Local Check)

- Test the supplied pack's 1.0.1 JAR on signed ARM64 Beta 7: startup, tutorial,
  held-key and Phone-keypad input, combat and restart/continue.
- Reproduce the game's Sound setting switching off after host-menu return;
  re-enabling it restores an active audio player. Capture title/gameplay audio
  without claiming subjective listening acceptance. No runtime change or release.
  [Evidence and limits](docs/checks/2026-11-14-crash-titans.md).

## 2026-11-14 - Dual Beta 7 Released

- Publish ARM64 combined and ARMv7 Java/Mophun APKs, code 321, with independent
  graphics/control defaults, linked profiles, scoped resets and Beta 6 migration.
- Verify 424 JVM tests per optimized target, 85 native ARMv7 checks, signed
  profile UI/serialization, bounded Asphalt xBRZ rendering and readable-file
  preservation across updates. Restore temporary settings and return to ARM64.
- Verify all six asset digests and both public APK/checksum downloads. Preserve
  the existing signing identity and publish matching source bundles.
  [Verification and limits](docs/releases/v0.7.0-beta.7-checks.md).

## 2026-11-14 - Beta 7 Feature Demo (Public Media)

- Add a 40-second signed ARM64 Retroid recording showing independent profile
  catalogs, the graphics editor, an in-game CRT profile switch and a short race.
- Verify that keeping the graphics change preserves the control assignment.
  Restore temporary catalogs, game configuration, saved data and device settings.
- Decode the final silent MP4 and inspect representative frames and captions.
  [Video and capture scope](screenshots/releases/v0.7.0-beta.7/README.md).

## 2026-11-14 - Independent Graphics and Control Profiles (Unreleased Source)

- Separate global defaults, named profiles, per-game assignments and bulk override
  reset for graphics and touch controls. Editing either category leaves the other
  intact. Retain extra buttons and the existing physical-controller editors.
- Extend graphics to built-in xBRZ/CRT, FSR/sharpness, smoothing, interpolation,
  sizing, rotation/orientation and supported capture options. Keep guest resolution,
  renderer compatibility and performance settings per game.
- Split Beta 6 combined profiles while preserving LCD inheritance/exceptions;
  retain other existing graphics as overrides. Back up both independent catalogs.
- Verify a separate Debug build, 419 app JVM tests and 116 targeted Retroid checks.
  This is not a new release or ARMv7/signed-update acceptance.
  [Checks and engine limits](docs/checks/2026-11-14-graphics-profiles.md).

## 2026-11-14 - Beta 6 Feature Demo (Public Media)

- Add a 58-second Retroid recording of named profiles, two extra Gamepad buttons,
  assignment through the UI and Asphalt gameplay on the signed ARM64 Beta 6 app.
- Trim navigation/loading pauses and add English captions; preserve normal speed.
  The video has no audio. Restore temporary demo settings after recording.
- Decode the final MP4 end to end and inspect representative frames.
  [Video and capture scope](screenshots/releases/v0.7.0-beta.6/README.md).

## 2026-11-14 - Dual Beta 6 Released

- Publish signed ARM64 combined and ARMv7 Java/Mophun APKs, version code 320,
  with the linked touch/LCD profiles and extra Gamepad buttons described below.
- Verify both optimized builds, 424 JVM tests per target, native ARMv7 profile/
  input/archive and process checks, Diamond Rush profile/backup/relaunch, and
  Asphalt with saved extra buttons on both final signed APKs.
- Verify signature continuity, readable library-file preservation during updates,
  source bundles and uploaded asset hashes. Retroid returns to ARM64.
  [Release notes](docs/releases/v0.7.0-beta.6.md) ·
  [Checks and limits](docs/releases/v0.7.0-beta.6-checks.md).

## 2026-11-14 - Linked Touch Profiles and Extra Buttons (Public Source, Unreleased)

- Add Global default and named reusable touch/LCD profiles, assignment to individual
  or selected prepared games, per-field override sources/reset, and profile
  creation, duplication, rename and safe deletion. Shared changes apply on reopening
  a game; existing per-game settings remain explicit exceptions on upgrade.
- Extend the touch editor with up to twelve extra Gamepad keys, independent labels,
  size/opacity and portrait/landscape placement. Retain simultaneous input, proper
  releases during layout changes, and reversible editor/game drafts.
- Include profile definitions and assignments in library/phone backup paths;
  preserve destination profiles on ID/name conflicts and preserve explicit null
  overrides. Keep engine compatibility and physical bindings outside shared settings.
- Pass 424 JVM tests and 86 targeted Retroid Android checks; Debug lint has zero
  errors and 807 warnings. This is source and a separate Debug package, not a new
  public APK or signed-upgrade/full-game acceptance.
  [Usage](docs/SHARED_PROFILES.md) · [Verification](docs/checks/2026-11-14-shared-profiles.md).

## 2026-11-13 - Retroid Demo (Public Media)

- Add a silent recording of the signed Beta 5 ARM64 app on Retroid: library
  views, compatibility settings, Deep Abyss gameplay, in-game panels and return
  to the library. Inputs use ADB; this adds no new physical-button, audio or
  full-game acceptance. [Video and capture details](screenshots/releases/v0.7.0-beta.5/README.md).

## 2026-11-13 - 0.7.0 Beta 5 (Released)

- Publish two signed code-319 APKs: combined ARM64 and Java/Mophun-only ARMv7.
  Both retain Android 10+, the official app identity and existing saves.
- Identify the installed distribution in About. Keep the Beta 4 settings fix.
- Verify both builds/ABI guards, 424 JVM tests per target, native ARM32 Retroid
  checks and selected real-game save round trips. Preserve the explicit limits
  for older low-memory phones, full games, physical input and audio listening.
- Verify signed ARM64/ARMv7 switching without uninstalling, all six uploaded
  asset digests and both public APK downloads. Remove the expired FAQ Discord
  invitation; a replacement link/button remains pending.
  [Verification](docs/releases/v0.7.0-beta.5-checks.md).

## 2026-11-12 - 0.7.0 Beta 4 (Released)

- Fix Compatibility settings launching a game instead of opening its editor:
  recognize the library card's standard Android edit action and explicitly
  request editing after first game preparation.
- Publish signed code 318 with matching app sources, unchanged dependency/Symbian
  bundles and SHA-256 checksums; verify uploaded digests and public downloads.
- Verify the reported menu path on the final signed Retroid APK and preserve
  all 329 readable external file hashes across the in-place update.
- Pass two focused Android navigation tests and 424 JVM tests; production guards
  pass and release lint has zero errors / 806 warnings.
  [Verification and limits](docs/releases/v0.7.0-beta.4-checks.md).

## 2026-11-10 - 0.7.0 Beta 3 (Released)

- Publish the combined ARM64 APK, version 0.7.0-beta.3 / 316, with multi-phone
  EKA2L1 transfer/retry, localized recovery, Ocean/Amber styles and Website actions.
- Include matching app/dependency/Symbian sources and SHA-256 checksums. Verify
  all five upload digests and authenticated/public APK/checksum downloads.
- Verify 424 JVM tests, production guards, source restoration and official signing
  continuity. Release lint has zero errors and 806 warnings.
- Upgrade the official Retroid app without uninstalling: preserve 36 game records,
  296 Java/Mophun payload hashes and 7,799 phone files. Verify Beta 2 to Beta 3
  separately on API 30; briefly launch an animated Deep Abyss level on the signed APK.
- Update README/FAQ/transfer guidance and seven issue status summaries; preserve
  original reports and keep their remaining acceptance work open.
- Keep N95 cold startup, broader compatibility and native ARMv7 acceptance open.
  No ARMv7 APK is published. Earlier local checkpoints below retain their original
  test scope; promoted runtime code is now public.
  [Release evidence and limits](docs/releases/v0.7.0-beta.3-checks.md).

## 2026-11-10 - Retroid Candidate Checks (Local Only)

- Install a separate Debug test variant on the Pocket Classic because the
  existing app's certificate differs. Back up the original APK/data; all 8,492
  checked library, phone and settings files remain unchanged.
- Verify Deep Abyss lifecycle/resume/real-save backup, Diamond Rush RMS backup,
  a three-game DocumentsUI journey and seven selected UI regressions on Android 14.
- Complete native N95 / Asphalt 3 installation and observe a moving race through
  LCD Soft / LCD Classic Keep/Resume, Original/Undo and library reopening. This
  leaves full-race and audible/physical-button acceptance open. A separate cold
  native-process launch stays blank/white on Original with a responsive host menu;
  retain this concrete #48 failure for diagnosis.
- Correct test-only window/render synchronization, keyboard-aware picker cancel
  and exact-name document search; retain initial failures, including the SimCity
  replay that generated no saves. A manual 236.016s follow-up restores the
  constructed Townhouse and saved budget with two unchanged RMS files. [Evidence](docs/checks/2026-11-10-retroid.md).
  No production runtime change, source push or APK publication.

## 2026-11-10 - Paired Absorbed Lifecycle Check (Local Only)

- Add an opt-in two-emulator fixture using real game processes, encrypted peer
  transport and synthetic local admission/signaling. Verify live peers before
  deliberate host process death, lease revocation and a fresh session.
- Final isolated run passes one scenario per endpoint in 246.246s / 242.226s;
  both rounds reach paired levels. Retain failed input/environment runs, including
  an emulator-port conflict corrected with separate ports and an isolated ADB server.
- Keep game rendering/input, the observed connection banner, sustained
  synchronization, full matches and physical/live-room acceptance open.
  [Evidence](docs/checks/2026-11-10-paired-real-game.md). No production runtime
  change, public-source push or APK publication.

## 2026-11-10 - SimCity Progress Restore (Local Only)

- Build a Townhouse in Sunny Glen, save through the guest menu, export/import,
  then reopen the same house and saved budget. Two RMS hashes survive unchanged;
  the complete bounded manual/instrumentation scenario passes in 324.174s.
- Add bounded manual gates to the opt-in Java game fixture. Object and budget
  evidence is visually reviewed; repeating tutorial prompts and full-game/device
  limits remain explicit. [Evidence](docs/checks/2026-11-10-simcity-progress.md).
- No production runtime repair, public-source push or APK publication.

## 2026-11-10 - In-place Debug Update Check (Local Only)

- Add an opt-in seed/verify/cleanup fixture across installation with `adb install -r`.
  Three Java/Mophun entries, 19 file hashes, catalog metadata and remembered
  navigation/settings survive replacement by the combined candidate.
- Seed/verify pass in 3.434s/2.997s. Correct transitional screenshot capture by
  waiting for the expected bound row and UI idle. No production runtime repair.
- The baseline combines Beta 2 runtime sources with current Linux build plumbing;
  both APKs share a local Debug key and version code. This is not signed-release
  upgrade acceptance. [Evidence](docs/checks/2026-11-10-in-place-upgrade.md).

## 2026-11-10 - Mixed-library DocumentsUI Check (Local Only)

- Add an opt-in whole-library transfer journey through actual Android document
  pickers, using two Java games, one Mophun game and synthetic save sentinels.
- Verify cancellation/retry, activity recreation, profiles/favorites/history,
  shared-file conflicts, duplicate rejection with newer destination saves and
  recovery after a deliberately corrupted archive. One scenario passes in 22.335s.
- Preserve earlier test-input failures and their corrections in the
  [evidence record](docs/checks/2026-11-10-library-journey.md). No production runtime
  change, physical-device acceptance, source push or APK publication.

## 2026-11-10 - Real-game Save and Backup Checks (Local Only)

- Add isolated opt-in Java/Mophun archive round trips using real game-generated
  saves, production checksum validation/import, byte preservation, duplicate
  rejection and fresh launch. Recompile Java DEX on restore and retain profiles.
- Deep Abyss 1.4 recognizes its nonempty restored resume save and returns to
  Level 1 gameplay. Diamond Rush preserves four RMS files and starts a level;
  its New game menu does not prove loaded progress. SimCity's confirmed menu
  save generates two RMS files that survive export/import and reopen the saved
  district/tutorial.
- Retain failed empty-save attempts and corrected guest-input sequences in the
  [evidence record](docs/checks/2026-11-10-real-game-backups.md). Update #13 without
  closing broader compatibility work. No production runtime repair, public source
  push, APK publication, physical-device or complete-game acceptance.

## 2026-11-10 - Real-game Emulator Checks (Local Only)

- Continue without the handheld using exact private Java/Mophun samples. Record
  launch/menu/level observations separately from complete-game acceptance.
- Add an isolated Mophun lifecycle test for pause/resume, save-preserving reimport
  and fresh activity launch. Deep Abyss 1.4 preserves two generated save files;
  the 1.1 run creates none and does not establish persistence.
- Make Java input injection explicit and checked. Make N95 fixture startup fail
  if its separate game process disappears after preparation; native startup on
  this x86_64 emulator encounters unsupported ARM translation instructions.
- [Evidence and boundaries](docs/checks/2026-11-10-real-games.md). No production
  runtime change, physical-device acceptance, public source push or APK publication.

## 2026-11-10 - Combined Functionality Candidate (Local Only)

- Assemble combined Debug/test and optimized unsigned Release after the approved
  functionality sequence. Production payload guards and seven final Android
  library/queue regressions pass. Correct only indentation in capability checks;
  combined lint remains zero errors and 804 warnings.
- Retain separate combined/ARMv7 artifacts and evidence; no publication or
  production signing. [Handoff](docs/checks/2026-11-10-functionality-candidate.md)
  identifies the pending valid Discord destination, handheld ADB authorization
  and the subsequent real-game/device matrix. No real-game acceptance is claimed.

## 2026-11-10 - Adaptive ARMv7 Build Target (Local Only)

- Add `-Parmv7=true`: one adaptive Java/Mophun APK, no Symbian, Android 10+,
  explicit artifact names and incompatible-mode rejection. Add the optional
  ARMv7 target to the existing manual server workflow.
- Hide unavailable library tabs and preserve their remembered state. Verify
  ELF32/ARM payloads and prohibit the Debug multiplayer probe in Release.
- Debug/test and optimized unsigned Release assemble; 70 selected Android cases
  pass after correcting CPU-reference and MIDI-timing fixtures. 419 app JVM tests
  pass; ARMv7 lint has zero errors and 1300 warnings in its broader test scope.
  [Evidence and failure history](docs/checks/2026-11-10-armv7-target.md).
- Physical ARMv7, real games, signed upgrades and publication remain unverified.

## 2026-11-10 - Java Multiplayer Lifecycle Check (Local Only)

- Verify the existing Java multiplayer lifecycle using synthetic room partners
  and a separate Debug game process: preparation/start, encrypted data exchange,
  process death, disconnect/cancel, room return and fresh preparation.
- All 52 selected Android cases pass. No production repair was needed in this
  checkpoint. [Evidence](docs/checks/2026-11-10-multiplayer-lifecycle.md) separates
  emulator protocol checks from live accounts, different networks and real games.

## 2026-11-10 - Ocean and Amber Styles (Local Only)

- Add two coordinated built-in styles, each with light/dark colors and names in
  eight languages. Preserve artwork, guest pixels and existing styles.
- Expose selected style as a checked radio choice for accessibility independently
  of focus; retain scrolling for compact displays.
- Eleven targeted Android checks pass, including contrast, focus states and
  appearance propagation; inspect light/dark captures. Correct one obsolete
  English-only resource assertion. Lint remains zero errors and 804 warnings.
  [Evidence and limits](docs/checks/2026-11-10-built-in-palettes.md).

## 2026-11-10 - Library Import and Backup Recovery Text (Local Only)

- Localize Java/Mophun scan, import and backup recovery in the eight supported
  languages. Preserve technical causes, file names and stored identities.
- Retain full folder-access recovery text across recreation; show localized
  cancellation, settings and shared-file summaries.
- Combined Debug/test APKs build; 38 targeted Android cases pass after correcting
  one obsolete English-only assertion. The behavioral checkpoint has 424 passing
  JVM tests; final lint remains zero errors and 804 warnings.
- [Checks and limits](docs/checks/2026-11-10-library-transfer-messages.md): synthetic
  files and emulator only; native-speaker/device review and real-game testing
  remain open. No publication or release change.

## 2026-11-10 - Multi-Phone Transfer and Website Action (Local Only)

- Add multi-phone EKA2L1 selection, a retained source snapshot and queue,
  cancellation and retry of unfinished copies/indexing. Completed phones are
  skipped, preserving newer destination saves and the active phone selection.
- Render retained known failures in the current language. Add a localized
  Website action in About/Help and guarded external-link handling. The official
  Discord invitation has expired; its replacement remains pending.
- Combined Debug/test APKs assemble; 10 standalone queue checks, 424 JVM tests
  and 39 targeted Android checks pass. Lint has zero errors and 804 warnings.
  One test helper confused a dialog title with its button; the corrected scenario
  passes on rerun. [Detailed evidence](docs/checks/2026-11-10-phone-transfer-queue.md).
- The checks use synthetic transfer data and an API 30 emulator. Physical handheld
  authorization is pending; no real-game or complete-collection acceptance is
  claimed. No source publication, release asset or GitHub Actions change.
- Record the approved functionality-first sequence; local builds are explicitly
  permitted for this session, without changing the default server workflow.

## 2026-11-10 - Documentation and Issue Reconciliation (Documentation Only)

- Reconcile the 33 reviewed issues with released implementation, remaining
  acceptance and deferred research; preserve original reports and dated evidence.
  Close #39 for the whole-phone transfer accepted by its reporter on November 4;
  retain broader collection migration in #49 and standalone Drive E limitations.
- Correct obsolete APK download/build instructions, historical test-count claims,
  multiplayer availability and the former two-edition ARMv7 proposal. Classify
  #52 as an untriaged launch bug; no game fix is claimed.
- Add a maintained [issue-status index](docs/ISSUE_STATUS.md). Live release metadata
  was rechecked; APK bytes, signing, builds, device/game tests and online services
  were not revalidated. No runtime, release asset or GitHub Actions change.

## 2026-11-02 - Server Build Migration (Public Source, Infrastructure)

- Move heavy Android compilation to a manually invoked, isolated Linux builder.
  SDK, native outputs and Gradle caches stay on the server; verified APKs,
  reports and R8 crash mappings are retrieved to the project drive. Signing
  keys stay local and certificate continuity is checked before accepting output.
- Fix Windows-to-Linux source restoration (executable permissions and line
  endings) and incremental peer-notice packaging without deleting native caches.
- Verify the combined Java/Mophun/Symbian build, production-payload guards,
  424 JVM tests, six source-restoration tests and three configuration guards.
  A second warm run passes; the first full Gradle build took 32m 43s, later
  warm Gradle runs took 30s and 20s, excluding setup/guard overhead.
- This does not replace the published Beta 2 APK, enable GitHub Actions or
  establish device compatibility. Retroid was reserved and untouched; existing
  shared Windows caches were not deleted.
  [Workflow](docs/REMOTE_BUILDS.md), [verification](docs/checks/2026-11-02-remote-build.md).

## 2026-11-02 - 0.7.0 Beta 2 Published (Released)

- Publish one adaptive signed ARM64 APK, version `0.7.0-beta.2`, code 315.
  Includes all maintenance work below since Beta 1 Revision 1: Java conversion,
  uncommon sizes and center-button fixes; Symbian native modes, sensors, pause,
  file/memory safety; EKA2L1 phone import, transfer retries and launch recovery.
- Fresh release assembly, payload guards and 424 JVM tests pass. Release lint:
  zero errors, 803 warnings. Signature matches the prior official app. All five
  uploaded asset sizes/digests and public APK/checksum downloads match staging.
- Retroid was reserved for another project at the owner's request. No final
  signed Beta 2 installation or smoke test was performed; earlier Debug sample
  and workflow results remain dated device evidence. Known Symbian rendering,
  touch/tilt and N95/Asphalt issues remain, with no universal widescreen claim.
- Publish matching app source and verified unchanged dependency/Symbian sources;
  preserve earlier releases, tags and APKs. GitHub Actions remains disabled.
  [Release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.7.0-beta.2),
  [notes](docs/releases/v0.7.0-beta.2.md),
  [verification](docs/releases/v0.7.0-beta.2-checks.md).

The following development entries retain their original pre-release availability
and test dates. Their code through `42a94d08` is now included in Beta 2; this does
not turn their limited observations into complete-game acceptance.

## 2026-11-02 - Representative Game Sample and Shared Repairs (Public Source, Unreleased)

- Recognize explicit uncommon Java screen dimensions without treating arbitrary
  artwork sizes as display settings. Preserve manual custom-size support.
- Make the physical D-pad center key use Java Fire by default; preserve custom
  mappings and disabled bindings.
- Normalize legacy boolean returns during Java conversion and invalidate only
  the executable cache, so retained JARs benefit without reinstalling games or
  replacing saves. SimCity Metropolis passes its former ART verifier failure
  and reaches the new-game introduction on Retroid.
- Initialize Symbian sensor delivery on the Android main looper even when the
  engine loads on a worker. Labyrinth Touch no longer hits the reproduced sensor
  registration error, but its incomplete scene remains an open rendering issue.
- Stop rewriting Symbian screen-mode dimensions for Portrait/Landscape trials.
  Select an existing initial mode instead, preserving the physical panel,
  compatibility modes and mode IDs. Games may still choose their own orientation;
  this is not a universal widescreen override.
  Fruitz's Portrait startup panic is gone; Fruitaholic reaches its board through
  touch. Copied N95/EKA1 mode-cycle tests retain the original phone-file hashes.
- Add opt-in, disposable-phone/game observation harnesses. Cover ten Java JARs
  and ten Symbian packages, keeping startup, menus and gameplay distinct. Five
  JVM tests and 46 focused Retroid checks pass. No full-game, physical tilt,
  universal widescreen or audio-quality acceptance; no release APK update.
  [Evidence and remaining problems](docs/checks/2026-11-02-game-sample.md).

## 2026-11-02 - Shared Game Launch Recovery (Public Source, Unreleased)

- Show caught Java, Mophun and Symbian launch failures in the same centered
  console-style screen: game name, technical reason, Retry and Exit game.
  Include new copy in all eight supported languages.
- Route Java constructor/startApp exceptions and Mophun worker errors into
  this screen. Hide the legacy Java toolbar even before a game displays a frame.
- Retry only on user action, using confirmed settings. Wait for the old Java
  process or native worker to stop; prevent duplicate button actions. Preserve
  the separate network-room flow and Symbian Try Original/Keep/Undo recovery.
- Retroid: 22 focused/lifecycle/UI checks plus two native UI flows pass. Confirm
  Java PID replacement, Mophun worker replacement, unchanged confirmed settings
  and fixture save sentinels, and Snakes startup after a rejected draft.
- Separate Debug installed, no public release update. This is launch recovery,
  not a general native-crash, hang or black-screen fix.
  [Evidence](docs/checks/2026-11-02-launch-error-recovery.md).

## 2026-11-02 - Recover from a Rejected Phone Screen Mode (Public Source, Unreleased)

- Offer Try Original directly when native Symbian preparation rejects a chosen
  screen mode. Use a centered confirmation with the game title in all eight languages.
- Retry from confirmed settings with only the emulated screen reset, as an
  unsaved preview. Keep saves it; Undo returns to the library. Failed trials
  cannot silently replace unrelated confirmed settings.
- Do not time out recovery into the known-bad configuration. Preserve normal
  20-second rollback for ordinary settings trials. Never retry automatically.
- Retroid: 32 focused checks and the real error/recovery flow pass, including
  Close, waiting beyond 20 seconds, Undo and Keep. Debug installed separately;
  no public release update. This is not a generic black-screen or crash fix.
  [Evidence](docs/checks/2026-11-02-symbian-screen-recovery.md).

## 2026-11-01 - Phone-Specific Screen Choices (Public Source, Unreleased)

- Offer only native screen orientations available on the selected Symbian phone,
  in library settings and during play. Detect them when preparing the phone;
  keep Original available before discovery. Explain this in all eight languages.
- Preserve the phone's original capabilities during per-game trials. Discard
  cached choices when phone metadata or configuration changes, including
  same-size replacements; keep this disposable data outside games and saves.
- Show the library game title, including its custom name, in native game menus.
  N-Gage 2.0 games no longer need to fall back to a generic Symbian label.
- Retroid: 22 focused Android checks, N95 and EKA1 real-menu paths, native
  orientation/geometry cycles and source-phone hash preservation pass. Separate
  Debug installed; no public release update and #50 remains open for widescreen.
  [Evidence and limits](docs/checks/2026-11-01-symbian-screen-options.md).

## 2026-11-01 - Native Symbian Screen Orientation Trials (Public Source, Unreleased)

- Try the virtual phone's native Portrait or Landscape geometry per game on
  Symbian 9, separately from rotating or stretching the Android picture.
- Require restart confirmation; consume trial settings before native boot.
  Keep saves them, while Undo restarts the confirmed setup. Original stays default.
- Accept only dimensions already advertised by the phone. Keep EKA1 and unknown
  phone generations on their original geometry, with the existing Fit/Stretch
  and image-rotation controls. Preserve source phones and saves.
- Remove arbitrary-size experimental presets after device checks exposed broken
  output. This is not universal widescreen or higher-resolution 3D rendering.
- Retroid: native geometry/row-pitch and startup-capture checks, original-phone
  hash preservation, guarded legacy behavior and focused settings/input tests.
  All eight languages include the new controls. No release APK update; #50 stays
  open. [Evidence and limits](docs/checks/2026-11-01-symbian-screen-orientation.md).

## 2026-11-01 - Import Virtual Phones from EKA2L1 (Public Source, Unreleased)

- Import a complete accessible EKA2L1 folder or ZIP from Library transfer or
  Phone backups. Choose a registered phone, review its size and confirm a separate
  copy of its installed games, components and saves; no SIS reinstallation needed.
- Convert shared C/E storage to isolated phone storage, retain portable identity,
  reject incomplete/unsafe input and roll back uncommitted copies. Reimporting
  the same snapshot reuses the earlier destination without replacing newer saves.
- Preserve source files and existing phones. Clarify external-card/private-storage
  limits and retain the eight-language UI. Transfer/restore completion returns to
  the shared library rather than the preceding transfer menu.
- Stop deleting native backup output documents after export failure. Final
  provider writes remain non-atomic; use a new filename and retain an older backup.
- Retroid: focused storage/localization checks, real native phone-copy validation
  and the Android picker/preview/cancel/import path. No public APK or release bump.
  [Verification and limits](docs/checks/2026-11-01-eka2l1-transfer.md).

## 2026-11-01 - Safer Backups and Retryable Library Transfers (Public Source, Unreleased)

- Retry only failed or unprocessed games after a partial import or cancellation.
  Review the remaining selection before continuing; completed games and newer
  destination saves are not reimported. A failed shared-files step can be retried
  separately, without selecting games again.
- Prepare backup ZIPs in local cache before opening the chosen document. Source
  validation/cancellation failures no longer truncate or delete an existing
  document. Final provider-write failures remain possible; retain an earlier
  backup until the new archive has been checked.
- Keep progress counts scoped to games rather than extra shared-file result
  rows. Reject duplicate-source retries before copying/conversion, and do not
  report a committed import as failed solely because staging cleanup failed.
- Preserve the result/review distinction across screen recreation and an early
  cancellation with no completed games. Reuse the existing localized actions.
- Evidence and limits: [transfer recovery checks](docs/checks/2026-11-01-library-transfer-recovery.md).
  No release APK, firmware, game payload or signing material is published here.

## 2026-11-01 - Reliable Trials, Restart and Menu Cancellation (Public Source, Unreleased)

- Preserve the full settings-trial time when opening menus, losing focus or
  returning from the background. Reattached preview controls resume their
  remaining budget instead of losing the timer; timeout fires once.
- Keep Java's running trial intact when Restart/Undo cannot hand off to a new
  process. Remove failed pre-launch drafts so a later normal Play does not
  unexpectedly use them. Apply the shared cleanup to library-card settings,
  standalone settings and the compatibility helper; keep launch errors visible.
- Respect noncancelable menu states for touch close, controller B and system
  Back. Ignore canceled key releases and disabled menu actions, including
  interrupted installer confirmation/close presses.
- Retroid: 79 focused Android checks plus three installed-game scenarios pass.
  Absorbed covers speed/screen trials and restart; Deep Abyss covers speed trials
  and exit; Snakes covers repeated restart/background return. These are bounded
  UI/startup checks, not complete-game acceptance. No public APK/version change.
  [Evidence and limits](docs/checks/2026-11-01-workflow-recovery.md).

## 2026-11-01 - Symbian Pause and Resume Ownership (Public Source, Unreleased)

- Prevent old or redundant Resume signals from letting the guest or graphics
  worker continue through a newer pause. Recheck current state on every wake,
  notify only on a paused-to-running transition, and retain stop-from-pause.
- Add a native regression reproducing the old failure and checking stale
  wakeups, repeated Resume, 200 threaded races and shutdown. Ten native helper
  executables plus the actual CPU/Dynarmic regression pass on Retroid.
- Snakes passes moving-frame checks before pause and after Resume, LCD Soft,
  LCD Classic and Original. Twelve focused Android checks pass, including three
  restarts and returns from Home. Update obsolete test menu routes to More.
- Keep #48 open: N95/Asphalt still fails cold startup before pause. No game data,
  firmware, public APK or release version is changed.
  [Evidence and limits](docs/checks/2026-11-01-symbian-pause-wakeup.md).

## 2026-11-01 - Symbian File and Memory Fault Safety (Public Source, Unreleased)

- Give duplicated Symbian file handles independent positions and lifetimes;
  preserve non-truncating writes, guest mode fields and failure rollback.
  Reject invalid adopted/internal file handles instead of using them blindly.
- Fix cleared/missing-permission TLB entries matching guest page zero. Stop
  translated execution after unrecovered memory access, and correct the ARM64
  abort check's load width so the halt word does not cause an alignment fault.
- Ten native ARM64 regression executables pass on Retroid. The actual-CPU test
  reproduces a host crash before the repair and passes zero-page permissions,
  read/write fault containment, recoverable reads and subsequent execution.
- Snakes passes live movement checks across Resume, LCD Soft, LCD Classic and
  Original on the final Debug build. Fifteen focused LCD/session checks also
  pass; six unrelated opt-in fixture cases are skipped.
- Keep the N95/Asphalt problem open. The final build reaches a race, but its
  post-Resume movement check fails and a second cold launch stalls before the
  menu. Neither establishes a completed LCD fix. No release asset or
  version is changed. [Evidence and limits](docs/checks/2026-11-01-symbian-file-and-fault-safety.md).

## 2026-11-01 - Native LCD Preview Safety (Public Source, Unreleased)

- Remove paused-guest geometry reads from Symbian/N-Gage live picture presets.
  Sample the viewport without waiting for native locks; keep the last valid
  snapshot during contention and share it with touch/screenshot presentation.
- Bound LCD line storage and reject non-finite geometry without removing valid
  LCD Soft/Classic choices or changing guest speed and imported phone data.
- Preserve the native output surface during menu pause; only actual surface
  destruction detaches it. A new Retroid Snakes check verifies changing frames
  after Resume, Soft, Classic and Original. N95/Asphalt cold-start failures occur
  before filtering and remain unresolved; no N95 after-pause pass is claimed.
- Retroid checks pass: 21 focused Android cases, 3 Snakes menu/export scenarios,
  and native ARM64 regressions including deliberately busy geometry locks.
  The exact community N95/N-Gage 2.0 failure is not reproduced; #48 stays open.
- Update only the separate local Debug install. The public 0.7.0 Beta 1 Revision
  1 APK is unchanged. [Evidence and limits](docs/checks/2026-11-01-native-lcd-preview.md).

## 2026-10-28 - Centered Library Card Titles (Released, Revision 1)

- Center Grid/Gallery game names below artwork; keep List names start-aligned.
  Reset alignment on every bind so recycled rows cannot retain another mode's
  alignment. Preserve card geometry, line limits, artwork and focus behavior.
- Publish `0.7.0-beta.1-r1`, code 314, replacing the APK on the existing Beta 1
  page at the maintainer's request. No new release page or engine changes.
- Two focused Retroid tests and signed Grid/Gallery/List visual checks pass.
  Matching r1 app source and updated checksums are published; all five asset
  digests and public APK/manifest downloads match. #46 is now delivered.
  [Focused verification and publication state](docs/releases/v0.7.0-beta.1-r1-checks.md).

## 2026-10-28 - 0.7.0 Beta 1 (Released)

- Publish one signed adaptive ARM64 APK, code 313, with Java, Mophun and
  experimental Symbian/N-Gage. Existing official installs update in place.
- Include eight UI languages and offline language selection, per-game virtual
  gamepad mapping, Phone menu-handle/opacity controls, Java audio repairs and
  clearer localized menus/import recovery. Games and user content are unchanged.
- Fix shared SIS partial-update preflight (#47) and a reproduced menu-rotation
  placement race. Preserve conflicting-installer rejection and pending games.
- Verify 419 JVM tests, 45 focused Retroid checks, 28 optimized installer checks
  and a final 216-case Retroid regression run. Upgrade retains 329 readable
  external file hashes; internal/inaccessible data is outside that hash check.
- Publish matching app/dependency/Symbian sources and SHA-256 manifest. All five
  asset digests/sizes and public APK/manifest downloads match. Actions stays off.
- #46 centered Grid/Gallery names was missed and is **not included**. Exact
  quiet-music game reports and Treasure Towers remain unverified. Do not read
  this release as closing every issue or guaranteeing all N-Gage installers.
  [Release notes](docs/releases/v0.7.0-beta.1.md),
  [verification and availability](docs/releases/v0.7.0-beta.1-checks.md).

## 2026-10-28 - N-Gage Platform Preflight (0.7.0 Beta 1 Preparation)

- Preserve distinct same-UID partial updates and all embedded dependency ranges
  when inspecting modern SIS/SISX installers. Keep full-package conflicts,
  identical controllers and unsupported repeated types blocked before installation.
- Identify the conflicting installer, UID and versions in all eight advertised
  UI languages; preserve the pending game and existing virtual phones.
- Correct the real N-Gage 2.0 test to use the same component preflight as the
  app. Verify clean N95 setup, native installation and reuse on Retroid, plus
  dependency/conflict/recovery checks. This is not full-game acceptance or
  confirmation of the reporter's exact, still-unknown installer.
- Prepare version `0.7.0-beta.1`, code 313, including the preceding audio,
  touch-control and language batches. Publication is recorded separately after
  signed-build and update checks.
- Reconcile game-menu placement against current display configuration during
  layout. Release checks reproduced stale placement after rotation even though
  resources had the new orientation; repeated rotation coverage retains the
  original placement assertions instead of extending waits or masking failures.
  [Installer evidence](docs/checks/2026-10-28-ngage-platform-preflight.md),
  [release notes](docs/releases/v0.7.0-beta.1.md).

## 2026-10-28 - Japanese and Simplified Chinese (Public Source, Unreleased)

- Add Japanese and Simplified Chinese to the in-app and Android language lists,
  using native names. Each covers 1517 canonical resources, including imports,
  firmware guidance, game menus, controls, transfers and Social messages.
- Extend layout checks for CJK text and large fonts, scroll/select the new
  picker entries, check cross-process updates without recreating the probe,
  and exercise cold-update persistence for each new language.
- Prevent shared game menus from resizing a detached window during Activity
  recreation. Preserve pending placement and finish preview cleanup only once.
- Verify the combined Debug build, 419 JVM tests, 75 focused checks on Retroid
  and 75 on Android 11, plus cold-update persistence for both new languages
  on each target. Resource completeness is not native-speaker approval.
- Keep English canonical, user/game content and saved identifiers unchanged.
  Further language expansion is deferred at the maintainer's request; this
  does not remove inherited translations or imply full diagnostic coverage.
- Development source and local Debug only; no new signed APK or release update.
  [Verification and limits](docs/checks/2026-10-28-japanese-chinese-localization.md).

## 2026-10-28 - French, German and Responsive Localized Panels (Public Source, Unreleased)

- Add French and German to the in-app and Android language lists. All five
  advertised translated locales contain 1517 canonical resources, including
  import, system-file guidance, game controls, Social and recovery messages.
- Localize network-game preparation failures using stable notice identities.
  Preserve file verification and diagnostic causes; ignore late picker errors
  after account changes or Activity destruction.
- Adapt settings rows to long words, enlarge lobby initials for large fonts,
  and keep lengthy archive summaries scrollable without hiding the file list.
  These shared fixes address failures found on Android 11 and Retroid.
- Extend array-reference checks and locale-aware regression tests. Source,
  local Debug checks and [dark screenshots](screenshots/development/2026-10-28-localization-europe/README.md)
  are available; no new signed APK or release update.
  [Verification and remaining limits](docs/checks/2026-10-28-french-german-localization.md).
- Verify 419 JVM tests and 55 focused tests each on Retroid and Android 11,
  including cold-update language persistence on both. Lint: zero errors /
  698 warnings. This does not certify live games, network matches or all languages.

## 2026-10-28 - Language Picker and First Translation Batch (Public Source, Unreleased)

- Add Settings > Language with System default and native names for English,
  Spanish, Brazilian Portuguese and Russian. The three new locales each cover
  all 1505 canonical Android resources, including library, game menus, controls,
  transfers, system-file guidance and Social screens.
- Persist selection across launches and in-place updates. Share Android 13+
  system per-app language settings; synchronize app-owned processes on Android
  10-12. Keep Java guest locale independent of UI language and avoid destroying
  game Activities merely to change app labels.
- Make the selected choice visible with a check mark and checked accessibility
  state, separate from controller focus. Apply the same repair to list settings.
- Remove remaining literal XML menu/game-screen labels and refresh game-chrome
  accessibility labels after language changes. Expand the audit to visible XML
  text and reject incomplete advertised locales and invalid format structures.
- Keep inherited partial languages and English fallback; do not translate game
  assets, user messages or technical identifiers. Remaining raw/backend errors,
  other issue #43 languages and native-speaker acceptance remain open.
- Verify combined Debug assembly, 414 JVM tests, 53 focused Retroid checks and
  cold-update persistence. Lint reports zero errors / 565 warnings; the resource
  audit has no missing advertised keys, structural errors or visible XML literals.
  No signed/public APK update. [Checks and screenshots](docs/checks/2026-10-28-app-languages.md).

## 2026-10-28 - Room Messages and Current Product Help (Public Source, Unreleased)

- Extract 66 room, publication, delivery and temporary-contact notices into
  resources. Keep network commands, account identifiers and user text unchanged.
  New contact journals retain optional display keys; old messages remain readable.
- Fix a stale mailbox error surviving an account switch. Keep relationship
  recovery and ownership decisions independent of translated labels.
- Replace inherited About/Help with current AbyssME guidance, project/support
  links and scrollable content. Preserve upstream attribution and license access.
- Extract remaining direct helper-screen actions and game-information labels,
  preserving original game versions and vendor names.
- Verify combined Debug assembly, 414 JVM passes, 29 focused Retroid passes and
  seven account-protected skips; lint reports zero errors / 439 warnings.
  About/Help layout checks cover 36 cases, including expanded/RTL text and 200%
  fonts. Full translations and language selection are not delivered yet.
  No public APK update. [Evidence](docs/checks/2026-10-28-social-help-localization.md).

## 2026-10-28 - Native Import Messages and Safe Queue Persistence (Public Source, Unreleased)

- Extract 163 more app-owned archive, firmware and component errors, native
  import progress and installer labels into English resources. Preserve raw
  filenames, game names, original causes and unknown external diagnostics.
- Store optional display identities with new archive queue messages, so they
  can be rendered using the current UI locale after reload. Keep old queues
  readable without guessing translation keys from their English text.
- Bound optional metadata and reject oversized journal writes before replacing
  the previous queue. Malformed display metadata cannot change import decisions.
- Fix cancellation during a phone collection import: stop further installations,
  clean temporary files and retain phones successfully imported before cancel.
- Verify combined Debug assembly, 410 JVM passes, 124 Retroid passes and six
  optional skips; lint has zero errors / 418 warnings. Full language selection
  and reviewed translations are still pending. No public APK update.
  [Evidence and limits](docs/checks/2026-10-28-native-import-localization.md).

## 2026-10-28 - Native Transfer and Recovery Localization Preparation (Public Source, Unreleased)

- Extract Symbian/N-Gage host actions, archive queues, saved components,
  backup/restore and uninstall warnings into canonical English resources.
  Version-specific backup contents and destructive-action warnings stay intact.
- Give 55 app-owned backup/removal failures stable keys and retain English
  diagnostics, original causes and user paths. Backup progress supports localized
  presentation without changing cancellation or legacy callbacks.
- Adapt archive actions and role selectors to narrow screens and large fonts;
  keep the Import action disabled while work is running. Count summaries use
  label/value wording that does not produce singular/plural mismatches.
- Add resource, callback, cancellation and 144-case queue layout coverage.
  Fix lint findings in progress formatting and the preceding chat-state diff.
  [Verification and limitations](docs/checks/2026-10-28-native-transfer-localization.md).
- Full localization remains open: more helper/backend messages, language
  selection and reviewed translations are still needed. No public APK update.

## 2026-10-28 - Social and System-File Localization Preparation (Public Source, Unreleased)

- Move account sign-in/recovery, chat/friend actions, lobby directory and room
  controls into English resources, including accessibility labels and complete
  formatted messages. Render chat dates using the UI locale.
- Replace account/chat/directory display-state comparisons with typed notices.
  Distinguish generated placeholders from real messages/chat names so user text,
  account identifiers and protocol payloads remain unchanged.
- Extract system-file requirements and pending-import decisions. Use phone
  generation/readiness keys rather than English titles; keep phone firmware and
  the N-Gage 2.0 platform installer distinct. Preserve technical identifiers in help.
- Verify 410 JVM tests and 53 Retroid checks; 10 optional/account-protected cases
  are skipped, not passes. Seat layout covers 90 locale/font/width/theme cases.
  Final lint stalled during file-tree analysis and was cancelled; no fresh lint
  result is claimed. Offline fixture screenshots were inspected.
- Full localization still needs backend/helper messages, remaining system-file
  subflows, language selection and reviewed translations. No public APK update.
  [Evidence and limits](docs/checks/2026-10-28-social-system-localization.md).

## 2026-10-28 - Localization Preparation Across Library and Game Controls (Public Source, Unreleased)

- Extract English library actions, installer/transfer menus, shared game settings
  and physical/touch mapping labels into string, array and plural resources.
  Java, Mophun and Symbian game hosts use the shared resources.
- Separate resolution dimensions, stored profile IDs, import state, primary
  actions and preset swatches from their displayed labels. Preserve guest/user
  text and saved settings. Fix an inherited Russian missing-format-argument bug.
- Let long menu headings wrap and stack choice rows on narrow/large-font layouts.
  Add Debug-only pseudolocales and a manual AST/resource audit with format checks.
- Verify 408 JVM tests and 53 Retroid tests, including expanded strings, 200%
  font, numeric resolution selection, mapping IDs and gallery recreation. Repair
  the gallery fixture's stale navigation setup; restore tab preferences afterward.
  Lint: zero errors / 408 warnings.
- Full localization is not complete: firmware onboarding, detailed Social flows,
  helpers/errors, language selection and reviewed translations remain open.
  No public APK or release update. [Evidence](docs/checks/2026-10-28-localization-journeys.md).

## 2026-10-28 - Audio Repeat Lifecycle and Settings Text Resources (Public Source, Unreleased)

- Keep audio notifications ordered per player without blocking other players.
  Tolerate listener removal/failure and replay/close from a callback.
- Preserve finite repeat counts across replay and remaining repeats across pause;
  ignore completion after stop/deallocation. Keep completed time even on Android
  backends that return zero at the end. Stop re-realizing during deallocation.
- Do not let an old Nokia Sound completion or an intermediate repeat mark the
  current sound stopped. Existing instruments and gain curves are unchanged.
- Begin #43 with resource-backed English Settings, theme labels, shared menu
  labels and folder scan messages/plurals. No new language or picker is enabled.
- 408 JVM, 35 Retroid audio and 24 settings/catalog checks pass; lint has zero
  errors / 443 warnings. Combined Debug only, no public APK
  update. [Verification and limits](docs/checks/2026-10-28-audio-lifecycle-settings.md),
  [localization scope](docs/LOCALIZATION.md).

## 2026-10-28 - Independent MIDI Players and 16-bit ADPCM (Public Source, Unreleased)

- Give direct MIDI players independent synthesizer/output sessions. Fix channel
  volume, player mute/gain/pan, event slices and stop/close/deallocate behavior,
  including direct notes played without starting a timeline. Preserve authored
  dynamics and the existing instrument bank; no global loudness boost.
- Keep original sample rate and 16-bit precision when converting supported
  IMA/Yamaha ADPCM. Remove the lossy 8-bit encoder step without replacing codecs.
- 402 JVM and 29 Retroid audio checks pass, including measured concurrent-player
  gain/isolation, silence and exact mono/stereo decoded samples. The bridge builds
  for four Android ABIs; only arm64 received runtime verification.
- Combined Debug installed separately from the official app. No public APK or
  release update; exact quiet-game reports and subjective/headset checks remain
  open. [Evidence and artifact identity](docs/checks/2026-10-28-audio-isolation.md).

## 2026-10-28 - Audio Pipeline Recovery and MIDI Measurements (Public Source, Unreleased)

- Fix incomplete/incorrect audio stream copies, failed-load recovery, stale seek
  positions, long-track seek overflow and lost duration after playback ends.
- Prepare audio during prefetch; report real failures without entering a false
  playing state. Keep optional metadata failures separate from playback.
- Stop forcing ADPCM audio down to 16 kHz. The compact decoder still outputs
  8-bit PCM; a 16-bit upgrade is not included or claimed.
- Verify independent music/effect volume, mute/resume, finite loops, tone
  replacement and playback speed on Retroid. 398 JVM checks, 20 audio device
  checks and two additional private MIDI comparisons pass; lint has zero errors.
- Cops 1.2.1, Bounce Tales and Splinter Cell 2 MIDI samples match direct Android
  output closely. No global boost or authored MIDI changes. This does not close
  the quiet-music reports for Avatar 1.1.6 / Cops 1.2.3.
- Install five additional owner-supplied games in the separate Debug library;
  Rayman 3 reaches gameplay. Preserve the official app and its data. No public
  APK update. [Evidence and limits](docs/checks/2026-10-28-audio-pipeline.md).

## 2026-10-28 - Per-Game Touch Gamepad Mapping (Public Source, Unreleased)

- Add a Buttons tab to the graphical touch-layout editor, with a phone-key
  picker, selected-button preview and Native arrows / Numpad 2/4/6/8 + 5 templates.
- Remap directions, OK/fire, soft keys and four action buttons per installed
  game. Diagonals follow the mapped directions or use an explicit single key.
  Keep literal Phone and 123 keys available without altering physical bindings.
- Preserve button shapes after remapping, balanced press/release/repeat and
  multi-touch ownership. Release held keys on layout changes and hiding controls.
- Keep mappings separate from portrait/landscape positions; add independent
  resets, detached drafts, rotation restore and existing Try/Keep/Undo persistence.
- Use Soft Console tabs and key faces; keep tabs outside the scrolling panel.
  The complete target keypad fits the tested Retroid layout without scrolling.
- 398 JVM and 72 Retroid Android tests pass, including Java Canvas callbacks,
  Mophun keypad/button masks and Symbian scan codes. Lint has zero errors and
  447 warnings. Manual ADB UI checks confirm mapping, Keep, relaunch and Avatar
  menu navigation. [Evidence](docs/checks/2026-10-28-touch-gamepad-mapping.md).
- Treasure Towers is not yet reproduced. No claimed quiet-music repair beyond
  the earlier Nokia API fix, no new platforms, no public APK/release update.

## 2026-10-28 - Audio Gain and Phone Handle Controls (Public Source, Unreleased)

- Implement Nokia Sound gain, exact 0..255 readback, mute and gain retention
  across player replacement/resume. Preserve the MMAPI volume curve and default
  loudness. Add opt-in bounded Debug diagnostics without game-data capture.
- Add per-game move/hide controls for Java's floating menu handle, independent
  portrait/landscape positions, safe bounds and an Android Back fallback.
  Reuse the visual editor and Try/Keep/Undo instead of saving a drag immediately.
- Add separate shortcut opacity. Let Phone/Gamepad buttons use 20..100% opacity
  in Separate and Overlay layouts, including previously opaque gamepad parts.
  High contrast stays fully opaque; gameplay pixels and hitboxes are unchanged.
- Prevent moved handles from covering the temporary Keep/Undo panel. Preserve
  existing screenshot/display visibility and five-second shortcut collapse.
- Record the approved stabilization order **#41 -> #42 -> #45 -> #43**; new
  platforms (#44) are deferred. Touch gamepad remapping/localization are queued,
  not delivered by this batch.
- 395 JVM passes; Retroid focused suite: 59 passes, one optional capture skip.
  Eight audio cases include measured output. Lint: zero errors, 446 warnings.
  [Evidence and limits](docs/checks/2026-10-28-audio-and-phone-controls.md).
- **Not a fix claim for reported Avatar 1.1.6/Cops 1.2.3 quiet music.** Available
  older editions use MMAPI and request full gain on captured tracks; further
  synth/output comparison is needed. No signed APK or release assets changed.

## 2026-10-26 - Beta 1 Revision 1 (Released)

- Center short confirmations across common menus. Center ordinary panels on
  square/near-square handhelds; keep side panels for sufficiently wide screens
  and bottom panels for tall touch phones. Preserve Back, focus and preview cleanup.
- Build `0.6.0-beta.1-r1`, code 312, for an update to the existing Beta 1 page.
  Signed Retroid upgrade preserves 329 readable external files. 395 JVM tests
  pass; the 41-case Android suite has 34 passes and 7 optional skips on Retroid
  and on the emulator retry. Release lint has no errors and 447 existing warnings.
- Add a [dark-only screenshot collection](screenshots/releases/v0.6.0-beta.1-r1/README.md),
  including all library views across phone, near-square, 16:9 and 4:3 layouts,
  gameplay, touch controls, controller mapping, menus and settings. Clearly label
  signed hardware captures, resized viewports and emulator Debug captures.
- [Revision scope](docs/releases/v0.6.0-beta.1-r1.md) and
  [verification/publication record](docs/releases/v0.6.0-beta.1-r1-checks.md).
  Published on the existing Beta 1 page at 18:01 UTC. Original assets/tag remain
  unchanged; source tag `v0.6.0-beta.1-r1` identifies commit `98dc7095`.
  Public APK/checksum downloads and all nine asset digests/sizes were verified.

## 2026-10-26 - 0.6.0 Beta 1 (Released)

- Publish [0.6.0-beta.1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.6.0-beta.1),
  code 311, with one signed adaptive APK and corresponding sources. Verify all
  five asset hashes/sizes and unauthenticated APK/checksum downloads. Older
  release assets remain unchanged; GitHub Actions remains disabled.

- Bring the cumulative four-tab library, contextual game actions, in-game panels,
  reversible visual presets, keypad placement and social refresh into one beta.
- Finish the main settings/account/transfer journey with common Soft Console
  surfaces, themed brightness/style choices and responsive account content.
  Apply the same materials to native system-file setup and archive review.
- Enable the existing encrypted two-player Java Bluetooth adapter in Release,
  explicitly labeled **early experimental, low compatibility**. Keep matching
  game versions, admission, preparation and Ready requirements; offline games
  never require Fluxer. No Mophun/Symbian online adapter or relay is added.
- Preserve account storage, imports, backups, game identity and existing input
  mappings. Release guards additionally require the peer binary and notices.
- Fix a library database shutdown race reproduced while switching screens on
  the emulator. Unsubscribe before closing, finish accepted writes, and detach
  preference callbacks from closed repositories. Adjust fallback card geometry
  for large text and check both resolved and fallback layouts.
- [Release scope](docs/releases/v0.6.0-beta.1.md),
  [verification and publication](docs/releases/v0.6.0-beta.1-checks.md).
  The following dated UI entries record their original development status.
- Upgrade Retroid in place from 0.5; 329 readable external files retain their
  hashes. Check the signed library and Java/Mophun/Snakes menu startup. Add
  [sixteen current screenshots](screenshots/releases/v0.6.0-beta.1/README.md).
  The final Debug live pair passes preparation, launch and process-death return;
  full matches and different-network compatibility remain separate open work.
- Next phase: usability, reliability and compatibility, not feature expansion.

## 2026-10-26 - Soft Console Friends and Chats (#40, Unreleased)

- Bring Friends and Chats into the same light/dark Soft Console materials:
  molded tabs and contact filters, recessed lists, a visible selected conversation,
  and shared edge panels for contact actions and message-delivery decisions.
- Show incoming request counts on Friends. Keep Account, My room and Browse
  lobbies in compact Social options; retain Earlier/Latest and Conversations there.
- On short screens, remove the permanent history row and quiet successful-sync
  notice, combine contact filter/search where width permits, and limit composer
  growth. Large text delays the two-pane layout instead of squeezing both panes.
- React to keyboard inset changes; reclaim the header on extremely short typing
  viewports and restore it when the keyboard closes. Keep the latest messages
  anchored through rotation/keyboard resizing without interrupting older-history reading.
- Preserve contact confirmations, account isolation, per-conversation drafts,
  explicit delivery retry and its nonce. Dismissing a local notice requires
  confirmation and does not delete or resend a remote message.
- [Development evidence and captures](docs/RETRO_LIBRARY_REFRESH.md#friends-and-chats-2026-10-26-unreleased).
  No public APK, release or server changes; no new live-network acceptance.

## 2026-10-26 - Game-Aware Lobby Directory (#40, Unreleased)

- Publish the selected verified Java game's title and exact edition/adapter in
  public Debug rooms. Update free seats and gathering/playing state from the
  room owner; no local paths, member identities or connection secrets are projected.
- Coalesce selection changes while a directory command awaits confirmation.
  A reply for an older game cannot confirm the newest choice. Preserve private
  rooms, explicit retry, recovery closure and independent product quotas.
- Give the directory Soft Console light/dark surfaces and contextual room
  details. Separate loading, provider failure, filter misses and empty catalogs;
  offer Retry for recoverable errors and hide joining for full/playing rooms.
- Reduce narrow-header clutter with Social options. Retain My room, Chats and
  Account; show progress while checking/connecting and Cancel request during admission.
- Reject selecting a two-player game in an oversized room before invalidating
  its current preparation. Keep host admission, exact JAR checks and Ready explicit.
- Preserve requested privacy/close removal after a lost or rejected publication
  reply, without retrying an uncertain publication or looping rejected removals.
- Verify 391 JVM cases, 14 Android cases on each target and two short-screen /
  large-text cases. Real dedicated accounts on Retroid and an Android emulator
  pass selected-game discovery, admission, seat updates, privacy and cleanup
  while preserving separate TrainerOS advertisements. This is not new match or
  different-network acceptance. No public APK/release or server change.
- [Evidence and labeled screenshots](docs/RETRO_LIBRARY_REFRESH.md#game-aware-directory-2026-10-26-unreleased).

## 2026-10-26 - Native Library Settings and Console Selectors (#40, Unreleased)

- Add Display and Controls to Symbian/N-Gage game actions without opening system
  tools or initializing the native engine just to edit a draft.
- Share native phone/game profile loading between library and runtime, retaining
  controller defaults, custom profiles and phone/UID isolation. Try in game uses
  the existing one-launch draft with Keep/Undo; confirmed settings and saves stay
  separate from unconfirmed changes.
- Reuse the native display editor before and during play. Offer supported size,
  rotation, orientation, FPS, speed and LCD effects, without unsupported Java
  compatibility, Mophun CPU-budget or GPU-enhancement controls.
- Restyle shared edge-panel selectors as molded keys in light/dark themes.
  Labels open the selector by touch without adding a second controller focus
  stop. Pin Try in game / Try changes below long settings lists.
- Retain system tools, launch-file export, artwork and uninstall actions. No
  emulator-core, game-save format, public APK or release changes.
- Verification: 379 JVM tests; final Android suites pass 51 on Retroid and 49 on
  the phone emulator, plus two focused 480x320dp / 150% text checks. Snakes starts
  from its library trial and Undo restores the saved picture without config writes.
- [Verification and development screenshots](docs/RETRO_LIBRARY_REFRESH.md#native-library-settings-2026-10-26-unreleased).

## 2026-10-26 - Library-to-Room Flow and Lighter Console Materials (#40, Unreleased)

- Add Debug-only Play Together for verified installed Java entries referencing
  Bluetooth. Carry the selected game into the existing room workflow; explicit
  Create prepares it, without automatically pressing Ready or replacing a room.
- Add Return to active room to shared Social, using a read-only main-process
  projection so Java's separate process cannot create another room owner.
  Preserve the original room below the game when navigating back from Social,
  so game process death still has a room screen to return to.
- Show responsive player seats, initials, host and preparation state, with existing
  invite/remove/friend actions. Keep game selection above players and Ready/Start
  visible outside scrolling content. Preserve admission and launch authority.
- Show Game in progress during a running match instead of unavailable Ready/Start.
  Confirm End game session; canceling the confirmation keeps the session running.
- Scope selected-game browsing to matching game editions/adapters plus unassigned
  rooms. Keep Release online capabilities disabled and the existing unassigned-room
  publisher unchanged; this is not selected-game publishing.
- Brighten the light console shell/cards, soften recess edges and gray gradients,
  and retain restrained colored keys. Dark/High contrast and game artwork remain
  intact. [Implementation and checks](docs/RETRO_LIBRARY_REFRESH.md).
- Verify two paired BT Biplanes launches in one private room on Retroid and phone
  emulator, including Social return, canceled session ending and process-death
  recovery. This is menu/session lifecycle evidence, not complete-match acceptance.
- Final checks: 379 JVM passes, 22 Android UI passes on each target, with a
  separate Retroid rerun of the visible-create regression. Add nine labeled
  development screenshots; no public APK or release asset update.

## 2026-10-26 - Live Picture Presets and Phone Keypad Presentation (#40, Unreleased)

- Preview supported image presets immediately from visual tiles over the paused
  game. Keep/Undo stay visible below the scroll area; Back or interruption rolls
  back the trial. Save only picture fields, not another page's pending controls
  or performance settings. Retain legacy advanced Try/Keep/Undo controls.
- Support Java/Mophun live size/rotation and capability-gated effects. Native
  Symbian offers LCD previews; size/rotation stay apply-on-resume in Advanced.
  Fix LCD preview unnecessarily reconfiguring the paused native surface/timing.
- Add per-game Separate/Overlay presentation for Phone Keypad, with independent
  placement by mode/orientation, a full game viewport and adjustable transparency
  in Overlay. Preserve default Separate, Gamepad/Legacy and physical mapping.
- Refine molded keycap highlights/press appearance and fix moved-group membership
  during layout. Add transaction, failure, focus, fixed-footer, native-host and
  overlay geometry/multitouch regression coverage. Debug only, not a public APK.
  Pass 374 JVM and 89 Android checks on each target (six optional skips each).
  Verify paused-frame effects on Retroid and phone keypad trial/save in emulator;
  restore the fixture profile and add labeled development screenshots.
  [Verification and limits](docs/RETRO_LIBRARY_REFRESH.md).

## 2026-10-26 - Contextual Actions and Shared Game Panels (#40, Unreleased)

- Give game actions a small artwork header and primary Play, Display, Controls,
  information and favorite commands. Move card editing and relevant legacy
  install/repair/export/remove commands into More without dropping engine guards.
  Java and Mophun settings open inside the same panel; unprepared games retain
  their existing preparation route. Symbian system actions remain engine-owned.
- Extend Soft Console side/bottom panels to the Java, Mophun and Symbian game
  menus. Keep Resume, Display, Controls, Social and Exit prominent; retain capture,
  fast-forward, restart and engine settings in More. Canceling restart returns to
  More, and returning between action pages restores controller focus and scroll.
- Reuse the existing Lobbies, Friends, Chats and account destinations from the
  library and all three game menus. Keep the panel underneath Social so Back
  returns to the previous game menu. No new account or room actor is introduced.
- Preserve solo pause ownership and clear gameplay input on menu transitions.
  Java network launches distinguish a local panel/Social transition from normal
  backgrounding instead of unconditionally pausing the guest on focus loss.
- Fix first-tap game launch in Gallery/List/Grid without turning long holds or
  canceled touches into launches. Verify 374 JVM tests and 44 Android checks per
  target: 43 pass/1 skip on Retroid, 42 pass/2 skips on the phone emulator. Check
  solo menu/Social return in all three engines and compact/portrait panels;
  paired network menu acceptance remains open.
- Keep detached settings drafts and existing Try/Keep/Undo behavior. Instant
  visual previews, active-room shortcuts, compatible Play Together entry and
  phone-control redesign remain later #40 work. No public release asset changes.
  [Verification and limits](docs/RETRO_LIBRARY_REFRESH.md).

## 2026-10-26 - Soft Console Library Materials (#40, Unreleased)

- Keep the approved four-platform structure and give the library a matte molded
  shell, recessed content well and gently rounded, subtly glossy platform keys.
  Use muted platform colors, shallow contact shadows and clear focus/press states.
  Existing artwork, game identities and view preferences are unchanged.
- Restyle temporary library panels with the same materials and quieter action
  rows. Preserve Light/Dark/System and all three palettes; High contrast stays
  flat with explicit edges. Remove Android's duplicate rectangular focus highlight.
- Combine tools into one header on short landscape viewports, retaining all view
  controls and leaving Add game in Menu. Restore the full header on taller screens.
- Add material-state and compact-layout regression coverage. Fix the rotation
  test's early assertion by waiting for the dialog configuration traversal, and
  restore palette preferences after the rendering test.
- Combined Debug only, installed on Retroid and the Android phone emulator. No
  public APK/release change; game-menu restructuring, Display previews, phone
  controls and lobby polish remain separate work. [Evidence](docs/RETRO_LIBRARY_REFRESH.md).

## 2026-10-26 - Platform Library Refresh (#40, Unreleased)

- Give Java ME, Mophun, Symbian and N-Gage their own tabs. Keep all three library
  views and cover formats, remove the permanent game-details sidebar, and retain
  existing import and card actions. Show the N-Gage generation filter only when
  both Classic and 2.0 are present.
- Remember each platform's view, collection, query, position and selection, with
  one-time migration of previous preferences. Fix stale focus resetting the
  scroll position after reopening and reject launch from an outdated filter.
- Add circular L2/R2 navigation with key/axis deduplication and guarded horizontal
  swipes. Put Search, Add, Social and Menu directly in the header, with a compact
  view switcher and temporary side/bottom library menus.
- Verify the combined Debug build with 372 JVM tests and Android UI suites on
  Retroid and a phone emulator. This is the first library slice, not completion
  of #40; game menus, Display previews and Phone-control redesign come later.
  No public APK/release update. [Evidence and limits](docs/RETRO_LIBRARY_REFRESH.md).

## 2026-10-26 - Bluetooth Game Selection and Signaling Order (Unreleased, Debug)

- Test three more unmodified, locally supplied Bluetooth games on Retroid and
  an emulator. Dogfight and Constructo reach two-device L2CAP gameplay;
  Constructo returns normally to the room. Absorbed reaches paired RFCOMM
  gameplay when its server is opened before guest discovery. Full matches and
  sustained synchronization are not yet accepted.
- Fix room snapshots being moved behind pending peer negotiation messages by
  queue coalescing. Preserve authority-before-offer order and control barriers,
  with a regression test that fails on the old implementation.
- Add bounded manual gameplay duration and sanitized test diagnostics. Keep
  room/process assertions separate from actual game acceptance. Graphical
  artifacts, vendor-key detection and remote-network coverage remain open.
- No public APK, release, Nextcloud upload or enabled Release multiplayer.
  [Results, build identity and limits](docs/BLUETOOTH_GAME_SELECTION.md).

## 2026-10-25 - Bluetooth Game Return and Repeat Sessions (Unreleased, Debug)

- Fix transport overflow from many small Bluetooth writes. Coalesce adjacent
  stream data without requiring flush, preserve ordering and wait for queue
  capacity while keeping space for control messages.
- Fix normal game exit creating a replacement connection during cleanup.
  Require fresh preparation and Ready for another session in the same room.
  Correct a late callback that incorrectly told returning players to rejoin.
- Connect the unmodified BT Biplanes twice between Retroid and an emulator,
  returning normally after host exit and then guest exit. No room recreation or
  app restart between sessions. This does not establish complete gameplay,
  audio/save compatibility or correct rendering; graphical artifacts remain.
- Pass 381 JVM checks and 65 Android checks per target on the final Debug
  source/artifact. Installed hashes match. Keep Release capabilities disabled;
  no new public APK, release or upload. [Evidence](docs/BLUETOOTH_GAME_CHECK.md).

## 2026-10-25 - Room-to-Game Workflow (Unreleased, Debug)

- Connect installed Java game selection to the room. Verify actual files and
  the single MIDlet entry, reject another edition, and prepare code off the UI
  thread. Games need their own Bluetooth multiplayer mode; selection does not
  turn a single-player game into multiplayer.
- Add host Start after both players press Ready. Wait for both game processes
  to attach before starting their MIDlets, with bounded cancellation and stale
  attempt protection.
- Keep the room alive during gameplay and return with fresh readiness after
  exit/disconnect. Fix the guest-return lifecycle failure found in live testing.
- Pass 378 JVM checks, 60 Android checks on each target and live two-account
  Retroid/emulator startup/return scenarios in both host roles with a real MIDlet.
  Keep Release capabilities disabled pending actual
  multiplayer-game and different-network checks. No new public APK or upload.
  [Evidence and limits](docs/ROOM_GAME_LAUNCH.md).

## 2026-10-25 - Isolated Game-Process Network Bridge (Unreleased)

- Add a private, one-use connection from the room process into a separate game
  process. Bind it to the admitted account, attempt and verified installation;
  reject repeated tickets, changed files and mismatched paths.
- Wait for network attachment before constructing a network-launched MIDlet.
  Keep ordinary single-player startup/restart unchanged. A network restart must
  return to the room instead of silently becoming a disconnected game.
- Bound both IPC queues, interrupt blocked IO on shutdown, and revoke the exact
  connection when Android kills the game process. Keep a failed virtual adapter
  closed rather than falling back to the phone's Bluetooth radio.
- Keep slow installed-file verification outside the packet lock so it cannot
  stall the room or delay cancellation of an obsolete launch.
- Pass 361 JVM tests and 59 Android checks each on Retroid and an emulator,
  including a separate-process encrypted 256 KiB RFCOMM fixture and process-death
  cleanup. Verify ordinary Sudoku launch/restart/exit on Retroid via ADB.
- Keep production multiplayer disabled until verified game selection, coordinated
  Ready/launch/return and a real match are connected and checked. Debug installs
  only; no public release/upload. [Evidence and limits](docs/MIDLET_NETWORK_BRIDGE.md).

## 2026-10-25 - Bluetooth Peer Bridge and Room Preparation (Unreleased)

- Connect virtual Java Bluetooth to the encrypted peer transport: device/service
  discovery, custom attributes, independent RFCOMM streams and L2CAP packets.
  Add bounded receive credits so a slow game reader does not cause unbounded buffering.
- Close blocked operations on disconnect, reject stale stream identities and
  invalid metadata, and distinguish normal stream EOF from a failed peer session.
- Bind network preparation to the host's current admitted room/game/attempt and
  explicitly verified local content. Only a successful peer handshake can mark
  Prepared; Ready stays manual. Fence old callbacks and revoke stale readiness.
- Verify actual Java Bluetooth APIs between Retroid and an emulator through real
  Fluxer signaling, in both host roles: 256 KiB stream echo, custom service data,
  L2CAP negotiation, truncation and empty packets. Fix orderly-close/flush behavior
  and initial service-attribute preservation during this implementation.
- Pass 353 JVM tests and 50 focused Android checks on each target. Keep production
  capabilities disabled: the separate `:midlet` process still needs an IPC bridge,
  verified game selection, coordinated launch and return handling before real matches.
  Debug installs only; no public release or upload.
  [Exact evidence, artifacts and limits](docs/BLUETOOTH_PEER_BRIDGE.md).

## 2026-10-25 - Android Secure Peer Transport (Unreleased)

- Add an Android-native encrypted peer channel using pinned libdatachannel and
  Mbed TLS, without Qt or sending game data through chat. Bind a connection to
  the admitted players, room generation, exact game and fresh attempt.
- Fit connection signaling into the normal private-message limit; handle reordered
  fragments and reject wrong senders, stale bindings, conflicting repeats and
  certificate changes. Bound native queues and close explicitly on overload.
- Fix connection rejection when device clocks differ: use a local monotonic
  attempt lifetime and fresh room-bound nonce, with regression tests.
- Connect Retroid and an Android emulator through real dedicated Fluxer accounts
  for signaling; exchange 100 ordered binary test packets in each direction.
  Keep ordinary chats readable by masking the signaling payloads.
- Include dependency notices in the APK and add a corresponding-source archive
  to release preparation. Enable crypto-library locking for native worker threads.
- Pass 327 JVM tests and 33 Android checks on each target, plus the live two-account
  exchange. Keep emulator/native-device and actual-game acceptance distinct.
- Leave production game capabilities disabled. This is a tested transport core,
  not a playable Java match: Bluetooth service/stream multiplexing and room/game
  launch integration remain. Debug installs only; no public APK or cloud upload.
  [Detailed checks, artifacts and limits](docs/SECURE_PEER_TRANSPORT.md).

## 2026-10-24 - Virtual Java Bluetooth Adapter (Unreleased)

- Add a transport-independent JSR-82 backend for device/service discovery,
  custom service metadata, RFCOMM streams and L2CAP packets through the APIs
  Java games already call. Leave the physical Bluetooth backend selected normally.
- Fence cancelled searches and old sessions, bound/copy service attributes, check
  negotiated MTUs and preserve packet boundaries. Honor existing stream lifetime
  after connection close while allowing session shutdown to interrupt blocked IO.
- Pass 312 JVM tests and 23 API/core checks on each of Retroid and an Android
  emulator. Install only the separate Debug package. No new public APK or upload.
- Keep production multiplayer capabilities disabled: encrypted P2P, room/game
  launch integration and a real two-device game are still unimplemented.
  [Evidence, build hash and limitations](docs/VIRTUAL_BLUETOOTH.md).

## 2026-10-24 - Public Rooms and Shared Directory Rollout (Unreleased App)

- Deploy the existing shared directory with independent limits: 32 TrainerOS
  listings and one AbyssME public room per account. Preserve original data and
  keep a matching source/database backup; no new bot or community.
- Verify public discovery and admission on Retroid plus an emulator, then guest
  departure, invite-only withdrawal, republishing and close. Concurrent TrainerOS
  entries remain separate; quota/product conflicts are rejected.
- Repair stale-room joins with a correlated unavailable response, without leaking
  another room or canceling a current membership. Fix a merged service-source
  regression that let legacy meeting fields alias an AbyssME room.
- Pass 294 JVM, four Retroid core and 26 service checks; both final live pair roles
  pass. Save labelled development captures. Public APK/Nextcloud unchanged.
  [Evidence, failed attempts and limits](docs/FLUXER_PUBLIC_DIRECTORY_CHECKPOINT.md).

## 2026-10-24 - Non-Friend Rooms and Directory Coexistence (Unreleased)

- Preserve TrainerOS's deployed meeting features and 32-listing allowance in the
  separate shared-service PR. Keep one independent AbyssME public room per account
  and prevent cross-product overwrite. Pass 22 service tests; no server deployment.
- Repair slow inbox polling starving queued invitations/close messages. Keep
  provider errors bounded and show useful verification/privacy/rate-limit notices.
- Stop replayed host admission or terminal messages from leaving an already-used
  invitation visible after reopening the app; they never restore old membership.
  Cover authenticated sender, incarnation and replay boundaries with regressions.
- Verify automatic temporary friendship, cleanup and Keep using real accounts on
  Retroid and an Android emulator (four successful role runs). Combined Debug
  builds and 292 JVM tests pass. Public
  release files are unchanged. [Evidence and limits](docs/FLUXER_NONFRIEND_CHECKPOINT.md).

## 2026-10-24 - Live Two-Account Chat and Private Rooms (Unreleased)

- Verify normal friend request/acceptance and two-way web/Retroid messages with
  authorized test accounts. Complete browser-approved sign-in on a second Android
  instance, without bypassing its pending email-verification restrictions.
- Repair discarded room invitations caused by independent device clocks. Share a
  bounded future-deadline tolerance across room, directory, publication and contact
  messages; retain strict expiry, replay, authenticated sender and offer ownership.
- Give Friends its own contact status instead of the empty chat-list message.
- Pass 287 JVM tests, 12 Retroid chat/friend UI checks, one assisted live sign-in
  and four live private-room role runs. Retroid and the emulator exchange host/guest
  roles, recreate screens, maintain heartbeats, leave and close. Save labelled
  live-account screenshots. [Evidence and limits](docs/FLUXER_LIVE_PAIR.md).
- Public APK and shared service unchanged. Non-friend contact cleanup, public
  publication and game adapters still need their own live acceptance.

## 2026-10-24 - Live Fluxer Sign-in and Community Access (Unreleased)

- Complete browser-approved sign-in with an email-verified test account on
  Retroid. Verify session restore in a new process and after activity recreation.
- Verify automatic membership in the shared lobby community and authenticated
  directory loading; independently observe membership in the Fluxer web client.
  No compatible rooms were available during this check.
- Add two explicitly opted-in Android live checks; both passed. No production
  runtime changes, public APK update or server deployment in this checkpoint.
  Chat exchange, friends, room publication and playable multiplayer still need
  their own acceptance. [Evidence and limits](docs/FLUXER_LIVE_ACCOUNT.md).

## 2026-10-24 - Temporary Room Contacts and Keep (Unreleased)

- Connect admitted room members to the account-private temporary-contact journal
  and authenticated private-message transport. Invitations and directory browsing
  never create friendships; existing relationships remain outside automatic ownership.
- Add Keep as friend, connection/cleanup status and Open Friends to My room.
  Resume unfinished cleanup from the journal without restoring stale room readiness.
- Coordinate manual friend mutations with automatic ownership through a shared
  lease. Keep persistence/host acknowledgement precedes manual changes; late
  callbacks release the lease without mutating another account. Prevent premature
  Keep acknowledgement while a provider creation is still pending.
- Prioritize current participants and directory replies, rotate historical contacts,
  and retain eligibility of active DMs beyond the recent-conversation cache.
- Pass 279 JVM tests, 34 Retroid Android checks, combined Debug app/test builds
  and lint. Save two native fixture-labelled captures. [Evidence](docs/LOBBY_CONTACTS.md).
  Ordinary registration with a new disposable mailbox was rejected by Fluxer;
  live authenticated two-account acceptance remains open. Public APK/server unchanged.

## 2026-10-24 - Rooms, Invitations and Confirmed Publication (Unreleased)

- Add My room: create invite-only/open/approval rooms, invite a friend, accept or
  decline invitations, approve requests, remove players and leave/close with confirmation.
  Bind the native screen to authenticated private-message delivery and host authority.
- Add shareable room locators and directory-to-room navigation with explicit
  confirmation. A link is not a secret invitation and cannot bypass host policy.
- Preserve room ownership across rotation and navigation in the app process;
  fence old account callbacks, expire stale joins and invalidate readiness when
  membership or connections change. Ready remains disabled without a real adapter.
- Persist publication intent/revision before writes; add private correlated bot
  results in TrainerOS PR #260 and explain the cross-product one-room conflict.
  Do not treat a sent message as successful publication or lost replies as success.
- Use the existing styled game-menu dialogs for room actions, compact the screen,
  and distinguish disabled Ready. Repair stale admission/reconnection status,
  coalesce obsolete queued snapshots and bound the full-room wire payload.
- Pass 265 JVM tests, 32 Retroid Android checks, combined Debug builds/lint and
  19 shared-service tests; save five labelled screenshots. [Evidence and limits](docs/LOBBY_ROOMS.md).
  The shared bot is not deployed, live authenticated acceptance remains open,
  and no public APK or playable-online-game claim is added.

## 2026-10-24 - Compatible Lobbies and Community Access (Unreleased)

- Add Lobbies to the Library menu, with search, free-seat filtering, refresh,
  expiry and direct access to Chats/Account. Hide unrelated TrainerOS and unknown
  runtime advertisements rather than offering a false Join action.
- Automatically attempt to join the verified shared community when first needed.
  Persist the attempt per account, reconcile uncertain replies without replaying
  the join, and offer explicit retry after an error. Ordinary offline play is unchanged.
- Prepare a versioned extension in [TrainerOS PR #260](https://github.com/EriArk/TrainerOS/pull/260),
  keeping one public room per account across both products and preserving old readers.
  The shared service is not deployed; the original dirty TrainerOS checkout is untouched.
- Pass 222 JVM tests, 28 Retroid Android checks, combined Debug app/test builds and
  lint; the shared service passes 15 Python tests. Save five fixture-labelled device
  screenshots. [Evidence, device checks and limits](docs/LOBBY_DIRECTORY.md).
  No public APK update, actual room joining or playable online multiplayer.

## 2026-10-24 - Fluxer Friends and Requests (Unreleased)

- Add Friends beside Chats and to the Library menu. Search friends, incoming/
  outgoing requests and blocked accounts; add someone by full Fluxer tag.
- Accept, decline or cancel requests; remove friends and block/unblock with
  confirmation. Recheck the relationship before acting, reject stale actions
  and reconcile uncertain replies without automatically repeating a write.
- Open a friend's direct conversation while keeping its draft; Back returns to
  Friends. Opening a conversation does not send a message. Account changes
  dismiss pending actions and clear private state.
- Pass 187 JVM tests and 21 Retroid Android checks, plus combined Debug app/test
  builds and lint. Fix numeric tag suffix normalization and reject mismatched
  relationship/user identities. Check portrait, landscape, light/dark themes,
  request acceptance, confirmation, tag validation and lost-reply reconciliation.
- [Evidence and limits](docs/FLUXER_FRIENDS.md),
  [six fixture-labelled screenshots](screenshots/development/2026-10-24-fluxer-friends/README.md).
  Tests use simulated contacts; real two-account friend/chat acceptance remains
  open. Only a separate local Debug APK was installed. No public APK, server,
  bot or Nextcloud update. Compatible rooms and online gameplay remain later stages.

## 2026-10-24 - Private Fluxer Chats (Unreleased)

- Add Chats to the Library menu and Open chats to a securely signed-in account.
  Browse/search existing direct and group conversations, read earlier messages,
  keep separate drafts in memory and send text from a native Android screen.
- Use two panes on wide landscape screens and a list/conversation flow on narrow
  screens. Keep the composer and latest messages visible with the keyboard, and
  preserve drafts across rotation. Light/dark themes and controller focus follow
  the existing UI; account changes clear private conversation state.
- Handle blocked accounts, expired sessions, inaccessible conversations and rate
  limits. Unknown delivery is not silently resent; an explicit retry reuses its
  nonce within a bounded window. Late responses cannot restore the wrong account
  or erase a successful send. Recheck Account when returning from chats.
- Pass 161 JVM tests and 16 Retroid Android checks, including fixture chat UI,
  keyboard, Unicode draft rotation, actual Retry popup and the live anonymous
  account handoff. Real authenticated chat/restore/logout still need acceptance.
  [Evidence and limits](docs/FLUXER_CHATS.md),
  [fixture-labelled screenshots](screenshots/development/2026-10-24-fluxer-chats/README.md).
- Install only a separate local Debug APK. No public APK, bot or server update.
  Friends, compatible live lobbies and playable online games remain later stages.

## 2026-10-24 - Fluxer Account Screen (Unreleased)

- Add Fluxer account to the Library menu and Settings. Sign-in uses an approval
  code on the official Fluxer website, with no password form inside AbyssME.
- Add verified-session restoration, encrypted Android Keystore storage excluded
  from backups, sign-out and explicit local removal when the service is offline.
  Expiry, rate limits, cancelled/late responses and failed saving are handled
  without silently claiming success. Rotation preserves an active sign-in.
- Keep ordinary offline play unchanged. Chats, friends and compatible public
  lobbies remain subsequent stages, not completed features.
- Pass 133 JVM checks and ten Retroid Android checks, including live anonymous
  handoff creation/pending polling/cancellation and light/dark account layouts.
  Account approval and authenticated requests still need live acceptance.
  [Evidence and limits](docs/FLUXER_ACCOUNT.md),
  [development screenshots](screenshots/development/2026-10-24-fluxer/README.md).
- Install only a separate local Debug APK. No new release asset or server change.

## 2026-10-24 - Lobby Lite Foundation (Unreleased)

- Adapt TrainerOS's temporary lobby-contact lifecycle to Android Java, including
  account-local atomic journaling, Keep as friend, bilateral cleanup, recovery,
  pre-existing relationship protection and late-reply/rate-limit handling.
- Add the host room/preparation/Ready model with exact game/adapter identity,
  generation checks and one launch attempt; keep lobby and game lifetimes separate.
- Add bounded L2CAP packet framing over a supplied ordered stream. Preserve
  partial/coalesced packet boundaries, negotiated MTUs and close behavior without
  modifying the existing physical Bluetooth backend.
- Pass 111 JVM tests and four Retroid Android checks. Fix Android's trusted
  system-directory alias handling found during the device pass while retaining
  account/journal symlink rejection.
- This is an internal foundation, not playable online multiplayer: authentication,
  Lobby UI, P2P transport and virtual game-network integration remain unwired.
  No public APK or server update. [Details and evidence](docs/MULTIPLAYER.md).

## 2026-10-24 - 0.5.0 Beta 1 (Released)

- Publish 0.5.0-beta.1, code 310, as a new release approved by the maintainer,
  preserving older APKs and immutable source tags. Published 2026-10-23 at
  21:32:23 UTC (2026-10-24 in the maintainer's timezone).
- Enable the verified Java/Mophun image presets and experimental enhancements
  in Release: Pixel sharp, Smooth, FSR, xBRZ, CRT EasyMode, optional frame
  interpolation and Mophun CPU budget. Defaults remain unchanged. Imported
  profiles with explicitly enabled experimental settings now apply in Release.
- Include Integer picture size, aligned Mophun LCD geometry, processed Mophun
  capture, Java cadence/input fixes and interrupted-import recovery developed
  since r1. Preserve existing games, saves and per-game settings on upgrade.
- Symbian/N-Gage remains included, but does not gain these new GPU effects.
  No claim of universal 60 FPS, full-game acceptance or proportional speedup.
  [Release notes](docs/releases/v0.5.0-beta.1.md).
- Verify the signed upgrade on Retroid, with 327 readable external files
  unchanged, actual shader trials and native Snakes gameplay. Publish five
  matching APK/source/checksum assets; anonymous APK/checksum downloads match.
  Add [signed-app screenshots](screenshots/releases/v0.5.0-beta.1/README.md) and
  [verification boundaries](docs/releases/v0.5.0-beta.1-checks.md).

The development entries below retain their original checkpoint labels. Their
Debug-only/unreleased descriptions are superseded by this release where listed
above; local audition tools and private game captures are not runtime features.

## 2026-10-23 - Faster xBRZ Without Lowering Resolution (Unreleased)

- Analyze xBRZ edges once per guest pixel, then resolve the original ordered
  blends at output resolution. Cache the decision texture through output-only
  resizes and invalidate it for new guest frames, size changes and mode resets.
- Keep the original single-pass path for small scales. Do not add interpolation,
  FSR, reduced-resolution processing or different edge thresholds.
- Verify the selected captured frame against the original shader with exact
  pixel agreement on Retroid. Paired processing cost falls from about 44.2 to
  6.9 ms in that fixture; this is not a whole-game FPS measurement.
- Update adaptation provenance, regression fixtures and evidence. Public APKs,
  defaults and Symbian are unchanged; this remains opt-in Debug functionality.
  [Evidence and limits](docs/checks/2026-10-23-xbrz-two-pass.md).

## 2026-10-23 - xBRZ and CRT EasyMode Presets (Unreleased)

- Integrate the two owner-selected shaders as standalone per-game Java/Mophun
  image presets in the experimental Debug menu, with live Try / Keep / Undo.
- Disable FSR, smoothing, interpolation and LCD decoration when selecting either
  preset; preserve game geometry, rotation, speed, CPU budget and controls.
- Reuse the bounded shared GPU pipeline, crop texture padding before filtering,
  cache repeated frames and retain ordinary rendering as a failure fallback.
- Include original upstream shader notices and pinned provenance. Verify output,
  menu state, serialization and surface recovery on Retroid; do not change the
  public beta, Symbian rendering or existing profile defaults.
  [Evidence and limits](docs/checks/2026-10-23-retro-shader-integration.md).

## 2026-10-23 - Retro Shader Selection (Local Audition)

- Compare ten standalone retro filters and an unfiltered control using the same
  captured game frame on Retroid. Include SuperEagle, HQ2x/3x/4x, xBR no-blend,
  xBRZ, ScaleFX, Advanced Cartoon, CRT EasyMode and CRT Geom.
- Export individually numbered images without FSR, interpolation or an extra
  LCD overlay. Preserve opaque capture for RGB-only shaders and adapt a CRT
  macro/local-name collision without changing its formulas.
- Add a reproducible, opt-in test harness and staging helper; shaders and game
  captures remain local, outside APK assets. All 11 Retroid cases pass; the
  emulator attempt ends before testing in a startup ANR. No production menu,
  saved profile or public release changes. Owner selection is pending.
  [Evidence and limits](docs/checks/2026-10-23-retro-shader-audition.md).

## 2026-10-23 - Same-Frame Visual Review (Development Only)

- Export labelled Pixel sharp, Smooth and FSR 0/50/100% comparisons from one
  captured game frame through the actual Retroid GPU, with matching zoomed crops.
  Keep LCD and interpolation off for the spatial comparison.
- Capture a separate three-frame synthetic interpolation comparison. These are
  composed diagnostics, not five live screenshots or proof of perceived smoothness.
- Pass 10 targeted Retroid checks. Runtime code and public APKs are unchanged;
  visual acceptance is pending. [Evidence](docs/checks/2026-10-23-visual-review.md).

## 2026-10-23 - Small-Object Interpolation and GPU Surface Recovery (Unreleased)

- Recover intermediate positions for small sprites on verified uniform
  backgrounds, including motion across neighboring flow tiles. Preserve static
  HUD details and prefer real pixels for uncertain matches or occlusion.
- Reject conflicting neighbor motion and never override a locally rejected
  match. Keep guest speed, the 50 ms interpolation window and image presets intact.
- Invalidate Mophun GPU presentation/capture when its surface is destroyed;
  fence old acknowledgements across pause and recreation. This repairs a stale
  capture request reproduced during the extended device checks.
- Verify 102 selected Retroid checks, 49 emulator GPU checks and 75 JVM tests; keep effects Debug-only
  and off by default. No public APK update or Symbian rendering change.
  [Evidence, cost and limits](docs/checks/2026-10-23-sparse-motion.md).

## 2026-10-23 - More Reliable Intermediate Frames (Unreleased)

- Fix inconsistent pixel selection during odd-pixel motion in the shared Java
  and Mophun GPU interpolator. Snap the displacement once for both frames.
- Reject ambiguous opposite-direction matches in repeating patterns, retaining
  current real pixels instead of trusting search order or distance bias.
- Refresh the live interpolation phase after motion-pass preparation so CPU-side
  stalls do not replay an already-expired transition. Keep guest timing and the
  existing maximum 50 ms interpolation window unchanged.
- Reproduce both shader defects before repair on Retroid; verify 94 selected
  device checks, 75 JVM tests and the Deep Abyss first-level introduction.
  Effects remain Debug-only/off by default; no public APK update.
  [Evidence and limits](docs/checks/2026-10-23-motion-rounding.md).

## 2026-10-23 - Integer Scaling and LCD Alignment (Unreleased)

- Add Integer picture size for Java and Mophun: use the largest whole-pixel
  magnification that fits, with Fit downscaling when the original is too large.
  Keep source resolution, speed and image filters independent.
- Align Mophun Canvas/GPU output and the LCD mask to the same pixel boundaries,
  including odd viewport/image sizes and all four rotations. Preserve the
  existing Original/Fit/Stretch modes and LCD appearance.
- Expose the mode through the in-game Try / Keep / Undo workflow and Java's
  advanced scale selector; disable the inapplicable percentage input there.
- Reuse Mophun drawing bounds instead of allocating a rectangle every frame.
- Verify 75 JVM tests and 44 selected Retroid checks, including pixel comparisons
  and real-game touch-layout captures. No public APK or Symbian scale change.
  [Evidence and limits](docs/checks/2026-10-23-integer-scaling.md).

## 2026-10-23 - Image Presets and Sharpness Comparison (Unreleased)

- Add Pixel sharp, Smooth and Enhanced (FSR) presets to the Debug Enhancements
  page; move manual filtering/sharpness into Fine tuning. Preserve Custom values
  and the existing Try / Keep / Undo and profile saving workflow.
- Keep interpolation, CPU budget, emulation speed/FPS, LCD effects and geometry
  independent from spatial presets. Do not replace custom shaders or force a
  different Java renderer. Leave existing profiles and release defaults intact.
- Compare identical source frames with the shared GPU pipeline. Pixel sharp
  preserves exact source colors; FSR and linear filtering soften high-frequency
  detail. Static interpolation did not add blur in the regression fixture.
  No title-specific patch or unverified shader change was made.
- Unreleased source/local Debug builds only; no public APK update.
  [Comparison, checks and limits](docs/checks/2026-10-23-image-presets.md).

## 2026-10-23 - Mophun Enhanced Image Capture (Unreleased)

- Save Mophun screenshots and automatic missing covers from the processed GPU
  image, including FSR/sharpening and intermediate frames. Add a per-game
  Enhanced / Original capture choice using Try / Keep / Undo; retain source
  resolution in Original mode. Exclude controls and preserve image rotation.
- Preserve interpolation history during capture, bound readback resources and
  fall back to an at-shutter source snapshot if GPU capture is unavailable.
  Keep PNG encoding/storage off the UI thread and capture missing art before
  releasing GPU resources on Activity pause.
- Fix automatic artwork taking priority over a user-selected icon. Use the
  library's shared artwork precedence; do not overwrite existing custom images.
- Unreleased source/local Debug checks, not a public APK update. GPU effects
  remain Debug-only and off by default. [Evidence and limits](docs/checks/2026-10-23-mophun-capture.md).

## 2026-10-23 - Shared GPU Enhancements for Mophun (Unreleased)

- Add optional Mophun GLES presentation using the same FSR 1.0, sharpening,
  motion interpolation and load protection as Java. Keep Canvas output when
  effects are off or GPU rendering fails; do not change guest timing or saves.
- Preserve touch keypad/gamepad overlays, LCD effects, rotation and game-area
  clipping. Expose image effects beside CPU budget in the Debug per-game
  Enhancements page, using the existing Try / Keep / Undo workflow.
- Stamp completed Mophun frames atomically and avoid copying/uploading duplicate
  host redraws. Keep shader work outside the guest snapshot lock, bound retained
  frames and release resources on Activity pause or disabling effects.
- Debug-only, opt-in and off by default. No public APK, tag or release update.
  At this checkpoint, in-app screenshots still exported source pixels; the
  subsequent capture change above removes that limitation.
  [Checks and remaining limits](docs/checks/2026-10-23-mophun-gpu.md).

## 2026-10-23 - Yield Interpolation Under Rendering Pressure (Unreleased)

- Temporarily stop optional motion search/intermediate redraws when CPU
  submission repeatedly exceeds the refresh budget or GPU work remains pending
  past that budget. Finish the current pair with real pixels instead of freezing
  an intermediate image. Keep incoming guest frames and FSR presentation.
- Add a bounded EGL 1.5 completion probe with zero-timeout polling and CPU-only
  fallback. No GPU timer, requested GPU wait, frame readback or extra guest-buffer
  lock. Recover after 500 ms and healthy submissions rather than oscillating.
- Keep saved settings, guest clocks/input and FPS limits intact; reset transient
  protection on pause, context recreation or disabling interpolation. Add policy,
  actual-pixel, optional-fence and Canvas integration checks.
- Debug-only and off by default, with no public APK/release change.
  [Evidence and limitations](docs/checks/2026-10-23-interpolation-load.md).

## 2026-10-23 - Pace Intermediate Frames From Guest Submissions (Unreleased)

- Timestamp completed pixels in Canvas repaint, GameCanvas flush and extended
  image submission. Carry that timestamp with the same image/serial snapshot;
  a delayed GPU upload no longer starts another full presentation delay.
- Spread interpolation over the actual source interval at stable 20/25/30 FPS.
  Raise the maximum window from 33.3 to 50 ms, trading up to 16.7 ms more
  presentation delay at 20 FPS for steadier motion. Skip an overdue interval's
  prefix rather than replaying its entire motion faster.
- Keep presentation time monotonic; cover variable cadence, late draws, clock
  discontinuities, multiple host refresh rates and actual GPU pixel positions.
  Preserve input processing and the guest-buffer unlock boundary.
- Effects remain Debug-only, opt-in and off by default. No guest clock, ordinary
  rendering, public APK or release change. [Evidence and limits](docs/checks/2026-10-23-interpolation-cadence.md).

## 2026-10-23 - Guard Interpolation Against False Motion (Unreleased)

- Preserve newly appeared/disappeared pixels when a neighboring block's motion
  cannot explain both frame endpoints. Include diagonal detail in matching and
  reject templates that rely on repeated border pixels.
- Add a coarse GPU-only scene-cut guard so an accidental local match does not
  leave a ghost across a broad image transition. Keep normal horizontal,
  vertical and diagonal scrolling, and recover on the following frame.
- Reproduce four defects on the previous Retroid Debug build before applying
  shared shader fixes. Add seven regression tests, including scrolling and
  reset/recovery controls. [Evidence and limits](docs/checks/2026-10-23-motion-guards.md).
- No guest timing/input, ordinary rendering or effect-default change. Effects
  remain Debug-only and opt-in; no public APK or release update.

## 2026-10-23 - Reduce EASU Work on Flat Regions (Unreleased)

- Reuse EASU sample coordinates and avoid eight outer texture fetches plus
  filter arithmetic when the four nearest RGB colors exactly agree. Preserve
  guest resolution, full filtering at edges and the existing output clamp.
- Keep branchless evaluation on software renderers after detecting a large
  SwiftShader control-flow regression. Shader selection needs no user setting
  and does not depend on game names.
- Add a frozen pre-optimization shader in test assets, full-image comparisons
  across synthetic scenes/phone resolutions and paired content-dependent cost
  measurements. [Evidence and limits](docs/checks/2026-10-23-easu-flat-regions.md).
- Effects remain Debug-only, opt-in and off by default; no public APK update.

## 2026-10-23 - Fused Sharpening and Presentation (Unreleased)

- Apply experimental FSR sharpening directly during final Canvas presentation,
  instead of writing and then copying a separate output-sized texture. Keep the
  same RCAS equations and restore the normal shader state for surface callbacks.
- Save one output-sized RGBA target (about 2.64 MiB at 720x960) on the Canvas
  path. This does not change guest resolution, image defaults or emulation speed.
- Retain the texture-output path for same-GPU quality and cost comparisons;
  cover rotations, padding, fractional scale, sharpness, interpolation, cached
  draws and disabling/resetting effects. See
  [verification and measured costs](docs/checks/2026-10-23-enhancement-presentation.md).
- Keep effects Debug-only and opt-in. No public APK or release asset update.

## 2026-10-23 - Separate Guest Drawing From Enhancement Passes (Unreleased)

- Release the Java guest-buffer lock immediately after texture upload and
  geometry capture. Motion estimation, FSR, sharpening and final presentation
  now run without blocking new guest-buffer writes for their entire duration.
- Keep a GL-owned vertex snapshot and the uploaded frame's identity. Concurrent
  resize/rotation does not mutate the vertices being presented, and the FPS
  counter cannot count a newer submission before it is drawn.
- Preserve bounded textures, idle caching and reset/fallback behavior without
  an extra CPU frame copy. Expired interpolation skips unnecessary motion search.
- Reproduce the old locking problem on Retroid, then verify concurrent guest
  flush/input, uploaded-pixel ownership and colored corners through rotation.
  See [evidence and remaining limits](docs/checks/2026-10-23-enhancement-upload.md).
  Enhancements remain Debug-only and off by default; no public APK change.

## 2026-10-23 - Interpolation and GPU Refinement (Unreleased)

- Cap the experimental interpolation window at 33.3 ms instead of 100 ms.
  Slow games hold the completed image afterward; this is not universal 60 FPS.
- Protect unchanged HUD/text pixels and viewport edges from motion warping;
  reject inconsistent color channels instead of blending a ghost image.
- Skip motion search for already-fast streams and static blocks; reuse template
  samples and cached shader uniform locations. Skip completed-frame resolve.
- Fix ambiguous thin-edge motion matching using adjacent pixel samples and
  pixel-center sampling; verify horizontal and vertical motion in both directions.
- Fix FSR changing pixels at native size with zero sharpness. Run EASU only for
  real upscaling and skip RCAS at zero strength, including padded Canvas input.
- Keep the features Debug-only, opt-in and unreleased. See
  [checks and limits](docs/checks/2026-10-23-enhancement-refinement.md).

## 2026-10-23 - Experimental Image Enhancements and Mophun CPU Budget (Unreleased)

- Add opt-in, Debug-only Java OpenGL ES FSR 1.0 upscaling with adjustable RCAS
  sharpness and a separate motion-estimated frame-interpolation prototype.
- Align intermediate redraw requests with Android animation/vsync callbacks;
  cache completed unchanged output. Count guest frame submissions rather than
  synthetic redraws in the FPS counter.
- Reset interpolation history on menu/background transitions, resize and context
  recreation; restore original rendering after shader/FBO errors. Bound texture
  allocation and do not silently replace custom shaders or renderers.
- Add per-game Mophun CPU budgets of 100/150/200/300%, changing VM instructions
  per scheduling slice without changing SDK time or the frame cap. This is not
  a calibrated CPU frequency or a guaranteed speed increase.
- Use the existing Try / Keep / Undo and profile serialization paths. Existing
  profiles default off/100%; Release builds hide and ignore the experimental
  options. Preserve AMD's MIT notice and document the exact shader provenance.
- Retroid and emulator validation, GPU cost and remaining quality/latency limits
  are recorded in [the evidence report](docs/checks/2026-10-23-enhancements.md).
  No public APK or release tag was changed; Symbian behavior is unchanged.

## 2026-10-20 - Java Sample: Input, Screen Cleanup and Import Recovery (Unreleased)

- Sampled 20 supplied Java variants across older MIDP, Nokia APIs, Canvas,
  GameCanvas and M3G, recording the actual checkpoint reached for each.
- Preserve complete button taps between GameCanvas polls; handle held aliases
  independently and reset stale input across hide/resume.
- Rebuild missing/empty prepared files when reopening their original JAR,
  retaining the installed entry, settings and RMS data.
- Remove obsolete Canvas controls and graphic layers when leaving for a native
  LCDUI menu; restore them when returning to the game.
- Added regression coverage with before-fix failures. Remaining auto-resolution
  and startup findings are documented, not hidden behind per-title patches.
  Emulator evidence only; public APKs unchanged.
  [Results and limits](docs/checks/2026-10-20-java-game-sweep.md).

## 2026-10-20 - Java Frame Cadence Corrections (Unreleased)

- Keep the shared frame limiter's cadence through small scheduler oversleeps,
  without accumulating catch-up work after a pause or a missed period.
- Preserve redraw requests arriving during parallel software/hardware Canvas
  presentation. Bursts still coalesce to the latest frame.
- Identified the Retroid collection's Metal Slug Mobile Impact and confirmed its
  own 100 ms game loop. No title-specific patches, fake CPU setting or claim of
  converting that game to 60 FPS.
- Fresh JVM checks: 49 passes; Android 15 emulator: 37 passes; Debug build/lint
  passed. Retroid unavailable; release APKs unchanged.
  [Evidence and limits](docs/checks/2026-10-20-java-frame-cadence.md).

## 2026-10-19 - Beta 3 Revision 1 Published: Configurable Fast-forward

- Add temporary per-game 150/200/300/400% acceleration for Java, Mophun and
  Symbian/N-Gage, with on-screen toggle, direct game-menu action and controller
  Hold/Toggle mapping. Triggers support both axes and digital events without
  leaking the reserved input into the game.
- Restore the previous speed/frame cap on stop, menu/focus loss and controller
  disconnect. Keep activation out of saved profiles and backups; fast-forward
  settings participate in Try/Keep/Undo. Extend shared clocks/audio to 400%.
- **Released:** 0.4.0-beta.3-r1, code 309, on the existing Beta 3 release page.
  Original assets/tag retained; no new release page. Matching source tag points
  to `0b22cb63`. All five uploaded revision asset digests/sizes matched; public
  APK/checksum downloads were verified. GitHub Actions remains disabled.
- Final signed build, production guards and lint passed (zero lint errors).
  Fresh JVM run: 44 passes. Final Retroid shared UI/live Java, Mophun and N-Gage
  check: six passes; final phone-emulator UI rerun: six passes. Earlier clock,
  audio and controller suites are detailed in the evidence record below.
  Signed upgrade from 308 preserved all 329 readable external-file hashes;
  the library and Bounce Tales menu/fast-forward smoke check passed.
  No full-game, physical-button comfort or listening acceptance is claimed.
  [Behavior and limits](docs/FAST_FORWARD.md),
  [verification](docs/releases/v0.4.0-beta.3-r1-checks.md).

## 2026-10-19 - 0.4.0 Beta 3 Published

- **Released:** [0.4.0 Beta 3](https://github.com/EriArk/JavaEmulator/releases/tag/v0.4.0-beta.3),
  code 308, at 03:54:59 UTC. Includes the LCD effects/export, library navigation
  and portable native titles described in the preparation entries below.
- Source tag `6245cad0`; final clean signed build, APK guards and lint passed.
  Fresh JVM run: 39 passes. Installed the final APK on Retroid over the candidate;
  all 329 readable external-file hashes matched and the library reopened.
- Exported and restored all 49 pinned engine archives; resolved sources for 118
  runtime artifacts. Uploaded APK, matching app source, dependency/native source
  bundles and checksums. All five remote digests/sizes matched. Downloaded APK
  and checksums before publication, then verified an unauthenticated public APK
  download after publication.
- Updated README, download pointers and status for announcement/site handoff.
  No APKs added to Git, no Actions enablement, website or Nextcloud deployment.
  [Verification and limits](docs/releases/v0.4.0-beta.3-checks.md).

## 2026-10-19 - Portable Symbian titles and Beta 3 preparation (historical checkpoint)

- Custom Symbian/N-Gage card titles now belong to virtual-phone data and travel
  with phone backups, including subsequent edits and re-exports. Existing local
  title preferences migrate without replacing newer edits.
- Archive format 3 validates title metadata before restoring a separate phone.
  Formats 1 and 2 remain readable; new archives need Beta 3 or newer at the
  destination. Android row IDs, favorites and play history remain local.
- Failed title saves leave the editor open. Retroid passed 21 backup/artwork
  checks, a complete restore-to-launcher/native-startup flow, 20 shared
  library/LCD checks and a separate artwork UI recreation check. Conditional
  skips and evidence limits are listed in the
  [checkpoint](docs/checks/2026-10-19-phone-titles.md).
- Next candidate is 0.4.0-beta.3, code 308. Public GitHub release is still
  0.4.0-beta.2 as checked on 2026-10-19; no publication or site/cloud deployment
  is implied by this preparation entry.
- Signed candidate built with clean release/guards/lint and 39 fresh JVM passes.
  Installed over Beta 2 on Retroid; all 329 readable external-file hashes were
  retained and the 40-game library opened. Phone emulator: 21 passes and one
  optional capture skip. [Candidate details](docs/releases/v0.4.0-beta.3-checks.md).

## 2026-10-19

- **Local, unreleased after 0.4.0 Beta 2:** improve library navigation with a
  persisted platform filter combined with Recent/Favorites, per-collection scroll
  restoration and Play last. Expose favorites consistently on touch, group title
  and artwork under Edit card, and retain native custom titles across rescans.
  Correct stale asynchronous filter results, locale-dependent search, late native
  selection loss and scroll-margin drift. Capture light phone and dark handheld
  interfaces; keep release packages and existing game files unchanged.
  [Verification and limits](docs/checks/2026-10-19-library-session.md).

- **Local, unreleased after 0.4.0 Beta 2:** add per-game Clean / With LCD effect
  screenshot export for Java, Mophun and Symbian/N-Gage. PNGs exclude app controls;
  LCD export size is bounded, and old profiles keep Clean by default. Correct
  uneven LCD grid bands at fractional scales and use logical Mophun pixels even
  with HD rendering. Mophun exports now honor image rotation; Java raw capture
  no longer risks sharing its live bitmap with screenshot processing.
  [Verification and availability](docs/checks/2026-10-19-lcd-export.md).

- **Local, unreleased after 0.4.0 Beta 2:** add Off / LCD Soft / LCD Classic
  screen effects to Java, Mophun and Symbian/N-Gage. Shared Display controls
  expose intensity and reversible per-game trials. Grid geometry follows guest
  pixels and rotation, fades at low scale and leaves touch controls/menu pixels
  alone. Existing profiles remain Off. Verified mode changes, Undo and saved
  selection after relaunch on Retroid and the emulator; 34 focused checks passed
  on each, plus 39 JVM tests. A short Mophun menu sample showed no extra jank;
  this is not a whole-game FPS guarantee. Fresh screenshots and documentation
  added. Removed Android's unwanted full-frame focus tint on the Mophun game
  surface without changing menu focus. Production app and published Beta 2
  unchanged; no release/upload.
  [Verification](docs/checks/2026-10-19-lcd-effects.md).

## 2026-10-18

- **Released:** [0.4.0 Beta 2](https://github.com/EriArk/JavaEmulator/releases/tag/v0.4.0-beta.2),
  code 307, at 20:22 UTC. Publishes the three visual styles, per-game touch layout
  editor, compact library, native custom artwork and version-2 phone backups
  described below. Source tag `ac698c24`; final signed rebuild and production
  guards passed, then installed on Retroid without uninstalling. All five
  uploaded asset sizes/digests matched; APK and checksums were downloaded again
  and matched before publication. Updated README, status, download pointers and
  five signed-device screenshots. GitHub Actions remains disabled. No website
  or Nextcloud deployment. [Verification](docs/releases/v0.4.0-beta.2-checks.md).

- **Release preparation, 0.4.0-beta.2 (307):** combine the visual styles, touch
  layout editor, compact library and native artwork/backup changes below.
  Clean signed build, production guards and lint passed. Upgrade over Beta 1
  preserved all 329 readable external files. Verified signed touch placement
  persistence after game relaunch and captured five fresh interface screenshots.
  Fresh checks: 39 JVM passes, 66 Retroid and 36 emulator instrumentation passes;
  one optional capture skipped per device. Source inventory and fresh native
  source restoration passed. Not yet published at this checkpoint.
  [Evidence and limits](docs/releases/v0.4.0-beta.2-checks.md).

- **Local, unreleased after 0.4.0 Beta 1:** include custom Symbian/N-Gage covers
  and icons in whole-phone backups. Restore artwork atomically with the new
  phone, keeping the original unchanged; support re-export after artwork edits
  or resets. Continue reading version-1 backups; new version-2 backups require
  this implementation. Validate image sizes, decoding, paths and file hashes.
  No new release, upload or production-app replacement.
  [Verification](docs/checks/2026-10-18-symbian-artwork-backup.md).

- **Local, unreleased after 0.4.0 Beta 1:** extend the existing Artwork menu to
  Symbian, N-Gage and N-Gage 2.0 cards. Choose separate cover/icon images or
  restore each automatic image independently. Keep overrides separate from
  generated art and isolated by system/UID. Fix picker callbacks rejecting
  native cards' negative IDs; refresh both the library and selected detail art.
  Rescan, recreation, invalid image and cross-system isolation checks added.
  At this checkpoint custom art was not in phone backups; the follow-up above
  adds it. No release or upload.
  [Verification](docs/checks/2026-10-18-symbian-artwork.md).

- **Local, unreleased after 0.4.0 Beta 1:** add Classic / Retro LCD / High
  contrast styles separately from brightness, with themed cards, menus, mapper,
  installer and touch controls. Add a per-game visual touch layout editor with
  drag/nudge/resize, separate orientation/layout placements and the existing
  reversible preview/save workflow. Improve square-screen gallery density,
  compact list rows, filter access, large-font header layout and controller focus
  retention. Refresh engine appearance from the main process. Debug builds and
  UI checks only; no new public APK or distribution.
  [Evidence, screenshots and limits](docs/checks/2026-10-18-visual-polish.md).

- **Released:** [0.4.0 Beta 1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.4.0-beta.1),
  code 306, at 15:33 UTC. One signed adaptive APK replaces separate Phone and
  Handheld downloads and includes the unreleased-after-beta.6 improvements below.
  All five uploaded assets matched local hashes/sizes; APK and checksums were
  downloaded and verified. Source tag `d6f42706`. Final signed Retroid checks
  covered migrated Java launch, Always touch preview and automatic rollback,
  plus native Snakes startup/main menu. Source/dependency bundles accompany it.
  Updated README, migration guide and three signed-build screenshots. Actions
  stays disabled. No website or Nextcloud deployment in this checkpoint.
  [Verification and limits](docs/releases/v0.4.0-beta.1-checks.md).

- **Release preparation, 0.4.0-beta.1:** signed unified APK built and installed
  over Handheld beta.6 on Retroid. All 324 readable external files retained
  their hashes before launch. Exported two games through the old signed Phone
  app's menu; restored one new game through the unified migration workflow,
  leaving the existing-game conflict unchecked. Both RMS hashes and all 55
  previous profile field values matched; existing game data stayed intact.
  Corrected the migration help path. Updated download/migration documentation
  for one APK. Clean release build, production guards, zero-error lint and
  118-artifact source inventory passed. No website deployment.
  [Release verification](docs/releases/v0.4.0-beta.1-checks.md).

- **Public source, unreleased 0.4.0-beta.1 (code 306):** unify the primary APK
  for phones and handhelds. Unlock portrait/landscape library and settings;
  retain controller focus and per-game orientation/mapping choices. Add shared
  Auto / Touch / Controller priority and Auto / Always / Off screen buttons.
  Disconnecting releases held input and pauses; reconnecting does not resume
  without user action. Restore full game space when controls are hidden.
  Fix legacy keypad cancellation releasing guest keys. Add Phone migration
  actions through existing save-preserving backup workflows; keep the old app
  intact and explain separate Symbian backups and non-transferred app preferences.
  Keep the old Handheld package ID; retain the Phone flavor only for migration
  tests. No new release, uploaded APK or website deployment.
  [Evidence and remaining release checks](docs/checks/2026-10-18-unified-apk.md).

- **Public source, unreleased after beta.6:** replace the full-width Keep/Undo
  strip with compact shared preview controls for Java, Mophun and Symbian.
  Keep 48 dp touch targets, accessible icon names/tooltips and visible focus;
  use a dark palette in either app theme. Stable timer width avoids layout
  shifts. Preserve game bounds, shortcut-row clearance, preview lifetime and
  existing menu actions. Retroid and emulator each passed 32 UI/settings checks;
  two real Java/Mophun display-trial workflows passed with inspected captures.
  Both combined debug variants built. No new beta or distributed APK.
  [Evidence and limits](docs/checks/2026-10-18-compact-preview.md).

- **Public source, unreleased after beta.6:** deliver the current Java screen
  size before an already-queued paint, suppress stale resize notifications, and
  defer hidden-game resize callbacks until foreground return. Retain GameCanvas
  cached-graphics recovery. Fix black GLES screenshots by rendering before pixel
  readback and using captured dimensions for bitmap conversion. Four focused
  regressions failed before their fixes. Retroid and emulator each passed 61
  checks; a real Java workflow passed four resolution/Home/return/Undo cycles
  without restarting. No new release or APK distribution.
  [Evidence and limits](docs/checks/2026-10-18-resize-resume.md).

- **Public source, unreleased after beta.6:** preserve directly submitted Java
  frames across host-only scale, rotation, smoothing and surface changes.
  Avoid unnecessary guest paint callbacks that could replace the current frame
  with stale/empty graphics; retain callbacks for actual logical size changes.
  Two regressions failed before the fix, then passed with software, GLES and
  hardware surface coverage. Retroid and the Android emulator each passed 56
  checks; two live Java/Mophun display-trial workflows also passed on Retroid.
  Both combined debug variants built; 38 JVM tests per variant and zero-error
  lint passed. This does not resolve every startup black screen. No new APK
  distribution. [Evidence and limits](docs/checks/2026-10-18-display-presentation.md).

- **Public source, unreleased after beta.6:** import Mophun MPN games from ZIP/7z
  through the existing installer. Mixed JAR/MPN archives show one game chooser;
  single-game archives skip it. Correct the combined build's 7z routing and
  retain original source/entry identity. Reimports preserve saves, settings and
  installed cards. Bound extraction and content staging; reject unsafe paths,
  duplicates, invalid or oversized payloads. Retroid passed 56 focused/regression
  checks; the Phone emulator passed 17. A real archive-to-game-menu workflow
  passed on Retroid. No new beta or distributed APK.
  [Evidence and limits](docs/checks/2026-10-18-game-archives.md).

- **Public source, unreleased after beta.6:** Add folder now finds loose Mophun
  MPN, KJX and standalone JAD files, without duplicating same-name JAR/JAD pairs.
  Count only committed additions; report blocked subfolders, loading providers
  and traversal limits. Preserve installed entries and metadata on rescans.
  Mophun installation replaces its discovered placeholder, retains favorites
  and remembers validated source copies without touching saves or profiles.
  Both base/combined debug variants built; 26 focused checks passed on Retroid
  and 26 on the Phone emulator. A real emulator system-picker/import/launch/
  rescan workflow passed. No new beta or APK distribution.
  [Evidence and scope](docs/checks/2026-10-18-game-folders.md).

- **Public source, unreleased after beta.6:** audio follows per-game emulation
  speed through shared Java media/tone players, Mophun session MIDI and Symbian's
  common output. Tempo and pitch change together; no extra setting. Preserve
  paused/prepared state, normal-speed recovery after backend rejection, and
  media-position continuity across native rate changes. Java MMAPI time uses
  the guest clock. Existing Mophun sound enablement is unchanged. Both combined
  debug builds, 32 JVM checks per variant and zero-error lint passed; Retroid
  and the Android emulator each passed 36 shared audio/timing/settings checks.
  Native waveform/rate tests and five live UI checks passed on Retroid, including
  Deep Abyss/Snakes speed trials and Snakes restart/background return.
  Listening quality, Android 16 and complete-game sync are not certified.
  [Evidence and limits](docs/checks/2026-10-18-audio-speed.md).

- **Released:** [0.3.0-beta.6](https://github.com/EriArk/JavaEmulator/releases/tag/v0.3.0-beta.6),
  code 305, published at 09:48 UTC. Both signed APKs and three matching source
  bundles are public. All six uploaded asset digests matched; APKs and checksum
  list were downloaded and verified before publication. Final signed Retroid
  checks covered Java startup/live speed trials and native Snakes launch.
  Handheld upgraded in place; all 323 readable external files retained their
  hashes before launch. Protected/private files were not independently hashed.
  Handheld beta.6 remains installed. Both release builds, production guards and
  lint passed (zero errors, warnings remain). GitHub Actions remains disabled.
  [Release checks](docs/releases/v0.3.0-beta.6-checks.md),
  [three new screenshots](screenshots/releases/v0.3.0-beta.6/README.md).

- **Released in beta.6:** implemented separate per-game
  50-200% emulation-speed presets for Java, Mophun and Symbian, with live Try /
  Keep / Undo. Guest clocks remain continuous across changes; host UI and FPS
  limits stay independent. Java timing conversion uses private cache and leaves
  installed files/saves untouched. Retroid and Android emulator each passed 29
  shared timing/settings checks; Retroid live trials passed in Java, Deep Abyss
  and Snakes. Audio is not time-stretched; not every game's pacing follows
  percentage speed. Includes the earlier native FPS and file-transfer changes.
  [Evidence](docs/checks/2026-10-18-emulation-speed.md).

- **Released in beta.6:** added per-game frame-rate presets to Mophun
  and Symbian/N-Gage through More and Display, with live Try / Keep / Undo.
  Old native profiles retain 60 FPS; Java limits are unchanged. Mophun uses
  the shared monotonic limiter; Symbian covers swaps, window redraws and direct
  framebuffer polling, including safe Unlimited handling. Retroid checks in
  Deep Abyss and Snakes passed alongside shared settings/pacing checks on
  physical hardware and the Android emulator. This is not a percentage-speed
  control or a universal fix for fast-running games.
  [Evidence](docs/checks/2026-10-18-native-frame-rate.md).
- **Released in beta.6:** hardened the shared Symbian file server's
  read, section-read and write bounds; removed an unsafe beyond-EOF write,
  preserved partial-read lengths and supported wide write offsets. Protected
  application lookup and launch with one kernel lock. No per-title exceptions
  or changes to installed game/firmware files. Retroid native checks, both
  combined debug builds, 29 JVM tests per variant and lint passed. Snakes passed
  a title-screen/restart/exit check. Asphalt 3 reached a race but still produced
  a blank screen after restart; the stronger runtime check now fails on that
  result. This is not a complete Asphalt compatibility fix.
  [Evidence](docs/checks/2026-10-18-symbian-file-transfers.md).
- **Released:** [0.3.0-beta.5](https://github.com/EriArk/JavaEmulator/releases/tag/v0.3.0-beta.5),
  code 304, published at 07:00 UTC. Signed Handheld/Phone APKs and matching app,
  dependency and native source bundles are public. All six asset hashes matched;
  both APKs and the checksum file were downloaded and verified before publication.
  Final signed Retroid checks covered Deluxe Quick play/portrait/restart, Mophun
  gameplay, Snakes menus and the retained 39-game library. Both release builds,
  29 JVM tests per variant, APK guards and lint passed (zero errors, warnings remain).
  [Checks](docs/releases/v0.3.0-beta.5-checks.md),
  [seven fresh captures](screenshots/releases/v0.3.0-beta.5/README.md).
  Retroid's official variant is Handheld beta.5; temporary production Phone was
  removed with data retention. GitHub Actions remains disabled.
- **Released in 0.3.0-beta.5:** fixed a shared startup deadlock affecting
  MIDlets that wait for their screen inside startApp(), reproduced with Age of
  Empires II Deluxe 02.00.35. Retained surface-independent rendering and guarded
  pause/resume, declined startup and obsolete queued start requests. No per-game
  exception or changed JAR. [Evidence](docs/checks/2026-10-18-java-startup.md).
- **Verified locally:** Deluxe reached Quick play on Retroid and the Phone
  emulator; Retroid touch navigation, pause/resume and exit worked. Six startup
  regression cases plus 21 Canvas cases passed on the emulator; a preceding
  36-case combined Phone run passed on Retroid. Real Mophun Phone appearance and
  native Snakes shared-control UI tests also passed. Android 16 / Deluxe 02.00.39
  are not claimed verified. Final signed-APK checks are recorded separately below.
- **Released in beta.5:** Phone's upper game shortcuts now open from a
  small edge arrow and collapse after five idle seconds. They overlay the game
  without reserving a portrait row or resizing the image. Normal game/keypad
  touches do not reveal the panel; Handheld access remains unchanged.
- **Released in beta.5:** Phone's Controls page adds a per-game Button
  theme (Follow app / Dark / Light), allowing dark touch controls with light app
  menus. The shared Java/Mophun/Symbian touch deck and top game shortcut buttons
  use the selected palette;
  normal settings preview/Undo/Keep preserves confirmed values.
- **Released in beta.5:** refreshed the Phone number pad with raised key
  faces, clearer digit/letter typography and tactile marks on 5. Landscape uses
  a connected navigation cross. Hit targets, key codes and multitouch behavior
  remain unchanged; the custom Legacy keyboard is not restyled.
  [Appearance checks](docs/checks/2026-10-18-phone-touch-appearance.md).
- **Verified locally:** the Phone control/chrome batch built in both base and
  combined variants with zero lint errors. The final Phone emulator suite passed
  43 selected checks; Retroid passed 34 shared-component/input checks. These do
  not establish physical-phone ergonomics or full-game compatibility.
  A real Phone UI case also passed theme/layout/orientation changes, relaunch
  persistence and auto-hide; seven inspected development screenshots are included.
- **Released in beta.5:** fixed stale Java Graphics targets after buffer
  growth, GameCanvas buffer resizing and size-notification ordering. Hardened
  GLES context/geometry updates and ignored obsolete surface callbacks. These
  address shared resize failure classes, not every game's black screen.
  Stable-size GLES frames reuse texture storage; no measured FPS gain is claimed.
- **Released in beta.5:** recognize explicit paired screen dimensions
  such as LG TargetLCD, and prefer original over target-display resolution.
  No per-title rules or resetting of existing settings.
- **Released in beta.5:** restore transfer source/save/settings folders,
  subfolder access and pending picker state after Android process recreation.
  A returned selection cannot be lost to an automatic rescan; interrupted
  imports/exports are not silently repeated.
  A real emulator process-death/DocumentsUI round trip returned to review with
  the selected game's saves included, without committing an import.
- **Released in beta.5:** protect Symbian replacement sessions from stale
  exits/surfaces and prevent background surface/menu events from resuming games.
- **Verified locally:** both base and combined variants built; zero lint errors,
  29 JVM tests per variant, 98 final emulator checks and 98 earlier Retroid checks.
  A separate Snakes UI/pixel check passed on Retroid. Added Canvas/GameCanvas
  frame-cap coverage; no universal simulation-speed claim. Physical testing was
  initially paused because another app appeared; concurrent device use was an
  unconfirmed inference, subsequently corrected by the owner. Public beta.4 is unchanged.
  Final Phone emulator checks also covered Bounce Tales size trials/Undo,
  restart and exit, with inspected game images rather than a full playthrough.
  [Evidence and limits](docs/checks/2026-10-18-runtime-transfer.md).
- **Physical follow-up:** Retroid passed 100 selected checks with the final
  runtime/transfer fixes, plus two Snakes UI cases. The new opt-in native test
  covers three consecutive restarts and Home/return cycles, inspecting captured
  guest pixels rather than Android menu chrome. This adds regression coverage,
  not a new runtime fix or a full-game/audio/save acceptance claim.
  Bounce Tales also passed 128x160 / 480x800 / 240x320 live trials, Undo,
  restart and exit on Retroid; captured game images were inspected.

## 2026-10-17

- **Released:** [0.3.0-beta.4](https://github.com/EriArk/JavaEmulator/releases/tag/v0.3.0-beta.4),
  code 303, published at 20:32 UTC. Both signed combined APKs, matching app
  source, dependency/native sources and checksums are available. All six
  uploaded digests matched; both APKs and the checksum list were downloaded
  again and verified. Source tag: `7b4742f8`.
- **Included in beta.4:** Gallery now offers Automatic / Wide / Portrait
  cover formats through Library menu. Covers fit without cropping, cards stay
  aligned, and the choice survives activity recreation. Artwork files and
  List/Grid icon behavior are unchanged.
- **Included in beta.4:** square and near-square handhelds use a compact
  library header without the detail pane crowding games. Layout responds to
  available dp, aspect ratio and font scale, not a device-specific rule. Phone
  portrait and short-landscape layouts remain supported.
- **Included in beta.4:** added Restart game to the shared game menu for
  Java, Mophun and Symbian. Confirmation preserves saved settings and discards
  unconfirmed previews. Fixed a stale Symbian menu-dismiss callback that could
  pause the new session. This is not a general black-screen compatibility fix.
- **Verified locally:** both developer variants built; 29 base JVM tests each,
  zero lint errors, emulator layout checks and physical Retroid checks. Bounce
  Tales, Deep Abyss and Snakes restarted to their game menus. New captures and
  explicit verification limits are in the [check record](docs/checks/2026-10-17-gallery-restart.md).
  These development checks preceded the separate signed-release verification.
- **Final release checks:** 29 release JVM tests per variant, no failures/errors;
  lint passed with 403/410 warnings. Both signed variants installed on Retroid.
  Gravity Defied reached its track and restarted; Phone G.R.A.W. 2 reached its
  menu with numeric and Gamepad controls. Only Handheld beta.4 remains installed,
  with 39 library entries. [Verification and limits](docs/releases/v0.3.0-beta.4-checks.md).
- **Post assets:** added [11 fresh beta.4 screenshots](screenshots/releases/v0.3.0-beta.4/).
  Replaced obsolete promotional folders and pinned historical evidence links.
  README and status/download documentation now point to beta.4.

## 2026-10-16

- **Device-only:** added 30 user-supplied Java games to Retroid's Handheld
  beta.3 library, bringing it to 39 entries. Gravity Defied reached its track
  and was added to Favorites. A crashing Doodle Jump fixture was excluded.
  Source hashes and preservation of the original local catalog entries were
  checked; full-game compatibility was not. No app code, APK or public game
  bundle changed. [Checks](docs/checks/2026-10-16-retroid-collection.md).

## 2026-10-15

- **Released:** [0.3.0-beta.3](https://github.com/EriArk/JavaEmulator/releases/tag/v0.3.0-beta.3),
  code 302, published at 19:16 UTC with both signed APKs, matching source bundles
  and checksums. All six uploaded digests matched; both APKs were downloaded
  again and verified. The October 15 changes below are now included in this
  release; their earlier "unreleased" labels describe the development checkpoints.
  Retroid retains only the latest Handheld package, with nine game entries;
  17 old/alternate packages were removed while retaining their data.

- **Included in beta.3:** fixed N-Gage card identification
  in a mixed SIS/card phone, shared by the catalog, library and removal checks.
  Native regressions cover multiple cards and hidden-app exclusions. Both signed
  variants built, passed APK guards/lint and 25 JVM tests each, and upgraded on
  Retroid. Snakes reappeared without reimport and reached gameplay; the Phone
  Gamepad and shortcut choices survived the upgrade. Beta.2 was withheld before
  publication and its source tag is unchanged.
  [Checks](docs/releases/v0.3.0-beta.3-checks.md),
  [fresh captures](screenshots/releases/v0.3.0-beta.3/).

- **Withheld candidate:** 0.3.0-beta.2, code 301, combined signed Handheld and Phone
  APKs. Both release JVM suites passed 25 tests; production-content guards and
  lint passed (402/409 warnings retained). Both signed variants upgraded from
  code 300 on Retroid. Phone shortcuts, both decks and a haptic request were
  checked in the final APK. Matching source/dependency materials are prepared;
  this checkpoint is not yet public availability.
  [Release checks](docs/releases/v0.3.0-beta.2-checks.md).

- **Public source, unreleased:** added On-screen shortcuts to More and Playing
  settings. Java Phone can hide Display and Screenshot independently while
  retaining Menu and both menu actions; preferences survive game/UI transitions.
  Restored tactile feedback to Phone/Gamepad touch controls across Java, Mophun
  and Symbian, with one pulse per new virtual key rather than per direction or
  repeat. The shared Controls page exposes the existing per-game setting with
  Try / Keep / Undo; Android touch-feedback policy remains respected. Physical
  controllers do not gain automatic vibration. Retroid Phone passed 47 checks,
  Handheld 45 with two Phone-only skips, and the Phone emulator 43. A Retroid
  touch pulse was confirmed by Android's vibration service, not by a human
  sensation check. No public APK update.
  [Details and screenshots](docs/checks/2026-10-15-phone-shortcuts-feedback.md).
- **Public source, unreleased:** separated Java game screen startup from Android
  surface creation so early buffered frames are not discarded while the host
  prepares its view. Fixed obsolete screen callbacks, hidden repaint state,
  fullscreen-size notification on return and deferred/duplicate game alerts.
  Lifecycle work stays queued in immediate-event mode to avoid a Display lock
  deadlock. Added 15 shared-mechanism regression cases, with no game-specific
  branches or settings. Both Retroid variants and the Android 15 Phone emulator
  passed 43 focused checks each. Ghost Recon reached the first level on Retroid;
  its historical intermittent report remains open. Public APKs are unchanged.
  [Checks and limits](docs/checks/2026-10-15-canvas-lifecycle.md).
- **Public source, unreleased:** automatic Java setup now retains filename
  hints such as `128x160`, `176x220` and `S40v3` through file-provider imports,
  ZIP/7z selection, recompilation and backup/restore. Explicit game metadata
  has priority; existing/manual settings and launcher identities are preserved.
  Paths, outer archive names and advertising addresses do not select a phone.
  Both Retroid variants and the Android 15 Phone emulator passed 67 focused
  checks each. Four fresh archive JARs on Retroid reached intro/title/menu
  screens with the recorded automatic setup. This does not establish full-game
  compatibility or resolve the intermittent Ghost Recon failure. No release
  APK update. [Evidence and limits](docs/checks/2026-10-15-source-hints.md).
- **Public source, unreleased:** added a genuine Light appearance, selectable
  with Dark and Follow system in Settings. The library, settings, installation
  and transfer screens, shared game menu, controller mapper and both Phone touch
  layouts use paired palettes. Native engine activities honor the app override
  instead of silently reverting to the system theme. Game artwork and rendered
  game pixels are unchanged. Fixed the narrow portrait mapper's overflowing
  Identify button using a named, tooltip-equipped icon button. Both Retroid
  Phone and the Android 15 Phone emulator passed 29 focused checks each;
  Retroid Handheld passed 28 with one Phone-only skip. Checks include theme
  persistence, contrast and control layout/input checks.
  No new public APK; the reporter's Samsung Android 16 remains unverified.
  [Evidence and screenshots](docs/checks/2026-10-15-light-theme.md).
- **Public source, unreleased:** cancelled external imports and closed errors
  now return to the calling launcher instead of leaving the AbyssME library
  open. The fix covers Java choices/errors, Mophun import errors, Symbian
  inspection cancellation and invalid native launch files. Imports started
  inside AbyssME still return to its library. Real Beacon 1.8.10 launches on
  Retroid covered Java, Mophun and Snakes in both debug variants, including
  first Java imports, prepared games, ZIP selection and explicit copy reuse.
  Added exact Beacon setup instructions. Both Retroid variants passed 27
  focused Android checks; the Phone emulator passed 26 with one Symbian-only
  skip. ES-DE remains untested; no release APKs changed.
  [Evidence and limits](docs/checks/2026-10-15-beacon-launcher.md).
- **Public source, unreleased:** importing the same Java game through another
  URI now offers **Use existing** or **Install separately** instead of quietly
  creating a duplicate. Reuse keeps the original game, saves, settings and
  launcher references; the choice is remembered for that source and content.
  Changed JAD properties prompt again. Multiple matching copies remain separate
  and can be selected explicitly. Room v4 adds remembered choices without
  deleting catalog rows; reinstall preserves them. Existing duplicates are not
  automatically merged. Both Retroid variants and a portrait Android 15 Phone
  emulator passed 42 focused Android checks each; both combined variants passed
  25 JVM checks. Public release APKs are unchanged.
  [Scope, evidence and screenshots](docs/checks/2026-10-15-source-aliases.md).
- **Public source, unreleased:** Symbian game actions now includes **Uninstall
  from phone**, showing the target phone, package, affected apps and save-data
  consequences. Cancel is the default; a shortcut opens the exact phone's backup
  flow. Dependency/ownership guards block unsafe removals. Interrupted removals
  keep their library references until the actual native result is verified.
  Retroid Handheld/Phone checks covered three real SIS/SISX games, cancellation,
  removal, reinstall, dependency rejection and unchanged original phone data.
  Each variant passed 25 JVM and 39 focused Android checks, with 2 optional skips.
  Card-only and N-Gage 2.0 platform game uninstall remain unsupported; no automatic
  rollback is promised. Public APKs are unchanged.
  [Evidence and limits](docs/checks/2026-10-15-symbian-uninstall.md).
- **Public source, unreleased:** Java frame-rate limits now show their current
  value in More, offer presets in the shared menu and Display, and support
  per-game Try / Keep / Undo. Fixed limits not being saved from the old runtime
  dialog. Replaced wall-clock/integer-millisecond pacing with a monotonic,
  concurrent-safe per-Canvas budget. This is not a universal game-speed control.
  Both variants passed 25 JVM and 31 Retroid checks; Asphalt 3D retained the
  selected limit after relaunch. The exact fast-game report remains unverified
  (#22). [Evidence and limits](docs/checks/2026-10-15-frame-rate.md).
- **Public source, unreleased:** added raw ROM + RPKG import from ZIP/7z with
  nested/uppercase files, shared validation, cleanup and persistent errors.
  Existing virtual phone data is not replaced. Real N95 archive imports and
  reimports passed through both Retroid app variants; the reported N70 dump
  itself was not tested (#23).
- **Public source, unreleased:** Game actions > Game information displays the
  installed MIDlet-Version/vendor, retaining the original version string and
  existing JAD/JAR resolution. Missing/corrupt metadata is explicit; renamed
  games and saves are not changed (#21).
- **Public source, unreleased:** native games can export `.abyssme` launch
  files to start an installed game without repeating installation. Fixed
  Mophun exit returning to the AbyssME library after external launch. Added
  Handheld/Phone frontend examples. Tested real Pegasus and Daijisho routes on
  Retroid, including content URI grants, exit/return, multi-JAR selection and
  a warm Java launch. ES-DE/Beacon acceptance remains open in #7.
- Combined debug builds passed; each variant passed 19 JVM checks, 19 focused
  Android checks (2 optional skips) and 3 opt-in UI checks. No release APKs were
  replaced or new test builds distributed. Public 0.3.0-beta.1 remains unchanged.
  [Evidence and remaining boundaries](docs/checks/2026-10-15-import-launchers.md).

## 2026-10-14

- **Released: 0.3.0-beta.1**, 2026-10-14 at 16:18 UTC. Java, Mophun and experimental Symbian/N-Gage now
  share one in-game menu, with paused exit confirmation and consistent
  Display/Controls/Screenshot/More actions. Fullscreen game menus retain hidden
  system bars on both variants. The signed arm64 Handheld/Phone APKs include the
  accumulated system-file setup, native archive import, dependency guidance,
  touch/controller controls and whole-phone backups described below. Rebuilt
  the native engine from exported pinned sources; curated redistributable assets
  and bundled component notices. Handheld upgrade retained all 18 inspected
  library/save/config files. Both signed variants installed on Retroid and
  imported system files/Snakes through the public UI. Optimized rehearsals:
  175 core checks and 10 game/menu scenarios passed; 11 explicit optional skips.
  Published both arm64 APKs, app/native/dependency source bundles and checksums;
  all remote digests and re-downloaded APK hashes matched. Final device results are tracked in
  [release checks](docs/releases/v0.3.0-beta.1-checks.md).

The local-only entries below are historical implementation checkpoints. Their
code is now part of this public combined beta; private games and firmware are not.

- **0.3 beta preparation:** unified the Java/Mophun/Symbian in-game menu and
  paused exit confirmation, moved Screenshot to the home page and its button
  visibility to More, and kept Resume as the first controller action during
  trials. Retroid debug UI checks: 8 pass / 2 skip on Handheld, 9 pass / 1 skip
  on Phone. Preparing combined arm64 signed builds, pinned source materials,
  curated engine assets and GeneralUser GS attribution. Not yet a publication
  claim. [Release checks](docs/releases/v0.3.0-beta.1-checks.md).

- **Local Symbian RAR/7z import / not shipped:** native game archives now enter
  the existing preview/install flow without manual unpacking. Verified the
  supplied Asphalt RAR, solid 7z with SIS/SISX, and RAR5 decoding. A phone choice
  can be reused for the same package type within one archive; existing game
  bindings take priority. Retroid: 83 focused checks passed per variant, two
  older opt-in cases skipped; three Handheld and two Phone UI checks passed.
  Three supplied games installed from 7z on disposable phones, with one choice
  reused for the two modern packages. Ordinary JVM tests: 14 passed per variant.
  Encrypted archives and universal mixed-platform collections are not supported.
  Local builds only, no public APK or push; installation is not gameplay
  acceptance. [Evidence](docs/SYMBIAN_INTEGRATION.md#rar7z-and-archive-phone-choice-2026-10-14).

- **Local Symbian archive queue / not shipped:** added ZIP batch preview and
  selection for SIS/SISX and native game packages, with reusable component
  installers, duplicate/alternate-version defaults and durable per-file
  results. Errors no longer discard the remaining queue; waiting games can
  be deferred and retried. Completed imports do not replay after journal
  recovery. Games installed on different phones all reach the shared library;
  Done clears only temporary queue copies. Retroid: 59 focused checks passed
  per variant, one older optional case skipped; two UI checks passed per
  variant. Actual legacy SIS, modern SIS and SISX games from the supplied
  archive installed on disposable phone copies. Phone layout checked in both
  orientations; ordinary JVM suites rerun, 14 passed per variant. Installation
  is not gameplay acceptance. Local experimental builds only; no public APK
  or push. [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#archive-queue-and-sissisx-import-2026-10-14).

- **Local Symbian component setup / not shipped:** modern SIS/SISX imports now
  identify declared missing components by package UID and version, show the
  required name/version, and continue the retained game after its installer is
  supplied. Saved installers can be preloaded, reused and removed without
  uninstalling games. The same flow covers dependencies of the N-Gage 2.0
  platform installer. Added bounded metadata parsing, preflight dependency
  planning, corrupt-cache rejection, registration checks and explicit retry
  after interrupted installs. Retroid: 43 checks passed per variant, one older
  opt-in scenario skipped per variant; a separate real document-picker/native
  installation workflow passed on a disposable N95 copy. Legacy SIS requisites,
  conditional dependencies and full game compatibility are not claimed.
  No public APK or push.
  [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#component-installers-and-resumable-setup-2026-10-14).

- **Local Symbian direct touch / not shipped:** connected touches on the game
  picture while keeping numeric/Gamepad controls independent. Added rotated
  viewport mapping, bounded pointer IDs and release on pause/focus/layout
  changes. Replaced SurfaceView with TextureView after device captures exposed
  missing visible rotation; fixed resize reference cleanup. Also fixed phone
  backup before first boot without modifying the original phone. Retroid:
  24 focused checks pass per variant, native Nokia 5800 Calculator touch/result
  checks pass at all four rotations, and the Phone Snakes/display/mapper/deck/
  screenshot workflow passes. These are automated device checks, not complete
  touchscreen-game acceptance. No public APK or push.
  [Evidence](docs/SYMBIAN_INTEGRATION.md#direct-touch-and-visible-rotation-2026-10-14).

- **Local Symbian phone backups / not shipped:** added menu-based export and
  restore of a stopped virtual phone, including supplied firmware, games, saves
  and game settings. Restore previews the contents and creates a separate copy;
  existing phones and saves are not replaced. Backup ZIPs are recognized by the
  shared importer. Added hash/path/space checks, failed-transfer cleanup and
  native validation before publication. Backup-only navigation no longer boots
  the original phone or triggers its incidental OS writes. Tested archive
  rejection/recovery and a restored Snakes launch on Retroid; actual SAF export
  was independently hash-checked. Ordinary JVM tests remain 14/14 per variant.
  No public APK, push or licensing change.
  [Contract and evidence](docs/SYMBIAN_PHONE_BACKUPS.md).

- **Local Symbian controls and clearer setup / not shipped:** added the shared
  in-game Display, graphical controller mapper/presets, diagonal bindings,
  screenshots and reversible settings, saved per game and virtual phone. Phone
  now has numeric and Gamepad touch decks in portrait and landscape. System
  files names required phones/formats, separates firmware from the N-Gage 2
  installer and games, and offers the next missing input. Setup/pending-import
  dialogs use the app's dark menu. Replaced unreliable Android-surface capture
  with the engine's game-frame capture after rotation/menu transitions.
  Broad Retroid regression run before the final capture change: 68 checks passed,
  nine conditional skips. Final APKs: eight focused checks passed and one fixture
  skip per variant; native Phone screenshot flow also passed three repeat runs.
  Ordinary Handheld/Phone compilation and 14 JVM tests per variant pass.
  Direct guest touchscreen input, whole-phone backup and general dependency
  resolution remain open; individual game stability is deferred. No public
  APK, push or licensing change.
  [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#common-controls-and-setup-guidance-2026-10-14).
- **Local unified Symbian import / not shipped:** the shared library + now routes
  Java archives, Symbian games and system archives to their appropriate importer.
  Users can preload their N-Gage 2.0 installer once; games reuse it on their
  selected phone when the platform is missing. Native registration is checked,
  failed installs require explicit retry, and pending game input is retained.
  Added a cancellable dark inspection dialog and rejected ambiguous archives.
  Fixed a native crash when a previous import screen shut down a newly opened
  session. Retroid: 61 checks passed, eight conditional skips; actual Downloads
  picker preload also verified. Ordinary Handheld/Phone compilation passes.
  No new full-game/audio/save claim, public APK, push or licensing change.
  [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#unified-import-and-saved-platform-2026-10-14).
- **Local shared Symbian library / not shipped:** installed Symbian and N-Gage
  games now appear beside Java/Mophun in Gallery/List/Grid, search, Favorites
  and Recent. Native icons and N-Gage banners are extracted separately; wide
  title banners fit without cropping. Play uses each game's exact phone and UID,
  skips the temporary environment page and returns to the shared library.
  Package-only N-Gage 2 apps are detected without game-name special cases.
  Stale entries fail safely and native options exclude Java file operations.
  Retroid: 53 checks passed, eight conditional skips, including direct Snakes
  and Asphalt launches, return, artwork and retained-import regressions.
  Ordinary Handheld/Phone Java compilation passes without the Symbian module.
  This does not resolve earlier intermittent Asphalt startup or establish
  audio/save/full-game compatibility. No public APK, push or license change.
  [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#shared-library-and-direct-launch-2026-10-14).
- **Local resumable Symbian import / not shipped:** game input now remains
  available while adding missing system files or the N-Gage 2.0 platform.
  Successful system import resumes automatically; dependency installation stays
  on the game's chosen phone. Existing platforms are reused and N-Gage opens
  automatically after staging, without requeuing packages already consumed by
  the guest. Added durable progress, explicit retry after an interrupted native
  install and isolated pending-input removal. On Retroid, 44 checks passed and
  eight conditional cases skipped, including a fresh isolated N95/platform
  setup, retained-import UI and handoff to the existing N-Gage installation.
  Guest confirmations and completion acknowledgement remain interactive; this
  is not a new gameplay or full-game compatibility result. No public APK/push.
  [Evidence and limits](docs/SYMBIAN_INTEGRATION.md#resumable-game-import-2026-10-14).
- **Local prepared-system collections / not shipped:** added menu import for
  multi-phone ZIP/7z collections. ROM and read-only Z files are isolated per
  content identity; archived writable drives, settings and saves are excluded.
  Added native BCJ2 decoding, bounded writes, CRC/hash verification, cancellation
  cleanup and explicit partial-import results. Fixed incomplete metadata reads,
  folder-alias handling and empty model labels; unknown OS versions are no
  longer guessed for this import path. Existing game bindings take priority,
  with N-Gage/N95 recommendations when the choice is unambiguous. Retroid
  registered all 21 complete supplied phone sets; repeat import reused 19 and
  completed two after the metadata fixes. Selection, bindings and 588 existing
  writable-drive files were unchanged. Real Android picker/reimport checks pass;
  baseline: 33 passed, eight conditional skips. These are import checks, not
  all-phone boot or game compatibility. No public APK or firmware publication.
  [Evidence and remaining work](docs/SYMBIAN_INTEGRATION.md#prepared-system-collections-2026-10-14).
- **Local Symbian key routing / not shipped:** corrected captured-button
  delivery, separating scan codes from logical keys and choosing one recipient
  by modifiers, signed priority and request recency. Removed implicit priority
  escalation and duplicate focus delivery; repeats respect normal captures and
  cancelled pending repeats are dropped before delivery. Native checks pass on
  Retroid: 27 routing plus 12 cleanup assertions. Two launches of the existing
  Asphalt installation reached races; acceleration, pause and resume were
  observed. Snakes also reached gameplay and responded to D-pad turning.
  The Asphalt runs did not reproduce `USER 44` or unexpected backgrounding,
  but do not establish their root cause or deterministic startup. No firmware,
  games or saves were replaced. Baseline instrumentation: 21 passed, six
  conditional skips. [Evidence](docs/SYMBIAN_INTEGRATION.md).
- **Local Symbian input repair / not shipped:** implemented window-group key
  capture cancellation and cleanup on group destruction. Requests no longer
  remain registered after explicit cancellation or their owning window closes.
  Twelve native regression assertions pass on Retroid. Three diagnostic-build
  launches of the already installed Asphalt reached race frames without game
  reinstallation; a preceding run still reported guest `USER 44`, so this does
  not close the intermittent stability issue. Temporary focus/panic tracing was
  removed from the final local build. Its sampled runs still show both races
  and unexpected return to the platform; neither startup issue is declared fixed.
  Final baseline: 21 passes and six conditional skips. The supplied 1.47 GB system archive has
  also downloaded successfully and passed 7-Zip integrity checks; its 21 system
  sets remain local and have not been bulk-imported or declared compatible.
  [Build and acceptance boundaries](docs/SYMBIAN_INTEGRATION.md).
- **Later local N-Gage compatibility work / not shipped:** resolved Asphalt 3's
  guest installation Error -1 by normalizing an unsupported Spanish language
  tag in temporary achievement metadata. Original archives are untouched and
  the original XML is retained outside guest cleanup. Added seven regression
  tests, including unsafe XML, backup failure and bounded tree complexity.
  Removed the extra 180-degree direct-screen presentation turn. On Retroid,
  Asphalt reached a moving race with upright graphics; Snakes gameplay was
  replayed. Cold Asphalt relaunch remains unreliable, and one earlier attempt
  reported guest `USER 44`; neither is claimed fixed. Final baseline: 21 passes
  and six conditional skips. These later observations supersede the installer
  blocker recorded below, not the remaining stability/audio/save gates.
  [Evidence and exact build boundaries](docs/SYMBIAN_INTEGRATION.md).
- **Local Symbian experiment / not shipped:** Snakes reaches 3D gameplay on
  Retroid using the supplied N-Gage system files. Fixed card discovery, startup
  font initialization and guest shutdown/return. Added bounded system ZIP
  extraction with integrity/path checks without copying archived saves or config.
  Both supplied system archives pass extraction checks; seven baseline tests
  pass, with four private-input tests skipped in that suite and tested separately
  where noted. No audio, durable-save or full-game acceptance is claimed.
- **Local N-Gage 2.0 work / incomplete:** the supplied N95 environment and
  platform install; regional-English selection fixes the observed platform
  launch failure. Android font fallback makes missing text readable, with
  typography still imperfect. Fixed memory-card package staging. Asphalt 3
  was recognized but its guest installation reported Error -1 at this earlier
  checkpoint; see the later fix above. Source remains uncommitted on the
  experiment branch, no APK published.
- **Local system catalog / not shipped:** system archives can now be added
  in advance in the experimental System files page. Identical ROM/RPKG content
  reuses its existing system without reinstalling; different firmware has isolated
  state. Game import selects a matching generation or asks when several match,
  then remembers the choice. Fixed card ZIPs containing embedded installers,
  including Snakes. Added atomic catalog writes, interrupted-import cleanup and
  path/size/duplicate checks. Retroid passes 14 baseline cases, with six conditional
  cases skipped; private fixture and system-selection UI checks pass separately.
  Full dependency matching, the shared library and game-import resumption after
  missing-system prompts remain open. At this checkpoint Asphalt also reported
  Error -1 on a fresh managed N95; package staging alone is not game installation.
  [Evidence and remaining work](docs/SYMBIAN_INTEGRATION.md).

## 2026-10-13

- **Local Symbian experiment / not shipped:** added an opt-in embedded EKA2L1
  Android host, built as a separate arm64 debug package without replacing the
  ordinary Java/Mophun app. Added private ROM/RPKG and game-picker paths,
  environment/app selection, basic controller bindings and lifecycle adapters.
  Native build and four firmware-free Retroid checks pass; the private game
  installation check is skipped. Ordinary Handheld still builds and its 14 JVM
  tests pass. Snakes, Asphalt 3 and the supplied N-Gage 2.0 platform SIS remain
  private. Subsequently located N-Gage/QD and N95/5320 system archives in the
  user's Nextcloud; not yet imported and no accepted gameplay. Shared library, backups,
  Phone controls and dependency/asset publication review remain outstanding.
  [Prototype scope and evidence](docs/SYMBIAN_INTEGRATION.md).

- **Released:** [0.2.0-beta.1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.2.0-beta.1),
  the first public combined Java + experimental Mophun beta. Handheld/Phone APKs,
  matching source/dependency archives and checksums are uploaded; all five GitHub
  asset digests match local files. Clean `main` release builds, lint and APK guards
  pass. Both debug variants also build from a source ZIP without Git history or
  private signing files. Existing package IDs/signing key remain unchanged.
  [Release notes and limitations](docs/releases/v0.2.0-beta.1.md).

- **Production-switch batch / release preparation:** ordinary builds now use
  the FreeJ2ME-derived M3G replacement and independent tone compiler. Removed
  the inherited EPL Java/native M3G and tone sources; Mascot Capsule remains.
  Promoted the Mophun runtime and fixture-free checks into the same app, without
  private games or preview activities. Added GPLv3 combined-app licensing,
  retained component notices, source inventory and an APK contamination guard.
  Prepared Handheld/Phone 0.2.0-beta.1 (code 200) with the existing release key.
  Actual Phone beta.2 upgrade retains the library and RMS read/write; Retroid
  passes 363 production renderer checks and both devices pass 25 Mophun checks.
  This entry alone does not announce publication. [Report](docs/releases/v0.2.0-beta.1-checks.md).

- **Public source / unreleased:** fixed an optimized-build crash when restarting
  a phone-profile trial. Touch settings and preparation hints now have stable
  JSON names; profile copying remains writable under R8. Also fixed JAR
  conversion of Java 7/8 exception handlers by retaining stack-map information,
  and removed a test-only transitive dependency from app runtime.
  Both ordinary variants build; 14 JVM cases pass each, plus three importer
  regressions. Five optimized profile checks pass on Retroid and five on Phone;
  Retroid passes 48 debug settings checks. [Details](docs/RELEASE_PROFILE_SAFETY.md).
- **Separate experiment / not shipped:** added isolated, optimized upgrade
  rehearsals. Real MIDlet RMS values survive original-to-replacement engine
  updates and remain writable on Retroid and Phone; all 11 inspected files
  retain their hashes. Retroid passes 324 release-compatible renderer checks
  and the full 363 unmeasured debug suite. Not a production-signed upgrade or
  release clearance. [Evidence](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/experiments/m3g-host/release-20261013.md).

- **Public source / unreleased:** More now provides Screen presets and Phone
  profile. Screen size can be tried live; compatibility presets explicitly
  restart the game, with Keep / Undo and automatic rollback. Current custom
  properties, controls and confirmed settings are preserved until Keep.
  Automatic preparation now requires stronger phone/display evidence instead
  of selecting a vendor from an API mention or an anonymous image alone.
  Retroid passes 43 focused settings/UI checks; Phone emulator passes the same
  43 plus one renderer regression. Both ordinary debug variants build and pass
  14 JVM cases each. [Workflow and evidence](docs/GAME_PRESETS.md).
- **Separate experiment / not shipped:** reduced redundant GPU texture bindings,
  target setup and repeated mesh index validation. Same-APK Retroid GPU A/B
  retains all 34 pixel CRCs, with roughly 4-5% lower wall cost in sprite/cache-
  churn scenes; many other cases change little. Final renderer suite passes
  371 checks. Not a universal game-FPS gain, engine switch or APK distribution.
  [Evidence](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/experiments/m3g-host/presets-20261013.md).

- **Public source / unreleased:** screen preparation no longer mistakes anonymous
  square textures for a phone display. This fixes the cause of PGR 3D's cropped
  128x128 menus on fresh preparation, without a game-specific override or changing
  existing settings. Four new regression cases; 24 compatibility checks pass on
  Retroid and 24 on the Phone emulator. Both ordinary APK variants build and
  14 fresh JVM cases pass per variant.
- **Separate experiment / not shipped:** compared DiRT 3D and PGR 3D gameplay
  against the original engine on Retroid. Both sides sustain about 16.6 and 13.3
  surface buffers/host updates per second respectively. PGR remains more costly
  to render, but these short races show no sustained update-rate deficit. Not
  unique-frame, physical-controller, audio or full-game acceptance. Mophun uses a
  different renderer and was excluded. No APK distribution or engine/license
  switch. [Captures and limits](https://github.com/EriArk/JavaEmulator/blob/e9cea5c6/experiments/m3g-host/racing-20261013.md).

- **Separate experiment / not shipped:** specialized GPU programs by texture
  count and sprite/mesh path, reduced readback to color-writing rectangles and
  packed sprite lookup data in bulk. Same-APK Retroid comparison cuts flat/
  two-sided lighting costs by 22-34% and sprites by 9-14%; all 34 pixel CRCs
  match. Retroid passes 370 checks; Phone emulator passes 22 focused checks.
  Original speed parity remains open. No production switch, license change
  or APK distribution. [Changes and evidence](https://github.com/EriArk/JavaEmulator/blob/8d43830f/experiments/m3g-host/shaders-20261013.md).

- **Separate experiment / not shipped:** reduced LCDUI framebuffer copying,
  added an opaque-bitmap NDK read path, whole-frame GPU submission, hardware
  clears and conservative mesh rejection. Fixed depth offsets, write-only depth
  passes, render-target validation and RGB888 quality hints after original-engine
  review. Retroid synthetic costs fall 17-34%; all 34 before/after pixel CRCs
  match. Final Retroid suite passes 361 checks and Phone focused suite passes 36;
  the full Phone attempt timed out. Fresh Deep and Asphalt gameplay captures
  are recorded, including Asphalt lap progression. Original speed parity is
  still pending. No engine/license switch or APK distribution.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/525ab8a4/experiments/m3g-host/throughput-20261013.md).

- **Public source / unreleased:** new game profiles now choose font sizes from
  the prepared virtual resolution instead of using 240x320 sizes everywhere.
  Advanced adds an Automatic font preset; saved explicit sizes stay unchanged.
  Constructo's small-screen tutorial is readable on Retroid. Four Android font
  tests pass on Retroid and Phone emulator; ordinary Handheld/Phone debug builds
  and 14 unit tests per variant pass. No APK distribution in this batch.
- **Separate experiment / not shipped:** fixed GPU diagnostics accessing an
  uninitialized Activity and enabled cadence capture from non-debuggable research
  APKs. Compared actual Retroid gameplay with the original engine across Asphalt,
  Constructo and Deep Java. Six short captures maintain about 60 surface buffers/s
  without >100 ms presentation gaps; this is not unique game FPS or speed parity.
  Scene differences, lower candidate host throughput and thermal-data limits
  remain explicit. Final Retroid measured suite passes 332 checks; focused tests
  pass 31 on Retroid and 31 on Phone emulator. No engine/license switch or release.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/01a8837b/experiments/m3g-host/gameplay-20261013.md).

- **Separate experiment / not shipped:** moved flat/two-sided lighting to
  indexed GPU geometry, corrected unlit flat colors and portable front/back
  selection, reduced repeated shader state updates and fixed mesh-cache churn.
  Split ordinary/extended shaders after detecting extra overhead. Retroid
  passes 325 checks; Phone emulator passes 14 focused checks, not the full suite.
  Synthetic flat/two-sided lighting cost is roughly halved; ordinary-scene
  timing and pixel-rounding limits remain explicit. Fresh Asphalt, Constructo
  and Tower Bloxx captures are recorded, with a final Asphalt recheck. No
  production engine/license switch or public APK.
  [Implementation, measurements and evidence](https://github.com/EriArk/JavaEmulator/blob/64c4f866/experiments/m3g-host/lighting-20261013.md).
- **Separate experiment / not shipped:** added compact indexed mesh buffers
  retained in GPU memory, bounded cache eviction and mutation/context-loss
  recovery. Four-texture meshes can now use hardware geometry. Retroid and Phone
  emulator each pass 311 checks; all 30 before/after fixture images match.
  Repeated dense-lighting scenes cost 14-15% less and multi-object scenes 6-8%
  less than the previous GPU checkpoint. Cold fallback costs and an unstable
  long benchmark run are documented, not presented as universal acceleration.
  Fresh Asphalt, Constructo and Tower Bloxx captures are included. No production
  engine/license switch or public APK.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/0697d76c/experiments/m3g-host/indexed-20261013.md).
- **Separate experiment / not shipped:** moved supported mesh transforms,
  clipping and lighting to the GPU, added a bounded immutable geometry cache
  and removed depth readback at target release while preserving CPU fallback
  barriers. Retroid and Phone emulator each pass 301 checks. Repeated synthetic
  dense-lighting scenes cost 60-66% less, multi-object/material scenes 23-29%
  less and sprites 14-17% less. Fresh Asphalt, Constructo and Tower Bloxx gameplay
  captures are included. Hardware geometry stays opt-in; pixel-rounding
  differences, unsupported states and the remaining native performance gap are
  explicit. No production engine/license switch or public APK.
  [Architecture, checks and screenshots](https://github.com/EriArk/JavaEmulator/blob/0dbea9db/experiments/m3g-host/hardware-20261013.md).
- **Separate experiment / not shipped:** reduced CPU overhead of GPU submission
  and fixed a mixed-material color-write regression found on Retroid. Repeated
  geometry/many-draw fixtures cost about 14-21% less; all 30 image checksums are
  unchanged. Portrait sprites remain slower, so universal speedup or parity with
  the original engine is not claimed. Retroid and Phone emulator each pass 262
  checks. Fresh Constructo Combat and Tower Bloxx gameplay captures and pinned
  audio dependency provenance are recorded. No production engine/license switch
  or new public APK.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/81c8b2d8/experiments/m3g-host/submission-20261013.md).
- **Separate experiment / not shipped:** fixed disappearing objects in large 3D
  scenes, camera ranges, spotlight behavior, transparency and CPU/GPU edge
  sampling. Hardened model-file parsing and nested resource loading. Retroid
  and Phone emulator each pass all 260 checks; 70 standalone models/resources
  from eight private games load. Fresh Asphalt, DiRT and Deep gameplay captures
  are recorded. This is not full-game or performance parity; GPU stays opt-in,
  and the production engine, license and public APKs are unchanged.
  [Implementation, native differences and evidence](https://github.com/EriArk/JavaEmulator/blob/a9f51dbe/experiments/m3g-host/scene-contracts-20261013.md).
- **Separate experiment / not shipped:** fixed 3D deformations ignoring changed
  geometry and colors, corrected overlapping bone bindings and lighting on
  scaled skeletons, and rejected overflowing bone ranges. Added loaded-model
  and animated-hierarchy coverage. Final Retroid passes 184 checks; Phone
  emulator passes 106 shared/animation/deformation checks. Fresh Deep:
  Submarine Odyssey Java gameplay screenshots are recorded. Native comparison
  differences and an interrupted crash are explicit; no complete-game parity,
  engine switch, root license change or public APK is claimed.
  [Implementation and verification](https://github.com/EriArk/JavaEmulator/blob/139aa143/experiments/m3g-host/deformation-20261013.md).
- **Separate experiment / not shipped:** corrected smooth 3D animation curves,
  looping transitions, long rotations and blending of simultaneous movements.
  Edited curves refresh correctly; reverse/fractional playback updates safely,
  circular key ranges load, and invalid sequence files are rejected. Final
  Retroid passes 163 checks; Phone passes 85 shared/animation checks. A fresh
  GPU-enabled Retroid build reaches an Asphalt race, with screenshots recorded.
  No full-game/audio/FPS guarantee, production engine switch or release APK.
  [Implementation, native comparison differences and evidence](https://github.com/EriArk/JavaEmulator/blob/beff7fc9/experiments/m3g-host/animation-20261013.md).
- **Public source, unreleased:** ordinary debug builds no longer require a
  private release-signing configuration. Both variants build, pass their JVM
  tests and complete lint without it. Release assembly still requires a real
  signing setup and fails clearly when it is missing. Closed issue #1.
- **Separate experiment / not shipped:** corrected copied 3D scenes losing
  alignment links, animation tracks being cloned instead of shared, and resources
  disappearing from traversal when one of several references is removed. Fixed
  camera validation while preserving camera-less file loading. Retroid passes
  140 checks; Phone passes 139 before the final loader guard and all 62 shared
  checks afterward. Eleven new cases also pass on the original engine.
  [Scope, results and artifact hashes](https://github.com/EriArk/JavaEmulator/blob/68866a93/experiments/m3g-host/scene-copies-20261013.md).
- **Local test preparation only:** stored user-provided N-Gage Asphalt 3 and
  Snakes archives and extracted files outside Git. Neither game was executed or
  bundled; this does not introduce N-Gage support.

- **Separate experiment / not shipped:** reuse GPU textures across material
  switches with bounded memory and revision-aware updates. Increased the number
  of cached small textures after an Asphalt smoke run exposed repeated uploads,
  without raising the byte limit. Retroid's material-switching fixtures cost
  about 10-11% less; all 30 comparison images are unchanged. Final Retroid passes
  129 checks; Phone passes 129 before capacity tuning and five affected checks
  afterward. Fresh Asphalt gameplay and cache counters are recorded, not a
  general FPS or full-game guarantee.
- **Research build preparation:** fetch source from a revision-pinned,
  hash-verified archive instead of requiring a maintainer-local checkout.
  Cached offline builds and invalid-input rejection were checked; source
  identity and license are retained in APK assets. Production engine, root
  license and public APKs are unchanged.
  [Implementation, checks and screenshot](https://github.com/EriArk/JavaEmulator/blob/a7a54bc3/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** batched GPU rendering of meshes and
  sprites, reducing repeated context switches and geometry uploads while
  preserving CPU/2D drawing order and context-loss recovery. Retroid's 16-mesh
  benchmark costs 23-26% less than immediate GPU submission; all 28 benchmark
  images are unchanged. Both final variants pass 124 checks without skips.
  Added fresh Retroid screenshots: Asphalt gameplay and Deep's animated menu,
  alongside original-engine references. These are not full-game parity or FPS
  guarantees. GPU remains off by default; main's engine/license and public APKs
  are unchanged.
  [Implementation, measurements and screenshots](https://github.com/EriArk/JavaEmulator/blob/33619e43/experiments/m3g-host/gpu/README.md).

## 2026-10-12

- **Separate experiment / not shipped:** added bounded recovery of pending GPU
  frames after private-context loss, retaining textures, transparency and depth.
  Removed repeated graphics setup and fixed allocation overhead introduced by
  replay storage. Added seven checks for controlled loss, changed draw data,
  memory/draw limits, repeated failure, reset and caller-context preservation.
  Final Handheld and Phone builds each pass 119 checks without skips on Retroid
  and the Android emulator.
  All 28 benchmark images remain unchanged; final multi-mesh cost is within 1%
  of the previous checkpoint in the recorded Retroid comparison. This is not
  a game-FPS or real OS/driver-reset guarantee. GPU stays off by default; no
  main engine/license change or release APK.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/a7b5d204/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** added GPU Sprite3D and the remaining
  alpha/luminance image formats. Sprites and 3D meshes now share the same frame;
  invisible sprites no longer trigger needless transfers. Preserved exact crop,
  flip and fractional sampling, and transparent pixels do not block later objects.
  Final Retroid/Phone emulator builds each pass 112 checks; all 28 benchmark
  scenes use GPU. Standalone sprites remain slower than CPU, so GPU stays off
  by default. A fresh Deep session reaches a tutorial dialogue over 3D scenery;
  screenshots and limits are recorded. No engine/license switch or release APK.
  [Implementation and evidence](https://github.com/EriArk/JavaEmulator/blob/285d26ce/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** moved depth bias and remaining
  framebuffer multiplication modes onto GPU. Fixed needless readbacks for empty
  models and incorrect object ordering after negative CPU depth. Final Retroid
  and Phone emulator builds each pass 104 checks; all 22 earlier benchmark
  images remain unchanged. A fresh Asphalt session confirms thousands of
  GPU-biased draws with visible gameplay. Effects are not uniformly faster than
  CPU in isolation; no full-game/audio acceptance or release is claimed.
  GPU stays off by default and main's engine/license/APKs are unchanged.
  [Implementation, screenshot and remaining limits](https://github.com/EriArk/JavaEmulator/blob/333dd8a0/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** added four texture layers, all texture
  blend modes and mipmapping to the experimental GPU renderer. Cached unchanged
  uploads, preserved mutable textures and fixed constant-coordinate mip selection.
  Final Retroid/Phone emulator builds each pass 98 checks. Texture-heavy fixtures
  improve about 1.7-2.9x versus native CPU; some simpler cases remain slower.
  GPU-enabled Asphalt 3 and Deep reach gameplay on Retroid, with real GPU calls
  confirmed and screenshots recorded. This is not full-game/audio/controller
  acceptance; unsupported effects still use CPU. GPU stays off by default and
  main's engine/license/public APKs are unchanged.
  [Implementation, screenshots and limits](https://github.com/EriArk/JavaEmulator/blob/5433c574/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** keep consecutive 3D models in one GPU
  frame and synchronize before CPU drawing or screen output. Added GPU alpha/
  additive transparency and linear/exponential fog. Retroid and Phone emulator
  each pass 92 checks. A 16-model fixture falls from 21-22 to 5.4-5.7 ms compared
  with per-model GPU transfers; all 22 residency comparison images are unchanged.
  This is not an equivalent game-FPS gain: some scenes remain slower than CPU.
  Unsupported effects retain CPU fallback; GPU stays off by default. Main's
  engine/license and published APKs are unchanged.
  [Implementation, evidence and remaining limits](https://github.com/EriArk/JavaEmulator/blob/88d48084/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** added opt-in GLES3 rendering for lit
  geometry and one texture, with perspective, alpha rejection and shared
  color/depth across GPU/CPU draws. Fixed the initial transfer bottleneck using
  bulk copies and shader packing. Both devices pass 87 checks, including six
  explicit GPU checks. Linear-filter and lit-grid samples improve versus native
  CPU, while simple nearest-filter samples remain slower. Unsupported effects
  fall back unchanged; GPU stays off by default. No production switch, licensing
  transition, new release or real-game GPU acceptance.
  [Implementation, comparison images and measured limits](https://github.com/EriArk/JavaEmulator/blob/5b777ae2/experiments/m3g-host/gpu/README.md).

- **Separate experiment / not shipped:** fixed wrong back-face lighting on
  shared vertices and transforms processing unused buffer tails. Reused lighting
  across a draw, retained sparse texture scratch and skipped unused light setup.
  Both devices pass 81 checks; standalone probe builds; Asphalt 3 reaches a
  moving Retroid race. Twenty cache-on/off scenes match and eighteen older
  images remain unchanged. A new lit grid costs 15-19% less than uncached
  lighting, not a game-FPS or old-engine parity claim. Main's engine, licensing
  and public APKs remain unchanged.
  [Implementation and measured limits](https://github.com/EriArk/JavaEmulator/blob/197f9955/experiments/m3g-host/native/README.md).

- **Separate experiment / not shipped:** replaced dithered mip-level switching
  with real level interpolation, including alpha, in Java and native rendering.
  Corrected detail selection for narrow projections and nearest-level rounding.
  Precomputed native scales reduce the cost of the higher-quality filter.
  Both devices pass 74 checks, all 18 Java/native benchmark scenes match, and
  the standalone probe builds. Filtering costs more than the old approximation;
  no legacy-GLES performance-parity claim, production switch or new release.
  [Implementation and limits](https://github.com/EriArk/JavaEmulator/blob/610302b1/experiments/m3g-host/native/README.md).

- **Separate experiment / not shipped:** accelerated mipmapped textures and
  Sprite3D rendering, retaining the shared-buffer Java fallback. Fixed lost
  fractional texture coordinates, rectangular/NPOT mip scaling and stale levels
  after image changes. Both devices pass 71 checks; all 18 benchmark scenes
  retain exact Java/native pixels. New mipmap/sprite workloads improve about
  1.3x/1.6x versus Java, not a game-FPS or legacy-GLES parity claim. Asphalt 3
  reaches a running Retroid race. Production engine and public APKs unchanged.
  [Implementation and limits](https://github.com/EriArk/JavaEmulator/blob/b624a71e/experiments/m3g-host/native/README.md).

- **Separate experiment / not shipped:** expanded native raster acceleration
  to four independent texture layers, all current texture blends and exponential
  fog. Fixed zero-density fog tinting for models and sprites. Newly accelerated
  benchmark scenes cost about 1.7-1.9x less than Java with identical pixels;
  simple-scene overhead and the legacy-GLES performance gap remain.
  Both devices pass 66 checks; Deep reaches gameplay, turns and resumes on
  Retroid. No production-engine switch or new release APK.
  [Implementation and limits](https://github.com/EriArk/JavaEmulator/blob/3605df3a/experiments/m3g-host/native/README.md).

- **Separate experiment / not shipped:** added native CPU acceleration for the
  alternative M3G renderer, keeping the Java fallback and shared color/depth
  buffers. Fixed independent repeat/clamp texture axes. Same-APK synthetic
  scenes render 1.74-2.02x faster with identical pixels; this is not game FPS
  or parity with the faster legacy GLES engine. Retroid Handheld and Phone
  emulator each pass 63 checks, and Asphalt reaches a moving Retroid race.
  Production M3G, root licensing and release APKs remain unchanged.
  [Implementation and measured limits](https://github.com/EriArk/JavaEmulator/blob/1b302bb9/experiments/m3g-host/native/README.md).

- **Separate experiment / not shipped:** fixed a crash with nonconsecutive M3G
  texture units and replaced the external angle approximation with platform
  math. Added two shared raster regressions, two candidate math checks, and
  repeatable eight-scene performance/image measurements. Final candidate passes
  58 focused checks on Retroid and Phone emulator; native passes 49 shared checks.
  Asphalt reaches a moving race. Matched non-debuggable samples still show a
  software-rendering cost gap; no performance-parity claim, quality reduction,
  production-engine switch, root-license change or release.
  [Evidence and next gate](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/docs/m3g-performance-2026-10-12/README.md).

## 2026-10-11

- **Separate experiment / not shipped:** fixed the traced Asphalt shadow alpha,
  independent color/alpha write masks and sprite near/far clipping; added
  scene/picking checks and bounded drawing/copy timing. Brought current mainline
  UI/storage work into combined Handheld/Phone research builds. Replaced the
  additional inherited EPL tone compiler with original Apache-2.0 code and
  repaired direct ToneControl playback/completion/validation. Candidate passes
  61 focused checks per device, plus independent MIDI parsing; both combined
  app suites complete with explicit variant skips. Corrected 13 blocking XML
  lint findings without redesigning the UI. Production/license transition and
  public beta remain pending the documented release gates.
  [Evidence and remaining work](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/docs/m3g-beta-readiness-2026-10-11/README.md).

- **Separate experiment / not shipped:** reproduced and fixed material
  emission/alpha with no lights and fog distance under parallel projection.
  Added regressions and bind-to-release timing for direct-flush games: 32 checks
  pass on both Retroid engines and candidate emulator; standalone candidate
  retains 18/18. Deep provided usable target-session measurements and resumed
  gameplay after Home/Recents. Asphalt still shows a hard black shadow. Source,
  failures and screenshots are on the experiment branch; production engine,
  licensing and release APKs are unchanged.
  [Dated evidence](https://github.com/EriArk/JavaEmulator/blob/044d9a28/docs/m3g-shading-2026-10-11/README.md).
- **Separate experiment / not shipped:** reproduced and fixed bilinear texture
  edge bleeding in the generated alternative M3G renderer. Added eleven raster
  cases to six host checks: 17/17 pass on Retroid for both engines and candidate
  emulator. Completed bounded Deep/DiRT observations, preserving rejected
  timing and unavailable Deep paint-cost data. Deep returns to its own pause
  menu in the same process; gameplay after return remains unverified. Asphalt
  shadow difference is not fixed. Published evidence/screenshots only; main
  engine, licensing and release APKs unchanged.
  [Dated evidence](https://github.com/EriArk/JavaEmulator/blob/86d79068/docs/m3g-filtering-2026-10-11/README.md).
- **Separate experiment / not shipped:** added opt-in host cadence/PSS collection
  with rejected-sample reporting and six parser checks. Both measured engines
  pass six Retroid host checks; candidate also passes on the emulator. One
  matched Asphalt pair completed about 91 seconds per engine; candidate paint
  cost is higher (window-p50 median 8.74 vs 3.66 ms) and shadows/filtering differ.
  Emulator Asphalt survived three resumes and a switch to DiRT reached gameplay;
  emulator surface timing was rejected for a polling gap. Published raw windows,
  hashes and screenshots, not APKs/games. Longer three-title performance and
  replacement acceptance remain open; main engine/licensing unchanged.
  [Dated evidence](https://github.com/EriArk/JavaEmulator/blob/08f38c78/docs/m3g-runtime-2026-10-11/README.md).
- **Separate experiment / not shipped:** connected the alternative M3G renderer
  to the real AbyssME host in isolated candidate/baseline debug builds. Six host
  checks pass on Retroid for both engines and on the emulator for the candidate;
  reproduced and fixed an Image2D/framebuffer ownership regression. Deep,
  Asphalt 3 and DiRT reached gameplay in the fixed Retroid smoke sample; DiRT
  required manual 320x240 instead of its incorrect auto-profile. Published
  eight screenshots, exact variants and build/test records, not game archives
  or APKs. Main engine/licensing unchanged; performance and broad compatibility
  remain open. [Dated evidence](https://github.com/EriArk/JavaEmulator/blob/d91321b0/docs/m3g-host-2026-10-11/README.md).
- **Separate experiment / not shipped:** expanded alternative M3G checks to
  scene loading and animation, with a separate unchanged-current-engine APK.
  Fixed premature multi-section loading in the candidate's generated sources.
  Candidate: 18/18 synthetic checks on Retroid and emulator; current engine:
  10/10 shared cases on Retroid, emulator attempts stalled/exited and remain
  unresolved. Published 17 frame comparisons and before/after reports, not
  game-compatibility claims or release APKs. Main engine/licensing unchanged.
  [Dated evidence](https://github.com/EriArk/JavaEmulator/blob/9e758abe/docs/m3g-scenes-2026-10-11/README.md).
- **Separate experiment / not shipped:** built a standalone Android probe for
  a FreeJ2ME-Plus M3G alternative on `codex/m3g-replacement`. Eight synthetic
  checks passed on Retroid Pocket Classic and an x86_64 emulator; diagnostic
  screenshots and raw reports are published on that branch. Current mainline
  M3G and licensing remain unchanged; no real-game compatibility or replacement
  is claimed. [Branch results](https://github.com/EriArk/JavaEmulator/blob/8d7aafdf/docs/M3G_REPLACEMENT.md).
- **Research / not shipped:** audited EKA2L1 as an embedded Symbian / N-Gage
  engine and documented one-app setup, import, controls and backup goals,
  source findings, licensing/build gates and staged acceptance. No native
  integration, game run or new APK in this batch.
  [Integration plan](docs/SYMBIAN_INTEGRATION.md).
- **Public source / experimental.15:** J2ME Loader whole-library import can
  request access to a blocked nested folder and resume scanning. Wrong-folder
  selection and cancellation are recoverable; save folders are checked and
  the access message remains readable. Source identity survives extra grants.
  [d39ed742](https://github.com/EriArk/JavaEmulator/commit/d39ed742),
  [workflow](docs/LIBRARY_TRANSFER.md).
- **Verification:** the combined Phone/Handheld APKs reported 132 selected
  Android cases OK per variant, subject to variant skips; 14 JVM tests per
  variant. A real J2ME Loader emulator import preserved the two RMS files by
  hash. This does not certify every provider or the reporter's devices.
- **Documentation/media:** published 12 fresh development screenshots covering
  the library, gameplay, mapping, touch layouts and settings, with an unchanged
  PNG pack and capture manifest.
  [2835c239](https://github.com/EriArk/JavaEmulator/commit/2835c239),
  [archived screenshots](https://github.com/EriArk/JavaEmulator/blob/23da5d4b/screenshots/post-2026-10-11/README.md).
- **Documentation:** added the shared current-status source for website and
  post authors, including local-only work and evidence boundaries; added this
  historical changelog and an update contract. No new app build in this batch.

## 2026-10-10

- **Public source / experimental.13:** compact installer with scrollable
  details/archive choices, reachable actions and persistent errors. ZIPs
  selected through file pickers are recognized as archives.
  [696da084](https://github.com/EriArk/JavaEmulator/commit/696da084).
- **Public source / experimental.14:** accepting mismatched JAD/JAR metadata
  retains the selected source and reinstall identity instead of failing with
  a null URI. Different aliases for the same Downloads file remain a separate
  [open issue](https://github.com/EriArk/JavaEmulator/issues/20).
  [7ba384b2](https://github.com/EriArk/JavaEmulator/commit/7ba384b2).
- **Integration status:** recorded the positive Wolphun response and requested
  precise permission scope. A later reply reaffirmed GPL 3.0; no combined
  public release was created. [Licensing record](docs/LICENSING.md).

## 2026-10-09

- **Public source / experimental.8:** unified library and in-game Display and
  Controls pages, with Try/Keep/Undo trials and automatic rollback of an
  unconfirmed preview. Expert settings remain separate.
  [5a4bc726](https://github.com/EriArk/JavaEmulator/commit/5a4bc726).
- **Public source / experimental.9:** compact console-style library and mapper
  pages for small handheld screens, more space for games, on-demand actions
  and controller navigation.
  [ba252272](https://github.com/EriArk/JavaEmulator/commit/ba252272).
- **Public source / experimental.10:** library focus fixes, conservative icon
  and cover selection, custom art and explicit legacy-art refresh.
  [17ef6dcf](https://github.com/EriArk/JavaEmulator/commit/17ef6dcf).
- **Public source / experimental.11:** compact Phone library and shared menus
  with reachable Back/Close actions while content scrolls.
  [1ae5503b](https://github.com/EriArk/JavaEmulator/commit/1ae5503b).
- **Public source / experimental.12:** Settings grouped into Library, Playing
  and Support; transfer chooser, selection and results separated for small
  screens. [83b2fc2d](https://github.com/EriArk/JavaEmulator/commit/83b2fc2d).

## 2026-10-08

- **Public source / experimental.5:** menu-based library backup/restore, screenshot actions,
  Phone orientation/contrast fixes and transfer documentation.
  [4f4d1468](https://github.com/EriArk/JavaEmulator/commit/4f4d1468).
- **Experimental.4:** an optional camera button for both engines, including
  non-pausing Mophun frame capture; app-wide visibility and PNG gallery storage.
- **Public source / experimental.6-7:** more conservative first-launch
  preparation. Explicit metadata wins; ambiguous hints, advertisements and
  unusual image dimensions do not force a guessed phone profile. Existing
  settings remain intact.
  [749ea2ed](https://github.com/EriArk/JavaEmulator/commit/749ea2ed),
  [230122df](https://github.com/EriArk/JavaEmulator/commit/230122df).
- **Verification:** a six-game archive sample recorded mixed results, including
  a recurring Ghost Recon black screen. These checks did not produce a broad
  compatibility guarantee. [Smoke matrix](docs/GAME_SMOKE_MATRIX.md).

## 2026-10-07

- **Public source:** graphical per-game controller mapper, named schemes and
  presets, button identification, D-pad/stick diagonal bindings, improved Phone
  numeric/Gamepad controls, live Java image rotation and display adjustments.
  J2ME Loader import and non-destructive migrations were included in this
  accumulated batch.
  [c49fef57](https://github.com/EriArk/JavaEmulator/commit/c49fef57).
- **Experimental, first combined snapshot:** Java and Mophun in the same
  Handheld app, `.mpn` import/library integration, shared mapper, targeted Deep
  Abyss 1.1/1.4 work, game-controlled save/resume, native dialog and scene API
  fixes, and MIDI for the verified 1.4 profile. Gameplay and selected scene
  transitions were observed; next-level completion was not confirmed.
- **Experimental.2:** supplied both Phone and Handheld APKs; live Java image
  rotation and improved touch/display experience. At this snapshot, Mophun
  still required physical controls.
- **Experimental.3:** Mophun gained the shared Phone keypad and virtual Gamepad
  in portrait and landscape, independent touch/physical input ownership and
  saved per-game touch settings.
- **Publication boundary:** Java/UI source was published while optional-engine
  implementation and game fixtures remained ignored locally. Existing licenses
  were retained; no public combined release was made.
  [a0daaf2a](https://github.com/EriArk/JavaEmulator/commit/a0daaf2a).

## Earlier Milestones

- **2026-10-06, public source/docs:** contributor setup, support templates and
  public-repository cleanup; undocumented fixtures replaced. GitHub Actions
  remains intentionally disabled. New public APKs go to Releases, not the Git tree.
- **2026-10-04, media:** published the beta.2 screenshot set and source credits.
- **2026-07-20, released:** [beta.2](docs/releases/v0.1.0-beta.2.md) added a
  separately installable Phone variant with portrait/touch support while
  retaining the controller-first Handheld variant.
- **2026-07-18, released:** [beta.1](docs/releases/v0.1.0-beta.1.md), initial
  AbyssME beta release.
- **Before beta.1, public source:** retro-modern Gallery/List/Grid library,
  separated cover/icon presentation, enlarged icons, fullscreen game chrome,
  installer styling, quick display presets and early compatibility/artwork
  heuristics. These are baseline work, not newly announced October features.

## How to Add an Entry

Use the actual work/release date, a user-visible result, its availability label,
and a commit or evidence reference. Record limitations where they change the
claim. Test counts belong to the specific build and selected suites, not the
whole project. Do not erase earlier failures, invent release dates or rewrite
Git history to make a progress narrative look cleaner.
