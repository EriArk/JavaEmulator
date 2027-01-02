# AbyssME - Current Product and Development Status

**Last updated: 2027-01-02.** Verification dates are recorded per section.
This is the starting point for website copy,
announcements, progress posts and project handoffs. It includes work that exists
only in local experiments or private test builds. Describing that work here
does not publish its implementation or make it a released feature.

Read this page for the current state, [CHANGELOG](../CHANGELOG.md) for dated
changes, and the linked evidence for detail. This is a maintained snapshot,
not a live feed. Verify GitHub Releases, recent commits and build notes before
calling a version "latest" after this date. If local evidence is inaccessible,
attribute its results to the dated maintainer record below; do not infer a pass.

The [platform issue index](PLATFORM_ISSUES.md) maps platform-specific tasks to the maintainer roadmap, including the initial integration order and scope decisions.

The [Rdx expansion](https://github.com/EriArk/JavaEmulator/issues/142) has six active tasks for portable devices. TV-only systems have been removed from that proposal.

## RC 19 for Android ARM64 (2027-01-02)

**Released.** [Public RC 19](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.19) · [Release notes](releases/v1.0.0-rc.19.md) · [Checksums](releases/v1.0.0-rc.19/SHA256SUMS) · [Retroid checks](checks/2027-01-02-rc19-wiz.md)

Build 362 is available through **Archive → ⋮ → App updates**. Public revision
34 retains 89 platforms and 45 Archive games. Private Tester revision 28
retains all 90 platforms including Siemens. The [website](https://abysstail.art/en/projects/abyssme)
offers ARM64 RC 19 and ARMv7 RC 11. See [live delivery](checks/2027-01-02-rc19-wiz.md#live-delivery).

Sqrxz 3 v1.05 on GP2X Wiz now accepts Up at its first prompt. The fix
preserves the save state layout. An RC 18 checkpoint loaded on the host
and matched a fresh run after input. See the device checks for the exact
scope. [GPFCE and the two PC ports](checks/2027-01-02-rc18-wiz.md) remain
unverified for gameplay.

## RC 18 for Android ARM64 (2027-01-02)

**Released.** [Public RC 18](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.18) · [Release notes](releases/v1.0.0-rc.18.md) · [Checksums](releases/v1.0.0-rc.18/SHA256SUMS) · [Retroid checks](checks/2027-01-02-rc18-wiz.md)

Public revision 33 offered 89 platforms and 45 Archive games. Private Tester
revision 27 retained all 90 platforms including Siemens. Use **Archive → ⋮ →
App updates** on your existing channel. The [website](https://abysstail.art/en/projects/abyssme)
linked to ARM64 RC 18 and ARMv7 RC 11. See [delivery checks](checks/2027-01-02-rc18-wiz.md#live-delivery).

Both editions of build 361 installed over RC 17 on a Retroid Pocket Classic
and kept the existing Sqrxz 4 card. Using ADB gamepad input on Tester, we
collected an item in Sqrxz 4 and reached level 02 in Xump. The reported
Albion and Warcraft archives lack the original PC data. The app now explains
what to add. Gameplay for those two ports remains unverified. Physical buttons,
listening quality and full playthroughs remain untested in this pass.

## RC 17 for Android ARM64 (2027-01-02)

**Released.** [Public RC 17](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.17) · [Release notes](releases/v1.0.0-rc.17.md) · [Checksums](releases/v1.0.0-rc.17/SHA256SUMS) · [Delivery checks](checks/2027-01-02-rc17-candidates.md#live-delivery)

Both signed channels offered build 360. Use **Archive → ⋮ → App updates**
on the current channel. Public revision 32 retains 89 platforms and 45
catalogue games. Private Tester revision 26 retains all 90 platforms,
including Siemens. Its previous links still work. Siemens firmware
boot remains unverified. The [website](https://abysstail.art/en/projects/abyssme)
offered ARM64 RC 17 and ARMv7 RC 11 in all ten languages.

Both editions installed over RC 16 and reopened separate Infinity Blade
saves on Retroid Pocket Classic. Public used a direct APK install.
[Tester also updated through the app](checks/2027-01-02-rc17-candidates.md#tester-update-on-retroid).
Input came from ADB. The full campaign, sound quality and physical
controls still need testing. The development thread has both APK links.

## iPhone OS folder previews (2027-01-02)

**RC 17.** A renamed IPA can now show its title,
version and icon before installation. A [host scan and six Retroid
reader checks](checks/2027-01-02-ipa-previews.md) covered large files
and invalid artwork. A separate Android test confirmed that the title, icon path
and zero play count survived a database reopen.

## Custom touch switches (2027-01-02)

**RC 17.** A switch in a shared layout or a game's
own layout now stays down after the last finger lifts. Tap the same
button to release it. Cancelling a gesture still clears held controls.
[Host checks](checks/2027-01-02-touch-switches.md) cover the handheld and
Symbian touch handlers. Both shared and per-game switches passed Android
input tests on Retroid. Full Symbian gameplay remains unverified.

## iPhone OS audio completion and game saves (2027-01-02)

**RC 17.** The [Retroid playback checks](checks/2027-01-02-iphone-player.md)
showed a short sound completing and replaying from its callback. A
stalled run loop still lost one replay in the first diagnostic. The
delayed replay test subsequently passed on signed Tester RC 17. Infinity Blade 1.4.3
restored two independent characters on the same card after a restart.
The same player could wait on a detached worker. A [separate guest
test](checks/2027-01-02-iphone-player.md#waiting-on-detached-workers)
reproduced this. The detached worker test passed on signed Tester RC 17.

## iPhone OS gestures (2027-01-02)

**RC 17.** The [Retroid gesture check](checks/2027-01-02-iphone-gestures.md)
now delivers all eight points of a quick return stroke. It also preserves
the release point and distinguishes a swipe followed by a tap from a
double tap. The other players keep their previous input policy. On a
private build, Infinity Blade 1.4.3 accepted the healing gesture in
combat and resumed the Feral Troll checkpoint after exit. Input came
from ADB.

## RC 16 for Android ARM64 (2027-01-02)

**Public release.** [GitHub](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.16) · [Release notes](releases/v1.0.0-rc.16.md) · [Checksums](releases/v1.0.0-rc.16/SHA256SUMS)

Public revision 31 offered build 359 through **Archive → App updates**.
All 89 Public platforms and 45 catalogue games remain. The [Retroid
update from RC 15](checks/2027-01-02-rc16-candidates.md#public-delivery)
kept the library and reopened the Infinity Blade bridge save. The
previously reported iPhone graphics, playback and update page changes
now ship in Public. The [website](https://abysstail.art/en/projects/abyssme)
linked to RC 16 for ARM64 and RC 11 for ARMv7 at release.

**Tester.** The 90-platform RC 16 APK passed a direct signed upgrade.
The [live feed check](checks/2027-01-02-rc16-candidates.md#tester-delivery)
at 02:04 UTC on 2 January still offered RC 13. [Siemens](../engines/pmb887x/README.md)
remains exclusive to Tester. Its portable emulator reached the file
picker on Retroid and still needs a verified firmware boot.

## RC 16 ARM64 candidates (2027-01-02)

**Signed candidates.** [Package and device checks](checks/2027-01-02-rc16-candidates.md)
cover Public (89 platforms) and Tester (90). Both updated existing RC 15
installs in a separate Retroid user, kept their library cards and
reopened different saves in Infinity Blade 1.4.3. The open updates page
refreshed on both editions. Public retained controller focus. A separate
development build reached Survival round two and returned to the story
character. These checks used ADB input. Distribution is recorded separately.

## RC 16 ARM64 preparation (2027-01-01)

**Local source.** Android build 359 is reserved for RC 16. The same
iPhone display path passed [five additional Retroid checks](checks/2027-01-01-iphone-display.md#other-display-paths-on-retroid)
for static frames, ES1 and ES2 switching, antialiasing, RGB565 and
both landscape directions. The [clean ARM64 rebuild](checks/2027-01-01-iphone-display.md#clean-arm64-rebuild)
passed link and host checks. The exporter selects 1,926 platform source
entries for this build. Signed packages and delivery are separate.

## iPhone OS display performance (2027-01-01)

**Local source after RC 15.** Caching GLES entry points per context
raised Infinity Blade 1.4.3 from 13.46 to 27.57 guest FPS on average
in one [Retroid bridge comparison](checks/2027-01-01-iphone-display.md).
A second optimization cut duplicate copies without a measurable FPS
gain. With both changes and the measurement code removed, the player
won the first Bloodline 2 fight and [reopened level 5](checks/2027-01-01-iphone-display.md#second-bloodline-on-the-uninstrumented-core)
after a process restart. These are diagnostic results on one device.

## iPhone OS audio and Infinity Blade succession (2027-01-01)

**Local source and Retroid diagnostics after RC 15.** Infinity Blade
1.4.3 reached the throne room. Losing to the God King led to
[Bloodline 2](checks/2027-01-01-iphone-armv7.md#bloodline-2-on-the-handheld).
The next character kept equipment and earned currency through a player
restart and a diagnostic APK replacement. A win against the king and
a complete playthrough remain unverified. Input came from ADB.

[Playback tests](checks/2027-01-01-iphone-audio.md) found the audio
clock and output advancing during pause and a crash after repeated
AudioQueue disposal. The fixes passed the standalone Retroid checks and
both active game mixers held during a pause. Volume stayed muted.
The server snapshot now includes both patches and matched the pinned
18-file recipe. A signed release still needs separate verification.

## App updates during a scheduled check (2027-01-01)

**Local source after RC 15.** App updates reads the signed results for
the installed edition when a scheduled check finishes. On a Retroid
diagnostic build, both Modern and Classic updated the visible time
without disturbing checkbox focus. Modern also accepts the D-pad
immediately after opening an empty page by touch. [Tests and limits](checks/2027-01-01-live-archive.md)
include the host-only offer tests. The new arrow still needs a compatible
offer on a signed build.

## ARM64 download links (2027-01-01)

**Maintainer tooling.** The [catalogue check](../tools/platform_catalogue.py)
now compares the Public ARM64 download in the README and the release
guide with the published tag and its expected APK filename. It passed
on RC 15 and rejected an RC 14 filename under the RC 15 tag in either
document. [Eight offline tests](../tools/test_platform_catalogue.py) and
20 edits to in-memory copies of the two documents passed. This checks
the link text in source. See the [separate live download checks](checks/2027-01-01-rc15-candidates.md#public-delivery-and-in-app-upgrade).

## RC 15 ARM64 (2027-01-01)

**Public release.** [GitHub](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.15) · [Release notes](releases/v1.0.0-rc.15.md) · [Checksums](releases/v1.0.0-rc.15/SHA256SUMS)

Public revision 30 offers build 358 through **Archive → App updates**.
Public retains all 89 platforms. ARMv7 stays on RC 11.
The [Retroid delivery check](checks/2027-01-01-rc15-candidates.md#public-delivery-and-in-app-upgrade)
restored a game and its save in RC 13, installed RC 15 through the
app and resumed at the bridge. The 90-platform Tester passed its
direct installation check. Nextcloud later moved from RC 13 to RC 17.
The [development report](checks/2027-01-01-rc15-candidates.md#development-thread-1-january-at-2126-utc)
linked to Public RC 15 and Tester RC 13 as served at posting time.

## iPhone OS development (#67, 2027-01-01)

**RC 15 and private Retroid checks.** [Eleven original ARMv7 probes and a closed
game test](checks/2027-01-01-iphone-armv7.md) cover ES 1.1 and 2.0,
landscape touch, saves, exit, text conversion and Android provider calls.
Infinity Blade 1.4.3 resumed at the castle gates after two victories and
retained level 2, a newly equipped weapon and a changed dodge control
size across diagnostic builds. Input came from ADB. The [offline
recipe](checks/2027-01-01-iphone-gles20.md) now restores the tested
source changes. These changes are absent from RC 14. Full playability
is unconfirmed. Two additional dungeon victories reached level 3.
A [clean rebuild](checks/2027-01-01-iphone-gles20.md#clean-android-arm64-rebuild)
supplied both libraries for the last three fights. Six victories
reached level 4 in the diagnostic build. [Both signed candidates](checks/2027-01-01-rc15-candidates.md)
reached the tutorial after in-place upgrades. The 90-platform Tester
also reloaded the gate checkpoint. Public retains 89 platforms.

## RC 14 ARM64 (2027-01-01)

**Public release.** [GitHub](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.14) · [Release notes](releases/v1.0.0-rc.14.md) · [Downloads and in-app update](checks/2027-01-01-rc14-candidates.md#public-delivery-and-in-app-update)

Public revision 29 offered build 357 through **Archive → App updates**.
A Retroid Pocket Classic downloaded and installed this update from public
RC 13. The [build and save checks](checks/2027-01-01-rc14-candidates.md)
at `8debde73` cover both signed editions. Public retains 89 platforms.
ARMv7 stays on RC 11. The separate 90-platform Tester passed its signed
installation check. The RC 14 Tester was staged but never published.

The same generated Caanoo card reproduced the reported error on RC 13
and read its committed save on RC 14. No player card, physical controls
or full compatibility check.

## Folder installation retries (#196, 2027-01-01)

**RC 14.** [Retrying one failed game](checks/2027-01-01-folder-retry.md)
now keeps other failures and unstarted selections available in the same
dialog. Three regression tests and 212 host combinations passed. The
installed RC 13 still has the old behavior.

## PicoSystem timer cost (#112, #161, 2027-01-01)

**RC 14.** [Paired portable-core checks](checks/2027-01-01-picosystem-systick.md)
measured a 2.7% reduction in median CPU time across four Formula 1 pairs on
Linux x86-64. One pair was slower. Execution traces, video, PCM and the
tested save matched. ARM64 frame rate and physical input remain open.

## GP32 library images (#87, #161, 2027-01-01)

**RC 14.** [GP32 preview checks](checks/2027-01-01-gp32-preview.md)
covered both sideways RC 13 images, rotations and artwork precedence.
Home can orient the old JPEG using the saved angle. The shelf refreshes
the generated PNG during play. Retroid showed upright images in both places after playing.

## Native touch defaults (#194, #190, 2027-01-01)

**RC 14.** [Cross-platform inheritance checks](checks/2027-01-01-native-touch-bindings.md)
reproduced lost Playdate chords and unbound controls under a GP32 default.
The fix preserves target bindings, game overrides and layout geometry.
The host probe covered three screen shapes.

## Shared MicroPython notice (#113, #161, 2027-01-01)

**Local checks.** The Thumby host verifier now checks the shared re1.5
notice against its recorded digest. [Source and package evidence](checks/2027-01-01-thumby-re15.md)
documents both ports, their different inputs and four regression cases.

## App update channel selection (#183, 2027-01-01)

[Retroid reproduction](checks/2027-01-01-update-channels.md) confirmed
that signed RC 13 Public refreshed its own catalogue under Tester and
that first-time Tester setup needed a second press. The signed Tester
cache matched the published revision 22. **RC 14** routes both
manual and scheduled checks by edition and preserves explicit choices.
Four routing tests passed. On the [private ARM64 build](checks/2027-01-01-update-channels.md#changed-apk-on-retroid)
the first confirmation retrieved revision 22. Switching editions persisted
across restart and blocked the wrong check. The daily job advanced only
the matching timestamp. Public RC 13 then updated to RC 14 through the app.

## ExEn folder titles (#196, 2027-01-01)

[Signed RC 13 on Retroid](checks/2027-01-01-exen-folder-title.md#retroid-baseline)
listed Crazy Cobra as `download1` before installation. **RC 14**
reads the game title from a validated EXN header for a file or one
unambiguous ZIP member. Firmware requirements and ZIP review still apply.
31 JVM tests passed. On the [private Retroid build](checks/2027-01-01-retroid-library.md#private-arm64-development-builds)
the title appeared before installation with the system file warning intact.

## Private ARM64 integration (#161, 2027-01-01)

[The corrected matrix](checks/2027-01-01-arm64-matrix.md) checks all 89
published IDs against the base plus the portable modules and keeps Siemens
exclusive to Tester. The same **private debug APK** passed verification
for 90 platforms, with 15 targeted tests on Retroid and 28 host tests.
SDL2 still needs 16 KiB alignment work. These debug checks preceded signing.

## System file inventory by edition (#185, 2027-01-01)

[Source audit](checks/2027-01-01-resource-routes.md) counts 23 required
system input routes on Public ARM64 and 24 on Tester. Both have four
conditional routes. The portable Zodiac player omits the ROM argument.
The Siemens tester needs companion images. All 23 local checks passed.
This describes configuration, without granting rights to any firmware.

## iPhone build source packaging (#161, 2027-01-01)

**Local tooling.** [The optional WASI source](checks/2027-01-01-joint-wasi.md)
is checked against its Cargo lock digest when present in the combined source
bundle. Eleven tests and a small export and verification passed. The current
archive pins and the shipped SDL2 library are unchanged.

## Caanoo virtual SD recovery (#88, 2027-01-01)

**RC 14.** Reproduced the offline journal error on Retroid with a
generated card. GP2X, Wiz and Caanoo now [recover supported journals in
memory](checks/2027-01-01-gamepark-recovery.md). All 28 Linux JNI cases
matched expectations. A [private Retroid run](checks/2027-01-01-gamepark-recovery.md#first-retroid-run)
recovered committed data, protected a damaged image and exercised both
empty-card choices. Original cards and QEMU checkpoints are retained.
The [updated dialogs](checks/2027-01-01-gamepark-recovery.md#retroid-follow-up)
passed the narrow, square and landscape check. No original user card was tested.

## Initial Tester setup (#183, 2027-01-01)

**Private candidate.** The tester can [start with its catalogue
address](checks/2027-01-01-update-channels.md#initial-tester-address).
Explicit choices and the opt-in daily schedule are preserved. The build
check rejects the private asset in Public. Three Android address tests
passed on the private build. A signed RC 13 upgrade kept the configured channel.

## Library and games on Retroid (2027-01-01)

[RC 13 Public](checks/2027-01-01-retroid-library.md) reloaded Calculator
and Crazy Cobra after process stops. On the **private development APK**,
restoring Last Move preserved RMS, its favorite, the default profile and
individual geometry. Profile assignment showed the game title. Inputs
were injected. No audio listening or Symbian gameplay check.

## RC 13 ARM64 published (2026-12-31)

[GitHub release](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.13) · [Release notes](releases/v1.0.0-rc.13.md) · [Verified downloads](checks/2026-12-31-rc13-candidates.md#publication-and-download-verification)

The public build retains all 59 previous ARM64 platforms and adds 30
experimental ones. The separate Nextcloud tester has 90 including Siemens.
Both downloads are build 356. ARMv7 remains on RC 11. **Download manually**
for the catalogue key transition. Back up first. The public APK installs
over RC 12. Keep older installations until transfer is confirmed.
The website was updated in ten languages. Public catalogue 28 and tester
feed 22 passed HTTPS verification. Both [signed apps reached their own
catalogues on Retroid](checks/2027-01-01-update-channels.md) on 1 January.
See the follow-up above for channel selection and first-time setup.
The [Discord release posts](checks/2026-12-31-rc13-candidates.md#discord-release-posts)
are live. The development thread carries the tester link.

The [follow-up fixes](checks/2026-12-31-rc13-candidates.md#after-the-signed-build)
for duplicate profiles during restore, the game count and Siemens help
are in source only. Component review and hardware checks remain open.


## Earlier signing and deployment checks (2026-12-31)

The historical checks below predate RC 13. See the published downloads above for the current versions.

### Replacement signing identities

**Local preparation.** The [signing transition](checks/2026-12-31-signing.md)
retains the RC 12 public APK signer and replaces the tester certificate
and the shared catalogue key. Revision 27 is signed locally. Both
audiences will need to download the first new APK manually. The replacement
tester has a separate package to protect existing data.

## In-app updates (2026-12-31)

The [live catalogue check](checks/2026-12-31-app-updates.md) verified
revision 26 with both RC 11 offers. RC 12 has a new package and APK
certificate. Its updater needs an offer for that identity in a higher
revision. On Retroid, RC 7 fetched tester revision 21 and downloaded the
verified RC 11 tester from Nextcloud. Its 90 IDs include Siemens. The
local signing tool now checks feed separation and key continuity.
Neither channel was updated.

## Private tester inventory (2026-12-31)

The [packaging check](checks/2026-12-30-tester-inventory.md) requires
the full 90-platform set including Siemens, irrespective of the public
ARM64 selection. The [packager](../tools/remote-build/package-tester.sh)
also checks ESPboy and Thumby Color runtime files before and after signing.
The owner installation on Retroid remains RC 7, build 350. The signed
RC 13 tester was installed in a temporary guest and removed after the
[transfer check](checks/2026-12-31-rc13-candidates.md#retroid-pocket-classic).
RC 11 was the tester available during this pre-release check.

## Symbian and N-Gage in RC 12 (2026-12-30)

**Known packaging regression.** The published RC 12 APK lacks 46 of 48
[reviewed Symbian runtime assets](checks/2026-12-30-symbian-runtime.md).
Keep RC 11 for these platforms. All 48 files passed verification in the
[debug APK](checks/2026-12-31-joint-apk.md) and both [signed candidates](checks/2026-12-31-rc13-candidates.md).
RC 13 restored the missing files. A physical Symbian game check is still outstanding.

## ARM64 integration after RC 12 (#161, 2026-12-31)

**Private debug APK built.** The [combined ARM64 check](checks/2026-12-31-joint-apk.md)
verified 89 IDs and 80 installer classes in the actual APK. All 532 JVM
tests passed. The [selection](../tools/portable_matrix.py) adds 30 IDs
to the published 59. Siemens is separate. The debug build at `87eddba6`
uses the previous catalogue. On a [Retroid Pocket Classic](checks/2026-12-31-joint-apk.md#retroid-pocket-classic),
GP32 Gtris restored a manual state after a cold launch. PicoSystem
Formula 1 retained a high score of 60. Other engines and the distribution
review remain open.
No new private tester or feed was delivered. The last
[recorded tester distribution](checks/2026-12-20-rc11.md) was RC 11
(90 platforms, feed 21). The [31 December check](checks/2026-12-31-app-updates.md)
confirmed the offer and download through the installed client.

## ARM64 RC 12 published (2026-12-30)

[Download RC 12 for ARM64](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.12) (build 355).
The [release notes](releases/v1.0.0-rc.12.md) cover shared touch defaults,
folder indexing and installation, and the restored native board runtimes.
The build from `690fdedb` passed [532 JVM tests and
package verification](checks/2026-12-30-rc12-signed.md). The 59 ARM64
platform entries remain. The replacement certificate and package require
[manual transfer](LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12) from RC 11.
On a [Retroid Pocket Classic](checks/2026-12-30-rc12-retroid.md), the
restored RMS move, favorite, per-game controls and named touch profile
survived. ESPboy and Thumby Color reached a race. Original Thumby restored
the Donut Clicker counter. The existing combined tester and sampled saves
were unchanged. All seven release files were publicly accessible. The
[APK and five archive checksums](releases/v1.0.0-rc.12/SHA256SUMS) matched
GitHub's digests. A fresh public APK download matched the tested binary.
ARMv7 remains on [RC 11](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.11).

## ExEn restored a Crazy Cobra turn on Android (#60, #161) (2026-12-30)

An isolated [x86-64 Android player](checks/2026-12-30-exen-android.md) imported the name and icon before launch, read level 002 from a copied guest record and restored a manual slot across two processes. Both runs and a Linux trace agreed on 12 observed displays. This used the independent internal player. The public engine selection is unchanged.

## Crazy Cobra Arena checkpoint recovery (#60, #161) (2026-12-30)

On Linux the independent ExEn player [finished level 002 and opened Arena](checks/2026-12-30-exen-level.md). A valid save after the first Arena pickup exposed two unhandled Math fields. [The changed reader](checks/2026-12-30-exen-math.md) restored the next pickup with identical pixels, PCM and final state. Private player only.

## bada OSP second game save (#75, #161) (2026-12-30)

[A Linux BadaDoom sequence](checks/2026-12-30-bada-storage.md#partial-game-check-on-the-same-day) created a second save while preserving the first file byte for byte. Cold loading the second file remains open. No engine or public package change.

## Xump progress and settings on GP2X Wiz (#88, #161) (2026-12-30)

After the formatted write fix, [Wiz Xump v1.00](checks/2026-12-30-gamepark-progress.md) reopened level 03 from its own files, retained the 263-point entry and read the new volume after another cold start. Confirm EXIT inside Xump to write its files. Local Linux replay only.

## iPhone notices in About → Licenses (#161) (2026-12-30)

The app can display the five optional component texts after the standard credits. [Four Android 13 dialog checks](checks/2026-12-30-iphone-dialog.md) covered touch, controller input, three shapes and Classic. All five original texts appeared once per launch. The isolated x86-64 host had no iPhone engine. No public packaging change.

## AntiAir scoring during a GameKing effect (#94, #161) (2026-12-30)

The [GM-218 homebrew check](checks/2026-12-30-gameking-effect.md) restored mid-effect and scored 200 with Right and A. The same path with Right alone kept 100. All 49 restored frames and states matched uninterrupted play. This Linux check used a timed substitute for firmware services. Real game audio remains unverified.

## Five optional iPhone component credits (#161) (2026-12-30)

The [16 KiB candidate selector](checks/2026-12-30-iphone-five.md) can now preserve two native credits and three original GL notices in the same private archive. All five inputs matched their sources. The normal recipe and default selection are unchanged. Local miniature archives only.

## MRE input at a paused save (#58, #161) (2026-12-30)

A generated ARM program reproduced movement after a cold restore with the controls released. [The Linux check](checks/2026-12-30-mre-held.md) now keeps both markers still through six idle ticks. An unsafe combination of pending events leaves the previous slot in place. Existing slots with missing releases still need manual input. Local portable code only.

## MRE game state, per-game controls and narrow FPS margins (#58, #161) (2026-12-30)

Two private [Android x86-64 walkthroughs](checks/2026-12-30-mre-cards.md) verified Flappy Bird save and load across processes, Calculator key and pen input and a LittleDues guest file across launches. The FPS label now fits beside a full-height phone display on a square screen. The same player reverted to one line on narrow and wide displays. [Both settled Calculator frames](checks/2026-12-30-mre-digits.md) matched Linux. Crossfire, ARM64, physical hardware and a library upgrade remain open.

## iPhone graphics binding credits (#161) (2026-12-30)

The local [source review](checks/2026-12-30-iphone-bindings.md) located three missing credits in the GL generator path. The extractor reproduced all three from two pinned Cargo archives. The existing mcl summary retained the author and terms. No linked binary or public package has been accepted.

## GP32 tracker controls with a card inserted (#87, #161) (2026-12-30)

In the local Linux player, yAnl retained its muted channel and paused music across a state reload. The [SmartMedia route](checks/2026-12-30-gp32-tracker.md) returns to the browser after resuming and unmuting. The author intentionally turns the tracker sideways. The card and music file were unchanged. No new Android or hardware check.

## MRE key and pen releases under load (#58, #161) (2026-12-30)

The local portable runtime keeps matching releases in order when the input queue fills. A [Linux frontend test](checks/2026-12-30-mre-queue.md) now passes all nine scenarios, including cancellation and restore, up from four. It uses stand-ins for the guest. Pending input during save needs separate verification.

## Optional native credits in the iPhone build inputs (#161) (2026-12-30)

Local packaging tools can carry both verified iPhone notices into a candidate pair. The [ten focused tests and small ZIP comparison](checks/2026-12-30-iphone-stage-credits.md) retained the existing selection checks and rejected missing or altered additions. The actual build pair and public 59 are unchanged.

## Xump configuration and cold Continue on Caanoo (#88, #161) (2026-12-30)

The local Linux player now writes formatted settings to the same per-game storage as binary records. [Xump 1.00](checks/2026-12-30-caanoo-level.md) kept its 392-byte configuration, opened level 03 with fresh lives via Continue and retained the 260-point score after a cold boot without a state slot. Earlier empty settings cannot be recovered. No Android or device result.

## OpenQuest inventory on Tapwave Zodiac (#85, #161) (2026-12-30)

The local Linux player restored both collected items from OpenQuest's own save and reached the scanner response. All 2,992 inventory pixels matched after loading. Extended the host probe for translucent menu text. The playthrough used short segments with guest saves between phases. [Evidence](checks/2026-12-30-zodiac-playthrough.md).

## Native credits for the iPhone source build (#161) (2026-12-30)

Two matching upstream credit files for SDL yuv2rgb and OpenAL Soft are now available in a separate local bundle. Both match the pinned originals byte for byte. Existing package inputs and the in-app dialog are unchanged at this step. [Proof and packaging requirements](checks/2026-12-30-iphone-credits.md).

## GP32 paired checkpoints and shared audio pause (#87, #161) (2026-12-30)

On the isolated Android x86-64 player, two plaintext GP32 programs kept independent checkpoints, card metadata and separate histories across opposite-extension reimports and a cold restart. Only yAnl had a SmartMedia card. GPem was a diagnostic named `.fxe`. Fixed an AAudio flush race seen on pause. The follow-up completed four flushes, three resumes and exit without a stream error. Physical audio and ARM64 remain open. [Two programs](checks/2026-12-30-gp32-pair.md) · [Audio transitions](checks/2026-12-30-handheld-audio.md).

## iPhone player notice inventory (#161) (2026-12-30)

Private source review for the proposed 16 KiB build. The modeled Rust notice generator reaches all 78 external normal dependencies in the selected ARM64 graph. The retained texts lack two specific credits from SDL yuv2rgb and OpenAL Soft. Binary contents, in-app coverage and redistribution remain open. [Source paths, hashes and limits](checks/2026-12-30-iphone-notices.md).

## Thumby game saves and the FPS label (#113, #161) (2026-12-30)

Private Android x86-64 player checks. Donut Clicker kept 1 through ZIP reimport and a cold launch. Thumby Color Formula 1 reopened at best 20 and current 0. Both cards recorded only the two launches each. The shared FPS label can use space below a wide game image. Verified the change on square, narrow and landscape displays. ARM64 and Retroid remain open. [Inputs, captures and limits](checks/2026-12-30-thumby-cards.md).

## Siemens PMB887x link commands (#81, #161) (2026-12-30)

Local builder checks now retain the expanded Ninja archive and link commands. The saved QEMU plan accounted for 1,178 objects. Build records require version 2. Actual ARM64 linking, system library selection and guest execution remain open. [Scope and checks](checks/2026-12-30-pmb-lifecycle.md).

## Gizmondo Reborn key-state dispatcher (2026-12-30)

Private Linux x86-64 type check for #84 and #161. The full `pocket-kernel` library now checks with `sky` enabled, including both calls to the corrected key-state helper. This covers 55 Rust sources and 14 font inputs. Runtime input, Android and physical hardware remain unverified. [Compiler evidence](checks/2026-12-30-reborn-kernel.md).

## Crazy Cobra score after a guest quit (#60, #161) (2026-12-30)

In the independent ExEn player on Linux, confirming quit and dismissing the result wrote five points to EEPROM. After starting another game, a [fresh process without a VM slot](checks/2026-12-30-exen-outcome.md) showed the same score in My scores. No new title, APK or hardware result.

## Offline Reborn dependency inventory (#84, #161) (2026-12-30)

[The Reborn kernel graph](checks/2026-12-30-reborn-meta.md) resolved offline. All 146 registry archives matched the lock. Thirty of 57 Linux dependencies have matching artifact candidates. The other 27 still need build work, including three with a different feature selection. This inventory gives no Android or full-kernel result.

## Hartung homebrew level and cold restore (#110, #161) (2026-12-30)

[Bellwake 1.0](checks/2026-12-30-master-play.md) reached port with all three bells on the final move. After saving during a tone with two keys held, a second Linux process matched the next 185 frames and 148,000 stereo pairs. This new homebrew uses a test reset stub. Original firmware startup, third-party games, Android and hardware remain open.

## MRE pet progress in LittleDues (#58, #161) (2026-12-30)

In [LittleDues 0.2.4 on the Linux host](checks/2026-12-30-mre-title.md), two feeding actions left two items and a taller pink gauge. The next process read the game's own save and reproduced every inventory pixel. The six-hour interval used a test clock. Android and physical input remain untested here. No public selection change.

## WinCE key states on ARM (#66, #84, #161) (2026-12-30)

Held directions now reach callers that compare the full ARM register with zero. In the [Dock Push source port](checks/2026-12-30-wince-title.md), both Linux host paths cleared all three boards in 3, 9 and 10 moves. The Gizmondo check used a reduced display. The [kernel type check](checks/2026-12-30-wince-kernel.md) passed for Pocket PC. Reborn lacked compiled dependencies. No Android, hardware or public build change.

## ESPboy race and unobstructed frame-rate label (2026-12-30)

On the [isolated Android 13 player](checks/2026-12-30-esp-race.md) Formula 1 restored a best of 50 next to a fresh score of zero. The optional FPS counter moves into a free side margin when it covers the guest. Narrow, square and landscape screens were inspected in a single process. The test-only APK used the real ESPboy installer and worker with a separate local ROM. No hardware, audible sound or public build claim.

## Epoch sliding puzzle after a cold checkpoint (2026-12-30)

With the locally supplied Epoch firmware, [a Linux replay](checks/2026-12-30-epoch-puzzle.md) preserved the shuffled board in a fresh process. Eighteen legal slides after restore reached the ordered board. All 1,640 continuation frames, generated audio and the final state matched. Short-tap behavior and physical input remain unverified.

## Caanoo analog controls in Xump (2026-12-30)

Xump v1.00 cleared level 01 and reached 130 points on level 02 on the [Linux Caanoo player](checks/2026-12-30-linux-play.md). Six checkpoint continuations, including a turn under stick input, matched in a new process. Game files stayed private. No physical stick or Android validation.

## Samsung bada OSP package consistency (2026-12-30)

The [standalone debug check](checks/2026-12-30-osp-package.md) now rejects a stale one-contact Java bridge and missing OSP player classes. Real D8 output for both bridge revisions and focused package fixtures were checked locally. The joint ARM64 artifact and device trial remain pending.

## MRE karaoke timestamp overlap (2026-12-30)

The [local text trace](checks/2026-12-30-mre-type.md) isolates the overlap in ABookPlayer 1.3 Classic Karaoke. The time and first transport bar share one eight-pixel cell. The bar overwrites three pixels of the last digit. All 237 width comparisons agreed. The phone's small-font metrics remain unverified, so the renderer and profiles are unchanged. Linux only.

## GameKing transfer timing and saves (#94, #161) (2026-12-30)

The portable GM-218 and GM-220 now keep timers running through DMA and can resume between a read and a write. The generated input and DAC checks passed on Linux. An older Aerial Mini save reproduced 37 frames, PCM and final state. [Model, slot limits and evidence](checks/2026-12-30-pocket-io.md). Physical timing and Android are untested.

## Second GP32 direct-boot program (#87, #161) (2026-12-30)

A source-built GPem diagnostic moved the square, restored the gradient, displayed both button lights and produced the expected stereo tone. A fresh Linux process reproduced six more frames and the next save. [Exact sources, toolchain and checks](checks/2026-12-30-gp32-gpem.md). The extra program is diagnostic only. A packaged FXE, ARM64 and Retroid remain open.

## WP7 game menu, controller input and cold restore (#77, #161, #190) (2026-12-30)

PongTwo reached a match through the XAP installer. Signal Dock completed six catches, then restored progress, zones and Show FPS. The WP7 editor offers the supported Touch action. D-pad diagonals and stick input work without controller zones. [Isolated Android 13 runs and screenshots](checks/2026-12-30-wp7-card.md) and [11 JVM checks](checks/2026-12-30-wp7-window.md). No ARM64 device or release result.

## MRE companion files and signed offsets (#58, #161) (2026-12-30)

ABookPlayer 1.3 now reads `Pilot.LRC` when it asks for `Pilot.lrc`. The adjustment shows the correct sign and tenths. Six host frames below the clock and 8,820 stereo sample frames matched the control, including from a version 1 save. [Local evidence and scope](checks/2026-12-30-mre-mobile.md). Android and physical audio remain open.

## Two contacts in the bada OSP player (#75, #161) (2026-12-30)

Independent touch IDs now reach the native OSP frontend from screen touches, controller zones and the Touch action. Five Linux groups passed with the real Java queue and JNI frontend and a recording Phone replacement. [Input paths and limits](checks/2026-12-30-osp-routing.md). Android needs a matching Java and native rebuild.

## PicoSystem Formula 1 cold race (#112, #161) (2026-12-30)

A fresh Linux probe read a saved high score of 20, started a new race at zero and steered right and back. All 4,100 flash bytes survived the flush. The earlier on-screen 50 had not reached the save file. [Local inputs and comparison](checks/2026-12-30-picosystem-session.md). No runtime change, Android or release test.

## Two independent native OSP contacts (2026-12-30)

Local #75 and #161. [BadaDoom on the Linux host](checks/2026-12-30-osp-session.md)
now keeps the first touch active when the second lifts. A one-pixel move
no longer selects Options again. The native test reached the episode menu.
The Android host still sends one contact at this revision.

## A scored Gtris line and cold continuation (2026-12-30)

Local #87 and #161. [The yAnl homebrew on Linux](checks/2026-12-30-gp32-gameplay.md)
cleared one line and kept 75 points after a cold slot restore. Two processes
kept separate states for the same plaintext GXB under two extensions.
This does not establish packaged FXE support or shared-card concurrency.

## Background MRE startup and session handoff (2026-12-30)

Local #58 and #161. Opening an MRE game and its drives no longer blocks
the Android UI thread during guest startup. [Two JVM checks](checks/2026-12-30-mre-startup.md)
covered cancellation, replacement, save, failure and late callbacks with
stand-in native calls. A pending native open can finish before the next
game starts. Android timing and native device acceptance remain open.

## ExEn in-game exit prompt and restore (2026-12-30)

Local #60 and #161. [Crazy Cobra V2 on Linux](checks/2026-12-30-exen-session.md)
restored its opening quit dialog in a new process. Cancelling resumed play
with matching video, PCM and VM state. One edition only. No VM changes.

## First world generation and cold play in MRE (2026-12-30)

Local #58 and #161. A new mtmine64 world now completes within a bounded
startup allowance while sequential output grows. [One seed on Linux](checks/2026-12-30-mre-world.md)
reached a player save, harvested four planks and restored the map and
inventory on a cold start. Startup took 12.51 CPU seconds and remains
synchronous here. Android responsiveness and physical gameplay are open.

## Native link records for Bada and WinCE (2026-12-30)

Local #161 source. The portable and joint recipes now require 17 native
library reports including the CMake and rustc targets. [Small Linux
links](checks/2026-12-30-ndk-indirect.md) matched the control output or
expected return values. Altered archive members and package bytes failed.
The real ARM64 build and review of corresponding source remain open.

## Siemens device list agreement (#161) (2026-12-30)

**Separate local PMB configuration.** All four recorded source selections still matched their locks. The verifier now cross-checks the selected devices against the header consumed by Ninja. [One 56-setting pair and five mismatch cases](checks/2026-12-30-pmb-delta.md) used the recorded plan only.

## Windows Phone touch order (#77, #161) (2026-12-30)

**Local portable source.** The XNA player keeps delayed taps in order and distinguishes sequential presses from simultaneous contacts. [Two Linux JVM guest runs](checks/2026-12-30-wp7-guest.md) verified the PongTwo menu, Signal Dock scoring, audio requests and saved score. No hardware timing claim.

## GameKing homebrew startup timing (#94, #161) (2026-12-30)

**Linux test launcher only.** An optional busy timer separates starting from firing in Aerial Mini and AntiAir Mini. [The two author releases](checks/2026-12-30-gameking-guest.md) resumed with 44 matching frames and states. The running app, audio mixer and firmware requirements are unchanged.

## Shared ARM audio calculation (#161) (2026-12-30)

**Local source.** The shared and Motorola ARM adapters now match all 32 expected PCM samples and 20 accumulator cases each. [A short GP32 homebrew replay](checks/2026-12-30-arm-mixer.md) preserved the older slot and matched video and audio. That guest’s use of the affected instruction is unknown.

## PCM calculation on Pocket PC and Gizmondo (#66, #161) (2026-12-30)

**Local source.** Fixed the 64-bit accumulator for four ARM signed halfword multiply-and-accumulate instructions in the WinCE adapter. A [small ARM mixer](checks/2026-12-30-wince-guest.md) now produces 32/32 expected samples per profile at the audio API boundary. No real title or audio output was tested.

## MediaTek MRE filenames (#58, #161) (2026-12-30)

**Local portable source.** ABookPlayer 1.3 found a Cyrillic folder and played a generated WAV with Cyrillic and Chinese characters in its filename. The [Linux check](checks/2026-12-30-mre-guest.md) matched 2,940 stereo frames and resumed the picker from a cold checkpoint. UCS-2, per-component byte limits and ASCII-only case folding still apply.

## Move persistence in a separate MIDlet (2026-12-30)

**Local Linux check.** An original headless MIDlet stored one move in the app’s RMS. A second JVM restored the exact board and left both files unchanged. [Evidence and the reason for using a separate game](checks/2026-12-30-folder-recovery.md#one-move-in-a-separate-midlet).

## Portable source sample coverage (#161) (2026-12-30)

**Local tooling.** The archive reader now checks 54 additional required paths and the pinned iPhone recipe, and screens GP32 program and card extensions. [Targeted Git archives](checks/2026-12-30-archive-delta.md) matched 150 requested files at the earlier revision and the two integrated GP32 files separately. Distribution rights and complete corresponding source remain open.

## Combined instrumentation inventory (#161) (2026-12-30)

**Local Linux inputs only.** The [updated selection](checks/2026-12-30-joint-test-classes.md#expanded-selection-after-folder-touch-and-gp32-work) gave 213 distinct runtime-visible JUnit methods in 27 suites in one DEX. No test execution is implied. A [separate Symbian import check](checks/2026-12-30-joint-transfer-java.md#remaining-symbian-dialog) used an XML-derived binding substitute.

## Restore access to remembered folders (#196) (2026-12-30)

**Local source and private Waydroid check.** Restore access reopens the original source after cancellation or a different selection. Three system picker results survived process recreation. Two installations, Sudoku’s own RMS record and GP32 package survived detaching and re-adding the source. [Checks, scope and evidence](checks/2026-12-30-folder-recovery.md). No interactive MIDlet play, physical SD or Retroid result.

## GP32 folder installs and concurrent reimports (#196, #161) (2026-12-30)

**Local source, portable option only.** Loose GXB becomes the 24th supported engine shelf for folder installation with both GP32 flags. A competing FXE cannot lend its name to a new GXB. The [GP32 report](checks/2026-12-30-folder-gp32.md) covers four flag pairs, 13 host tests, controlled concurrent imports and a separate Waydroid package check. Public flags are unchanged.

## Backup export constructor selection (2026-12-30)

**Local source.** The exporter now passes an explicitly typed application to the archive. Three transfer classes compiled against the cached Android dependencies. The [compiler evidence](checks/2026-12-30-joint-transfer-java.md) covers the overload and separate provider inventory. A complete build and backup round trip remain open.

## Folder installation after a system picker grant (#196) (2026-12-30)

[Six Android processes](checks/2026-12-30-folder-manager.md) confirmed read-only access after restarts, pre-install artwork, selective installation and removal after access loss. One uninstalled card disappeared. The installed game and source file hashes stayed intact. Local Android 13 subset only.

## Android 10 source review for the combined preview (2026-12-30)

[API review](checks/2026-12-30-joint-android-api.md) through `0d040d46` found no confirmed missing API 29 member among 83 candidates across 66 changed Java files. This local check covers folder installation, touch layouts and GP32 setup. Runtime and package checks remain separate.

## Provider checks with optional GP32 support (2026-12-30)

Refreshed the isolated ESPboy and Leapster Java classpaths for the new save reservation. Both compiled. The [four shared storage tests](checks/2026-12-30-folder-builds.md#provider-addendum-30-december-2026) passed in each environment. Linux host evidence only.

## Soft key spacing after a layout transfer (2026-12-30)

An actual Color gameplay window and an ESPboy diagnostic exposed a 36-pixel overlap after importing an adapted layout. The local writer now preserves the portrait soft-key gap in v3. Three Android touch edges were verified after a restart. [Board evidence](checks/2026-12-30-board-touch.md) and [version rules](SHARED_PROFILES.md#touch-layout-templates).

## Loading a Donut Clicker save on the original Thumby (2026-12-30)

On Linux, the current monochrome Thumby worker booted the verified Donut Clicker 2.5 inputs in two fresh processes. One A press changed the counter from 0 to 1. The first restored frame showed 1. [Input provenance and current-worker check](checks/2026-12-30-thumby-donut.md). No Android or release result.

## GP32 save card setup and paired restore (2026-12-30)

Local portable GP32 (#87, #161) can create a private 4 MB SmartMedia card from More for eligible homebrew. Backup, creation and portable launch share a lock. Restore preserves existing card and checkpoint pairs. [Setup and Android scope](checks/2026-12-30-gp32-setup.md) and [27 GP32 restore cases](checks/2026-12-30-gp32-restore.md). No retail media, physical test or release.

## Sharing adapted touch layouts (2026-12-30)

Local #190 and #194 changes preserve automatically hidden Gamepad buttons across named profiles, backups and layout files while retaining deliberate empty slots. Files with this information need a version 3 reader. Ordinary exports remain version 2. All 42 targeted Android tests passed in a private Waydroid app. [Checks and limits](checks/2026-12-30-touch-visibility.md#saving-and-sharing-an-adapted-gamepad).

## Game folders in Settings and Mophun on Android (2026-12-30)

Local #196 checks covered two Settings sessions and ten Mophun installer cases on Android 13 x86_64. The saved source survived a restart into Classic. Removing it updated the Settings summary and kept all nine test documents intact. [Screens, checks and test limits](checks/2026-12-30-folder-manager.md#entering-from-settings-and-reopening-a-source).

## Validate the Epoch speaker timer on restore (#100, #161) (2026-12-30)

The standalone Epoch adapter rejects a timer output outside 0 and 1 before loading or replacing a portable state. [Linux fixture checks](checks/2026-12-30-early-restore.md) rejected 254 invalid outputs and reproduced the previous core's frame, stereo output and valid state bytes. Local source only.

## Original Thumby inputs for Donut Clicker (#113, #161) (2026-12-30)

Local only. [Input and source checks](checks/2026-12-30-thumby-inputs.md) matched the credited Donut Clicker 2.5 script and both source-built system images to the signed catalog. No separate user override was identified in the checked paths. No save or device was accessed.

## Editing one button on a shared touch layout (2026-12-30)

A local binding now keeps the other automatically unused buttons hidden. Choosing Unbound explicitly restores that slot. The global confirmation focuses Cancel first and accepts one right press for OK. [Nine Android tests and a controller and touch walkthrough](checks/2026-12-30-touch-visibility.md#partial-game-edits-and-controller-confirmation) passed in Waydroid, including a fresh process. Local only.

## Blank SmartMedia for GP32 homebrew (#87, #161) (2026-12-30)

The local GP32 helper builds a fresh FAT12 image for an empty per-game directory. [Linux checks](checks/2026-12-30-gp32-blank.md) exercised short writes, conflicting files, concurrent creation and a 34,236-byte yAnl song across processes. No ordinary launch path calls it in this change. Android storage and Retroid remain open.

## Filter unused buttons on inherited touch layouts (2026-12-30)

Local source for #190 and #194 hides automatically empty gamepad controls during play and keeps every slot in the editor. Existing explicit layouts keep their bindings. [Host and Android controls checks](checks/2026-12-30-touch-visibility.md) include a remaining empty layer after a new local binding. No release or device claim.

## GP32 homebrew access to SmartMedia (#87, #161) (2026-12-30)

The independent GXB path detects an explicitly supplied per-game writable card and exposes 13 NAND callbacks. On Linux, yAnl saved a modified song and recovered all 34,236 MOD bytes after a cold launch without a state slot. [Four card tests and earlier no-card slots](checks/2026-12-30-gp32-song.md) passed. This check used a generated card with GPETC. Automatic setup and Android remain open.

## Isolated provider checks after #196 (2026-12-30)

Two older Thumby and Leapster host tests used a stale provider interface. Both corrected classpaths compiled the affected code and passed all four managed-storage tests each. [Commands and limits](checks/2026-12-30-folder-builds.md). No gameplay run was repeated.

## Library folder workflow on Android (#196) (2026-12-30)

A local manager in the Library and Settings source supports index-only, selected and bulk installs, review, retry and removing a source. On Waydroid, the app library showed icons before installation on a phone and in Classic on a square screen. Five titles installed without recording plays. A new Android process converted a shared card using the surviving child URI with the parent denied and no rescan. The other game's DEX, user icon and save marker matched. See [checks and boundaries](checks/2026-12-30-folder-manager.md). Settings navigation, physical media and the full ARM64 app still need checks.

## Folder installs on managed shelves (#196) (2026-12-30)

The local worker recognizes selected package extensions on 23 shelf IDs. It rechecks the file, game identity, destination and platform with the existing provider. Cases needing a decision stay in review. [Twelve host tests](checks/2026-12-30-folder-platforms.md) include real provider code for a subset of these routes. This does not change the public shelf list or certify every engine.

## Mophun folder installation (#196) (2026-12-30)

Where Mophun is enabled, the local queue can pass a loose MPN or one verified ZIP or 7z entry to the existing store without a launch. Conflicting entries stay available for review. [Ten host tests](checks/2026-12-30-folder-mophun.md) used generated packages. Android acceptance of this optional engine remains open.

## Installing indexed Java packages (#196) (2026-12-30)

The local batch worker uses the Java installer and dx without starting games. It validates paired descriptors, keeps artwork and prompts for duplicates and ambiguous packages. [Five Android cases and the host checks](checks/2026-12-30-folder-install.md) passed. Real picker permissions and game launches remain open.

## Remembered folder links and migration (#196) (2026-12-30)

Room v5 tracks each document separately from the grants used to read it. Forgetting a folder keeps installations and hides only the unique source cards. Older cards retain their IDs, edits, favorites, play history and art on reconnection. [Five migration and two catalog checks](checks/2026-12-30-folder-catalog.md) passed on isolated Waydroid. A real removable volume and in-place user upgrade remain open.

## Prebuilt images for the private ARM64 preview (2026-12-30)

The optional Linux joint builder can verify two existing image IDs and the build recipes under one server lock before it requests private inputs. It skips both Docker builds, checks again and starts the selected image by ID without a pull. [17 local tests](checks/2026-12-30-joint-warm.md) passed. The server, trusted image IDs and APK are unverified.

## GameKing ADPCM host check (#94, #161) (2026-12-30)

An independent decoder now accepts caller-supplied tables in a Linux probe. Synthetic checks covered all 256 byte values, seven rates, 11,200 stereo frames and seven state restores. No BIOS data was imported. Game playback still needs a permitted table source and verification of the mixer. The active player is unchanged. [Evidence](checks/2026-12-30-gameking-service.md).

## Game folder metadata before first play (#196) (2026-12-30)

Local source. The old Android indexer reproduced six empty icons and duplicate tree identities on Waydroid. The new reader pairs local JAD and JAR files, extracts bounded artwork and identifies cases for review. Startup cleanup retains the preview cache and pending card art. The new reader passed 21 host tests. See [initial checks](checks/2026-12-30-folder-preview.md) and the [subsequent Android workflow](checks/2026-12-30-folder-manager.md).

## Indexed draws in Samsung bada OSP (2026-12-30)

Local #75 and #161 source now handles byte and short indices for OSP sprite draws. [Generated ARM guest on Linux](checks/2026-12-30-osp-guest.md) matched four frames (1,536,000 pixels) and the earlier five-frame control. BadaDoom does not exercise this call. No hardware, game or Android acceptance.

## GP32 music editor replay (2026-12-30)

Private Linux evidence for #87 and #161. In [yAnl](checks/2026-12-30-gp32-play.md), copying a note, changing its pitch, pausing and returning to Gtris matched 49 frames, 49 PCM blocks and the final state across replay. No engine change, Android, speaker or device acceptance.

## GameKing timer reloads (2026-12-30)

Local #94 and #161 follow-up. Rewriting timer 1 no longer suppresses a running GameKing DAC interrupt on GM-218 or GM-220. [Host checks](checks/2026-12-30-gameking-mix.md) matched 24,000 stereo pairs, the previous 32,000 pairs and four restored slots. Aerial Mini and AntiAir Mini still need the missing sound service. No real firmware, Android or hardware check.

## Portrait controls across screen shapes (2026-12-30)

Local #190 and #194 updates keep a deliberately moved soft key clear of its neighbours on narrower phones when there is room. Old layouts, overrides and the v1/v2 exchange format retain their coordinates. [Two-way file checks, 24 Android tests and the editor journey](checks/2026-12-30-touch-gaps.md#file-exchange-and-android-follow-up) passed on host and Waydroid. No gameplay, Retroid or release check.

## BBK setup at Play (2026-12-30)

Local #185 and #190 work now checks the selected BBK pair before recording play. Play and trial can repair a missing file through the model picker. [Host checks and three Waydroid screens](checks/2026-12-30-bbk-setup.md#play-and-trial-follow-up) covered cancellation, retry, activity recreation and the final launch requests using generated data. No firmware boot, Retroid or release check.

## Separate iPhone build inputs (2026-12-30)

Local #161 tooling can select an entire rebuilt iPhone directory after the archive merge, verify its source and resource inventory and recheck both written archives. [Ten host tests and the restored checkout](checks/2026-12-30-sdl-candidate.md) passed. The existing pair still uses a 4 KiB SDL library. Replacement binaries, link evidence, Android page-size tests and redistribution review remain open.

## ExEn row and column effects (2026-12-30)

Local source for #60 and #161 now implements two ExEn V2 image shifts on 8-bit targets. [Linux comparison](checks/2026-12-30-exen-followup.md) matched all 23,232 pixels per generated frame on record and replay, five unchanged diagnostic files and the last instruction row in Crazy Cobra. Separate source clipping, use of these effects in a game, Android and hardware remain unverified. No distribution change.

## Distinguish the new touch draft from a saved profile (2026-12-30)

Creating a touch profile now starts with **Edit**. **Save profile** is visible above the controls. The first save goes straight to the default choice. Existing profile edits retain their confirmation. [Three Waydroid sessions](checks/2026-12-30-touch-android.md#create-a-new-touch-profile-from-scratch) verified direct save, exit, discard and persistence. A narrower portrait screen exposed a separate shoulder button overlap.

## Seek and resume longer WAV tracks in MRE (2026-12-30)

The local MRE player now renders long PCM tracks from their source bytes. [ABookPlayer 1.3 on Linux](checks/2026-12-30-mre-followup.md) passed a seek to 65 seconds, pause, resume in a new process and transition to the next generated track. Version 3 saves are needed for long WAV audio. Versions 1 and 2 still load. No Android or audible playback test.

## Retain original Thumby flash across reimports (2026-12-30)

Reimporting the same original Thumby title and script content repairs a missing or damaged game ZIP and updates the source hash without changing the flash ID. [Six host stages](checks/2026-12-30-thumby-saves.md) used the licensed Donut Clicker 2.5 script and a sector marker. Its actual in-game score, the guest firmware and hardware still need checking.

## Review Tamagotchi and webOS files with the source sample (2026-12-30)

The source review sample now includes four previously skipped tracked files. It checks three exact notice paths in the joint and standalone Siemens inventories. [Six tests and two Git archive samples](checks/2026-12-30-source-handoff.md) passed. No release artifact, license or distribution decision changed.

## Keep Thumb register loads intact on the shared ARM engine (2026-12-30)

An overlapping Thumb load also affected the shared and Motorola builds. [Generated execution checks](checks/2026-12-30-thumb-shared.md) found 777 wrong loads per build before the fix. Each now passes all 2,040 nonempty register combinations and a branch after restoring the generated state. No old user saves, Android or retail games were tested.

## Stop Windows Phone catch-up steps on pause (2026-12-30)

The portable Windows Phone player finishes the current step on focus loss and skips the rest of the delayed batch. It rechecks playback before starting audio or locking a canvas. [Two JVM regressions](checks/2026-12-30-wp7-lifecycle.md) now save step 2 instead of 5 and leave the frame count at 52 during a cancelled bitmap copy. Actual Android timing and the visible counter remain open.

## Preserve Thumb function pointers on Pocket PC and Gizmondo (2026-12-30)

The portable WinCE CPU now keeps the loaded register when Thumb LDMIA includes its base in the register list. Both Linux profiles previously jumped into data. [The generated tests](checks/2026-12-30-wince-runtime.md) passed all 2,040 register combinations per profile, a call and return, and page-boundary checks. APK and games remain untested.

## Restore missing webOS launch files (2026-12-30)

The webOS host now validates the cached manifest and main entry before launch. [An IPK fixture](checks/2026-12-30-webos-life.md) reproduced the launch failure across JVMs, then verified recovery, retry and preservation of the installed file and saved data. This covers the entry and manifest only. WebView and PDK execution are open.

## Private ARM64 previews on a shared builder (2026-12-30)

The Linux client disables SSH forwarding. The private joint compilation now uses one CPU, lower scheduling weight and private file permissions. [Four local checks](checks/2026-12-30-joint-transfer.md#private-preview-on-a-shared-builder) passed with shell fixtures and no Docker run. Batch SSH from the workstation did not authenticate. No sources were transferred and the joint APK is still pending.

## Keep the profile name visible above the keyboard (2026-12-30)

The name field is now 48 dp tall with the square keyboard open. Both actions fit, and dismissing the keyboard restores the heading. [Waydroid checks](checks/2026-12-30-touch-android.md#naming-a-profile-with-the-keyboard-visible) cover touch, controller key events and three screen shapes. This corrects the clipping in the earlier import test.

## Keep BBK game data with its firmware model (2026-12-30)

A partial BBK firmware import no longer selects an incomplete model. A damaged selected pair stops startup before entering another model's saves. Reimporting the same GAM repairs missing or truncated game content. [Generated file checks](checks/2026-12-30-bbk-setup.md) covered both save directories, the profile and library metadata. The shared Play setup still needed a model choice in this check.

## Game.com saved-data prompt after restore (2026-12-30)

The Game.com adapter preserves whether the guest has already seen its one-time saved-data prompt. The [Linux regression](checks/2026-12-30-gamecom-slots.md) matched two uninterrupted reference runs and six earlier snapshots. A zero slot before the first frame was a display indicator. Slot 2 remained selected. No hardware or retail game check.

## Windows Phone XNA on Android ART (2026-12-30)

The [isolated Waydroid probe](checks/2026-12-30-wp7-android.md) drove the portable Player with Tide Lights, verified posted pixels and restored a save in another Android process. The Chimes diagnostic confirmed two audio starts. These original XAPs do not establish retail compatibility, physical controls or audible output.

## GameKing DAC timing on both models (2026-12-30)

The local GameKing core now keeps the fractional delay between DAC interrupts on GM-218 and GM-220. [All 32,000 generated stereo pairs matched](checks/2026-12-30-gameking-audio.md), including ten resume cases. Four earlier saves retained their bytes. The two GM-218 games still need a system mixer, so real game audio is open.

## Verify webOS bridge files in the joint package (2026-12-30)

For #161, [the joint APK inspector](checks/2026-12-30-joint-contents.md) now checks the Mojo adapter and art notice and rejects the excluded desktop applet. All 11 focused tests passed. Both files in the stored RC 11 APK matched the current sources. A complete joint APK remains unverified.

## Apply an imported touch profile immediately (2026-12-30)

Fixed the false profile-change warning when a newly saved layout has fractional button positions. [Android evidence](checks/2026-12-30-touch-android.md) for #190 and #194 includes a two-app import, 35 passing tests, two board mappings, phone-only extras, one game override, undo and three process starts. The square keyboard still clipped the name prompt in this run. These are private Waydroid control tests.

## ESPboy and Thumby checks in Android WebView (2026-12-30)

The [isolated Android test](checks/2026-12-30-boards-android.md) reproduced the RC 11 missing-module message for both ESPboy and Thumby Color. All four suites passed on Waydroid API 33 with the staged modules. They cover board-specific errors, Thumby Color input, a generated ESP display and two storage paths. This private probe does not establish Retroid or joint APK acceptance.

## Handheld audio through rapid pause and resume (2026-12-30)

Local changes in the native process reader keep the unwritten part of a short blocking PCM write and wait for all requested pauses before playing new sound. Duplicate pause commands are suppressed. [12 generated packet checks](checks/2026-12-30-handheld-process.md) passed with stand-ins for AudioTrack and the process pipe. Hardware playback and guest timing are still open.

## Check the Thumby and PicoSystem resource paths (2026-12-30)

The [#185 source audit](checks/2026-12-30-board-resources.md) now follows Gradle’s actual asset selection for the original Thumby and the joint PicoSystem preview. All 17 tests passed and 47 invalid changes were rejected. Both reports covered 126 routes on 90 shelves, including the TI-Nspire setup check. These are source counts, separate from APK availability.

## TI-Nspire Play checks the selected calculator (2026-12-30)

Local source for [#185](https://github.com/EriArk/JavaEmulator/issues/185) checks each TI-Nspire card before Play or a trial records history. A new session needs both seed images. A prepared session keeps its own NAND when shared files change. Missing NAND with session markers requests restoration. The [host check](checks/2026-12-30-nspire-setup.md) includes fourteen blocked states and two cards. No calculator firmware, Android boot or release test.

## Windows Phone stereo pan (2026-12-30)

The portable XNA player accepts a nonzero pan on mono PCM effects and tracks stereo completion in frames. A generated game went from no output to seven effects and one posted frame. The JVM probe matched all 192 samples, pause and release. [Limits](checks/2026-12-30-wp7-audio.md)

## Java GLES Smooth during frame interpolation (2026-12-30)

Java ME uses the requested sampling filter on the final interpolated draw. Three magnification comparisons and one minification comparison now match the ordinary Smooth path byte for byte in Mesa softpipe GLES 2.0. Pixel sharp, filter restoration and the small FSR fallback were checked. [Limits](checks/2026-12-30-gles-smooth.md)

## iPhone source build and page alignment (2026-12-30)

The isolated archive now configures OpenAL without omitted examples. Its generated HRTF data matched every source byte. The Rust linker option yielded four 16 KiB LOAD segments in a Linux sample. Android native rebuild and playback remain open. The joint inputs still contain the original 4 KiB SDL library. [Evidence](checks/2026-12-30-iphone-audio-build.md)

## R-Zone HeadGear backlight (2026-12-30)

Fixed marks now receive the red HeadGear tint alongside the switched LCD segments. Three R-Zone configurations and a Tiger control loaded older 460-byte checkpoints and retained byte-identical audio and states in generated Linux fixtures. [Before and after](checks/2026-12-30-lcd-controls.md)

## ARM preloads on the shared interpreter (2026-12-30)

Generated guest programs reproduced sixteen unwanted data reads or branches before the fix. Both the shared ARM9 and Motorola builds passed all sixteen cases plus normal loads, Thumb and state checks after the change. No ABI or save format change. [Scope](checks/2026-12-30-arm-hints.md)

## LCD effect at low intensity (2026-12-30)

Soft and Classic no longer round all submitted paint to zero at low positive intensity. The Linux JVM probe found 20 fully transparent submissions among 800 combinations before the edit and zero afterwards. It measures alpha at the Canvas boundary. Pixel appearance and physical displays remain unverified. [Evidence](checks/2026-12-30-graphics-effects.md)

## Joint Android test compilation (2026-12-30)

The Linux host compiled 12 changed app test classes and six preview engine test classes. D8 preserved all 145 JUnit method names and runtime annotations. The classpath includes projected dependencies. Full Gradle compilation, installation and test execution remain open. [Scope and hashes](checks/2026-12-30-joint-test-classes.md)

## Pocket PC and Gizmondo preloads (2026-12-30)

Both replacement WinCE CPUs handle ARM data preloads without reading outside a buffer or treating a data byte as the next instruction address. Four hint encodings now pass on Linux. Normal loads still check memory access. [Guest and limits](checks/2026-12-30-wince-execution.md)

## bada OSP progress on game completion (2026-12-30)

Native OSP now delivers `OnAppTerminating` once on normal worker return. A generated game reopened at level 3 after finishing. Two native checks, a JNI pause and restart sequence and the floating-point ABI control passed on Linux. No Android or commercial game acceptance. [Evidence](checks/2026-12-30-bada-storage.md)

## iPhone dependency graph for ARM64 (2026-12-30)

Two clean offline Cargo resolutions agreed on all 124 Android ARM64 packages and the expected dynamic SDL and static OpenAL options. Nine workspace inputs match Beta 1. The locked archive cache and inventory are local. Native builds, alignment and distribution review remain open. [Reproduction and scope](checks/2026-12-30-iphone-cargo.md)

## GP32 audio stop and restart (2026-12-30)

The local portable GP32 board silences stopped playback and starts a fresh DMA stream without the previous sample. Two generated audio programs and a ten-button test passed. An earlier stopped slot round-tripped byte for byte. Four local Gtris frames retained the same pixels, PCM and following state. No device or speaker check. [Evidence](checks/2026-12-30-gp32-audio.md)

## Retry a completed joint APK transfer without rebuilding (2026-12-30)

The Linux joint client saves the run and checksums before requesting reports. A download retry verifies the original host, checkout and reports with the same artifact checks. Two local shell tests passed using a generated ZIP. No remote build or APK result. [Tests and limits](checks/2026-12-30-joint-transfer.md)

## Restore iPhone build sources from the locked supplement (2026-12-30)

The offline path restores touchHLE, checks two missing compile-time templates and can reuse the verified Boost subset. Seven Rust includes passed and host CMake configured Dynarmic. The 40 retained files and one options update matched. The original 4 KiB SDL failed the new staging path as required. No native replacement or APK is available. [Evidence for #161](checks/2026-12-30-iphone-offline.md)

## Keep Leapster video transfers working across mirrored RAM (2026-12-30)

The independent Leapster and Leapster 2 players now finish a VRAM transfer that spans a RAM mirror. Generated programs recovered cursor movement, button transitions, video and audio and replayed prior checkpoints. Invalid transfers outside the window stayed blocked. Linux only. [Evidence](checks/2026-12-30-leapster-play.md)

## Keep FPS timings aligned with delayed frame reads (2026-12-30)

Show FPS timestamps the count after each read, including the first sampling interval after a pause. The Linux JVM model measured 20 and 20 FPS across a simulated 50 ms delay and checked timer cleanup. Android frame times remain unverified. [Shared HUD probe](checks/2026-12-30-fps-review.md)

## Check the selected Hiptop game before starting its player (2026-12-30)

The launcher now requests a usable Hiptop system pack when a handset game has no matching LINK map. Simulator games keep their independent route. Two generated JVM imports and five JavaScript cases passed. Large manifests still require startup validation. [Local checks for #185](checks/2026-12-30-systems-play.md)

## Keep keypad sizes when importing a shared phone layout (2026-12-30)

A WIPI default now maps the positions and sizes of standard keys onto GNEX and BREW in portrait and landscape. Platform actions and individual settings stay local. Five JVM tests passed. Separate processes exercised assignment, local edits, reset and export on generated data. Android and physical play are pending. [Results](checks/2026-12-30-touch-import-review.md)

## Wrap V.Smile Pocket pointer accesses at the selected address width (2026-12-30)

The independent board wraps ordinary pre-increment at 16 bits and keeps DS addressing at 22 bits. The generated guest recovered its red sprite and replayed an earlier checkpoint with byte-identical video, audio and state. Linux only. [Checks](checks/2026-12-30-vsmile-play.md)

## Read Tiny Arcade button states at byte and halfword offsets (2026-12-30)

The independent SAMD21 player now reads the high byte containing A and B from the live pins. A generated Thumb probe verified 224 values through both port addresses, including simultaneous inputs and separate releases. Linux host only. [Trace](checks/2026-12-30-samd21-play.md)

## Check Android launch classes against the compiled manifest (2026-12-30)

The joint debug builder checks private board processes, layout exchange and DEX definitions for registered platform classes. In a local selection at `8919ab03` all 80 providers and 78 manifest classes occurred once in a single DEX. Six newer Java files compiled and converted in isolation at `1242dde3`. Classpath projections remain. No new APK or device acceptance. [Evidence](checks/2026-12-30-joint-providers.md#one-android-dex-with-both-sets-of-players)

## Sample scaled Windows Phone sprites at pixel centers (2026-12-30)

The independent WP7 player keeps fractional positions and scale during XNA drawing. Two PongTwo frames now match the nearest-neighbour reference with generated textures. RuntimeProbe, StepChange and both Meter runs also passed on the Linux JVM. No device or release validation. [Checks](checks/2026-12-30-wp7-rendering.md)

## Recover interrupted board saves before play (2026-12-30)

The local Thumby, Thumby Color and ESPboy players preserve a committed 4 KiB flash sector when a legacy backup is its only surviving copy. The Linux callback probe passed 30 checks. Two short writes retained the previous ESPboy sectors. Android storage and an in-place upgrade are pending. [Results](checks/2026-12-30-board-storage.md)

## Keep the final ExEn instruction line visible (2026-12-30)

Local Linux checks for #60 and #161 recovered the final word of Crazy Cobra's Special pills page on the 128 × 141 display. All 104 square frames and four small-screen checkpoints stayed identical. The previously deferred session test also passed. No Android or distribution result. [Frame comparisons](checks/2026-12-30-exen-play.md)

## MRE track transitions within an audio block (2026-12-30)

The independent MRE player now supplies the rest of a PCM block when a guest starts the next track or repeats the current one at EOF. [Linux checks](checks/2026-12-30-mre-playback.md) with ABookPlayer removed 1,159 zero frames from the transition. The v1 and v2 comparison slots round-tripped byte for byte. No Android playback result.

## Joint debug provider definitions (2026-12-30)

The joint packaging check now requires each of 80 reflective providers once in DEX. [Separate local checks](checks/2026-12-30-joint-providers.md) found 50 public providers in RC 11 and 30 additional providers plus five existing ones in a new targeted D8 output. These results do not establish a new APK or device run.

## Export of inherited button combinations (2026-12-30)

Fixed #190 and #194 cases where a game inherited combinations after clearing its own mapping table. Layout export now preserves the active combinations and leaves the game and catalog untouched. Seven [host tests and a storage check](checks/2026-12-30-layout-storage.md) passed. The input was generated, with no Android device interaction.

## Samsung bada OSP drawing overhead (2026-12-30)

The local OSP renderer caches shader locations and uploads changed values. Eight BadaDoom title and menu frame checks matched, with 4 location queries instead of 448 and 106 parameter uploads instead of 448 over the same 112 draws. [Host evidence](checks/2026-12-30-osp-playback.md) covers call counts only. Audio, device performance and gameplay beyond the menu remain open.

## Early handheld slot preservation (2026-12-30)

GM-218, GM-220, Hartung and Epoch now refuse to overwrite incompatible portable slots and avoid collisions with old temporary files. [JNI checks](checks/2026-12-30-early-handheld-saves.md) fixed 36 failures and preserved both files on a forced short write on each model. Local Linux diagnostics only. No user slots, real MAME conversion or upgrade tested.

## WP7 and AndroidX manifest priority (2026-12-30)

Fixed an order-dependent debug manifest conflict. [Direct Android merger checks](checks/2026-12-30-manifest-order.md) produced identical joint manifests with Core before and after WP7. The smaller selection kept AndroidX. Both flag inventories stayed unchanged. No release manifest or device installation changed.

## Siemens pause and audio queue (2026-12-30)

The separate local PMB887x host cancels pending taps, releases held keys before the guest stop command and flushes queued mono output on pause. All 56 [host lifecycle checks](checks/2026-12-30-pmb-pause.md) passed. Guest execution, audible output, device FPS and Android acceptance are still open. Siemens stays outside the joint preview.

## Joint preview minimum API review (2026-12-30)

Local source review covered 106 host files and 57 application files for the Android 10 floor. All 146 distinct Java and Android member references checked in two selected API 34 compilations were present in the API 29 baseline. The [coverage and exclusions](checks/2026-12-30-joint-android-api.md) do not establish device compatibility.

## Board workers in a Linux browser (2026-12-30)

Thumby Color migrated and reopened a generated flash sector and responded to A press and release on both loads. ESPboy retained the old sector on a failed open and drew an exact 128 × 128 diagnostic in a separate run. The [browser checks](checks/2026-12-30-boards-browser.md) used staged payloads and simulated the Android bridge. No public APK or device result changed.

## ESPboy generated display check (2026-12-30)

Local review for #113 and #161. The pinned ESPboy core refused missing system input and wrote all 16,384 expected pixels from an original diagnostic in Node. The generated ELF and E9 image use no ROM services. The Android ROM requirement and public build are unchanged. See [reproduction and limits](checks/2026-12-30-esp-display.md).

## Switch Game.com audio clips at the requested cycle (2026-12-30)

The [Game.com clip check](checks/2026-12-30-gamecom-compat.md) covered a mid-frame start and replacement. All 1,600 stereo pairs matched. A 66,212-byte earlier checkpoint loaded and resaved unchanged. Linux host with generated guests and no physical playback.

## Save MRE sessions while Peanut keeps its log open (2026-12-30)

The [Linux Peanut check](checks/2026-12-30-mre-gameplay.md) restored a held A input in a new process and checked the subsequent release. The older Flappy Bird v1 slot matched byte for byte. Only one eligible sequential output can be open. No firmware, Android or device result.

## Resume the held direction on Nokia Communicator (2026-12-30)

[Nokia GEOS input](checks/2026-12-30-geos-interaction.md) now continues a held arrow after releasing Enter, F2 or another arrow. The diagnostic improved from five to eight passing cases out of eight. Linux host only, no game or device result.

## Require the WP7 session and close receiver in DEX (2026-12-30)

Two [local D8 outputs](checks/2026-12-30-wp7-dex.md) contained all 19 required classes. Three focused packaging tests passed. Some app dependencies used declaration substitutes. The joint APK has yet to be built.

## Protect Motorola save transfers at launch (2026-12-30)

[The MAGX launcher check](checks/2026-12-30-gp2x-phone-launch.md) kept existing card bytes and the regular save across two JVMs. Unsupported tar types stopped the transfer before a save was assigned. Generated files and a JNI stand-in only.

## Carry native phone button positions into the Java default (2026-12-30)

[WIPI to Java inheritance](checks/2026-12-30-touch-rotation.md) preserves the positions and sizes of shared keys and groups across portrait, square and landscape layouts. Discarded bindings no longer hide or relabel the Java button. Three host tests passed and three JVMs exercised inheritance, overrides and removal. Retroid rotation and input remain open.

## Restore the locked Symbian tree for the joint preview (2026-12-30)

The [separate Symbian check](checks/2026-12-30-joint-sources.md#separate-symbian-source-check) matched the RC 11 digest, all 49 component archives, the source lock and the 19 public patch files after a clean Linux restore. No native compilation or release acceptance.

## Keep Zodiac audio in sync across buffer boundaries (2026-12-30)

The [portable Zodiac resampling check](checks/2026-12-30-zodiac-gameplay.md) reproduced four failures with 48 kHz input. All 4,410 stereo pairs matched after the change, including a slower input control and recovery from empty or failed callbacks. Five generated ARM guests on Linux, no Android or device run.

## Silence stopped Didj tracks immediately (2026-12-30)

The [Didj playback regression](checks/2026-12-30-didj-playback.md) captured stale audio in 3 of 10 packets before the fix. All 40,960 generated stereo frames matched after the change. Linux host only, no Android or device run.

## Check the iPhone SDL host and the scope of a rebuild (2026-12-30)

The [iPhone host and staged SDL](checks/2026-12-30-sdl-stage.md) matched the tested Java declarations and all 52 native SDL imports. Three load segments in libSDL2.so remain at 4 KiB. The separate replacement checks preserve the other 40 iPhone files. No rebuild, APK or device acceptance.

## Check WP7 startup and exit registrations in the joint package (2026-12-30)

The [joint Android check](checks/2026-12-30-joint-preview.md#wp7-manifest-and-process-check) accepted a linked WP7 resource manifest and correctly rejected the public RC 11 manifest. Seven focused tests passed. The PowerShell receipt condition was inspected only. Application merging and gameplay remain open.

## Assemble the joint ARM64 source supplement for review (2026-12-30)

The [local supplement](checks/2026-12-30-joint-sources.md#full-local-export) at aa98d655 passed readback of 3,403 entries including the correction for the retired ExEn engine. Both source archives matched their pins. The Git checkout, Symbian sources and full rights assessment remain separate. Nothing was released.

## Keep WP7 movement and frame time in sync (2026-12-30)

The [XNA timestep check](checks/2026-12-30-wp7-gameplay.md) now reports consistent elapsed time to Update and Draw when the game changes speed. Seven updates and five frame presentations passed with a generated XAP on Linux. No Android or device result.

## Reset PicoSystem wake timing on restart (2026-12-30)

The [portable PicoSystem restart check](checks/2026-12-30-picosystem-followup.md) reproduced two early first polls across three launches. Resetting both counters made all three sessions read A down at 65,002 µs and then released. Generated UF2 on Linux only, with no Android or game acceptance.

## Verify the public RAR importer before native compilation (2026-12-30)

[Joint stage checks](checks/2026-12-30-joint-stage.md#blackberry-rar-importer) verified the restored BlackBerry importer and its distinct RC 11 packaged form. Three local tests passed. No Android build or game run.

## Select the public Tamagotchi bridge variant for the debug preview (2026-12-30)

The [joint preview](checks/2026-12-30-joint-preview.md#tamagotchi-variant) requests the release bridge to match RC 11. Only this dependency is affected. The 59 and 89 shelf projections passed with 41 invalid selections rejected. Android resolution and the packaged library digest remain untested.

## Verify the joint ARM64 inputs and downloaded libraries (2026-12-30)

The [clean joint stage](checks/2026-12-30-joint-stage.md) matched 4,118 files. The recorded RC 11 APK still lacks the ESPboy and Color core scripts and WebAssembly. All 119 staged board assets matched a local layout ZIP. SDL2 remains at 4 KiB alignment. The revised download check compares 14 libraries with the link report. No new APK, server run or device result.

## Keep diagnostic evidence for rejected NDK links (2026-12-30)

For #161 the portable link helper prints a bounded failure record before discarding temporary LLD statistics. It retains the first identifiable filename and counts, without printing full paths. Unknown link inputs still fail. [Nine selected host tests](checks/2026-12-30-ndk-diagnostics.md) passed. No NDK or APK run.

## Save an independent copy from the nested layout editor (2026-12-30)

Local #190 and #194 fix. Confirming a template now marks the copy for saving even when it matches the selected profile. Copied fields survive the editor draft round trip. A regular resize keeps other fields inherited. [Phone and GP32 comparisons and three tests](checks/2026-12-30-touch-copy.md) passed on Linux. Android rotation remains unverified.

## Keep explicit empty touch overrides across default changes (2026-12-30)

Local #190 and #194 validation. After disabling and reselecting a global touch profile, Gamebuino followed the new default and a linked phone kept its empty button list, mappings and own opacity. The selection did not rewrite either game file. [Three JVMs and a separate generated import](checks/2026-12-30-touch-lifecycle.md) passed without Android or a device.

## Gamebuino Classic controller defaults (2026-12-30)

Local #190 and #194 work. Before first launch the Classic game card now shows the same Start and Select actions as the web player. Remapping A keeps those defaults. [Six host cases](checks/2026-12-30-gamebuino-controls.md) passed, including the web key handler. Explicit older 9 and 7 assignments need manual remapping. No change to META.

## Recover missing native ESPboy and Thumby Color images (2026-12-30)

Local #185 and #113 follow-up. Reimporting a matching BIN or UF2 repairs a card whose metadata survived. ESPboy now records the correct source hash when switching between ZIP and direct imports. [Generated host cases](checks/2026-12-30-board-life.md) retained titles, favorites, flash and the richer LGE header. An installed APK missing board modules still requires an update.

## Export a clean sample of the integration sources (2026-12-30)

The local #161 review can now extract selected tracked files into an empty directory. The [expanded sample](checks/2026-12-30-distribution-review.md#clean-sample-follow-up) matched 586 files and 32 images. The older GameKing attribution is included for the art comparison. No complete source or redistribution approval.

## Windows Phone controls after launch and resume (2026-12-30)

Local #77, #190 and #194 work. A controller A press on WP7 could crash when no custom mappings existed. The host now resolves partial mappings, updates them after a save and resume and releases held contacts. Four failures reproduced before the change. [Seven host cases](checks/2026-12-30-wp7-controls.md) passed afterward. The Android window and physical input remain untested.

## Reset the GP32 display limit on full mode changes (2026-12-30)

Local #87 and #161 follow-up. The portable GP32 player clears the previous LCD end address when the guest selects a full surface. Four [Linux checks and Gtris comparisons](checks/2026-12-30-gp32-select.md) passed. In the examined game, Select opens the music tracker. The earlier palette correction is separate. No Retroid run.

## Explain separated ExEn histories (2026-12-30)

On the local independent player, a startup notice distinguishes an inherited plain image from an older save that needs Handyplay. [Five generated histories](checks/2026-12-30-exen-progress.md#earlier-save-guidance-in-the-portable-player) passed across JNI on Linux. Android rendering and real slot conversion were not tested.

## Joint ARM64 debug selection (2026-12-30)

A local #161 integration target selects 89 shelves, including 30 additions to the 59 public IDs. ExEn keeps ID 73. Siemens remains separate. The [selection and staging checks](checks/2026-12-30-joint-preview.md) passed on the host, including both projected registries, 41 rejected options and 34 retained RC 11 components. No joint APK or device acceptance yet.

## Zodiac controls before first launch (2026-12-30)

Local #85, #190 and #194 follow-up. The editor and runner share the Zodiac defaults for Start, Select, L2 and R2. Remapping A no longer silently changes Start into B. Explicit bindings, unbound inputs and existing saved tables retain priority. [Two focused JVM regressions](checks/2026-12-30-zodiac-controls.md) failed before the fix and passed after it. No Android screen or device check.

## Keep Sailfish RPM routing consistent (2026-12-30)

The new GamePark selection cannot execute native Sailfish games. Import and restored launch now require the Linux guest for terminal or Qt packages. The web route and the private Linux option remain available. [All four flag combinations](checks/2026-12-30-sailfish-preview.md) passed a Linux host probe using synthetic RPMs. No APK, Qt or actual game run.

## Protect earlier Communicator disks (2026-12-30)

Local #161 work. If a Communicator card contains only the previous phone.img, the portable path gives recovery guidance before creating a second disk. A portable disk keeps priority. The [Linux disk probe](checks/2026-12-30-geos-saves.md) checked a generated private marker, a dangling link, both disks and a separate card. Private selection, damaged portable data, backup and device scenarios remain open.

## Check the shared RP2040 guest explicitly (2026-12-30)

For #112, #113 and #161 the board verifier can check an extra PicoSystem guest in an opt-in test package. The ordinary public verifier continues to exclude it. [One synthetic board check](../engines/boards/test_kit.py) exercised absence, changed bytes, an unknown file and a changed Thumby guest. Six [platform verifier tests](../tools/remote-build/test_verify_platform.py) passed after extracting a reusable genre comparison. No APK or device change.

## Preserve per-card ExEn progress (2026-12-30)

Local #60 and #161 follow-up. A missing portable EEPROM can inherit a compatible plain per-game image once. Earlier files and slots stay intact. The [Linux storage probe](checks/2026-12-30-exen-progress.md) passed with generated game data, including interrupted writes, isolation and restart. Historical slot conversion and device behavior remain unverified.

## Offline ExEn gamelet services (2026-12-30)

Local portable interpreter work for #60 and #161. A generated V2 gamelet now passes native 90 and exercises price lookup, local SMS blocks and offline failure callbacks. An owner's Crazy Cobra game completed stage 001 on Linux and resumed at 002. [Checks and limits](checks/2026-12-30-exen-compat.md) include frame and save comparisons. No network messages, actual South Park or Pikubi 2 run, Android build or hardware check.

## Windows Phone save choice (2026-12-30)

For #77 and #161 the local portable player asks before starting a separate history for a card with existing WPR data. It remembers a successful choice per game and keeps both histories. [Host checks](checks/2026-12-30-wp7-saves.md) covered cancellation, re-entry, progress, audio and exit with generated games. No WPR conversion, Android dialog rendering, cross-process or device check. Public selection unchanged.

## Record selected NDK archives and keep standalone notices (2026-12-30)

The portable debug builder now records archive hashes and members for 14 direct links and compares stripped outputs with the APK. Standalone NDK selections without GEOS retain the four pinned LLVM notices. [Seven host checks, four package checks and a simulated receipt](checks/2026-12-30-ndk-links.md) passed on Linux. CMake and rustc archive inventory, live r28c builds, PowerShell transfer and device verification remain open.

## Keep GP32 checkpoints independent of the old SmartMedia file (2026-12-30)

On its first checkpoint with inherited SmartMedia, the portable GP32 core saves a private copy even if the guest has not written to the card. It preserves `card.smc` and skips further clean writes. [Host evidence](checks/2026-12-30-gp32-card.md) covers the original failure, three SmartMedia tests and two byte-identical earlier slot round trips. Existing slots still need matching media and no device or app upgrade was tested.

## Export touch layouts after remapping a shared button (2026-12-30)

Local #190 and #194 follow-up. Sharing a game layout now drops a conflicting inherited chord from the exported copy when the user remapped that button. Stored defaults, local settings and file validation stay intact. [Three host tests](checks/2026-12-30-touch-transfer.md) passed with generated data after two pre-fix failures. No Android or physical controls tested in this pass.

## Play setup for ESPboy and Apple Newton (2026-12-30)

[ESPboy](checks/2026-12-30-espboy-setup.md) requests a verified 64 KiB ROM for native images only when the APK has the board resources. LGE bypasses this step. [Newton](checks/2026-12-30-newton-setup.md) reuses a selected or single restored image and offers installed choices if needed. A digest check protects existing per-ROM sessions. The [resource audit](checks/2026-12-30-resource-audit.md) now covers 15 shared setup entries. Linux JVM checks used existing local ESPboy inputs and generated Newton data. No firmware execution, rendered dialog, APK or Retroid verification in this pass.

## bada OSP touch release across pauses (2026-12-30)

The local OSP player discards queued gestures on focus loss, releases a delivered contact at its last position and keeps keyboard text. A generated ARM guest logged 13 expected callbacks through the Java player and host JNI instead of the earlier 18. Three older samples regenerated byte for byte. [Checks and limitations](checks/2026-12-30-bada-input.md) cover one contact on Linux. Android, audible playback and device testing remain open.

## Keep portable checkout inputs byte-stable (2026-12-30)

Local #161 follow-up. Git automatic line-ending conversion changed 36 of 41 sampled files on the Linux host. The [new checkout rules](checks/2026-12-30-portable-checkout.md) retained all 41 original byte sequences and a separate Didj patch. No native Windows or Android build.

## Keep Classic BlackBerry RAR import available beside bada OSP (2026-12-30)

Local bridge change. The BlackBerry selector stages its ARM64 decoder when the selected bada module only supplies OSP. It avoids duplicate libraries with Marmalade and retains the libarchive and unarr notices when BREW is absent. [Fourteen Groovy cases](checks/2026-12-30-blackberry-rar.md) passed. No Gradle, APK or real archive run.

## Run original PongTwo game code in the Windows Phone player (2026-12-30)

The local Java player runs unmodified MIT-licensed PongTwo C# with generated content. Both modes finished and returned to the title. [Host checks](checks/2026-12-30-wp7-original.md) include 20 finally scenarios, 27 invalid IL variants, four other programs and three DEX and packaging checks. No original game artwork or audio, general CLR support, Android run or release acceptance.

## Respect short GP32 LCD buffers (2026-12-30)

The local GP32 renderer reuses aligned DMA buffers across and within display lines. [Gtris source tracing and host replay](checks/2026-12-30-gp32-glyphs.md) identified the intermittent symbols as game music notes. Both new cases failed on the old board, all ten passed after the fix, and three host replays retained their video, PCM and save results. No device check.

## Pin the missing Wine sources and check Gizmondo font selection (2026-12-30)

Local #161 work. Added the Wine license and font generator, refreshed the notice and checked all 14 embedded TTFs. [Offline restoration and Rust selector tests](checks/2026-12-30-wince-fonts.md) verified the 464-file Gizmondo input set and the 18-module kit with 1,636 upstream files plus three companions. Both Linux selector builds passed 16 choices. The full Android library, relinking path and release review remain open.

## Check Didj components before Play (2026-12-30)

Local source for both Didj players. Shared setup identifies missing rootfs, Brio and Base_lib components. Reimport can repair a damaged copy while preserving other versions and game data. [Generated inputs and route checks](checks/2026-12-30-didj-setup.md) cover 32 blocked and 16 ready selections plus 11 source audit tests. No firmware boot or Android test.

## Keep restored Zaurus disks and checkpoints together (2026-12-30)

Local source only. The transfer tool restores a complete machine into a new or empty location and preserves any existing local session. Compact Microdrives survive another export before Play. [JVM and Linux checks](checks/2026-12-30-zaurus-backup.md) cover 16 transfer cases, first and repeated disk opening without HDD1, and 24 related regressions. No firmware boot or device acceptance.

## Zodiac battery polling and OpenQuest saves (2026-12-30)

The standalone Zodiac runner now answers the read-only battery query that interrupted ScummVM. [Linux host checks](checks/2026-12-30-zodiac-compat.md) reached the OpenQuest office, saved, interrupted two replacements, recovered the original slot in fresh processes and opened the cabinet. A generated AGI scene and 16 module lists were checked separately. No Kyra, 68k launcher, full-game or device acceptance.

## Sharp Zaurus disk reuse and safe exit (2026-12-30)

Local main requests missing SL-C3000 NAND and, only for a new disk, HDD1 through Play setup. Existing or compact Microdrives can reopen without the archive. A late start cannot supersede another game. [Three JVM runs, 50 shared exit checks and eight native save cases](checks/2026-12-30-zaurus-start.md) passed with generated data. The portable runner passed a syntax check. No real NAND, Android, gameplay or device run.

## Fresh frames after handheld checkpoint loads (2026-12-30)

Local main applies the frame fix to the shared fixed-size and LZ4 readers. A successful load retires the old pending frame, retains a synchronous redraw and leaves the previous frame available on rejection without redraw. [Eight host C cases and eight JNI checks](checks/2026-12-30-checkpoint-frames.md) passed. Actual Android display, audio and on-device FPS remain open.

## Communicator setup follows the active game disk (2026-12-30)

Local Nokia 9000 and 9110 paths now request a target ZIP through Play only for a new disk needing system files. Each backend keeps its own writable disk and validates a replacement base. [JVM setup and recovery tests](checks/2026-12-30-geos-setup.md) passed on both paths with generated targets. The [source audit](checks/2026-12-30-resource-audit.md) checks the private firmware transfer handlers too. No Android UI, real SDK or hardware acceptance.

## Four handheld models retain their saved sessions (2026-12-30)

Two GameKing models retain timer phase, short Hartung cartridges map across the slot and Epoch can scroll three LCD chips independently. Successful restores drop a pending pre-restore frame. [Eight deterministic Linux trials](checks/2026-12-30-early-handhelds.md) read previous saves, including two GM-218 games and the Epoch puzzle and demo. GM-220 and Hartung used diagnostics. Real GameKing mixing, Android, Retroid and visible FPS remain open.

## Board flash recovery and complete Thumby terms (2026-12-30)

Local source for ESPboy and Thumby Color now checks legacy saves before starting and waits for a successful image open before migration. Original Thumby’s scheduler notice travels with the app and the 1,672-entry source kit. Regenerate earlier board kits. [Eleven migration scenarios, staged Wasm checks and two sets of five packaging tests](checks/2026-12-30-board-followup.md) passed on Linux. The RC 11 native payload issue still needs a rebuilt and tested APK.

## Private firmware recovery for three handhelds (2026-12-30)

Local main includes authorized Psion EPOC32, Newton and legacy Zodiac firmware in version 3 library backups when a matching game exists. The ZIP is unencrypted. Existing selections and saves take priority. Versions 1 and 2 remain readable. [24 generated backup and restore checks](checks/2026-12-30-firmware-backup.md) passed on Linux. Android storage, provider writes, restored boots and Retroid remain open. No image is supplied with the app.

## System requirements by launch route and four more setup checks (2026-12-30)

**Local work for #185.** The [resource inventory](checks/2026-12-30-resource-audit.md) covers 126 routes across 90 shelves, with six plans kept separate. [GNEX, Hiptop, ExEn and NC1020](checks/2026-12-30-resource-preflight.md) now use shared setup before Play when required files are absent. Swerve and EEPROM stay optional. Ten audit tests and 16 generated imports passed. No rendered Android prompt, physical device, genuine firmware or release check.

## Siemens PMB887x isolated debug build and source inventory (2026-12-30)

**Local source only.** The [Siemens integration](checks/2026-12-30-pmb-integration.md) accounts for shelf 61 separately. There are 31 source candidates across two debug targets, 30 additions on `portable` and one on `pmb`. ExEn replaces an existing player. The public 59 ARM64 shelves remain unchanged. A [6,954-file kit](checks/2026-12-30-pmb-input-kit.md) survived a complete restore. Host checks exercised package and build-record rejection, 26 board mappings and a simulated launcher. The [QEMU configuration](checks/2026-12-30-pmb-config.md) is a build plan. ARM64 linking, Debian corresponding source and terms, Android, firmware and hardware checks remain open.

## Windows Phone 7 input, elapsed time and sound (2026-12-30)

**Unreleased host changes.** The [XNA checks](checks/2026-12-30-wp7-compat.md) cover simultaneous contacts, four-step catch-up and up to 16 overlapping sounds. Meter covered persistent saves, tempo and audio failure recovery. An adapted MIT PongTwo played through a round in 734 steps. The unmodified source build stopped on exception regions before the first frame. No Android test or release.

## GP32 8-bit system palette and Gtris Select (2026-12-30)

**Local Linux checks.** The [Gtris trace](checks/2026-12-30-gp32-exit.md) shows Select opens a tracker. A fresh launch now exposes an RGB332 palette after the default 8-bit display call. Eight tests passed, including the previous 440-frame video and PCM comparison and replay from an old state. Saved palettes are preserved. Occasional coloured glyphs after returning and hardware colour accuracy remain open.

## Restore required artwork and patch grants in Git source archives (2026-12-30)

**Local archive only.** The [source export review](checks/2026-12-30-distribution-review.md) identified 15 missing images. The corrected 18-module preview includes all 31 selected images, 159 sampled inputs and the byte-verified MIT grants for pico-emulator, didjemu and PocketHLE. Unrelated presentation art remains excluded. This is a sample of named paths, not a distribution approval.

## Nokia Communicator standalone runner and 18-module builder kit (2026-12-30)

**Local source.** [Integration checks](checks/2026-12-30-geos-integration.md) put shelf 62 in the optional ARM64 debug selection. The 18 modules cover 30 of 31 additions to the published 59, plus a replacement on 73. The 1,634-file input set and three RP2040 companions survived a clean restore. The [Linux runner](checks/2026-12-30-geos-link.md) exercised two generated boots, input, PCM, exit and persistent FAT16 files. It requires a user target. No real GEOS, Android or release acceptance.

## Samsung bada OSP file and keyboard compatibility (2026-12-30)

**Local Linux checks.** [BadaDoom 1.0.0](checks/2026-12-30-bada-compatibility.md) now finds a uniquely matching uppercase resource on read-only paths. Uppercase Y confirms exit. Both direct and JNI runs confirmed the title frame and exit. Seven regression tests passed, and the short comparison matched 142 frame checksums and the previous save. No Marmalade changes. The longer run timed out during cooling. No Android sound or device check.

## Preserve Linux phone game saves across player changes (2026-12-30)

**Local source and host checks.** [Transfer coverage](checks/2026-12-30-phone-saves.md) includes Maemo, MeeGo, MotoEZX and MotoMAGX. Standalone players import supported in-game files once and retain the old virtual card. Restore keeps conflicting histories separate. Four authorized packages reopened through JNI after an extracted backup restore with generated card data. Passed 69 reader, 11 backup and 39 exit checks. QEMU checkpoints require the original engine. Real cards, Android backup and an installed upgrade are unverified.

## PicoSystem colour output for two homebrew games (2026-12-30)

**Unreleased local source.** The [PicoSystem checks](checks/2026-12-30-picosystem-compatibility.md) cover the RGB444 FIFO and frame handoff fixes. Linux runs of InkTide and OrbitStop produced 18 and 40 frames, with moves, scoring and restarts. Two InkTide captures matched the reference pixels. Sound and flash checks used diagnostics. Four earlier games, APK and device testing remain separate.

## Standalone Windows Phone 7 XNA subset (2026-12-30)

**Local source only.** The [Java player](checks/2026-12-29-wp7-portable.md)
selects shelf 66 without the private WPR payload. Host tests ran two
original games. Signal Dock resumed in a new JVM after extracted-backup
restore and retained later progress on a second restore. The isolated
APK verifier now checks WP7 and Linux handset class definitions as well
as native files and credits. The projection is 29 of 31 additional
shelves. Third-party XAPs, manifest merging, device UI and release
eligibility are unverified.

## Standalone GP32 memory access (2026-12-30)

**Local source.** The [Gtris host measurements](checks/2026-12-30-gp32-compatibility.md)
show median CPU time per frame falling from 6.00 to 5.12 ms on this Linux
machine. The 440-frame video, PCM and final state matched the previous
implementation. All seven probes passed. Select still leads to a black
screen on both versions. Device performance and firmware remain untested.

## Standalone MRE file search, graphics and playback (2026-12-30)

**Local source, ARM64 debug alternative.** [MediaTek checks](checks/2026-12-30-mre-compatibility.md)
cover bounded guest directory search, RGB565 canvas layers and short file
playback. ABookPlayer resumed with 11 matching PCM blocks, Peanut restored
input and display, and mtmine64 game logic with a test wrapper preserved
construction between processes. The new library resumed a previous Flappy
Bird slot. GradTest, Calculator and LittleDues passed on Linux. The private
engine and release selection are unchanged. No new device result.

## Pending handheld launch and exit (2026-12-30)

**Local source.** Didj and Zodiac now release a guest that exits before the first
frame and ignore callbacks after a different game takes over. The shared screen
keeps the last diagnostic and waits for new pixels after a geometry change.
[Exit tests](checks/2026-12-30-handheld-exit.md) passed 39 of 39 JVM cases,
up from nine. The 26 existing lifecycle cases also passed. Android views,
native players and process events were simulated. No Retroid check.

## Standalone Nokia and Motorola Linux games (2026-12-30)

**Local ARM64 debug selection, no APK.** [Maemo and MeeGo](checks/2026-12-29-nokia-linux.md)
and [MotoEZX and MotoMAGX](checks/2026-12-29-moto-portable.md) add shelves
63, 64, 87 and 88. The source projection is 28 of 31 additional shelves over
the published 59. The private Linux guests remain separate. Host checks
reached gameplay in Alien Blaster, A Quest Too Far, Color Lines and LBreakout2.
Import routing passed 42 JVM checks across six configurations. No new
firmware, game, kernel or guest library enters the kit. An existing virtual
SD card blocks the portable player to protect progress. No device, audible
playback, upgrade or release validation.

## Shared pause, input, audio and FPS handling (2026-12-30)

Local [lifecycle checks](checks/2026-12-30-handheld-lifecycle.md) passed 26 of 26 cases after the change, up from 7. Undo refreshes the FPS overlay, focus transitions no longer repeat pause requests, rotation releases held inputs and a failed native audio output no longer stops frame or save delivery. A separate profile check preserved Java preferences. Android rendering, audible output and per-platform #136 acceptance remain open.

## GamePark in-game saves and backup protection (2026-12-30)

The [local transfer](checks/2026-12-30-gamepark-saves.md) reads supported F100, Wiz and Caanoo virtual cards without changing them. Standalone saves and restored card receipts must agree before histories can be combined. Linux JNI checks covered all three and a generated save reopened in another JVM after folder restore. Real cards, the Android archive flow and Retroid remain unverified. QEMU checkpoints still require the original engine.

## Tapwave Zodiac without Palm firmware (2026-12-30)

[Local debug runner](checks/2026-12-29-zodiac-portable.md) for shelf 49. The ARM64 source projection now has 24 extra shelves of 31. A Linux ScummVM module ran OpenQuest from its title to the office, including an in-game save and cold load. The standalone path copies an existing SD card once and preserves private RAM. The Java routing and host diagnostic checks passed. Kyra, general Palm OS, Android and physical-device acceptance remain open.

## Standalone Leapster and Leapster 2 routing (2026-12-30)

The [two-generation board](checks/2026-12-29-leapster-portable.md) adds shelf 53 to standalone GameKing, reaching 23 of 31 local ARM64 additions. Generated guests exercised the interpreter, pen, keys, PCM, storage and a second-process restore. File recognition now covers 136 CC0 catalogue identifiers. Four Java configurations and synthetic package checks passed. Real firmware, games, Android and Retroid remain untested on this path.

## Pocket PC and Gizmondo opt-in CPU replacements (2026-12-29)

[Local WinCE checks](checks/2026-12-29-wince-portable.md) covered two SkyEmu-backed PocketHLE variants, generated ARM and Thumb guests, both Java library selections, 22 JNI declarations and 730 pinned inputs. The portable debug projection is now 22 of 31 extra ARM64 shelves. The 59 public shelves are unchanged. Full Rust Android builds, license and relinking review, actual games and Retroid remain open.

## GP2X F100 in-level checkpoint (2026-12-29)

Local Linux only. [Xump](checks/2026-12-29-gamepark-portable.md) reached score 1 from 0. All 126 gameplay ticks after loading matched video presentation and stereo audio. Reusing a prior checkpoint is now supported by the replay tool. The Android host and physical controls remain unchecked.

## GP2X, Wiz and Caanoo source selections (2026-12-29)

The local ARM64 [source matrix](../tools/portable_matrix.py) reports
**20 of 31** additional tester shelves at this step, with 11 outstanding.
It checks the recorded 59 public ARM64 IDs, 90 tester IDs and the separate
ExEn replacement. The optional GamePark selection uses a standalone ARM
interpreter and services for native programs. [Host results and inputs](checks/2026-12-29-gamepark-portable.md)
include level 01 on all three Xump editions, separate score changes on Wiz
and Caanoo, manual restore, generated guest tests and a 736-source kit
round trip. The old virtual disk is preserved. No Gradle build, device
acceptance or release.

## Touch layout inheritance and recovery (2026-12-29)

The local editor and game settings keep explicit assignments, the target
control set, orientation-specific positions and compatible button actions
when a shared layout is used by default. An unavailable profile can be
restored without losing its ID. The checked loading paths preserve damaged
settings and existing keypads for recovery. [Host checks](checks/2026-12-29-touch-inheritance.md)
include GP32, Dingoo and GameKing input, an edited game exception, export,
restart, 54 focused cases and a further 19 caller and migration checks.
These are host results with Android stand-ins. The legacy migration was
called in isolation. No new APK or physical UI check for #190 or #194.

## Game.com audio after a checkpoint (2026-12-29)

New standalone checkpoints preserve the mixer phase, filters and active
clip. Restoring the generated two-cartridge scene matched uninterrupted PCM
in all eight blocks on Linux. Older slots still load at the same size and
retain their previous audio restart behavior. The [comparison](checks/2026-12-29-gamecom-restore.md)
includes SRAM and 12 checks against the earlier library. No retail cartridge,
Android package, device session or release was involved.

## Portable V.Smile Pocket selection (2026-12-29)

The GameKing debug selector now includes V.Smile Pocket, bringing the
local source candidates to **17 of the 31** shelves outside the 59-shelf
public baseline at this step. Cartridge detection, the system installer,
the controller route, audio, frame presentation and state restore have
[host evidence](checks/2026-12-29-vsmile-portable.md) with generated programs.
Real firmware, games, Android packaging and Retroid remain unverified.
The package checks exclude game and system files. No release change.

## Thumby Color and ESPboy input and restart checks (2026-12-29)

The local board runtime now retains short presses, clears inputs on pause,
flushes pending writes and preserves the RP2350 floating-point register bank
per core. On Linux the Color Formula 1 fixture twice recorded 60 points and
a new worker read back the save. The complete local runtime kit passed both
verifiers. The prepared host launch selected the expected board for each card.
[Board evidence and limits](checks/2026-12-29-board-execution.md) cover the
host fixture, prior failure and missing RC 11 payload. No new APK, WebView
device test or release.

## Standalone Sharp Zaurus and LeapFrog Didj (2026-12-29)

**Local debug selections.** [Two source-built runners](checks/2026-12-29-linux-portable.md) take the working inventory to **16 of 31** extra shelves, pending clean Android builds and device checks. The source-only set of 602 upstream files passed verification. Host tests covered Zaurus disk and NAND preparation, and Didj ARM and Thumb execution, relocations, threads and storage. Neither runner was tested on a real game or device in this pass. The public selection and private defaults are unchanged.

## Independent ExEn player and persistent progress (2026-12-29)

**Local ARM64 debug option and Linux tests.** The [standalone VM](checks/2026-12-29-exen-runtime.md) played Crazy Cobra through level 001 and loaded level 002 from the game’s stored EEPROM in a new process. A separate mid-melody checkpoint reproduced 142 frames, audio and VM state. The program uses external player files. The new saves are isolated from Handyplay. The narrowest tested LCD clips part of the title artwork. ExEn is already a public shelf and its default engine remains unchanged. No Android execution, device or release acceptance.

## SAMD21 software reset and score recovery (2026-12-29)

**Local standalone cores.** Gamebuino META and Tiny Arcade now process a guest software reset at an instruction boundary and retain completed flash and card writes. Jumprope kept a high score of nine across a retry and relaunch. In the tested Gruniożerca META binary, reading the score before SD startup leaves the previous file intact until a lower score can replace it. [Reproduction on isolated copies and remaining device checks](checks/2026-12-29-samd21-score.md).

## Tiger Game.com without the shared MAME library (2026-12-29)

**Local debug source only.** Tiger Game.com adds an eighth shelf to the standalone handheld core. The seven replacement modules now cover **14 of the 31 candidate shelves** outside the recorded 59-platform ARM64 selection. Linux tests imported a generated collection, started both slots and preserved separate saves for paired and single cartridges. No commercial firmware or game, Android build, physical device or release was tested in this pass. [Inputs, coverage and remaining checks](checks/2026-12-29-gamecom-portable.md).

## Gamebuino META and Tiny Arcade without gm0 (2026-12-29)

**Local debug source only.** Before the Game.com addition, these two standalone adapters brought the seven replacement modules to 13 candidate shelves outside the recorded 59 public ARM64 platforms. Jumprope raised its high score from eight to nine and showed nine after restart. Gruniożerca META played music and stored a point, though the next round still displayed a top score of zero. Linux and JNI checks passed. Android packaging and Retroid acceptance are open. [Inputs, checks and limits](checks/2026-12-29-samd21-portable.md).

## Tiger LCD and R-Zone without the MAME bundle (2026-12-29)

**Local debug source only.** The standalone handheld option now covers seven existing shelves. Four Sharp configurations passed synthetic Linux and JNI runs with save, restart and input checks. The two Tiger shelves bring the five replacement modules to eleven candidates outside the recorded 59 public ARM64 platforms. No new APK or physical gameplay check. [Source review, tests and limits](checks/2026-12-29-tiger-portable.md).

## Touch profiles and Retroid preflight (2026-12-29)

**Local, unreleased.** File imports return to the originating screen. The field list distinguishes inherited appearance from incompatible keypad controls. Five host checks and all eight language resource files passed. An isolated test APK was packaged. Linux USB access is working. The Retroid still needs on-device approval for USB debugging. No APK was installed. [Checks and remaining device work](checks/2026-12-29-touch-retroid.md).

## Cross-platform touch default (2026-12-28)

**Local, unreleased.** A saved or imported layout can become the default for games without an assigned profile. Game overrides remain in effect. Removing the selection restores the prior defaults. Four host tests passed using Android stand-ins. Android build, rendered screens and gameplay remain unverified. [Behavior, evidence and device checks](checks/2026-12-28-touch-default.md).

## Platform work paused (2026-12-27)

**Local checkout only.** The [handoff and verification record](checks/2026-12-27-platform-handoff.md) covers the independent ExEn host prototype, the repeated portable and ARM64 input checks and two desktop browser regressions. Crazy Cobra started and replayed an in-memory checkpoint. The next dialog requires native 101. Thumby Color stopped updating during a longer browser run and ESPboy missed the start sequence in another. Android and the published packages are unchanged.

## Preparing public platform inputs (2026-12-26)

**Local, no new Android package.** The [public ARM64 rehearsal](checks/2026-12-26-platform-restoration.md) restored all 2,484 staged inputs for the existing selection from archived release layers and the replacement board kit. The comparison with RC 11 matched the loaded content of all 41 staged libraries and all 2,314 other staged assets outside the boards. The old APK lacks 13 board files and has five different ones. The restored ExEn library keeps the RC 11 audio fix. SDL2 still uses 4 KiB alignment in this set.

The separate [debug preparation](checks/2026-12-26-portable-packaging.md) covers five opt-in modules for nine existing tester shelves. The release selection remains 59 ARM64 platforms and two ARMv7 platforms. A real server build, signed-output review and Retroid update are outstanding. Neither new server target publishes anything.

## Samsung bada OSP option (2026-12-26)

**Local debug source only.** The [native OSP player](checks/2026-12-26-bada-osp.md) reached the first BadaDoom level on Linux, moved, fired, saved through the game's menu and restored the position in a fresh process. The Java importer and JNI route matched. No sound, full playthrough, Android graphics, physical controls or Retroid upgrade was verified. The existing private Marmalade player is still the default. Its binary dependencies remain a separate distribution issue.

## MediaTek MRE core replacement (2026-12-26)

**Local debug source only.** An [independent VXP loader and runtime](checks/2026-12-26-mre-portable.md) uses SkyEmu and a small set of phone services. Linux tests restored Flappy Bird, Calculator with its MP3 and GradTest in fresh processes. LittleDues retained its pet across two restarts. The standalone option keeps old checkpoints and copies existing drive contents once. Crossfire, Android audio, physical input and an in-place update are outstanding. The older tester remains on Handyplay by default.

## GamePark GP32 core replacement (2026-12-26)

**Local debug source only.** The [standalone core](checks/2026-12-26-gp32-portable.md) booted yAnl from firmware and GXB on Linux. Both paths reached falling pieces in Gtris and restored a matching run in a fresh process. Synthetic SmartMedia writes preserved prior saves. Retail cards, the in-place upgrade and Android hardware checks remain open.

## Standalone handheld cores (2026-12-26)

**Local debug source only.** The [standalone handheld core](checks/2026-12-26-standalone-handhelds.md) separates GameKing, Game Master, Epoch, Microvision and Brick Game from the private MAME bundle. Epoch ran its puzzle and a homebrew demo on Linux. Two GameKing cartridges ran with a test launcher. The LCD cores ran synthetic programs only. The original saves remain accessible through the old core in dual mode. Actual firmware, game coverage, signed packaging and Android checks remain open.

## Board runtimes and packaging (2026-12-26)

**Local implementation, no new APK.** [Inspection and test evidence](checks/2026-12-26-board-runtimes.md) confirms that RC 11 ARM64 lacks the native modules for ESPboy BIN and Thumby Color UF2 games. The existing LGE and Color Python paths use separate engines. The corrected build requires both board modules, checks the final archives and distinguishes missing components from the ESP8266 system ROM prompt. Host workers restored each Formula 1 high score. The original Thumby TypeScript rebuild restored an RC 11 Donut Clicker save. Games that read either removed editor logo directly see a blank image.

The [offline rehearsal](checks/2026-12-26-board-runtimes.md#offline-distribution-rehearsal) reproduced all 120 board inputs in a separate checkout, including both guest ROMs and the original UF2. LGE and Color Python also restored synthetic data. The checked ZIPs are partial development materials.

The optional [PicoSystem replacement](../engines/picosystem/README.md) ran four firmware editions on a Linux host and reopened an Invader save. The public platform selection and default private core remain unchanged. Android build, signed archive checks and Retroid acceptance are outstanding.

## Museum editorial revision (2026-12-20)

**Published on the [website](https://abysstail.art/en/campaigns/abyssme) and in signed Archive catalogue 25.**
Nine halls now have 90 concise histories with 428 further chapters. All
36 routes (216 stops), 45 on-demand game descriptions and the Playdate
note share the same edition. Android carries eight languages. The website
adds Arabic and Hebrew. The [research log](../archive/editorial/PROGRESS.md)
records changes from the original 21 differing exhibit translations.

**[1.0.0 RC 11](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.11) (build 354).** The chapters and sources are now in both public APKs
and the separate tester APK. Signed public catalogue 26 and tester feed 21
offer the matching builds. [Release and in-app upgrade checks](checks/2026-12-20-rc11.md).
The earlier [museum checks](checks/2026-12-20-museum.md) cover the API 30
emulator, all 127 signed downloads and the ten public language versions.
See the [register](../archive/editorial/review.tsv) for individual records.

## Per-game saving and settings navigation (2026-12-19)

**[1.0.0 RC 10](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.10) (build 353).** The shared game editors save a layout,
controller mapping or touch zones directly. Modern Controls puts the layout
selector next to the editor. Settings search adds direct profile destinations.
[Scope and emulator checks](checks/2026-12-19-game-edits.md) distinguish these
changes from the RC 9 workflow. See [release and upgrade checks](checks/2026-12-19-rc10.md). Issue #190 remains open.

## Reusable touch layouts (2026-12-19)

**[1.0.0 RC 9](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.9) (build 352).** Saved layouts now resolve their source before export,
sharing, copying or use as a template. Uncertain cases prompt at the time of
the action. The preview matches the game surface, density and keypad layer.
[Measurements and test limits](checks/2026-12-19-touch-alignment.md).
[Release checks](checks/2026-12-19-rc9.md) cover the public APKs and separate tester update.

**[1.0.0 RC 8](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.8).** [Issue #194](https://github.com/EriArk/JavaEmulator/issues/194) adds
[editable copies and standalone layout exchange](SHARED_PROFILES.md#touch-layout-templates).
In the Modern editor, add a round, square or wide button and select one or more
keys on the guest control diagram. A button can hold them for the duration of the
touch or toggle them together. Tap a button to reassign it, drag to move it or
hold it to edit its properties. A copy keeps the source
profile independent. Native controls with different meanings require review.
[Android emulator checks and limitations](checks/2026-12-19-touch-templates.md).

## 1.0.0 RC 7 (2026-12-16)

**[GitHub prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.7).** Build 350 adds optional [16 dp snapping](checks/2026-12-16-touch-grid.md) to the shared touch layout editor. Tap the grid icon beside Done to enable it. Existing controls stay in place until moved. The legacy keypad retains its own editor.

**Availability.** Signed catalogue revision 21 offers public ARM64 with 59 platforms and ARMv7 with Java ME and Mophun. The existing private shares serve the separate 90-platform ARM64 tester and signed revision 17. [Upgrade checks and limits](checks/2026-12-16-rc7.md)

## GP2X family startup (2026-12-16)

**Private tester 1.0.0-rc.6.1.** The shared QEMU host now selects epoll/poll without probing io_uring on Android. A restricted Retroid test reproduced exit 159 and then showed both Xump editions running after the change. The normal in-app check reached level 01 on GP2X and Caanoo. [Evidence and scope](checks/2026-12-16-xump159.md). The existing tester shares now serve build 349 and signed feed 16. Public RC 6 remains at 348. Reserve a code above 349 for the next combined update.

## 1.0.0 RC 6 (2026-12-16)

**[GitHub prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.6).** Build 348 extends menu backgrounds around the camera cutout and keeps controls clear. Optional daily checks can send one Android notification per compatible new build. Tap to review the offer in Archive. Download and installation still require confirmation.

**Availability.** Public catalogue revision 20 offers ARM64 with 59 platforms and ARMv7 with Java ME and Mophun. The separate 90-platform ARM64 tester originally shipped with signed revision 15. [Checks and limits](checks/2026-12-16-rc6.md)

## 1.0.0 RC 5 (2026-12-15)

**[GitHub prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.5).** Build 347 fixes a remaining camera-side inset inside the fullscreen window. Android 11 measurements showed the RC 4 game surface was still 126 pixels narrower than its window. The renderer and touch overlay now share the full width before any custom calibration or scaling. Opening a shared game settings dropdown keeps the navigation bar hidden. [Measurements and scope](checks/2026-12-15-rc5.md)

**Availability.** Signed public revision 19 offers ARM64 with 59 platforms and ARMv7 with Java ME and Mophun. The existing private tester shares previously served combined ARM64 build 347 with 90 platforms and signed revision 14.

## 1.0.0 RC 4 (2026-12-15)

**[GitHub prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.4).** Build 346 lets phone windows fill the area around the camera cutout. Menu controls avoid the cutout. Android can still show its controls temporarily after a system gesture. The signed public catalogue (18) offers ARM64 with 59 platforms and ARMv7 with Java ME and Mophun.

**Separate tester.** The existing private shares previously served combined ARM64 build 346 (90 platforms) and signed tester revision 13. See [verification and limits](checks/2026-12-15-rc4.md).

## GP2X and Dingoo Xump checks (2026-12-15)

**Local checks on tester 345.** GP2X Xump reached level 01 on Retroid Pocket Classic and reopened from its installed card. One start prompt needed a pause and resume during testing. The Dingoo edition targets OpenDingux and is outside the native A320 importer. It was not run. [Checks and limitations](checks/2026-12-15-xump.md)

## Caanoo startup hotfix (2026-12-15)

**Tester only.** Combined ARM64 RC 3 build 345 and signed tester revision 12 were superseded by RC 4. The GP2X host now handles long private socket paths and slow startup. Xump reached level 01 on Retroid and reopened from the library. The original reporting device remains unverified. Public RC 3 stays at 344. Reserve version codes above 345 for future builds. [Checks and scope](checks/2026-12-15-caanoo.md)

## 1.0.0 RC 3 (2026-12-14)

**GitHub prerelease.** [Build 344](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.3) includes the Modern navigation, artwork and appearance changes below. Public ARM64 includes 59 platforms and ARMv7 includes Java ME and Mophun. Signed catalogue revision 17 and the ten localized website pages point to the public downloads. [Release verification](checks/2026-12-14-rc3.md)

**Separate tester.** Combined ARM64 build 344 covers 90 platforms. Its private download and signed revision 11 use the existing shares. Never install a public APK as a replacement for the combined tester.

## Modern menus and collection presentation (2026-12-14)

**RC 3.** The Library menu follows the approved Retroid preview. Modern shares focus treatments across menus, Home, library views and settings. Modern uses the available game artwork or initials in all three library views. Classic keeps its patterned placeholder. The saved appearance still has a checkmark independent of controller focus. Artwork, editable fields, primary actions and reader overlays retain their own treatment. [Scope and checks](checks/2026-12-14-modern.md#modern-lists-and-game-covers)

## First-launch appearance (2026-12-14)

**RC 3.** The new Modern preset uses AMOLED and low-intensity Rain. The main process initializes it before serving theme requests. The Classic layout and existing preferences remain available. [Verification](checks/2026-12-14-modern.md#first-launch-appearance)

## Museum navigation and immersive windows (2026-12-14)

**RC 3.** Modern Museum and Archive use consistent header actions and preserve the navigation of the originating section. Fullscreen behavior now applies independently of gamepad detection. [Verification](checks/2026-12-14-modern.md#museum-navigation-and-immersive-windows) does not cover every game engine.

## Favorites on Retroid (2026-12-14)

**RC 3.** The maintainer's Retroid Pocket Classic has an in-place combined build with platform captions and favorite indicators on Modern collection cards. [Device checks](checks/2026-12-14-modern.md#retroid-pocket-classic) are separate from RC 2 distribution.

## Modern navigation (2026-12-14)

**RC 3.** Home links to the Museum and prioritizes resume and recent games. Favorites and Recent use the library renderer across shelves. Genre filters live with library filters. Archive keeps the main navigation across its store screens and groups management commands in one menu. [Android 11 emulator checks](checks/2026-12-14-modern.md) cover Russian layouts and simulated controller input. The initial emulator checks preceded the Retroid pass.

## 1.0.0 RC 2 (2026-12-13)

**GitHub prerelease.** [Public build 342](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.2) ships the genre and configuration work below. ARM64 supports 59 platforms, while ARMv7 supports Java ME and Mophun. Signed public catalogue revision 16 offers both updates. [Release checks](checks/2026-12-13-rc2.md) include an on-device update from public RC 1 and game progress after installation.

**Separate tester.** The combined 90-platform tester uses build 343 and its own signed feed. RC 1 testers need one manual in-place installation to correct private update lookup. Keep future build numbers above 343. Only the two public builds are offered on the website.

## Modern in-game configuration (2026-12-13)

**RC 2 Android UI.** The [pause dock and quick layout editor](checks/2026-12-13-pause.md) shorten common per-game adjustments in the shared game menu. Classic and legacy keypad paths remain available. Modern now also opens [physical mappings and touch zones](checks/2026-12-13-pause.md#gamepad-and-touch-zones) directly for reversible trials. This is part of #190.

**RC 2 setup changes.** [Per-game profiles and import recovery](checks/2026-12-13-setup.md) include category-specific resets, explicit retries for failed documents and cancellable folder scans. Five cartridge providers can request missing system files when starting an installed game. The existing phone setup flows remain separate.

**RC 2 phone settings.** [Java ME screen sizes, colors and per-game profiles](checks/2026-12-13-phone.md) document the new fallback for unrecognized Java ME sizes, the RGB picker and the profile editor. The local combined ARM64 build is separate from public downloads.

**RC 2 recovery and help.** [Game recovery, handheld trials and setup help](checks/2026-12-13-recovery.md) covers Java ME recommendations before launch and after failure, the shared handheld preview handoff and Library help. Verified locally in a combined ARM64 tester.

**RC 2 edition checks.** [First launch, import and recovery](checks/2026-12-13-editions.md) records the local ARMv7, ARM64 and combined tester checks for #190. The Museum now chooses available artwork for each hall. Backup previews handle incomplete publisher and version information.

## Genre discovery (2026-12-13)

**Live service and catalogue, RC 2 Android UI.** [Genre discovery](checks/2026-12-13-genres.md) covers the Library, Archive and Museum games. All 45 downloadable editions carry signed genre IDs since revision 15. Both Android layouts support offline corrections, backup and optional lookup of missing tags.

## 1.0.0 RC 1 (2026-12-13)

**Museum links.** The live website serves [individual share cards](checks/2026-12-13-rc1.md#museum-link-previews) for 90 exhibits and 36 tours in ten languages. The website build generates previews from the catalog. No APK update is needed.

**Local media.** The [square Reddit video](checks/2026-12-13-rc1.md#reddit-video) is a separate, unpublished edit. The existing walkthrough remains unchanged.

**GitHub prerelease.** [Build 341](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.1) has two public APKs. ARM64 includes 59 platforms and ARMv7 includes Java ME and Mophun. Public catalogue revision 14 offers both updates, with the same on-demand games as revision 13. The separate 90-platform tester is available through its existing Nextcloud link and signed tester catalogue revision 8. [Verification and scope](checks/2026-12-13-rc1.md)

**Website.** The [project page](https://abysstail.art/en/projects/abyssme) offers only the two public RC 1 APKs. The tester link is reserved for Discord distribution. The [Pocket Gaming Museum](https://abysstail.art/en/campaigns/abyssme) has all 36 guided tours, 216 stops and 90 records, including the 31 additional platforms outside public ARM64. The masthead shows the Retroid and two phone orientations. The museum grid centers the exhibit labels and wraps long filter names. The website is deployed separately from this repository. [Website checks](checks/2026-12-13-rc1.md#website)

## Beta 7 candidates (2026-12-13)

**Unreleased.** [Local builds and checks](checks/2026-12-13-beta7-candidates.md)
cover public ARM64 (59 platforms), ARMv7 (2) and private ARM64 (90).
All three include the revision 13 catalogue with games delivered on demand.
Retroid upgrade checks covered each build. Retro Snake installed from the
Archive and ran on public ARM64. No release or update offer was published.

The [Retroid walkthrough](../screenshots/releases/v0.9.0-beta.7/retroid-pocket-classic-tour.mp4)
in the repository identifies the 90-platform library as the tester build
and shows a separate public ARM64 Archive download.
[Recording notes and credits](checks/2026-12-13-beta7-candidates.md#local-post-video).

## Public Archive catalogue (2026-12-13)

**Live service, no APK release.** The [public feed](https://abyssme-archive.abysstail.art/v1/packages/catalogue)
advanced from revision 8 to [revision 13](../archive/packages/catalogue.signed.json).
There are 45 on-demand games across 22 platforms. Availability depends on
the installed engines. App update offers, system resources and Museum
materials are unchanged. The earlier audit below predates this deployment.

- Verified both RSA signatures and fetched 45 packages and 56 remote gallery
  frames over HTTPS. All sizes and SHA-256 digests matched. The 13 game
  archive service tests passed. After atomic replacement, the public response
  matched the reviewed envelope (SHA-256
  `4868f53101e22ba9aabbf535b12fe981b3035ac7e2e7ddc60164e75eedae90e4`).
- Synced 263 Archive inputs to the combined build workspace and compared
  their contents. All 45 reviewed game packages and licenses were present
  as build inputs. The [asset task](../archive/packages/assets.gradle)
  excludes the game binaries from the APK.
- **Private Retroid tester.** Temporarily set aside the staged catalogue.
  Archive showed embedded revision 12. A manual refresh downloaded revision
  13, byte-identical to the public response. Confirmed Play actions for
  installed Japanese carrier games and opened the RubyRush gallery. Local
  evidence under `build/checks/20261213-archive-promotion/` includes
  `assets.json`, `catalogue12.png`, `afterRefresh.png`, `last.png` and
  `ruby.png`. No new installation or gameplay tests. Public APKs were not
  retested. Clients predating the [shared repository fix](checks/2026-12-12-ten-shelves.md)
  can lose Play and Install actions when indexing Japanese carrier games.

## Archive package audit (2026-12-13)

**Public source, unreleased.** The [coverage generator](../tools/archive/museum-coverage.py)
now hashes the catalogue payload separately from gallery images. Only the
[reported digest](../archive/packages/museum-coverage.json) changed. The
[APK check](../archive/packages/README.md#playable-museum-coverage) compares
the embedded envelope with the checkout and checks entries for exact copies
of reviewed games. Both [regression tests](../tools/archive/test_museum_coverage.py)
passed, including a renamed game.

**Local evidence.** The Retroid installation matched the private UI test APK
from run `20261212-233941-b2z7bp_l` (SHA-256
`b6f558740dbea29f3df3f0aa2f77f6d58e8f16c8332a412ce6050f2c11c2cf5c`).
Its embedded revision 12 (25 entries) matched the incremental build workspace.
The device cache matched revision 13 (45 entries) in source. The new check
rejected that stale APK. A separate ZIP size and SHA-256 scan found none of
the 45 game packages in it. The public catalogue endpoint returned revision 8
(3 entries). No new APK, game launch, public APK audit or deployment in this check.

## Modern menus and prompts (2026-12-12)

**Unreleased source and local Retroid tester.** [Shared menus and confirmations](checks/2026-12-12-modern-popups.md) use Modern colors and line icons. Engine processes receive the active layout with the palette. The Classic menu and guest rendering paths remain separate.

## Appearance and background choices (2026-12-12)

**Unreleased source and local Retroid tester.** [Appearance settings](checks/2026-12-12-visual-themes.md) offer nine palettes, including Lavender, Midnight and Porcelain. Modern shows previews for the palettes and all seven existing background choices. Classic remains independently selectable with the original settings layout. No release or default change.

## Launch games from Downloads (2026-12-12)

**Unreleased source and local Retroid tester.** [The Downloads screen](checks/2026-12-12-archive-play.md) addresses the earlier off-screen selection. The requested game stays first during installation. Opening Downloads from the Archive shows the newest transfers first. Play is available when the matching edition is installed and launchable. A starts the selected game. X or tapping the row opens download actions.

## Archive game download check (2026-12-12)

[Revision 13 verification](checks/2026-12-12-archive-game-check.md) on the local combined Retroid tester confirmed the 45 remote payloads for 22 platforms match their advertised sizes and hashes when fetched on the workstation. None were present as game files in the APK. Pocket Lights and CloudSort downloaded and installed on the Retroid. The Downloads screen initially showed older entries above the newly requested game. No production promotion or APK change.

## Museum downloads (2026-12-12)

**Unreleased source and local combined Retroid tester.** Archive → Museum content can update individual articles, credited photographs and guided tours with cover art. New tours can join existing groups. The daily Museum download setting is optional and off by default. Reviewed packages still require a signed catalogue update. No new public offers or APKs were published in this check. See [verification and limits](checks/2026-12-12-museum-sync.md) and the [publisher instructions](../archive/packages/README.md).

## Illustrated Museum tours (2026-12-12)

[Showcase A](checks/2026-12-12-tours.md) now covers all 36 Modern Museum tours and their 216 stops. Each tour has an illustrated scene with changing light and an optional guide. Select a device to visit its exhibit, or page through the original stories with a swipe or L1/R1. The [Japan pilot](checks/2026-12-12-japan.md) was the design reference. Available in source and a local combined Retroid tester only. No public APK change.

## Modern Museum tour artwork (2026-12-12)

[All 36 tour covers](../design-concepts/museum/generated-tour-covers-v2/contact-sheet.webp) now use credited device illustrations. The existing guide switch controls six separate owner-supplied poses on the carousel and tour cards. The larger guide uses each pose once per group and avoids consecutive repeats in the carousel. Titles, progress and the reader are independent of the artwork. [Artwork sources](../design-concepts/museum/tour-covers.md) · [Retroid checks and screenshots](checks/2026-12-12-tour-covers.md). Public source and local combined tester only. No public APK or server catalogue change.

## Playable Museum catalogue (2026-12-12)

The [Museum Games tab](../app/src/main/java/ru/playsoftware/j2meloader/applist/MuseumGames.java) shows “Coming soon to the Archive” on supported platforms with neither catalogue entries nor installed games. [The exhibit renderer](../app/src/main/res/raw/museum_exhibit_script.js) hides this status when a game appears. Local Chromium fixtures at 320×640, 390×390 and 640×320 checked all eight Archive translations, focus and the transition to a populated list. Local evidence in `build/checks/soon187/evidence`. Retroid combined tester update `20261212-195038-a7ipakcl` retained the staged catalogue and eleven sampled save digests. Archive and populated exhibit instrumentation reported OK (13 tests, `20261212-195318-6mmci5dj`). Empty lists were simulated in Chromium. Final French and Chinese terminology edits were checked there after the APK build began. Unreleased. No change to the production catalogue.

[Revision 13 on Retroid](checks/2026-12-12-ten-shelves.md) adds 20 games for ten platforms. There are now 45 games on 22 of 90 integrated platforms. The remaining 68 need at least 136 games for #187. All twenty reached gameplay screens in startup checks. Archive and Museum now look up Japanese carrier games in the shared app repository. The corrected tester launched TileTwins from the Archive using the staged catalogue. Public source and local combined tester only. Older clients need the lookup fix before receiving this catalogue. Production feed unchanged.

[Revision 12 and remote delivery](checks/2026-12-12-archive-on-demand.md) cover 25 games on 12 of 90 integrated platforms. At revision 12 the remaining 78 needed 156 games for #187. The four additional shelves are MakeCode Arcade, Gamebuino META, Tiny Arcade and PicoSystem. Games download on request. The Archive and Museum use the same signed catalogue. On Retroid an installed revision 11 client accepted eight more editions and their galleries without an APK change. Unreleased source and local combined tester only. The production feed has not been updated by this work.

[Revision 10 on Retroid](checks/2026-12-12-portable-arcade.md) adds two games apiece for Arduboy, Gamebuino Classic, Pokitto, Playdate and PicoPad. That revision had 17 games, 16 bundled, with eight of 90 integrated platforms at the two-game goal. Playdate uses the separate CrankLab companion. Existing PicoPad ZIP imports can match catalogue editions by content. Source and local combined ARM64 tester only. No release or feed deployment.

Unreleased source and local combined ARM64 tester. [Revision 9 evidence](checks/2026-12-12-museum-games.md) records four new game installs from exhibits on Retroid. Java ME now has Sudoku J2ME, Retro Snake and Lost Keep. KaiOS has Pocket Lights and Beacon Run. Original Thumby has Donut Clicker and Tiny Annelid. The latter downloads on first install. The [coverage inventory](../archive/packages/museum-coverage.json) tracks editions, rights, screenshots and leads for 96 platforms. At revision 9, three of 90 integrated platforms met the two-game target. Issue #187 remains open. No production feed or public release was changed.

## Library, settings and exhibit games (2026-12-12)

Unreleased source and a local ARM64 tester. Modern Home can reopen the latest game and show a private thumbnail and measured foreground time from participating Java ME and shared handheld sessions. Settings now searches localized titles and choice labels. Modern audio choices support preview before saving. The Modern exhibit Games tab combines signed editions with installed titles and keeps separate controls for details and play or download. Catalogue expansion and direct tour edition links remain open in #187. [Scope and Retroid checks](checks/2026-12-12-menu-personalization.md#continue-playing-and-exhibit-games)

## Menu personalization (2026-12-12)

Unreleased source and the local Retroid tester include a new Modern settings grid, six menu backgrounds plus a solid color, four music tracks and four interface sound sets. Backgrounds follow the active color palette. Appearance offers a live sample and a shared 0–100 intensity control. Library, Archive and Museum layouts adapt to handheld and phone widths. The touch editor, in-game settings and installer use localized actions across the eight selectable languages. The touch editor scrolls its tabs and stacks long labels. The seven translations cover all 2,046 translatable resource keys, including platform setup, profile assignment and storage recovery. The game area editor ignores empty drafts during rotation. [Coverage and limits](checks/2026-12-12-menu-personalization.md#platform-setup-profiles-and-storage) [Layout and locale checks](checks/2026-12-12-menu-personalization.md#localized-controls-and-installer) [Device checks and captures](checks/2026-12-12-menu-personalization.md)

The per-game touch zone editor can map the D-pad to a single virtual joystick on supported touch platforms. Drag from the center to set the radius. Unbinding the joystick restores individual direction targets. A Retroid test with injected controller events confirmed one move on release in Tizen 2048. Pac-Man Remix responded to separate arrow targets. Its Flick mode remains unconfirmed. Controller mapping, in-game settings, profile prompts and pixel entry have more room for translated text. [Joystick and menu checks](checks/2026-12-12-menu-personalization.md#d-pad-joystick-and-menu-polish)

## Published Beta 6 (2026-12-12)

The [public Beta 6 release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.6) ships build 339 from revision `386b18ab`. The ARM64 APK has 59 playable shelves and ARMv7 has Java ME and Mophun. The separately shared ARM64 tester has 90 shelves. Both public variants and the tester include the revised Modern controller navigation, illustrated timeline and offline screenshot galleries. On Retroid each public variant updated its corresponding Beta 5 package and started. [Distribution and update checks](checks/2026-12-12-beta6.md) · [Release notes](releases/v0.9.0-beta.6.md) · [Edition galleries](checks/2026-12-11-edition-galleries.md) · [Controller navigation](checks/2026-12-11-modern-navigation.md)

## Modern Museum and Archive (2026-12-12)

In the unreleased source and local Retroid tester, the featured tour shares its height with two rows of Museum halls on handheld and landscape screens. On Retroid two hall tiles fit beside the cover in each row. The next row uses the full width. The Modern Archive gives controller focus to Games on entry. [Retroid checks and screenshots](checks/2026-12-12-museum-archive.md)

## Archive, Museum and system files (2026-12-11)

The current source includes nine offline halls and 90 exhibits. The local Retroid tester also browses the collection by decade or region and launches the installed Donut Clicker edition from the Archive. [Release preparation checks](checks/2026-12-11-release-preparation.md) The public Archive HTTPS endpoint serves the signed catalogue. The in-app update check uses that catalogue and shows the time of the last successful check. Daily metadata checks are optional and honor the selected network restriction. On Retroid, the Archive installed the published Beta 5 through Android for both ARM64 and ARMv7 in separate rehearsals. The ARMv7 rehearsal retained a Java ME game’s saved position. The unreleased source and local Retroid tester can install games from the shared Archive and open them in Museum. Pocket Lights kept its move after an in-place update. The Archive checks three bundled firmware assets for original Thumby and PicoSystem and distinguishes user overrides. Archive → Downloads keeps game and app update transfers together, including paused progress across restarts. The shared queue also delivers individual Museum notes. The first live note adds an eight-language Root Bear crank example to the Playdate exhibit. Classic keeps the library as its launch destination. Museum and Archive are optional menu entries. Settings → Appearance switches between Classic and Modern. Modern has a Library home with platform stickers and recent games and a Museum home with a featured exhibit and hall tiles. The Modern Museum home uses a bundled HTML/CSS gallery, with an illustrated tour, optional guide, device halls, directional focus and gamepad actions. The gallery shows controller hints beside the title and adapts the tour and hall tiles to wide and square handhelds. Modern Archive has four sections and recommends packages from its catalogue. Modern device exhibits present the full original article, credited device art, specifications and a shelf-specific game list. Modern Museum halls display representative hardware and exhibit counts. Inside each hall, a chronological device grid supports search by model, maker, origin, period or platform. Modern Museum bundles all 36 authored tours in six sections. In the current source and local tester, the featured banner opens with the illustrated Japanese-phone tour and offers five shuffled alternatives. Swipe or use the bumpers to browse them; the D-pad navigates between destinations. Each tour has a distinct local cover. Readers can resume individual stops in eight languages and open their historical sources. The last stop offers a direct return to the same Museum home. [Tour artwork and device checks](checks/2026-12-11-archive-museum.md#authored-guided-tours) The game editions have individually credited artwork and link to their sources. Appearance offers an optional guide, independent lighting and selectable accents. Gallery coverage varies by exhibit. The full product targets in #183–185 remain open. [Checks, availability and release gate](checks/2026-12-11-archive-museum.md)

## iPhone OS and Symbian touch (2026-12-11)

The local Retroid tester recognizes repeated UIKit taps, preserves the endpoint of Symbian gestures, and sends taps over auto-hidden keypad buttons to the game. UNO Free now accepts rapid name entry with its frame-sampled touch profile. Six 10 taps/s runs entered all 36 letters on Retroid, including 30 ms gaps between presses. UNO Free also deals seven cards offline. On Retroid, dragging a green two onto a green eight left six cards in hand and the next player played a green five. [Quick Play verification](checks/2026-12-11-uno-quick-play.md) Fruitaholic reached gameplay on a Nokia 5800. The N95 LCD report [#48](https://github.com/EriArk/JavaEmulator/issues/48) was closed after the reported preset freeze could not be reproduced. [Games, timings and regression checks](checks/2026-12-11-iphone-symbian-touch.md)

## Gamate cartridge services (2026-12-11)

Brick Blaster runs with the built-in BIOS in the local combined tester. On Retroid, the first round accepted input and the score increased to 2. Other cartridges can still request a factory BIOS for additional services. [Gameplay, audio and save checks](checks/2026-12-11-gamate.md)

## RP2040 boot ROM (2026-12-10)

PicoSystem and original Thumby have source-built guest boot ROMs in the local combined tester. Custom ROMs take priority. PicoSystem boots the game UF2 directly. Original Thumby now also includes source-built MicroPython. Alien Invasion and Donut Clicker ran on Retroid without either system-file override. [Firmware and save checks](checks/2026-12-10-thumby-firmware.md) [Retroid acceptance and guest source](checks/2026-12-10-rp2040.md)

## Platform system files (2026-12-10)

System-file setup now opens the selected platform’s installer from populated libraries. On Retroid, the local combined tester used the built-in Gamate bootstrap for XGomoku and X-T-Rex. Brick Blaster required the factory BIOS at this earlier checkpoint. The inventory covers 90 shelves and six planned systems. [Inventory and verification](checks/2026-12-10-system-resources.md)

## Published and tester platform catalogue (2026-12-10)

The README catalogue is checked against published shelf IDs and current tester availability. Replayed the Beta 5 build configs at the tagged revision and checked the combined tester configuration. Public ARM64 has 59 shelves, ARMv7 has two, and the combined tester adds 31 to the ARM64 set. [Inputs and verification commands](RELEASING.md#readme-platform-catalogue)

## Gamepad virtual joysticks (2026-12-10)

The shared Gamepad layout supports a D-pad or left joystick, plus an optional right joystick. Existing games start with their previous layout. The local combined tester was exercised in Real Football and V-Rally 2 on Retroid. [Availability, native axis support and checks](checks/2026-12-10-virtual-sticks.md)

## Android home-screen game shortcuts (2026-12-10)

The source and local combined tester support game shortcuts on Android launchers with pin support. Hold an installed game, choose **More → Add shortcut**, then confirm in the launcher. [Tested titles and availability](checks/2026-12-10-game-shortcuts.md)

## Adobe Flash gameplay speed (2026-12-10)

The local combined tester reached the authored frame rates during World 1-1 in Super Mario Bros. Crossover (60 FPS) and shooting practice in Sierra 7 (24 FPS) on Retroid. The December 5 optimization is already in Beta 5. [Measurements, limits and screenshots](checks/2026-12-05-flash-performance.md#december-10-gameplay-recheck)

## ESPboy and Thumby Color native Formula 1 (2026-12-10)

**ARM64 release history.** Both native board runtimes were missing from [RC 11](checks/2026-12-26-board-runtimes.md). [RC 12 on Retroid](checks/2026-12-30-rc12-retroid.md#board-paths-in-the-same-signed-rc-12) reached a race on each platform.

The local combined ARM64 tester can import the original ESPboy BIN and Thumby Color UF2 on their existing shelves. ESPboy requires a player-supplied silicon ROM. Native board compatibility is experimental. [Retroid checks, audio and flash persistence](checks/2026-12-10-native-boards.md)

## ExEn South Park (2026-12-10)

South Park reaches Kenny Cow Dodge in the public ARM64 configuration on a phone emulator and in the combined tester on Retroid. A saved level resumed after a cold launch on Retroid. A stalled icon decoder now has a three-second deadline. These changes are in source and local candidates. [Device, audio and recovery checks](checks/2026-12-10-exen-south-park.md)

## Library artwork (2026-12-10)

Custom covers and icons were verified in the local combined ARM64 tester on Mophun and Letcool. A system-picked Boulder Dash cover survived a cold launch. The release and shared tester downloads predate this change. [Checks, backup results and screenshot](checks/2026-12-10-library-artwork.md)

## Sailfish OS native Qt Quick games (2026-12-10)

The local combined ARM64 tester runs the original Galaxy Attack HD RPM through level one with touch and game audio. NetHack and 2048 were rechecked on Retroid. The public APK and the downloadable tester have not been updated for this change. [Device checks and screenshot](checks/2026-12-10-sailfish-qt.md)

## PicoPad CircuitPython games (2026-12-10)

Shelf 46 runs DinoRun (Stage/ugame) and Pixel Snake (displayio/asyncio) in the local combined ARM64 tester. Both reporter ZIPs were matched to upstream and played on Retroid. Portable Stage games can be assigned to PicoPad at import. The source update is unreleased. [Runtime scope, checks and screenshots](checks/2026-12-10-picopad-circuitpython.md)

## Mythroad Adventure Island (2026-12-10)

The local combined Retroid tester runs Adventure Island through level one with movement and music, including after exiting and reopening the game. The core fixes cover legacy object cleanup and bitmap font selection. [Retroid capture and verification](checks/2026-12-10-mythroad-adventure-island.md)

## J-SKY Kitty Tennis (2026-12-10)

The combined Retroid tester runs the reported Kitty Tennis JAR through opponent selection and a rally. The public ARM64 candidate retains the J-PHONE classes after shrinking. These changes await distribution. [Game, sound and compatibility checks](checks/2026-12-10-jsky-kitty.md)

## Zune HD touch, text and Notes (2026-12-10)

The combined Retroid tester accepts repeated shots in Alien Blasting, displays the Retro Racing menu with proper glyph spacing and opens saved notes in Notes v1.2. These changes are awaiting distribution. [Game captures and verification](checks/2026-12-10-zune.md)

## ExEn and library compatibility (2026-12-10)

South Park reaches Kenny Cow Dodge on the combined Retroid tester. The source also fixes artwork selection across platforms and System Files orientation. The public ARM64 candidate contains all 59 expected shelf images. Galaxy Attack HD now identifies its native Sailfish Qt Quick requirement during import. These changes are awaiting distribution. [Build and device checks](checks/2026-12-10-compatibility.md)

## BlackBerry 3D performance and native Formula 1 files (2026-12-05)

The refreshed Beta 5 public ARM64 and combined tester accelerate common BlackBerry COD operations used by Need for Speed SHIFT. The ESPboy and Thumby Color libraries explain their supported game formats when importing board firmware. The Gamebuino META edition runs on Retroid in the combined tester. Native Formula 1 firmware reached the racing display on separate desktop hardware probes. [Compared scenes, firmware formats and availability](checks/2026-12-05-formula-shift.md)

## Flash presentation (2026-12-05)

The refreshed Beta 5 public ARM64 and combined tester APKs reduce frame-copy time on Retroid, label presented and authored FPS separately, and retry desktop Flash on a second GL backend after a wgpu panic. [Compared games, devices and timings](checks/2026-12-05-flash-performance.md)

## ExEn compatibility (2026-12-05)

Pikubi 2 Rainbow Attack reaches interactive gameplay in the refreshed Beta 5 ARM64 release and combined tester. The Retroid resumed the level after a cold state load. [Device checks and screenshots](checks/2026-12-05-exen-pikubi.md)

## ExEn audio (2026-12-05)

The Beta 5 ARM64 hotfix corrects interrupted melodies, retries audio output after errors and raises ExEn’s output by 6 dB. Crazy Cobra and Nightmare Buster produced audio on Retroid and in the signed public build on an Android phone emulator. On December 10 the verified Banjo-Kazooie T01.00.09 edition reached its first mission reward without requesting a melody in 1,200 host VM ticks. The three reported copies still lack identifying hashes. [Games, measurements and save checks](checks/2026-12-05-exen-audio.md)

## Maintainer test builds (2026-12-04)

Linux test APKs use per-run scratch on the Data checkout. An ARMv7 server build and a combined ARM64 tester packaging run retained their APKs and evidence and removed their scratch directories. Failure and cancellation checks also passed. [Cleanup results](checks/2026-12-04-apk-workspaces.md)

## 0.9.0 Beta 5 (2026-12-04)

Build 338 enables 59 shelves in public ARM64, two in public ARMv7 and 90 in the combined ARM64 tester. Six of 96 roadmap platforms remain. The tester's Windows Phone 7 XNA runtime reached the first mission of 2150 A.D. on Retroid. Native Windows Phone 8 remains a separate compatibility investigation. [Public downloads](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.5) · [Release and distribution checks](releases/v0.9.0-beta.5-checks.md) · [Release scope](releases/v0.9.0-beta.5.md) · [Windows Phone checks](checks/2026-12-04-winphone8.md) · [Coleco cabinet](checks/2026-12-04-coleco.md)

The [portrait gallery recording](../screenshots/releases/v0.9.0-beta.5/platform-library-90.mp4) scrolls through all 90 tester platforms in launcher order, from Java ME to Microsoft Zune HD. It was captured in a 1080 × 1920 portrait layout on the Retroid Pocket Classic with empty platforms visible.

The Game & Watch restart hotfix was checked on the Retroid with four Donkey Kong (Coleco) sessions in the same process. Its original installed cabinet digest was preserved. [Device and host checks](checks/2026-12-04-coleco.md#reopening-an-installed-cabinet)

## Native Windows Phone 8 (2026-12-04)

On Linux, the original Reaper XAP reached its menu and responded to Start. Bloons TD 5 and reVC entered their XAML startup paths and stopped before presenting a frame. The supplied 2150 A.D. XNA package reached the first mining mission in standalone WPR on a virtual Android phone. Native Windows Phone 8 still awaits Android library integration. [Package checks and engine changes](checks/2026-12-04-winphone8.md)

## OpenPandora host check (2026-12-04)

The original Raptor PND reached a flight scene with game audio on a Linux PC. A guest SDL change restored the game's 256-color palette. Android integration and device checks remain open. The private launcher has **90 of 96** named roadmap platforms after counting three implemented former candidates in the plan. [Host capture and supplied files](checks/2026-12-04-openpandora.md) · [Roadmap reconciliation](PLATFORM_ISSUES.md)

## Palm OS recovery, BlackBerry SHIFT and BREW racing (2026-12-04)

The private ARM64 tester can reset an individual Palm OS session to recover from a frozen or unreadable checkpoint. The BlackBerry interpreter now supports the 3D renderer and accelerometer worker used by both supplied editions of Need for Speed SHIFT. Mario Andretti Racing 3D v342 reached Greenhill on Retroid with the Swerve extension installed. [Verification and availability](checks/2026-12-04-shift-palm.md)

## iPod Click Wheel (2026-12-04)

The standalone Mini Golf port started on Retroid and diagnosed missing and damaged game data. Gameplay and AbyssME integration await an original matching game package. [Device and host checks](checks/2026-12-04-ipod-click-wheel.md)

## Microsoft Zune HD (2026-12-04)

The private combined ARM64 tester reached **90 platforms**. Shelf 90 imports Zune HD XNA homebrew. XNA Pong runs on the Retroid in landscape, 2048 responds to swipes and Drum Machine produces recorded audio. The tester retains seven Zune packages. During a Pong rally the shared counter displayed 17–18 FPS. [Games, saves, controls and device evidence](checks/2026-12-04-zune.md)

## TI-Nspire document games (2026-12-04)

The preceding private combined ARM64 tester had **89 of 93 planned platforms**. Shelf 89 imports TI-Nspire game documents and supports the CX II CAS calculator with its own OS, per-game NAND, automatic resume, keypad and directional controller mapping. The Retroid ran 2048, Classical Snake, Color Tetris, Minesweeper and Flappy Bird. Nspire Reversi reaches its title and reports an unavailable Lua graphics method when entering player selection. [Game screens, firmware and device checks](checks/2026-12-04-nspire.md#cx-ii-cas-document-games)

## Motorola MotoMAGX (2026-12-04)

The preceding private ARM64 tester had **88 of 93 planned platforms**. The MotoMAGX shelf imports MGX and PEP games, extracts their icons and uses each title's handset key bindings when supplied. [Packages, device checks and limits](checks/2026-12-04-motomagx.md).

## Motorola MotoEZX (2026-12-04)

The preceding private ARM64 Retroid build had **87 of 93 planned platforms, with six remaining**. The new shelf imports native Motorola games from MPKG, PKG and ZIP, reads their original icons, and supports the stylus and remappable handset controls. [Game checks and limitations](checks/2026-12-04-motoezx.md)

## Casio Prizm / fx-CG (2026-12-04)

The Prizm checkpoint brought the private ARM64 Retroid build to 86 platforms. Five original color add-ins reached a board, puzzle or level selector. The new shelf imports G3A files and companion data, extracts color icons and keeps calculator saves per game. [Retroid results and screenshots](checks/2026-12-04-casio-prizm.md)

## Casio fx-9860G (2026-12-04)

The monochrome Casio checkpoint brought the private ARM64 Retroid build to 85 platforms. Its monochrome calculator shelf accepts G1A files. Seven native add-ins reached a game or interactive demo screen. Laser Logic loads its levels from the companion file in a ZIP. Pong displayed the shared FPS overlay and the Tone utility produced a measured 440 Hz signal. [Games, input, storage and device checks](checks/2026-12-04-casio-fx9860g.md)

## Adobe Flash (2026-12-04)

The Adobe Flash checkpoint brought the private Retroid build to 84 platforms. Adobe Flash shares one offline player and save store with Flash Lite. FlyGuy reached flight with the D-pad. Canabalt reached a rooftop run with audio using the desktop WebGL renderer. [Game checks and screenshots](checks/2026-12-04-adobe-flash.md)

## Tiny Arcade (2026-12-04)

Tiny Arcade brought the private Retroid build to 83 platforms. CutieCritters and Flappy Birdz reached gameplay. Six original SD games remain installed. The new shelf includes original menu artwork, the cabinet’s two buttons, controller profiles, sound, offline history, a frame counter and writable game cards. [Retroid checks and screenshots](checks/2026-12-04-tinyarcade.md)

## Gamebuino META (2026-12-04)

Gamebuino META brought the private build to 82 shelves. The META shelf imports native games and their SD files. Gruniożerca reached gameplay with touch and controller input, produced audio and wrote a high score. Four more author-distributed games opened on Retroid. [Game checks and screenshots](checks/2026-12-04-gamebuino-meta.md)

## BlackBerry 10 WebWorks (2026-12-04)

BlackBerry 10 brought the private Retroid build to 81 platforms. Yasminoku imported from the author’s original BAR, accepted touch input and restored a move across a cold launch. A separate diagnostic exercised controller input, remapping, audio and the frame counter. Native QNX gameplay remains open. [Retroid checks and screenshot](checks/2026-12-04-bb10.md)

## RockIt Twist firmware research (2026-12-04)

The six US firmware packages passed integrity checks. An independent host probe exercised four original ARM reset vectors. Gameplay needs the installed game bundle. [Checks and required files](checks/2026-12-04-rockit-twist.md)

## BREW and BlackBerry startup fixes (2026-12-04)

Mario Andretti Racing 3D v342 reaches Quick Race on the updated Retroid tester with a Swerve module supplied by another installed BREW game. Mega Man Rush Marine for BlackBerry reaches Dr. Light’s laboratory in a minified ARM64 build on an Android emulator. These fixes are unreleased. [Reproduction and checks](checks/2026-12-04-andretti-blackberry.md)

## Leapster Explorer (2026-12-04)

Explorer brought the private ARM64 Retroid build to 80 platforms. The original Explorer runs the bundled Pet Pad through the shared Flash runtime, with touch, controller mappings, persistent game data and a factory firmware importer. [Retroid checks](checks/2026-12-04-leapster-explorer.md) · [Platform queue](PLATFORM_ISSUES.md)

## LeapFrog Didj (2026-12-04)

The Didj build brought the private Retroid catalog to 79 platforms. JetPack Heroes reached its first level with working input and PCM output. Didj imports player-supplied system packages and game art and uses the shared controller profiles and library backup. [Retroid checks](checks/2026-12-04-didj.md) · [Platform queue](PLATFORM_ISSUES.md)

## Sharp Zaurus (2026-12-04)

The SL-C3000 shelf installs native Qtopia games, shares imported system files across the library, and saves each game’s RAM, NAND and disk. Same and zTappy reached interactive game boards. [Device checks](checks/2026-12-04-zaurus.md) · [Platform queue](PLATFORM_ISSUES.md)

## First-generation TI-Nspire CX probe (2026-12-04)

Firebird ran an ARM diagnostic on Retroid. The first-generation CX system update, Boot2, writable flash and five native game files are ready for private testing. The first-generation Boot1 reset ROM is still needed to verify those native games. [Evidence and inputs](checks/2026-12-04-nspire.md)

## Wenquxing NC1020 (2026-12-04)

Wenquxing was the 77th shelf in the private combined build. Native flash images open the dictionary with their installed applications. The player supplies the shared ROM once. Golden Heroes reached its playable map. [Game and device checks](checks/2026-12-04-wqx.md) · [Platform queue](PLATFORM_ISSUES.md)

## BBK A-Series (2026-12-03)

Shelf 76 is in the private development build on the Retroid. It accepts native GAM games, installs firmware by model and uses the shared controller and display settings. Five game images produced changing frames on the host. Guest audio remains silent. The separate Wenquxing NC1020 probe reached the dictionary menus. [Game checks and limitations](checks/2026-12-03-bbk-wqx.md)

## 0.9.0 Beta 4 (2026-12-03)

Build 337 includes the December 3 Palm OS, BlackBerry, BREW, Symbian, Java ME and Letcool changes described below. Public ARM64 includes 50 platforms and public ARMv7 includes Java ME and Mophun. The 75-platform tester updated in place on Retroid and is available on the existing Nextcloud share. [Release notes and game checks](releases/v0.9.0-beta.4.md) · [Build and distribution verification](releases/v0.9.0-beta.4-checks.md)

## 0.9.0 Beta 3 (2026-12-02)

Build 336 ships on Android 10 and newer. Public ARM64 includes 50 platforms, with fixes to the early iPhone OS runtime and N-Gage 2.0. Public ARMv7 includes Java ME and Mophun. Both editions support writable shared storage and separate libraries on registered microSD cards. The 75-platform tester uses the existing Retroid application ID and the same read-only Nextcloud share. [Public release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.3) · [Build and distribution checks](releases/v0.9.0-beta.3-checks.md)

## Palm OS control panel (2026-12-03)

The private Retroid build includes a switchable Palm panel with working Graffiti input on the m515, keyboard shortcuts and model-specific navigation. Verified scrolling on both the m515 and Tungsten E2. [Device checks and screenshots](checks/2026-11-21-palm.md#palm-control-panel)

Games now default to a bottom panel with four numbered application buttons, navigation and keyboard access. Verified its portrait layout on Space Trader and Bejeweled. [Portrait checks and screenshots](checks/2026-11-21-palm.md#palm-game-buttons)

## Palm OS keyboard input (2026-12-03)

The private Retroid build accepts Android keyboard input in Palm OS fields. Verified Memo Pad on the m515 and the Owner field on the Tungsten E2 with the on-screen IME and injected hardware key events. [Input checks](checks/2026-11-21-palm.md#android-keyboard-input)

## Mega Man Rush Marine on BREW and BlackBerry (2026-12-03)

The private Retroid build selects the native handset resolution and sprite background for Rush Marine 1.0.7 and 1.1.11. Both editions reached the first playable stage. [Rendering and update checks](checks/2026-11-29-brew.md#december-3-mega-man-rush-marine)

The submitted BREW 1.0.7 ZIP with an opaque manifest reached the sea stage on Retroid. Reporting the emulated handset’s normal audio mode enables the original game music. The BlackBerry Storm 3.0.0 ZIP now runs its native touchscreen UI, introduction and playable Pandora’s Coast stage on Retroid with recorded audio. [BREW package and device results](checks/2026-11-29-brew.md#rush-marine-handset-audio-mode) · [BlackBerry gameplay and capture](checks/2026-11-29-blackberry.md#native-storm-gameplay)

The Storm version now exits cleanly to the library. An assisted host check restored the first completion flag and stage map after restart. The BREW handset build retained its game-written progress file on Retroid. An extended Storm host run also reported a repaint exception. [Storm exit and progress](checks/2026-11-29-blackberry.md#rush-marine-exit-and-progress) · [BREW cold launch](checks/2026-11-29-brew.md#rush-marine-progress-after-a-cold-launch)

On Retroid the original Storm COD entered Fang Island. The intermittent index 3 failure remains open. The private build now reports the original guest routine when a cleanup handler rethrows an exception. [Fang Island checks](checks/2026-11-29-blackberry.md#fang-island-and-guest-exception-reporting)

## Symbian guest screen checks (2026-12-03)

The private Retroid build now gives Avkon applications the selected firmware layout. On the Nokia N95, the landscape edition of Frozen Bubble shows both edges of the board and 3D Minigolf shows the entire first hole with both softkeys at 320 × 240. On the Nokia 5800, Fruitaholic accepted touch input and opened its board at 640 × 360. On the first tee in 3D Minigolf, both modes show the same course landmarks with a different shape. [First-tee comparison](checks/2026-12-03-symbian-gameplay-geometry.md#3d-minigolf-camera-comparison)

The portrait edition of Frozen Bubble still needs Original for its complete playfield. [Guest windows, screenshots and restart checks](checks/2026-12-03-symbian-gameplay-geometry.md#fix-and-device-verification)

On the N95, Frozen Bubble accepted shots after both LCD preset changes, and the Age of Empires III N-Gage trial reached its first mission after a cold launch from the library. The original title from #48 remains unidentified. [Cold launches and LCD checks](checks/2026-12-02-ngage-cold-launch.md#december-3-cold-launches-on-n95)

Xump for Symbian now starts on the N95 from the publisher’s original SISX. On Retroid the character moved across the first board and fell when steered off the path. The tested edition remains silent. [Startup fixes, screenshot and sound findings](checks/2026-12-03-symbian-xump.md)

## Java ME touch-game profiles (2026-12-03)

Phineas y Ferb and Wonder Zoo accepted touch input on the Retroid at their automatically selected resolutions. Rechecking both editions retained their manually selected sizes in isolated profiles. This verification used the existing private build. [Edition details and test results](checks/2026-10-15-source-hints.md#december-3-touch-game-checks)

## Treasure Towers (2026-12-03, Beta 4)

A fresh W810 import selects 176 × 220 from the game’s packed artwork. The in-game Screen mode controls the direction of movement independently of Android orientation. The NumPad touch mapping worked in both orientations on Retroid. Existing per-game settings are preserved. [Test and player instructions](checks/2026-10-28-touch-gamepad-mapping.md#december-3-treasure-towers)

## Early iPhone OS compatibility (2026-12-02, Beta 3)

The Android ARM64 engine implements the missing APIs reported in #128, #130–134 and #140. The private Retroid build ran the guest regression fixture, reached the first levels in Aeon Racer, Dinosaur Slayer and Pac-Man Remix, recorded Pac-Man audio and started the 3D course tutorial in Ernie Els Golf 2008. [Per-game results and remaining blockers](checks/2026-12-02-iphone-compatibility.md)

A follow-up private build runs Adventures of Veronica Wright 3.0.1 through its intro to the farmhouse scale puzzle. Landscape layout, touch navigation and Android playback capture were checked on Retroid. [Build and device evidence](checks/2026-12-02-veronica.md)

Duck Hunt Crazy 1.6 reaches Round 1 with its full landscape menu, touch firing and audio on Retroid. The original Potty Racers 1.8 now opens its offline promotional carousel. The transition to gameplay remains unresolved. [Compatibility matrix and private build](checks/2026-12-02-iphone-batch.md)

The December 4 private build follows runtime iPhone orientation requests even when the IPA omits orientation metadata. Duck Hunt Crazy kept the full menu and working touch input across Android rotations. [Retroid measurements and screenshots](checks/2026-12-04-iphone-rotation.md)

## Removable library cards (2026-12-02, Beta 3)

Each registered card can keep a separate catalogue, saves and virtual phones. Swapping cards can reopen the mounted library automatically. The original library remains available when separate card storage was set up. [Setup and verification](checks/2026-12-02-card-swap.md)

## Library storage locations (2026-12-02, Beta 3)

Settings offers file-manager-visible library folders and hides removable destinations that fail the actual file operations needed by game engines. The private Retroid build passed round trips on both internal storage and microSD. Custom folders require verified filesystem access in addition to Android's directory grant. [Checks and limits](checks/2026-12-02-library-destinations.md)

## N-Gage 2.0 launch recovery (2026-12-02, Beta 3)

A failed direct launch can leave a display worker running after the game has stopped. The private Retroid build can reopen the Nokia launcher on the same virtual phone. Asphalt 3 reached a race after LCD preset changes. The reporter’s exact game remains unidentified. [N95 device check](checks/2026-12-02-ngage-cold-launch.md)

## Java ME Ghost Recon 2 startup (2026-12-02)

The reported 128×160 edition reached its sound prompt on 12 cold Retroid launches and six launches of the public build on a phone emulator. Mission 1 responded to directional input on Retroid. [Device checks](checks/2026-12-02-ghost-recon-startup.md)

## N-Gage 2.0 uninstall (2026-12-02, Beta 3)

The game's removal review opens the N-Gage manager on the selected phone. After the guest deletes the title, AbyssME verifies removal before updating its shelf. Age of Empires III and Asphalt 3 were exercised on disposable phones on Retroid, including Nokia 5320. Brothers in Arms 1.2.3 reproduced the reported error with the old core on the 5320. The private build then removed the game and its saves, kept Age of Empires III playable and accepted the same Brothers in Arms package again. The private Retroid build includes the change. [Workflow and device results](checks/2026-12-02-ngage-platform-uninstall.md) · [Bug queue](checks/2026-12-02-platform-bug-triage.md)

## 0.9.0 Beta 2 (2026-12-01)

The [published ARM64 release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.2) includes 50 of the 75 tester platforms, an increase of 23 over Beta 1. Build 329 added Mythroad and Apple Newton. Build 330 adds GVM / GNEX with user-installed Kingston firmware. Build 331 fixes Bejeweled Twist loading on Zeebo and Dirk Dagger removal on Symbian. Build 332 adds J2ME Loader 1.9.1 ZIP migration and fixes the hidden keypad viewport. Build 333 adds reusable Legacy keypads and independent placement, width, height and visibility for individual platform controls. Build 334 adds a glyph-only Minimal style to the touch layouts and compact toolbar. Build 335 adds an optional toolbar docked above gameplay and a new handheld-and-phone launcher icon. ARMv7 includes Java ME and Mophun. The [audit](checks/2026-12-01-public-platform-audit.md) identifies the component and remaining work for each of the other 25 platforms. See the [release notes](releases/v0.9.0-beta.2.md) and [verification record](releases/v0.9.0-beta.2-checks.md).

The private ARM64 tester also uses build 335. All 75 shelves are enabled. The Retroid received an in-place update and the existing read-only Nextcloud share serves the verified APK. [Tester checks](releases/v0.9.0-beta.2-checks.md#public-and-private-build-335) · [Watch the 66-second tour recorded on Retroid Pocket Classic](../screenshots/releases/v0.9.0-beta.2/retroid-pocket-classic-tour.mp4)

## 0.9.0 Beta 1 (2026-12-01)

The renumbered release supersedes the withdrawn 0.8.0 Beta 2 listing. The public ARM64 edition includes 27 shelves and ARMv7 includes two. The private 75-shelf tester updated the existing Retroid installation and was delivered to the owner through Nextcloud. The portrait tour is available in the repository. [Release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.1) · [Tour and verification](releases/v0.9.0-beta.1-checks.md)

## 0.8.0 Beta 2 and separate tester build (2026-12-01)

The public ARM64 edition includes 27 shelves. Playdate requires a separately installed CrankLab companion, Tizen Mobile runs web widgets and LavaX runs LAV and PAC games. The public ARMv7 edition has two shelves. The separate 75-shelf tester APK uses the existing private test identity and was installed over the Retroid's previous build. [Public release](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.1) · [Build and installation checks](releases/v0.8.0-beta.2-checks.md)

## Platform history gallery (2026-12-01)

The combined build has 75 shelves and 74 offline exhibits in eight languages. Long-press a device to read its history and inspect its sources. LavaX has a game shelf while provenance for its article is being checked. [Editorial verification and phone screenshots](checks/2026-12-01-platform-history.md)

## LavaX (2026-11-30, private ARM64 integration)

The Wenquxing LavaX game shelf imports LAV programs, PAC packages and game ZIPs with resources. Tetris, BomberMan, Strategy One and Ninja were exercised on the Retroid. The runtime includes per-game file storage, checkpoints and a synthesized guest beep. The private launcher now has 75 shelves. The [owner’s EN/RU history](../archive/platform-history/EDITORIAL_AUDIT_AND_EXPANSION_2026-11-30.md#2-lavax--lavax) is available. Gallery publication awaits historical verification of the runtime’s origin, developer and chronology. [Device results](checks/2026-11-30-lavax.md)

## Letcool N350JP (2026-11-30, private ARM64 integration)

The Letcool shelf imports native NGame BINs and single-game ZIPs, reads embedded game art and supports an optional instrument bank. GoBang accepted moves, played sound and restored its board after a new core process started on Retroid. This was the first shelf from the Rdx expansion, alongside 73 shelves from the original 84. [Original integration](checks/2026-11-30-spmp8000.md)

**December 3, unreleased fix.** The original xrick ZIP reaches the first cavern on the private Retroid build with sound, gamepad input, 640 × 400 video and checkpoint restore after restart. [Device and regression results](checks/2026-11-30-spmp8000.md#december-3-fix-and-android-gameplay)

TGEmu r163 now opens its cartridge browser on the private Retroid build. SHMUP reaches gameplay and restores after a cold launch. [TGEmu results](checks/2026-11-30-spmp8000.md#december-3-tgemu-r163)

## Samsung bada native package recognition (2026-11-30, private combined ARM64 build)

The Wave shelf accepts ZIP-based OAP files and distinguishes native ARM packages from playable Marmalade games. BadaDoom entered the game thread in two standalone Badanaut builds on Retroid, then stopped before rendering. The original HLE author and Badanaut maintainer have been asked for reuse permission. [Device results](checks/2026-11-30-badanaut.md)

## In-Fusio ExEn (2026-11-30, private combined ARM64 build)

Crazy Cobra reached level 001 on Retroid, with the snake, obstacles, guest melodies and shared FPS display. The library imports original EXN gamelets and their icons, installs the simulator data, and includes game state in backups. This brings the private launcher to **73 of 84** planned systems and profiles. [Gameplay, sound and cold restore](checks/2026-11-30-exen.md)

## Coolbar / CBE (2026-11-30, private combined ARM64 build)

The Coolbar shelf brings the private build to **72 of 84** planned platforms. Doodle Jump reached gameplay with captured Android audio and a cold state restore. Whac-a-Mole restored its timed field. The common host follows the guest LCD size, and the library imports raw CBE applications and ZIP bundles with companion data. [Retroid tests and screenshots](checks/2026-11-30-coolbar.md)

## Mythroad / Sky-Mobi MRP (2026-11-30, private combined ARM64 build)

The Mythroad build reached **71 of 84** shelves from the pre-expansion plan. Reversi accepts keypad and direct touch input and reloads a saved position. 雷电1941 reaches flight with its companion plug-ins and produces recorded Android audio. Raw packages and game ZIPs use the shared library, remapping, FPS and backup facilities. [Retroid checks](checks/2026-11-30-mythroad.md)

## SnowFish / STEP (2026-11-30, private combined ARM64 build)

The SnowFish build reached **70 of 84** shelves from the pre-expansion plan. SnowFish imports native APP and ZIP games without a BIOS. A service-call fix lets 跳跃涂鸦2 reach its playable level with sound, on-screen controls, controller remapping and per-game state restore on Retroid. The game includes its original activation prompt. [Device checks and captures](checks/2026-11-30-snowfish.md#installed-android-library)

## Pimoroni PicoSystem (2026-11-30, private combined ARM64 build)

The device results below use DERP. The [December 26 replacement](checks/2026-12-26-board-runtimes.md#picosystem-replacement) has desktop checks only.

PicoSystem imports UF2 and single-game ZIPs. The December 10 local tester includes a guest boot ROM and also accepts a separately installed override. Invader restored its high score and produced Android audio, Match 3 reached the board and PiKart reached its first race. PiKart remains slow. [In-app tests and captures](checks/2026-11-30-picosystem.md#private-android-shelf)

## TTPCom WGE (2026-11-30, historical research)

TTPCom’s archived catalog identifies 19 games. Toshiba and Panasonic document retail handset editions. The original SDK installer and a handset game binary are still needed to establish the loader format and test execution. [Vendor records and fixture search](checks/2026-11-30-wge.md)

## Danger Hiptop / Sidekick (2026-11-30, private combined ARM64 build)

Shelf 68 imports original handset BNDLs and simulator JARs. The separately installed system pack includes shared SDK maps. LED Football reached a tackle with audible output and Predictoball responded to its virtual trackball. Train opened its timetable. The shared game screen supplies controller mapping, touch controls, graphics settings and a guest-frame FPS counter. The installed packages, data and settings passed isolated backup/restore. Availability is limited to the private combined build and the source adapter. [Inputs and device checks](checks/2026-11-30-hiptop.md#private-android-shelf)

## Samsung bada on Retroid (2026-11-30, private combined ARM64 build)

Shelf 67 imports original Marmalade games from ZIP and RAR with their titles and artwork. Farm Frenzy 2, Battle Frogging II and Slam Dunk Basketball launch in the shared AbyssME game screen. The runtime supports direct touch, controller touch zones and per-game storage. The shared HUD counts completed guest frames. General native OSP games remain open. [Device results and build inputs](checks/2026-11-30-bada.md)

## Windows Phone 7 XNA (2026-11-30, private combined Retroid build)

The Windows Phone 7 shelf brings the combined build to **66 of the 84 planned systems and profiles**. Astro Flare imports from its original XAP, with artwork, play history, shared FPS and controller touch zones. On Retroid it reached combat with captured audio, and its auto-fire setting survived a cold launch. Moto Trial Racer opened Level 1 with sound after fixing sensor initialization and touch polling. Both titles passed the backup and restore check. The runner is embedded in the same APK. Silverlight and native WP8.1 remain standalone research. [Integration and device checks](checks/2026-11-30-winphone.md)

## BlackBerry 10 feasibility (2026-11-30, standalone checks)

The original native-game probe preceded the [WebWorks integration](checks/2026-12-04-bb10.md). OpenTyrian requires an unavailable QNX ARM loader. X2048’s original web board reached score 12 on Retroid with a small Cascades message adapter. [Platform count](PLATFORM_ISSUES.md) · [BB10 checks and capture](checks/2026-11-30-bb10.md)

## Tizen Mobile native package check (2026-11-30, isolated Retroid guest)

Tizen 2.2 installed the original ScummVM ARM package and launched its 720 × 1280 OSP window. The guest graphics library provided empty OpenGL ES drawing functions, and the process faulted before Beneath a Steel Sky reached gameplay. The Tizen shelf supports web widgets. Native TPKs remain research-only. [Package, device trace and outstanding checks](checks/2026-11-30-tizen-native.md)

## Palm webOS native games on Retroid (2026-11-30, private combined ARM64 build)

The existing Palm webOS shelf launches native ARM software SDL games alongside web games. Commander Keen reached the first episode’s world map, produced audio and restored its position after a cold launch. [Device checks and screenshots](checks/2026-11-30-webos-pdk.md)

## Sailfish OS on Retroid (2026-11-30, private combined ARM64 build)

Shelf 65 imports original game RPMs. NetHack reached its dungeon through the ARM hard-float terminal guest. The Sailfish edition of 2048 ran from its bundled web assets and preserved its board after reimport. General native Qt/Silica support remains open. [Device checks and screenshots](checks/2026-11-30-sailfish.md)

## Maemo 5 and MeeGo Harmattan on Retroid (2026-11-30, private combined ARM64 build)

Shelves 63 and 64 import native Debian games. Alien Blaster reached playable flight with recorded audio on the N900 profile. A Quest Too Far entered its dungeon and restored a checkpoint after a cold restart on the N9 profile. Both currently target software SDL 1.2 games. [Device checks and screenshots](checks/2026-11-30-linux-phones.md)

## Nokia 9000i / 9110 Communicator on Retroid (2026-11-30, private combined ARM64 build)

Shelf 62 runs Nokia GEOS applications from their own game cards. SAME reached a score of 9 on the 9000i system, and Geo Raycast rendered its maze and map on the 9110 system. A note written on the 9000i survived a cold restart. [Device checks and screenshots](checks/2026-11-30-communicator.md)

## Siemens CX70 on Retroid (2026-11-30, private combined ARM64 build)

Shelf 61 imports Siemens phone images. Siemens 3D Rally reached the track with steering, pause, captured audio and the shared FPS overlay. Game settings survived a cold restart and the phone restored from a library backup. The native host was checked with the CX70 v56. [Device checks and screenshots](checks/2026-11-30-siemens.md)

## Siemens CX70 and Motorola P2K feasibility (2026-11-29)

Siemens 3D Rally reached a race with steering, pause and measured game audio on Retroid in the upstream firmware emulator. The installed Android WebView lacks the Memory64 support required by its browser engine. This standalone result preceded the native CX70 integration above. Motorola P2K is deferred after inspecting original Spout and 2048 executables. P2K remains deferred. [CX70 device checks](checks/2026-11-29-siemens.md) · [Motorola package checks](checks/2026-11-29-p2k.md)

## BlackBerry OS 4–7 on Retroid (2026-11-29, private combined ARM64 build)

Shelf 60 imports COD games and ZIPs of sibling modules. Arkanoid DX reached round one and scored 100 points on Retroid. Assassin’s Creed II reached playable Venice. Game audio, the shared FPS overlay, persistent records and an isolated library backup were checked. Castlevania’s ordinary MIDP JAR runs through Java ME. Native BlackBerry UI applications and title-specific compatibility remain open. [Device checks and screenshots](checks/2026-11-29-blackberry.md)

## GVM / GNEX on Retroid (2026-11-29, private combined ARM64 build)

Shelf 59 imports SGS games and collections. Push Stone reached a playable puzzle, Zola reached a fight, and Chase produced game audio. A diagnostic verified persistent game storage across a cold restart. Four games remain installed on Retroid. [Device checks and screenshots](checks/2026-11-29-gnex.md)

## Caanoo on Retroid (2026-11-29, private combined ARM64 build)

Shelf 58 imports the Caanoo edition of Xump and runs level 01 with stereo sound. Tested the touch deck, Android controller input, guest stylus coordinates, a cold checkpoint restore and an isolated library backup. The prior games and saves survived the in-place update. [Results and screenshots](checks/2026-11-29-caanoo.md)

## GP2X Wiz on Retroid (2026-11-29, private combined ARM64 build)

Shelf 57 runs the Wiz versions of Xump and The Cheap Game Show: Car. Xump reached level 01 with captured stereo sound and a cold checkpoint restore. Car reached 3,860 points. Both games restored in an isolated library backup. [Retroid screenshots and checks](checks/2026-11-29-wiz.md)

## Original GP2X on Retroid (2026-11-29, private combined ARM64 build)

Shelf 56 imports original GP2X game archives without a BIOS. Retroguru’s Xump reached level 01 with recorded stereo audio on the Retroid Pocket Classic. The touch deck and injected controller events operated the game. Its checkpoint restored after an in-place update and cold launch. [Device evidence](checks/2026-11-29-gp2x.md)

## Zeebo on Retroid (2026-11-29, private combined ARM64 build)

Shelf 55 imports console games with their companion files. Galaxy on Fire reached playable flight with Android audio, the numbered Zeebo touch deck and injected controller input. A flight checkpoint restored after an in-place update, and a library backup restored in isolation. [Device results](checks/2026-11-29-zeebo.md)

On December 1 the updated console bridge passed the Bejeweled Twist loading regression on Retroid. Classic mode accepted gamepad input, played audio and restored the board after a cold start. Galaxy on Fire restored its flight checkpoint. The public ARM64 APK and private tester include the correction in Beta 2 build 331. [Issue #154 device check](checks/2026-11-29-zeebo.md#bejeweled-twist-loading-regression-december-1)

## Qualcomm BREW phones (2026-11-29, private combined ARM64 build)

Shelf 54 imported all 103 games in the supplied ZIP and RAR collection on Retroid. It keeps each applet with its resources and uses the shared phone keypad, controller profiles and game settings. Pac-Man reached play with a black maze and captured game audio. Its 70-point checkpoint restored after a cold launch on Retroid. Asteroids reached the asteroid field. [On-device checks](checks/2026-11-29-brew.md)

## Leapster 2 on Retroid (2026-11-29, private combined build)

The Leapster shelf can run the same cartridge on either generation. Cosmic Math accepted stylus input, ran the asteroid activity and restored its checkpoint after a cold launch on Leapster 2. Console selection is saved per game. Three second-generation firmware revisions produced video and audio in on-device core checks. [Device results and screenshots](checks/2026-11-29-leapster2.md)

## Original LeapFrog Leapster on Retroid (2026-11-29, private combined build)

Shelf 53 runs Cars and Cosmic Math with audio on the Retroid. The stylus setup is shared across games, and each cartridge has its own saves. Both checkpoints restored after an in-place update. The device check covered touch controls, injected controller input and the shared FPS display. [Media and Retroid evidence](checks/2026-11-29-leapster.md)

## V.Smile Pocket on Retroid (2026-11-29, private combined build)

The 52nd platform shelf imports V.Smile firmware and cartridges. Dora’s Fix-It Adventure (USA) reached Number River on the Retroid with captured audio, touch controls and controller input. Loading a checkpoint after reopening the game returned to the activity map. The shelf counts Dora as one game alongside its separate firmware card. [Retroid evidence](checks/2026-11-29-vsmile.md)

## KDDI EZplus on Retroid (2026-11-29, private combined build)

The EZplus shelf imports KJX packages and uses the shared controls and game settings. Four games reached play on Retroid. NS-SHAFT now produces recorded QCELP effects. Uribo3 needs the J-Blend M3D renderer. The APK parsed all 306 KJX packages supplied for the check. [Device evidence](checks/2026-11-29-ezplus.md)

## DoJa shooters and Star i-appli on Retroid (2026-11-29, private combined build)

The December 4 private build runs Futari Tennis through a serve and opens Zuma Quick for GREE through its connection prompt. A playable Zuma round still requires a working game service. [Results and screenshots](checks/2026-12-04-doja-games.md)

The supplied yaku, thshot and tohoSINMA JAM/JAR pairs reached gameplay on the DoJa shelf with captured Android audio. Their checks cover new 2D drawing operations, textured primitives and sampled effects. Shelf 50 separately runs the publisher's Star FullApp edition of Treasure Getter with shared controls, platform history and isolated scratchpad storage. MiniApps and broader Star compatibility remain open. [Device evidence](checks/2026-11-29-i-appli.md)

## Tapwave Zodiac on Retroid (2026-11-29, private combined build)

Shelf 49 runs Tapwave Native Applications and imports the original Zodiac 1.1 update ZIP. Spout responded to virtual controls and an injected controller button on Retroid. Thruster loaded its SD assets, entered gameplay, and produced recorded Android audio. The supplied Warfare Incorporated distribution uses a Palm OS 5 application. It ran through the existing Tungsten E2 host and reached its playable demo campaign. [Device checks and screenshots](checks/2026-11-29-zodiac.md)

## Apple Newton on Retroid (2026-11-29, private combined build)

The private ARM64 build includes an Apple Newton shelf, a firmware picker and support for individual Newton packages and multi-game ZIPs. Attaxx ran with MessagePad 2100 firmware inside AbyssME on Retroid. Pen moves and a mapped controller button changed the board, the computer responded, and Android playback capture recorded game audio. A cold launch restored the saved position. [Device checks and screenshots](checks/2026-11-29-newton.md)

## Psion on Retroid (2026-11-29, private build)

Shelf 47 imports Series 3 OPL programs and their archived assets. Solitaire dealt cards and Minesweeper responded to touch and controller input with working graphics, sound and timer on Retroid. The separate [Series 5 / 5mx runtime check](checks/2026-11-29-psion5.md) booted both systems on Retroid. The 5mx CompactFlash fix lets the installed 4Play open its setup dialog. The optional Series 5mx 16-grey profile distinguishes the board and its holes. The 640 × 240 LCD shows the upper three rows of this fixed-size game. The same SIS displayed its colour board, accepted a move and played the computer’s reply with captured game audio on the emulated Series 7 on Retroid. The private combined app now also imports early EPOC32 SIS files on shelf 47, opens the firmware picker on first launch and runs 4Play on Series 7 with touch, controller input and Android audio. A saved match resumed on cold launch and reached the result dialog after the playback timer fix. [Device checks, inventory and screenshots](checks/2026-11-29-psion.md).

## PicoPad / picogame on Retroid (2026-11-29, private build)

Shelf 46 runs Python picogame packages. PicoRacer and PicoWing are installed on the Retroid Pocket Classic. PicoRacer sustained 37.5 presented frames per second over one three-second sample. The Android playback recording captured PicoWing effects. The game library includes package icons, captured covers, shared controller profiles, file saves and board NVM. [Device checks and limits](checks/2026-11-29-picopad.md).

## PewPew / Lite on Retroid (2026-11-29, private build)

Shelf 45 opens PewPew Python scripts and game ZIPs without a firmware install. Snake ran with the Lite palette and Lights Out with PewPew 10 red LEDs. The shared display HUD showed the games’ respective 4 and 6 FPS. A separate fixture exercised button remapping, guest file writes, cold restore and backup. [Retroid checks](checks/2026-11-29-pewpew.md).

## Playdate on Retroid (2026-11-28, private build)

Shelf 44 runs Celeste Classic and Root Bear using the ARM64 runtime from a separately installed CrankLab companion. AbyssME handles the library, artwork, saves, crank controls and game display. Celeste resumed at 100 m after the update. Root Bear accepted the circular touch dial, rotation on either selected stick and both shoulder-button pairs. Playback capture confirmed game audio in the earlier check. The two native C fixtures failed on different runtime APIs. [Retroid evidence and screenshots](checks/2026-11-28-playdate.md).

## Tiger Game.com on Retroid (2026-11-28, private build)

Shelf 43 imports both firmware images and collections of cartridges, with original labels for the game list. Lights Out responded to touch and controller zones, Batman & Robin ran from the second slot with sound, and a saved puzzle survived an in-place update. [Device checks and screenshots](checks/2026-11-28-gamecom.md).

## Tiger R-Zone on Retroid (2026-11-28, private build)

Shelf 42 runs Battle Arena Toshinden with the red HeadGear display. The Retroid reached Eiji's fight with Sofia, produced game audio and restored a saved round after an app update. The same cartridge importer recognizes Batman Forever and Indy 500. Device evidence currently covers Toshinden. [Retroid check and screenshots](checks/2026-11-28-rzone.md).

## Tiger LCD on Retroid (2026-11-28, private build)

Shelf 41 runs Tiger's 1992 Batman: The Animated Series with its original LCD and sound. The Retroid loaded the separate color backdrop, accepted virtual and controller input and restored a saved fight after an in-place update. The file picker and the game ZIP work without the optional backdrop. [Retroid evidence and screenshots](checks/2026-11-28-tiger-lcd.md).

## Game & Watch on Retroid (2026-11-28, private build)

Shelf 40 runs MADrigal MGW simulators. The supplied ZIP installed 58 cards with cabinet artwork. Parachute and Donkey Kong II reached gameplay. The same shelf also runs the original AC-01 Ball program with its own segment artwork, controls, audio and save states. [Ball device check](checks/2026-11-28-ball.md). [Controls, audio and save checks](checks/2026-11-28-gamewatch.md).

## Tamagotchi P1 and P2 on Retroid (2026-11-28, private build)

Shelf 39 runs the original Bandai digital pets. Each generation keeps its own pet, clock and care-alert preference. The app advances the original program across absences. Optional Android notifications open the pet that called. [Device and timing checks](checks/2026-11-28-tamagotchi.md).

## Brick Game on Retroid (2026-11-28, private build)

Brick Game is shelf 38 in the combined ARM64 build. The E-23 Plus Mark II 96 in 1 imports from a single ZIP and runs with its original LCD layout, melody data and controls. The falling-block game reached gameplay and restored a saved board after an in-place update. [Retroid verification and screenshots](checks/2026-11-28-brick-game.md).

## Microvision on Retroid (2026-11-28, private build)

The combined ARM64 build has 37 shelves. The supplied Super Blockbuster cartridge reached gameplay with paddle movement, Speed and Go, captured sound and a restored save state. Importing the ZIP and loose BIN kept one card with the supplied artwork. All 612 pre-existing game-data files retained their checksums. [Retroid checks and screenshots](checks/2026-11-28-microvision.md).

## MakeCode Arcade on Retroid (2026-11-28, private build)

The 36th shelf in the combined ARM64 test build imports source ZIPs, PNG cartridges and .mkcd / .mkcd-arcade projects. Games compile on the device and run offline. The grid includes the PyBadge sticker and a history card in eight languages.

Space Destroyer responded to injected Retroid controller events for movement and firing. Memory accepted touch controls and played its sequence in a digital audio capture. Reimporting Memory in another format retained one card and its saved run counter. All 169 prior catalog entries, 157 managed cards and 610 game-data files matched the pre-update snapshot. [Retroid screenshots, source versions and test scope](../engines/makecode/README.md).

## Controller touch zones (2026-11-28, private Retroid build)

During a game, open **Controls → Controller touch zones**. Select a button and tap its target on the paused game image. For either analog stick, drag from the desired center to set its travel. Choose **OK → Try changes**, then save the preview to keep the bindings for this game. Buttons hold a contact until released and sticks lift on returning to center. Touch-capable Java ME canvases, Symbian sessions with screen bounds, Palm OS, Pocket PC, MRE, early iPhone OS, Flash and the touch-enabled packaged web hosts use the shared editor.

On the Retroid Pocket Classic, PacMan started level 1 with A mapped to its on-screen Start button. In 2048, an Android virtual joystick moved the board and a second swipe after an in-place APK update raised the score from 20 to 24. Both games retained their separate bindings across relaunch. The controller suites passed 24 JVM tests and four Android tests, including concurrent stick, button and finger contacts at the guest View boundary. Physical analog hardware and the other guest engines were not exercised in these game checks. All 169 catalog entries, 157 managed game cards and 610 existing game-data paths survived the update. Only the played 2048 save changed content. [Button placement](../screenshots/development/2026-11-28-controller-zones/pacman-zone.png) · [Stick center and reach](../screenshots/development/2026-11-28-controller-zones/2048-stick-zone.png).

## Tizen Mobile web games on Retroid (2026-11-28, private build)

The combined ARM64 test build has 35 platform shelves. Tizen Mobile imports local web widgets (.wgt), reads their game icons and launches them without firmware. The platform grid includes the Samsung Z1 sticker and an offline history card in eight languages.

2048 accepted swipes, an on-screen direction and injected controller events. The board and best score survived an APK update, relaunch from the library and a repeat import from ZIP. PacMan reached level 1 with captured game audio. The shared picture settings, touch settings and FPS display were exercised on Retroid. Native Tizen packages (.tpk) are a separate roadmap task. [Source revisions, limits and device checks](../engines/tizen/README.md) · Screenshots (local device capture).

## Split phone keypad (2026-11-28, private Retroid build)

Select **Game menu → Controls → Touch layout → Split keypad**. In portrait, four rows below the game put the phone number pad beside eight direction keys, Fire and the two soft keys. **D-pad on the left** swaps the two blocks. It can be saved for a game or in a shared touch profile. Keypad placement, button theme and opacity use the existing touch settings. A wide landscape display puts the blocks beside the game.

Treasure Getter moved in response to the mirrored touch controls on Retroid. The saved layout survived a cold launch. The [right-hand](../screenshots/development/2026-11-28-split-keypad/portrait-right.png) and [left-hand](../screenshots/development/2026-11-28-split-keypad/portrait-left.png) examples are from the Retroid running with a temporary 720×1600 viewport. [Native Retroid proportions](../screenshots/development/2026-11-28-split-keypad/cold-retroid.png) were restored afterward. Automated checks covered simultaneous direction and Fire, the individual digit codes, mirrored geometry and the optional compact toolbar. The update retained 169 catalog entries, the managed game cards and 607 previously hashed data files.

## DoJa / i-mode on Retroid (2026-11-28, private build)

The 34th shelf in the combined ARM64 build runs DoJa games through the shared Java host. The grid includes an NEC N503i sticker and an offline history article in eight languages. Import a JAM alongside its JAR, an eligible standalone JAR, or a ZIP containing the pair. No BIOS is required. A companion .sp can supply initial save data.

On the Retroid Pocket Classic, 1942 Clone for i-mode flew past moving enemies after a tap on Play. The publisher's DoJa 5.1 edition of Treasure Getter rendered its tile map at 10 FPS. Injected controller and touchscreen events moved the player and triggered a jump. Digital capture confirmed in-game MLD music. A scratchpad fixture opened its existing save after the APK was updated in place. All 167 original catalog entries remain present. Managed game cards and all 607 previously hashed data files matched the pre-update snapshot. The DoJa library contains the two original games. The run did not cover a full playthrough, every DoJa API, manual controller operation or a library backup round trip. [Runtime, original titles and measurements](../engines/doja/README.md) · Retroid screenshots (local device capture).

## J-SKY on Retroid (2026-11-28, private build)

The combined ARM64 build has 33 platform shelves. **J-SKY** uses the Java host, its touch and controller settings, shared profiles and frame counter. Import a J-PHONE JAR or open its JAD alongside the matching JAR. No BIOS is required. Carrier descriptors and bytecode references identify the game. The launcher has a Sharp J-SH51 sticker and an offline history card in eight languages.

On the Retroid Pocket Classic, Connect Corp.’s 2002 Sample2Db displayed moving sprites and a score. An injected controller hat event moved the player indicator to the right, and tapping the on-screen left arrow moved it back. The selected touch layout and FPS toggle survived a cold launch. The game showed 10 FPS in one capture. A separate original TestMediaPlayer played its embedded Yamaha SMAF score through Android audio output (recorded peak −3.0 dBFS). The 165 existing catalog entries, managed game cards and 607 previously hashed game-data files survived the in-place update. The library gained the two original test applications. These examples exercise early J-PHONE APIs. Later Vodafone V-Appli and SoftBank S! Appli editions still need matching titles. Retroid captures (local device capture) · [Runtime and original test programs](../engines/jsky/README.md).

## Compact game toolbar (2026-11-28, private Retroid build)

In **Game menu → Controls**, enable **Compact game toolbar** to put the keypad, screenshot and game menu within one tap. It defaults to off and can also be set in a shared touch profile. The full keypad includes 0–9, star and hash. Closing it restores the compact layout. Turning the toolbar off restores the previous controls. Java ME, Mophun and the Symbian/N-Gage session use the same toolbar. [Issue #116](https://github.com/EriArk/JavaEmulator/issues/116).

Verified on the Retroid Pocket Classic touchscreen using injected taps in g2048 and Boulder-Dash. The Java ME check covered saving a screenshot, opening the menu, keeping the setting across a cold launch and restoring the shortcut handle. Seven Android instrumentation tests passed, including all twelve key codes at portrait and landscape sizes. The in-place update retained 165 catalog entries, the managed game cards and all 607 previously hashed game-data files. Symbian/N-Gage and a separate phone were not exercised in this check. Retroid screenshots (local device capture).

## Asphalt 3 cold launch (2026-11-27, private Retroid build)

One cold launch from the N-Gage library on the Retroid Pocket Classic reproduced the unresolved N95 issue. No AbyssME process remained before launch. After one minute, the new Symbian process still showed a blank white and black play area. The AbyssME menu responded. No display filter was changed. The log again recorded unsupported socket opcode 1005 and an invalid window region buffer. The cause remains undetermined. Local evidence is in `build/checks/n95-current/`. [Earlier cold and warm comparison](checks/2026-11-10-retroid.md) · [Issue #48](https://github.com/EriArk/JavaEmulator/issues/48).

## On-demand game cards (2026-11-27, private Retroid build)

Open a game's context menu and select **Game information**. The Android app contains the template and local package information. An optional online lookup fills the template on demand. The private service caches source-backed records and their localized cards for later users. Confirmed games link to Wikidata and, where available, to the attributed localized Wikipedia article. The device keeps fetched results for offline reading. [Service configuration and cache behavior](../services/game-archive/README.md).

On the USB-connected Retroid Pocket Classic, looking up the installed N-Gage game Snakes showed the loading indicator, then the sourced game record. A separate device test stalled the connection, checked the extended waiting message and timeout, retried successfully, then reopened the saved result with its test server closed. Six backend tests checked matching, shared cache reuse, source attribution and failure handling, corrections and spending controls. The live service returned English and Russian entries for Snakes and served the repeated English request from cache. The first test used USB forwarding. The active endpoint now accepts HTTPS at `https://abyssme-archive.abysstail.art/v1/card` through a dedicated Cloudflare Tunnel. A subsequent in-place private APK update fetched Snakes over Wi-Fi on the Retroid with USB forwarding removed. The test used public DNS while the home resolver still cached a negative answer. The phone’s original DNS settings were restored. The current service pairs the introduction with a sourced gameplay detail when available. Seven backend tests pass. [Wi-Fi result](../screenshots/development/2026-11-27-game-archive/https.png). Optional paid generation has only been exercised with a mocked response. The in-place update retained 165 catalog entries, 155 installed package cards and 607 inventoried game-data files. [Loading](../screenshots/development/2026-11-27-game-archive/loading.png) · [First result](../screenshots/development/2026-11-27-game-archive/result.png) · [Issue #137](https://github.com/EriArk/JavaEmulator/issues/137).

A follow-up check on the Retroid used the ordinary home Wi-Fi and the original DNS settings. With no USB forwarding, the game menu fetched a previously uncached Russian card for Snakes. After disabling Wi-Fi and confirming Android had no default network, a cold launch showed the same card. This check exposed an initial focus jump to the online switch on long saved cards. The updated private APK now opens at the description. A second cold offline launch verified the fix. Wi-Fi and the original app language were restored. The in-place update retained all 165 catalog entries, 155 installed package cards and 607 inventoried game-data hashes. [Offline Snakes card](../screenshots/development/2026-11-27-game-archive/retroid-offline-ru.png).

For games with several ports, the server now labels shared game history and shows a separate edition detail when the article names the selected platform. Frozen Bubble for Symbian was checked in English and Russian on the Retroid. The Russian source describes the mobile campaign of 100 levels. The port's release year remains unknown. Eight backend checks passed, including separation of edition details from article references. [Frozen Bubble card](../screenshots/development/2026-11-27-game-archive/frozen-bubble-ru.png).

On the Retroid, four library requests were checked against their exact archive request keys. Java ME used the installed MIDlet title, vendor and version. [Bounce Tales](../screenshots/development/2026-11-27-game-archive/java-bounce-tales.png) matched with Nokia and version 1.15 in the query. Tower Bloxx 1.3.10 had no verified Java ME result. When Wikidata has no Mophun edition, the public server now checks Sczther’s Mophun catalog on demand. The installed filename title `1849-Gold-Rush` matched [1849 Gold Rush](../screenshots/development/2026-11-27-game-archive/mophun-gold-rush.png) and showed MAX Artists. The shorter `Boulder-Dash` did not match the catalogued title `Boulder Dash M.E.`. Nine backend tests passed. This update required no APK change. [Catalog source](https://github.com/ptnnx/Mophun/wiki/Mophun-games-list-by-Sczther).

A subsequent public server update resolved both misses from that sample. Approximate title and vendor matching handles punctuation, edition labels and minor spelling differences. A linked game's Wikipedia platform field can establish an edition missing from Wikidata. On the same Retroid APK, after expiring the two earlier negative test results, [Boulder-Dash](../screenshots/development/2026-11-27-game-archive/boulder-dash-match.png) matched Boulder Dash M.E. by InstantCom and [Tower Bloxx](../screenshots/development/2026-11-27-game-archive/tower-bloxx-match.png) matched Digital Chocolate's Java ME game. Eleven backend tests passed. Optional model-assisted candidate selection used mocked responses in tests. The live archive has no OpenAI key configured.

## Platform history gallery (2026-11-27, private Retroid build)

Long-press a tile in Platforms or press **X** on a focused tile to open its native Gallery card. Tap or **A** opens the game library. The card shows the representative device, its sticker, a localized history and hardware facts. Source references and illustration credits open from the footer. The APK carries the text, artwork and credits offline. Reading external references opens the browser. The 32 authored cards cover eight locales. Each build exposes the cards for its available platform tiles.

On the USB-connected Retroid Pocket Classic, instrumentation opened all 32 available tiles and checked each displayed device name, matching sticker and eight packaged translations. Separate injected touch and controller events opened the N-Gage card, showed sources and credits, returned focus to N-Gage, and opened the two installed games' library with A. Java ME displayed its representative Nokia 6230. The Russian N-Gage card was captured in [handheld landscape](../screenshots/development/2026-11-27-platform-history/retroid.png) and [portrait](../screenshots/development/2026-11-27-platform-history/portrait.png). The language and rotation settings were restored. The in-place private update kept the 165 catalog rows, 155 managed package cards and all 607 inventoried game-data hashes. Local build and verification records are in `build/checks/platform-cards-114/`. [Editorial collection](../archive/platform-history/README.md) · [Issue #114](https://github.com/EriArk/JavaEmulator/issues/114).

## In-game FPS counter (2026-11-27, private Retroid build)

Open **Display → Show FPS** in the game menu. Keep saves the choice for that game. New profiles default to off and existing Java ME profiles retain their preference. The top-center readout samples frames supplied by the engine over elapsed time. The shared handheld host counts newly supplied buffers, Java ME counts renderer submissions, Mophun uses the producer's frame serial, Symbian and N-Gage use texture updates, and touchHLE counts window swaps. With frame interpolation enabled on supported renderers, the label identifies source FPS. A static scene can read zero. These rates describe frames delivered to the renderer and do not measure game logic speed.

A USB-connected Retroid Pocket Classic showed a numeric readout in one installed title from each of the 32 platform shelves, including the 2048 board, the Frozen Bubble menu and the Snakes startup screen. These were short launch samples. A separate device test measured a 20 FPS producer before and after a pause. A second test covered the default, undoing a change and reloading the saved on/off choices. In Crystball, an automated run opened the actual game menu, switched Show FPS off and on, chose Keep each time and checked both the on-screen result and the saved profile. The combined APK updated the existing installation in place. The 165 catalog rows, 155 installed package cards and all 607 previously inventoried game-data paths remained present. Two runtime logs and the Gizmondo runtime registry changed during game launches. Local build logs, screenshots, test results and the APK digest are in `build/checks/fps-136/`. The [platform integration checklist](PLATFORM_ISSUES.md) requires FPS evidence for future engines. [Issue #136](https://github.com/EriArk/JavaEmulator/issues/136).

## AMOLED palette (2026-11-27, private Retroid build)

The visual style picker offers AMOLED in all eight supported languages. Dark mode uses pure black for the library, platform gallery and main panel backgrounds. Light mode uses a neutral light palette. The private 32-platform APK was updated in place on the Retroid Pocket Classic and includes the Symbian uninstall fix below. Touch selection survived a cold restart. Pixel sampling confirmed black on the dark platform gallery. D-pad focus was checked with an injected Android key event. Both brightness modes passed picker and touch-editor capture tests. The library was also inspected at a 720 × 1440 portrait display override on the same Retroid. The update retained 165 catalog rows, 155 managed package cards and all 607 previously hashed game-data files. Local logs and screenshots are in `build/checks/amoled-138/`. [Issue #138](https://github.com/EriArk/JavaEmulator/issues/138).

## Symbian package removal (updated 2026-12-01)

The native uninstaller recognizes redundant FILENULL cleanup records inside an application's owned private directory, empty cleanup targets and ROM entries. Preflight and removal use the same concrete file list. Unsupported paths report the guest target, operation and reason.

On a Retroid Pocket Classic, a copy of the Nokia N95 (RM-320) phone with Xump reproduced the original error after replacing one registry cleanup target with a private-directory wildcard. The revised ARM64 library uninstalled the game and reinstalled the original SISX. Outside Xump's registry, only the guest SMS settings changed among the 6,926 inventoried files. In a separate uninstall of the original package, Frozen Bubble reached its main menu on that phone copy. The installed APK was unchanged. Local evidence: `build/checks/sis-removal-135/`. [Issue #135](https://github.com/EriArk/JavaEmulator/issues/135).

On December 1, build 330 reproduced the reporter's exact operation 8 refusal for `e:\dirkdagger\` with Dirk Dagger 0.1.0 (UID `0x20010929`) on a disposable Nokia 5320d-1 (RM-409, firmware 04.13) running on Retroid Pocket Classic. The pinned core defines operation 8 as FILENULL and passes those records to its file deletion routine. The revised ARM64 library keeps literal game directory markers out of the deletion plan and checks concrete targets for symbolic links.

The native uninstall completed, removed the package registry entry and dropped Dirk Dagger from the enumerated library. Frozen Bubble remained listed. All 333 surviving files inventoried on E: and in the C: SIS registry matched their original hashes, including a user save inside the marked directory. Reinstall restored both library entries and all game files. A conflicting regular file at the marked path blocked preflight and left all 381 inventoried files intact. These are native integration checks on an isolated phone, using the release APK's Java code and the rebuilt library. The fix shipped in Beta 2 build 331 on public ARM64 and in the private tester. The reporter's precise SIS and firmware revisions are unknown. Local logs and hash inventories: `build/checks/dirk135/`. [Report and device confirmation](https://github.com/EriArk/JavaEmulator/issues/135#issuecomment-7310724443).

## Retroid owner game library (2026-11-22)

The owner's existing 32-platform installation gained 53 freeware and homebrew game entries across 23 shelves. All 32 shelves contain games. On the Retroid, Java ME g2048 accepted moves, Flash FlxInvaders rendered the playfield, and Mega Duck Canyon Racer reached its title screen from its library card. The post-import inventory retained every previous catalog path and all 575 previously hashed game-data and save files matched. Local evidence is in `build/checks/retroid-games-32/` (initial and final catalogs, save hashes and screenshots). The added games are private device content.

## Private phone test APK (2026-11-22)

The ARM64 owner test APK includes all 32 platform shelves, including the eight development-only systems. It uses the existing combined debug package, code 325, Android 10+. Verified the APK signature, 32 sticker resources, enabled platform flags and 39 ARM64 native libraries. SHA-256: `d3da55b24d2f289e8415883ef32884a324ded85e57f05809ac83dfdeef76264a`. The APK was prepared for private phone testing. No handset run was performed for this rebuild.

## 0.8.0 Beta 1 released (2026-11-22)

The ARM64 release configuration exposes 24 shelves. Eight private integrations are excluded from its native libraries, manifest and gallery. ARMv7 retains Java ME and Mophun. Both official APKs were published at 14:36 UTC. Each passed 447 JVM tests. The ARM64 emulator upgrade and the signed 32-bit Retroid upgrade retained the previous libraries. Both website download buttons served the verified APKs. [Signed-build and device checks](releases/v0.8.0-beta.1-checks.md). [Platform list and build materials](releases/v0.8.0-beta.1.md).

## Platform distribution review (2026-11-22)

The private 32-platform build now uses an MIT CPU for Watara Supervision, imports original Thumby firmware and builds its LittleFS runtime from source. Existing saves reopened on Retroid. Permission requests remain open for GP32, the shared MAME build, the Unicorn-based engines and Color artwork. [Checks, notices and upstream requests](checks/2026-11-22-license-remediation.md) · [Initial audit](checks/2026-11-22-platform-distribution.md).

## Platform launcher (2026-11-22, private Retroid build)

The launcher shows platforms with games by default. Its **Show platforms without games** checkbox also reveals available empty platforms. Select a gray device to see its firmware requirements, open the system installer or add games. The preference survives restarts. [Launcher and import checks](checks/2026-11-22-empty-platforms.md).

## ESPboy Little Game Engine (2026-11-22, private Retroid build)

The ESPboy tile opens a dedicated shelf for LGE games with cartridge artwork, shared controls and guest saves. NinjaEscape reached the scrolling stage with gamepad input and recorded sound. Cityrunner restored a record of 105 after a cold launch. [Device checks](checks/2026-11-22-espboy.md).

## Thumby Color (2026-11-22, private Retroid build)

The Color shelf imports Tiny Game Engine scripts and arcade ZIPs with their assets and artwork. FroggyRoad restored its world and high score after an APK update. BustAThumb reached 70 points with controller input and produced title music and gameplay sounds. The shared touch and controller settings expose the D-pad, A/B, LB/RB and Menu. [Retroid results and screenshots](checks/2026-11-22-thumby-color.md).

## Original Thumby (2026-11-22, private Retroid build)

The Thumby tile opens its own library. Games can be imported as loose Python scripts or arcade ZIPs with assets. Alien Invasion reached combat with sound and controller input, 4Connect accepted moves on the touch deck and Donut Clicker restored its counter on a cold launch. [Device checks and screenshots](checks/2026-11-22-thumby.md).

## Epoch Game Pocket Computer (2026-11-22, private Retroid build)

The Epoch tile opens a separate library for system firmware and cartridges. On Retroid, the built-in puzzle started with touch controls and restored its board after a cold launch. Chris Covell’s cartridge reached the Epoch Land scrolling scene and played music through Android. Retail Astro Bomber reached level 1 with touch and controller input, digital audio and a cold checkpoint restore. The launcher, touch controls and checkpoint are shown in the [device check](checks/2026-11-22-epoch.md).

## Hartung Game Master (2026-11-22, private Retroid build)

The platform tile opens a separate library with BIOS and cartridge import. All 18 supplied games produced changing 61 × 64 frames in a native device sweep. Bubble Boy responded to controller events and produced audio in AbyssME. Falling Block responded to touch and restored a saved position after a cold launch. Hyper Space reached level one, but the tested sequences produced silent output. [Device check](checks/2026-11-22-hartung.md).

## Pokitto (2026-11-22, private Retroid build)

The Pokitto tile opens a library for BIN, POP and ZIP packages. MicroCity saved and reopened a city from its virtual SD card. Galaxy Fighter imported its artwork and music from the author’s ZIP and reached first-stage combat with digital audio. The shared graphics and physical mapping settings persisted through relaunch. [Device results and launcher screenshot](checks/2026-11-22-pokitto.md).

## Gamebuino Classic (2026-11-22, private Retroid build)

The combined build imports Classic HEX programs, ZIP packages and companion SD images. Bomber reached single-player gameplay with touch and controller input and recorded audio. The CHIP-8 player loaded BRIX from its writable game card. The adapter shares the library, graphics and controller profiles. A guest EEPROM write survived a cold launch. [Device checks](checks/2026-11-22-gamebuino.md).

## Arduboy / FX (2026-11-21, private Retroid build)

ArduGolf and Dazzle Dash launch from the new Arduboy / FX library. The build supports Intel HEX, packaged FX data, native A/B controls, shared controller profiles, game saves and a save-state slot. ArduGolf restored the first hole after a cold launch. Dazzle Dash produced audio through the Android mixer and responded to touch and controller events. [Device checks](checks/2026-11-21-arduboy.md).

## Maker handheld research (2026-11-21)

The review put Gamebuino Classic after Arduboy and before Pokitto. A standalone ARM64 Ardens core on Retroid produced input-dependent frames in ArduGolf and nonzero PCM in Dazzle Dash FX. Desktop checks covered Bomber on Gamebuino Classic, Pokitto's loader and PicoRacer in the picogame simulator. Nine candidates are scheduled and three need an engine decision. [Results, sources and Android coverage](checks/2026-11-21-maker-handhelds.md).

## Early iPhone OS (2026-11-21, private Retroid build)

The combined ARM64 build imports IPA games with bundle artwork and launches them from the iPhone OS tab. Castle Smasher 2.01 reached The Wall with landscape graphics, captured game audio, direct touch and a controller-driven touch cursor. The populated-library backup and restore test included its guest data. [Retroid check and scope](checks/2026-11-21-iphone.md).

## Platform controls (2026-11-21, private Retroid build)

The new handheld hosts share platform-specific input layouts. Game cards and running games use the same guest button labels in physical mapping. Console face buttons, shoulders and system keys, PDA application buttons and keyboard shortcuts appear where the core supports them. Layout editing supports touch reassignment, extra buttons and a phone-keypad fallback. [Platform coverage and Retroid checks](checks/2026-11-21-platform-controls.md).

## Gizmondo (2026-11-21, private Retroid build)

The combined ARM64 build imports Gizmondo SD card ZIPs through a dedicated tab. Carmageddon beta reached a playable Main Street race with recorded game audio, on-screen input and controller input. [Device check, save behavior and scope](checks/2026-11-21-gizmondo.md).

## Pocket PC (2026-11-21, private Retroid build)

Age of Empires Pocket PC Edition reached gameplay on Retroid with the alternative program included in the supplied archive. The original CAB reached its registration menu. The device played the game music, accepted stylus and controller input and reopened a saved match. [Package, evidence and limits](checks/2026-11-21-pocketpc.md).

## Atari Portfolio (2026-11-21, private Retroid build)

The combined build imports Portfolio COM, DOS EXE and ZIP games and guides the user through firmware selection. Bomber reached round one, Dozen restored its board after restart, and Cribbage dealt a hand. [Device results and limits](checks/2026-11-21-portfolio.md).

## Firefox OS and KaiOS (2026-11-21, private Retroid build)

The combined build has separate platform tabs for packaged Firefox OS and KaiOS games. Canada Goose reached gameplay with sound, reverse 2048 retained its best score, Falling Numbers responded to KaiOS soft keys and played music, and Frogr ran from its modern manifest. [Retroid checks and compatibility limits](checks/2026-11-21-b2g.md).

## Palm webOS web games (2026-11-21, private Retroid build)

The combined build opens Palm webOS IPKs from the platform grid and library. On Retroid Pocket Classic, 2048 restored its board and score, Far Out Fowl produced audible system-feedback tones in Android playback capture, Wordsel restored a submitted guess, and the Enyo version of Tetris reached its falling-block board in tablet mode. [Device checks and limits](checks/2026-11-21-webos.md).

## MediaTek MRE (2026-11-21, private ARM64 Retroid build)

The platform grid and library open MediaTek MRE VXP games with the shared keypad, controller and graphics settings. Crossfire reached level one with recorded Android audio. Flappy Bird restored a checkpoint after a cold start. Both cards and all previously recorded managed card paths remained present after the combined installation was updated. [Retroid checks and distribution scope](checks/2026-11-21-mre.md).

## Palm OS (2026-11-21, private Retroid build)

The private combined ARM64 APK uses native uARM for the Tungsten E2. On Retroid Pocket Classic, Bejeweled 2.1 reached its title in about five seconds from an Android open-file request with prepared firmware. An older WebView checkpoint restored at 10 points. A touch match took the score to 20, which survived a native save and cold reopen. Both controller input paths paused the game and Android captured its stereo PCM output. The m515 still runs Space Trader through CloudpilotEmu. [Device evidence and scope](checks/2026-11-21-palm.md#integrated-native-palm-os-5).

## TimeTop GameKing (2026-11-21, private Retroid build)

The fifteenth platform tile opens one GameKing library for GM-218 and color GM-220 cartridges. The app selects the matching user-installed BIOS. On Retroid Pocket Classic the GameKing folder indexed 21 cartridge ZIPs and both BIOS files. The monochrome BIOS ran Drifter, and the color Adventure cartridge reached stage one with touch and controller input. Android playback and a cold checkpoint restore were checked. All 21 supplied cartridges also ran through a separate scripted ARM64 core check. [Device evidence, scope and cartridge measurements](checks/2026-11-21-gameking.md).

## Gamate (2026-11-21, private Retroid build)

Gamate is the fourteenth platform in the combined test build. XGomoku and X-T-Rex reached gameplay through a separately imported UMC BIOS on Retroid Pocket Classic. Touch and controller input, Android playback audio and cold checkpoint restoration were verified. The supplied 58 retail game images booted in short host runs with both BIOS variants. On Retroid, the 4-in-1 cartridge played Mini Golf and Cube Up, and Galaxy Invaders entered its first wave. The runtime uses the shared library, profiles, display settings and portable backups. Opening a folder-indexed cartridge from a file manager also keeps one visible card. [Device checks and scope](checks/2026-11-21-gamate.md).

## Nokia Asha / Series 40 (2026-11-21, private Retroid build)

TouchMare 1.3 runs in the Java ME library with guest gestures, optional controller or keypad gestures, per-game graphics and RMS. On Retroid Classic it reached battle and Game Over. Bounce Tales 1.15 also entered its first level with ordinary Series 40 controls. Asha 311 and 501 handset detection is available for explicit model hints. On the 501 profile, Bubblet 1.0.5 completed a round and kept its 478-point high score across restart, update and reimport. The guest Back key and keypad-command visibility are implemented. Double-tap and two-finger pinch now reach guest canvases, verified with a diagnostic MIDlet on Retroid. Canvas-parented Nokia text fields open the Android keyboard and deliver edited text to the MIDlet. On Retroid, a MIDlet used the reported system-keyboard bounds to move its Save button above Gboard and saved the entered name. MIDlets can also launch and switch the phone and game keypads. On Retroid the phone keypad fired shots in TouchMare, and a focused CustomItem received numeric keys. [Device checks and scope](checks/2026-11-21-asha.md).

## Flash Lite (2026-11-21, private Retroid build)

Flash Lite is the thirteenth platform in the combined build. MicroInvaders and Balloonatroid reached gameplay on Retroid Classic, including a level loaded from a companion SWF. The platform uses the shared handheld controls, graphics settings and portable saves. [Import, gameplay and audio checks](checks/2026-11-21-flash-lite.md).

## Cybiko and handheld artwork (2026-11-20, private Retroid build)

Cybiko Classic v1 and Xtreme have a shared platform tile, separate machine profiles and writable volumes, firmware selection, application import, common controls and display settings. Xtreme Homerun Derby reached gameplay with Android playback audio. On Retroid, Classic Snake Battle reached its title and Maze Dweller reached level one. Classic v2 and wireless play remain open. The handheld library now recovers WIPI, P/ECE, GP32 and Cybiko icons, named ZIP artwork and runtime previews where applicable. [Device and artwork checks](checks/2026-11-20-cybiko.md).

## Mega Duck / Cougar Boy (2026-11-20, local Retroid build)

Mega Duck is the eleventh platform in the combined Retroid build. Its library opens cartridge files and single-game ZIPs and indexes collections by folder. Arctic Zone and The Brick Wall reached gameplay with captured stereo sound. The Brick Wall retained its physical mapping, touch deck, graphics settings and level checkpoint across a cold launch. [Cartridge tests, device checks and availability](checks/2026-11-20-megaduck.md) · [Platform grid](checks/2026-11-20-megaduck-grid.png).

## Watara Supervision (2026-11-20, local Retroid build)

Crystball and Challenger Tank reached gameplay with recorded Android playback audio on Retroid Classic. Supervision uses the shared display and controls, portable backup and per-game checkpoints. All 62 intact cartridges in the supplied collection produced changing video and audio samples in short scripted host-core runs. [Scope, device results and audio measurements](checks/2026-11-20-supervision.md).

## Retroid library and platform coverage (2026-11-20, local device)

The original nine platform tabs were populated during the handheld lifecycle audit. Watara Supervision and Mega Duck subsequently brought the populated tab count to eleven. The single Retroid installation now accepts Dingoo/Gemei distributions with companion assets and prepares P/ECE firmware directly from Aquaplus’s updater. Library backup covers installed handheld packages, including game settings, writable data and system selection where applicable. Platform tabs have room for their labels and scroll horizontally. [Device checks and remaining compatibility questions](checks/2026-11-20-platform-lifecycle.md) · [Tab strip](checks/2026-11-20-handheld-tabs.png).

## Platform launcher and device artwork (2026-11-20, local debug build)

The platform grid is the top level of the library. A sticker opens a library tab. Controller focus lights the device silhouette and enlarges it by 12%. Back or the library’s up arrow returns to the grid. Back from the grid leaves the app. The grid shares the library header with search across installed games, platform-specific import, social and settings. Disable **Show platform launcher** under **Settings → Appearance / Layout** to open the last tab directly. The [device reference catalog](../design-concepts/platform-stickers/README.md) lists all 72 illustrations. The GP32 checkpoint showed nine platforms; the Supervision build adds the tenth. [Nine-platform grid](checks/2026-11-20-gp32-grid.png). [Retroid screenshot](checks/2026-11-20-platform-launcher.png) · [Controller focus recording](checks/2026-11-20-platform-focus.mp4). Five library instrumentation checks passed. The recording used left-stick events injected through the connected Xbox controller input device.

## WIPI and SKVM (2026-11-20, local ARM64 debug build)

On Retroid Pocket Classic (Android 14), the local build ran Com2uS Inotia (KTF WIPI) through character creation into the village and Metal Slug (SKT SKVM) into the first combat stage. Android playback captures contained audio from both games. The games used the shared touch deck, physical mapper, graphics presets and preview controls. Inotia retained B → Right after relaunch. Metal Slug retained the CRT setting and responded to both the touch deck and events injected through the connected Xbox controller's input device.

The original Korean KTF ZIP now opens from the document picker, and audio resumes after an Android output-route change. Heart Catch and the SKVM slider passed launch and relaunch on the same device. The WIPI / SKVM library tab imports individual carrier ZIPs, retains a managed copy and opens the game from its card. Inotia and Metal Slug remained in the library after a cold start on Retroid. LGT gameplay, save restoration and hand-operated controller testing remain open. The APK and game captures are local. [Device evidence and scope](checks/2026-11-20-wipi-games.md) · [Build and fixtures](../engines/wipi/README.md) · [Issue #57](https://github.com/EriArk/JavaEmulator/issues/57).

## GamePark GP32 (2026-11-20, local ARM64 debug build)

The GP32 library supports firmware, SmartMedia cards and homebrew packages. Tomak reached its opening shooter stage from the original card. GP Fight reached a playable round after recovery of the supplied damaged card. Both produced Android playback audio and restored gameplay after a cold restart on Retroid Pocket Classic. Touch input, injected Xbox input and per-game controller remapping were exercised. [Device results and limits](checks/2026-11-20-gp32.md) · [Import and build](../engines/gp32/README.md).

## Aquaplus P/ECE (2026-11-20, local ARM64 debug build)

P/ECE has a platform sticker and its own library tab. Add a base flash image, then import a standalone application or a game ZIP with a PFS file list. Each game uses a separate writable copy of flash. P.K.O. 1.11 reached combat with recorded sound, touch and injected controller input on Retroid Pocket Classic. The CRT setting, a custom X-to-Start mapping and a game-created score file survived cold restarts. [Device evidence and limits](checks/2026-11-20-piece.md) · [Build and import](../engines/piece/README.md).

## Dingoo A320 and Gemei A330 (2026-11-20, local ARM64 debug build)

The two device stickers open separate library tabs backed by DingooEmu 0.3.0. On Retroid Pocket Classic, Digger reached its playable maze and 7 Days Salvation reached the first 3D room. Android playback captures contained sound from both. The shared touch deck, controller input, saved CRT setting and per-game physical remapping were exercised. Two other Gemei CC games opened to black on both Retroid and the upstream desktop emulator. Per-game save states restored both games after a cold restart. Restoration from the games’ own save slots and C2S gameplay remain open. [Device results](checks/2026-11-20-dingoo-gemei.md) · [Build and controls](../engines/dingoo/README.md) · [Issue #89](https://github.com/EriArk/JavaEmulator/issues/89).

## Game area calibration (2026-11-20, local debug build)

Under Settings → Appearance / Layout, choose Portrait game area or Landscape game area. Draw a rectangle across the exposed display, drag it or its edges, or enter X, Y, width and height in pixels. Save applies it to games using that orientation. Reset and Save restore the full window. The game and its overlay controls share the same coordinate space.

On Retroid Classic the editor test drew, saved and reopened a rectangle, entered exact pixel values and reset it. Screenshots matched the calibrated boundaries for Sudoku J2ME in portrait and landscape and Lemtris in landscape. The combined build includes the Symbian session integration. A running Symbian game and a physical Pocket Taco were not tested in this check. Local logs and private captures: `build/checks/2026-11-20-game-area/`. [Editor regression test](../app/src/androidTest/java/ru/playsoftware/j2meloader/ui/GameAreaTest.java).

## 0.8 storage and menu controls (2026-11-20)

The 0.8 release candidate supports verified library moves to removable SD, an adjustable portrait menu margin and independent menu orientation. On Retroid Classic, 12 focused instrumentation checks passed. A separate private-fixture test moved an N-Gage phone with Snakes, verified favorites and a save sentinel, restored a backup as a second phone and reopened both catalogs after the return move. Physical Pocket Taco coverage is pending.

Both local targets passed 445 JVM checks and 12 focused device checks each. A subsequent ARM64 debug fix preserves legacy Java ME private/cache paths. Three fresh processes passed a JSR-75 read/write round trip from internal storage to SD and back. [Candidate verification and reproduction](checks/2026-11-20-storage-layout.md).

## Dual Beta 10 Released (2026-11-16)

**Both signed code-324 APKs are published and download-verified.** Physical
controller mappings have their own global/named catalog, game assignments,
overrides and backups, independently of graphics and touch profiles.
Mophun sound is enabled for every game; BEEP synthesis and approximate
phone-model execution pacing address missing effects and excessive CPU speed.

Each target passes 439 fresh JVM checks and production guards. ARMv7 passes
27 focused Android checks, including three UI retries after dismissing Android's
ABI warning; ARM64 profile/importer and timing/audio checks are recorded in the
implementation report. Final signed builds launch supplied T610 Boulder Dash;
ARMv7 also demonstrates movement. Debug checks reach Lemtris tutorial with
captured audio and repeat Deep Abyss 1.1/1.4 lifecycle checks. Upgrade/switch
boundaries preserve all readable library files. Retroid returns to ARM64. The
website now shows Beta 10; ten localized pages, the guide and both complete APK
downloads pass. Temporary debug packages are removed.

The older cracked T300 Boulder sample remains unconfirmed beyond level
selection. A subsequent supplied-file check reaches Gold Rush level 1 and a
running V-Rally 2 race on signed ARM64 Beta 10. V-Rally audio is captured after
the countdown; this Gold Rush build imports no sound API. No additional APK
was needed. [Follow-up evidence and limits](checks/2026-11-16-goldrush-vrally.md).
Timing is approximate,
not cycle-exact, and physical dual-stick testing remains pending. Fixes apply
globally without a game allowlist.
[Release verification](releases/v0.7.0-beta.10-checks.md) ·
[Implementation and game evidence](checks/2026-11-16-physical-profiles-mophun.md).

## Dual Beta 9 Released (2026-11-15)

**Both signed code-323 APKs are published.** The controller mapper has separate
right-stick directions/diagonals, Identify and per-game saved bindings. Java ME,
Mophun and Symbian/N-Gage share axis selection; existing profiles leave the new
inputs unbound. This maps directions to digital keys, not proportional analog
camera control.

Each optimized target passes 439 JVM tests and 24 focused Android checks, with
the ARMv7 UI-dialog retry documented. Both signed APKs preserve readable library
files at install boundaries and accept virtual left/right-stick input. Physical
two-stick testing remains deferred; issue #55's hardware criterion remains open.
All six uploaded digests and public APK/checksum downloads match staging. The
website's two full APK downloads and ten localized Beta 9 pages also pass checks.
Retroid remains on ARM64; demo configuration, two saves and Android settings are
restored, and temporary instrumentation/controller fixtures removed.

[Release verification](releases/v0.7.0-beta.9-checks.md) ·
[23-second feature demo](../screenshots/releases/v0.7.0-beta.9/README.md) ·
[Implementation details](checks/2026-11-15-right-stick.md).

## Dual Beta 8 Released (2026-11-15)

**Both signed code-322 APKs are published.** M3G export to MIDP Graphics now
keeps the screen opaque, fixing black/striped Lara and loading text showing
through her model in the supplied Tomb Raider: Underworld 1.7.1 first room.
Startup failures expose the underlying game exception. Supplied Crash Titans
1.3.7 has inconsistent code/resource data and also fails outside AbyssME;
that particular JAR remains unplayable. A fresh original-class host recheck
confirms the failure despite valid ZIP CRCs; no additional runtime fix or beta
was produced for this file.

427 JVM tests pass per build; 88 renderer checks pass on each Retroid architecture.
Both signed builds pass bounded first-room movement checks and display the
underlying Crash error. Each signed upgrade/switch preserves 357 readable files.
Retroid is back on ARM64 and temporary instrumentation packages are removed.
All six uploaded digests and both public APK/checksum downloads match staging.
[Diagnosis and limits](checks/2026-11-15-tomb-underworld.md) ·
[Release verification](releases/v0.7.0-beta.8-checks.md).

## Crash of the Titans Investigation (2026-11-14)

Local signed-Beta-7 Retroid checks reach the tutorial and exercise held keys,
Phone touch controls, movement and combat without an observed crash. The sampled
1.0.1 JAR disables its own sound after host-menu return; enabling Sound in the
game restores an active player. Captured title/gameplay audio contains a signal,
but listening quality was not assessed. No runtime fix or new APK was made, and
the reporter's exact JAR/symptom remains unknown.
[Evidence, workaround and limits](checks/2026-11-14-crash-titans.md).

## Dual Beta 7 Released (2026-11-14)

**Both signed code-321 APKs are published.** Graphics profiles and control profiles
have independent global defaults, named profiles, game assignments and resets.
Graphics include supported xBRZ/CRT, FSR, interpolation, scaling and LCD options.
Beta 6 migration preserves LCD inheritance and existing graphics exceptions.

Each optimized target passes 424 JVM tests and production guards; lint has zero
errors. Native ARMv7 verification passes 85 checks (two UI tests retried after
Android's ABI notice). Final signed APKs preserve readable files across upgrades
and load the saved xBRZ setup in Asphalt. Retroid returns to ARM64; temporary
settings and instrumentation packages are removed. All six uploaded digests and
both public APK/checksum downloads match staging. These are bounded checks.
[Release notes](releases/v0.7.0-beta.7.md) ·
[Verification and limits](releases/v0.7.0-beta.7-checks.md).

A [40-second Beta 7 feature video](../screenshots/releases/v0.7.0-beta.7/README.md)
shows the separate catalogs, graphics editor, in-game xBRZ-to-CRT profile switch
and a short race on signed ARM64. The saved graphics assignment changes while
the control assignment stays intact. Demo settings and game saves were restored;
the silent recording does not extend the release acceptance scope.

## Independent Profiles Implementation Checkpoint (2026-11-14)

Graphics and controls have separate global defaults, named profiles, assignments
and per-game overrides. Graphics now include built-in xBRZ/CRT, FSR, smoothing,
interpolation, scaling and LCD options, subject to each engine's capabilities.
Beta 6 combined profiles migrate without losing LCD inheritance or existing
per-game graphics. Both catalogs and portable assignments survive library backups.

A separate Debug build passes 419 app JVM tests and 116 targeted checks on
Retroid; lint has zero errors. A bounded Diamond Rush smoke applies a named xBRZ
profile. The published Beta 6 APKs do not contain this
separation. The subsequent Beta 7 release and architecture/upgrade checks are
recorded above; this earlier paragraph describes only the implementation build.
[Usage and limits](SHARED_PROFILES.md) ·
[Verification](checks/2026-11-14-graphics-profiles.md).

## Dual Beta 6 Released (2026-11-14)

**Both signed code-320 APKs are published.** #53 adds global touch/LCD defaults,
named linked profiles, per-game overrides and bulk assignment. #54 adds up to
12 extra Gamepad buttons in the existing editor. Existing game settings remain
explicit overrides on upgrade; profiles and extra keys travel through backups.

Both optimized targets pass 424 JVM tests and production APK guards. Fresh native
ARMv7 verification passes 64 profile/input/archive checks, two target checks and
the Diamond Rush linked-profile/backup/relaunch journey. Final signed ARM64 and
ARMv7 APKs run Asphalt with a saved extra button. Signed updates preserve readable
external library files; Retroid is left on ARM64 after temporary-setting cleanup.
These are bounded game/device checks, not complete-game or human comfort acceptance.
[Usage](SHARED_PROFILES.md) · [Release notes](releases/v0.7.0-beta.6.md) ·
[Verification and limits](releases/v0.7.0-beta.6-checks.md).

A [58-second Beta 6 feature video](../screenshots/releases/v0.7.0-beta.6/README.md)
shows profile creation, two extra buttons, UI assignment and Asphalt gameplay
on the signed ARM64 app. It is an edited, silent device recording; demo settings
were restored afterward. This does not extend the release acceptance scope.

## Dual Beta 5 Released (2026-11-13)

**Both signed code-319 APKs are published.** A separate ARMv7
Java/Mophun APK accompanies the usual combined ARM64 APK; both require Android
10+. About identifies the installed distribution. Each target passes 424 JVM
tests and production guards. ARMv7 passes 78 targeted Android tests in a native
32-bit Retroid process plus bounded Deep Abyss, Diamond Rush and Java Asphalt 3D
checks. Signed ARM64 → ARMv7 → ARM64 updates preserve all 329 readable external
file hashes. Six upload digests and both public APK downloads match staging.
This is not older low-memory-phone or full-game acceptance.
[Verification and limits](releases/v0.7.0-beta.5-checks.md).

A [silent Retroid demo](../screenshots/releases/v0.7.0-beta.5/README.md), recorded
on November 13 using the signed ARM64 APK, shows library views, compatibility
settings, a short Deep Abyss level and in-game panels. The video is public in the
repository; ADB-injected controls do not establish physical-button or audio
acceptance. No new build or broader game testing accompanies this recording.

## Beta 4 Released (2026-11-12)

**0.7.0 Beta 4, code 318, is published.** It fixes
Compatibility settings launching the game from the library Advanced panel and
after first preparation. Both targeted Android tests and 424 JVM tests pass;
release lint has zero errors and 806 warnings. The signed combined ARM64 APK
uses the existing release certificate. The final signed APK opens the editor via
the reported library-card path on Retroid; the update preserves all 329 readable
external file hashes. All five release assets and public APK/checksum downloads
match staging. [Evidence and limits](releases/v0.7.0-beta.4-checks.md).

## Beta 3 Released (2026-11-10)

**0.7.0 Beta 3, code 316, is published.** The combined ARM64 APK, matching app
source, verified dependency/Symbian bundles and checksums are public. Multi-phone
transfer/retry, localized recovery, Ocean/Amber styles and Website actions are
included. Fresh build/guards and 424 JVM tests pass; release lint has zero errors
and 806 warnings. The signed APK upgrades the official Retroid app from 314 to
316: 36 Java/Mophun records, 296 library payload hashes and 7,799 phone payload
files survive unchanged. Beta 2 to Beta 3 also installs on API 30 with a two-game
saved-data fixture. The final signed Deep Abyss smoke reaches an animated level
and exits to the library. This is bounded acceptance, not complete-game or fresh
physical-button/audible-audio acceptance. Public APK/checksum downloads match.
[Release verification](releases/v0.7.0-beta.3-checks.md).

## Current Issue Review (2026-11-10)

Release metadata rechecked November 14 identifies Beta 7 as the newest published
beta. The issue review below retains its November 10 scope. Release-specific build, signature, upgrade and download checks are linked
above. Earlier issue/game results retain their dates and scope; live multiplayer
services were not rechecked during publication.

See [issue status and remaining work](ISSUE_STATUS.md) for the reconciled queue.
The #41/#42/#45/#43 implementation batches are released, with specific acceptance
still open. #48 N95 startup/LCD behavior and #50 broader guest-display research
remain unresolved; #52 is a new, insufficiently identified Crash Bandicoot report.
#51 has a released Website action; a valid Discord invitation is still needed. #44 new engines remains deferred.

The original #39 reporter confirmed the EKA2L1 transfer in Beta 2 on November 4;
that accepted whole-phone workflow closes #39. Broader migration stays in #49.
This is user feedback, not new maintainer device testing or standalone Drive E support.

## Functionality Preparation Checkpoints (2026-11-10)

The following paragraphs preserve the availability at each earlier checkpoint.
Their promoted implementation through `658cb164` is now in public Beta 3; private
fixtures/builds remain private. ARMv7 has public source only, without a release APK.

The maintainer approved [the functionality-first sequence](ISSUE_STATUS.md#development-focus)
before the next real-game matrix. Multi-phone EKA2L1 transfer now has local
selection/review, a retained snapshot/queue, cancellation and explicit retry of
unfinished copy/index operations. Completed copies preserve newer saves. Known
saved failures follow the current language. About/Help has a local Website action
with missing-handler recovery; the Discord action awaits a valid invitation.

Combined Debug and test APKs build locally. **10 standalone queue checks, 424 JVM
tests and 39 targeted Android checks pass**; lint has zero errors and 804 warnings.
Android checks use an API 30 emulator with ARM64 translation and synthetic transfer
files. One UI-test selector was corrected and its failing scenario rerun. Physical
handheld checks await USB-debug authorization. No real-game, whole-collection,
public-source or release acceptance is claimed. Beta 2 remains the published
one-phone-per-operation implementation. [Evidence and limits](checks/2026-11-10-phone-transfer-queue.md).

Java/Mophun import and backup recovery now also use localized, actionable
messages in all eight languages, while retaining technical diagnostics and file
identities. **38 targeted Android cases pass**, including archive round-trip,
folder-access recreation and four localization cases; lint remains at zero errors
and 804 warnings. This is a second local checkpoint, not a new public APK.
[Evidence and remaining review](checks/2026-11-10-library-transfer-messages.md).

Ocean and Amber are two additional **local-only built-in styles**, with light/dark
variants and an accessible checked-state picker. Eleven targeted Android cases
pass; representative captures were inspected. Imported skins and physical-device
acceptance remain outside this result. [Style checks](checks/2026-11-10-built-in-palettes.md).

The existing Java multiplayer lifecycle passes **52 fresh Android checks** using
synthetic room partners and a separate game process, including encrypted exchange,
process death and fresh preparation after return. No production change was needed.
Live-service, different-network and real-game acceptance are separate.
[Network evidence](checks/2026-11-10-multiplayer-lifecycle.md).

An explicit **local-only ARMv7 Java/Mophun target** now builds Debug and optimized
unsigned Release, excluding Symbian. Its 16 native libraries are ELF32/ARM and
70 selected Android cases pass in a 32-bit emulator process, with corrected
CPU/MIDI fixtures documented. Physical ARMv7, real-game, signed-upgrade and
release acceptance remain open. [ARMv7 checks](checks/2026-11-10-armv7-target.md).

The final **local combined candidate** builds Debug/test and optimized unsigned
Release; payload guards pass and seven final Android regressions pass. Combined
lint remains zero errors and 804 warnings after indentation cleanup.
[Candidate artifacts, pending inputs and real-game handoff](checks/2026-11-10-functionality-candidate.md).
Discord still needs a valid official destination, and physical tests await ADB
authorization. No new source or APK has been published.

## Real-game Emulator Follow-up (2026-11-10, Local Only)

The maintainer requested continued work while away from the handheld. Four exact
Java editions and Deep Abyss 1.4/1.1 have now been observed on the combined candidate
in an API 30 emulator. Diamond Rush and both Deep Abyss editions reach gameplay;
SimCity reaches the city view with a manual 320×240 profile and the two Crash editions reach menus/intro scenes.
Mophun lifecycle tests cover background pause, resume, duplicate import and a fresh
activity launch. Version 1.4's two generated save files survive reimport unchanged;
1.1 creates none in the short run, so its persistence remains unverified.

N95 platform startup is blocked by unsupported ARM instructions in the emulator's
translation layer, including an interpreter-mode experiment. No fresh N95/LCD
acceptance or #52 fix is claimed. A preparation helper now detects loss of the
separate native process; Java injected-input checks are also strengthened.
[Exact editions, failures and limits](checks/2026-11-10-real-games.md).
Physical testing was deferred at this checkpoint; the later authorized Retroid
follow-up is recorded below. No new source or APK is published.

### Real-game Save and Backup Follow-up

New opt-in tests exercise the production Java/Mophun archive and importer using
isolated game-generated saves. They compare all save paths/hashes, reject duplicate
restore without overwrite, verify profiles/catalog fields and relaunch restored
payloads; Java code is recompiled during restore.

Deep Abyss 1.4 now creates a nonempty guest resume file through its confirmed
exit path. After restoration, Resume game reaches Level 1 gameplay with input.
Diamond Rush preserves four RMS files and can start a level after restoration;
its New game menu does not establish loaded progress. SimCity's explicit return-
to-menu save path generates two RMS files that survive restoration; the restored
Sunny Glen save is recognized and reopens the city/tutorial. Earlier empty-
save attempts remain documented failures, not passes. These are local emulator
checkpoints, with no production runtime change or publication. Later-level progress,
audio, physical hardware and complete-game acceptance remain open.
[Save/backup evidence and failure history](checks/2026-11-10-real-game-backups.md).

The subsequent [mixed-library UI journey](checks/2026-11-10-library-journey.md)
passes export/restore through actual Android DocumentsUI for two Java games and
one Mophun game with synthetic saves. Picker cancellation, preview/result
recreation, cancel/retry before the first entry, catalog/profile preservation,
shared-file conflicts, newer-save duplicate protection and corrupted-archive
recovery pass in one 22.335s scenario. No production repair was needed; broader
provider and physical-device acceptance remain open.

The [in-place Debug update](checks/2026-11-10-in-place-upgrade.md) also passes:
a Beta 2 runtime snapshot with current Linux build plumbing is replaced by the
combined candidate without clearing data. Three catalog entries, 19 file hashes,
favorites/history and remembered Java/Mophun search/view settings survive.
Seed/verify pass in 3.434s/2.997s after strengthening UI synchronization. Both
artifacts use the same local Debug key and version code; official signed-release
upgrade and actual guest progress are separate acceptance steps.

A further [SimCity progress restore](checks/2026-11-10-simcity-progress.md)
constructs a Townhouse, saves through the guest menu, restores the archive and
reopens the same house with the saved 28,320 budget. The 324.174s scenario passes
storage/process assertions; object/budget evidence is visually reviewed. Tutorial
prompts repeat, and later district completion is not claimed. This is local-only
emulator evidence with no production runtime change.

The [paired Absorbed check](checks/2026-11-10-paired-real-game.md) now passes one
scenario on each of two API 30 emulators (246.246s / 242.226s): two short paired
level launches, encrypted packet exchange, a live peer immediately before host
process termination, revocation and a fresh session. Admission/signaling are
local fixtures. Earlier input failures and an emulator-port collision are retained
in the report. Sustained synchronization, the observed connection banner/rendering
artifacts, actual room UI rejoining and physical/different-network acceptance
remain open. No production runtime repair or publication.

## Retroid Follow-up (2026-11-10, Local Only)

The owner subsequently authorized physical testing. An isolated **AbyssME Retroid
Check** package is installed on the Pocket Classic (Android 14, native ARM64).
The original Debug app uses a different signing certificate, so it is backed up
and retained; 8,492 checked library/phone/settings files remain unchanged. This
is not an in-place update or public release.

Deep Abyss 1.4 passes lifecycle/save/archive/restore checks with visible resumed
gameplay; Diamond Rush preserves four RMS files and starts a level. SimCity's
initial replay fails its no-save guard, then a manual 236.016s scenario restores
its constructed Townhouse and 28,320 budget with both RMS files unchanged. The mixed
DocumentsUI journey passes in 34.437s, and seven selected UI regressions pass in
16.707s. Test helpers now handle keyboard dismissal, populated Downloads and
foreground/render synchronization. No production runtime change was needed.

Native N95 / Asphalt 3 installation completes and a moving race survives LCD
Soft / LCD Classic Keep/Resume and Original/Undo checks. Library reopening reaches
race startup with the native process retained. A separate force-stop/new-process
launch remains blank/white on Original after about a minute, while the host menu
responds; #48 cold startup remains reproducible and unresolved.
Physical buttons, listening, full games and broader #48 acceptance remain open.
[Exact artifacts, failures and limits](checks/2026-11-10-retroid.md).

## Product in Plain Language

AbyssME runs old mobile Java games, Mophun and experimental Symbian/N-Gage
games on Android phones and gaming handhelds.
It is an independent J2ME Loader fork focused on browsing a game collection,
using physical controllers, and adjusting each game's controls and picture
without a long setup process. It requires Android 10 or newer. Games are not
bundled. The public APK offers English, Spanish, Brazilian Portuguese, Russian,
French, German, Japanese and Simplified Chinese, plus System default. English
remains canonical; game text and user content are not translated.

- **One adaptive APK:** portrait and landscape, physical controllers and touch.
- Automatic controller detection with per-game priority/visibility overrides.
- Former Handheld installs update in place. The old Phone app remains separate;
  transfer its games and saves through the in-app backup/restore workflow.
- Experimental Mophun support is integrated in the same app, publicly since
  0.2.0-beta.1; the historical 0.1.0 beta.2 has no Mophun.
- Embedded Symbian / N-Gage has been included since the combined 0.3 beta. Snakes reaches
  gameplay on Retroid. Asphalt 3 now installs and has reached a moving race with
  upright graphics, but cold relaunch remains unreliable. The property-free
  developer build remains Java/Mophun-only. This does not establish audio/save or
  full-game compatibility.

## Availability: Do Not Mix These Channels

**Current public beta: [0.7.0 Beta 3](https://github.com/EriArk/JavaEmulator/releases/tag/v0.7.0-beta.3)**,
code **316**, published **2026-11-10 at 21:20:07 UTC**. One signed adaptive ARM64
APK includes Java, Mophun and experimental Symbian/N-Gage. Runtime/app-source tag
`v0.7.0-beta.3` identifies `658cb164`. Fresh assembly, production payload guards
and **424 JVM tests** pass; release lint has zero errors and 806 warnings.
Signature continuity, five asset sizes/digests and public APK/checksum downloads
are verified. Executed upgrades cover the official Retroid 314 installation and
an API 30 Beta 2 fixture. N95 cold startup, full-game, native ARMv7, physical-button
and audible-audio acceptance remain outside this release-specific result.
[Notes](releases/v0.7.0-beta.3.md), [verification](releases/v0.7.0-beta.3-checks.md),
[checksums](releases/v0.7.0-beta.3/SHA256SUMS.txt).

**Server build migration verified (2026-11-02, public source; infrastructure):**
manual SSH builds now compile the combined APK in an isolated Linux Docker
environment with bounded CPU/RAM and server-side SDK/native/Gradle caches.
The full build, production-payload guard and 424 JVM tests pass, including a
second warm run. Six restoration tests and three build-configuration guards
pass. Downloads include checksums, reports and R8 mappings; local signing
verifies the existing official certificate without uploading keys. Windows
source restoration and incremental peer-notice packaging were repaired.
No automatic publishing, device installation or Windows cache deletion was
added. At that checkpoint Beta 2 remained the Windows-built release; server-validation
APKs are local artifacts, not a new release. Retroid was not used.
[Workflow](REMOTE_BUILDS.md), [evidence](checks/2026-11-02-remote-build.md).

**Checkpoint note:** the dated entries between here and the previous beta record
describe the pre-release state when each batch was tested. Their code through
`42a94d08` is now in Beta 2. Phrases such as "unreleased" or "no public APK update"
in those historical checkpoints do not describe current download availability.

**Unreleased representative-game repairs (2026-11-02):** a Retroid sample of ten
Java JARs and ten Symbian packages exposed shared defects in uncommon Java size
hints, DPAD_CENTER input, legacy boolean-return conversion and Android sensor
queue initialization. Repairs do not identify individual game titles. Installed
Java games rebuild executable cache on demand without replacing originals or
saves. SimCity Metropolis now reaches its new-game introduction instead of an
ART verifier error; Labyrinth Touch's sensor registration failure is gone but
its level scene remains incomplete. Five JVM and 46 focused Retroid tests pass.
Game-by-game observations are not full compatibility acceptance; touch/tilt and
native rendering issues remain. Symbian Landscape is a phone-native mode, not
universal widescreen. Orientation trials now select an existing initial mode
instead of rewriting the phone's mode dimensions (including compatibility
modes); the physical panel is unchanged and games may override the initial
choice. Fruitz's reproduced Portrait startup panic is gone; Fruitaholic reaches
its game board through touch. N95/EKA1 mode cycles preserve source-phone hashes.
Separate local Debug installed; no release APK update.
[Sample matrix, resolution behavior and limits](checks/2026-11-02-game-sample.md).

**Unreleased launch-error recovery (2026-11-02):** caught Java, Mophun and
Symbian game-launch failures now share a centered console-style screen with
the game title, technical reason, manual Retry and Exit game. Retry uses saved
settings instead of keeping a failed trial; it waits for a fresh Java VM or a
stopped native session. Java constructor/startApp failures and Mophun worker
failures no longer rely only on an uncaught exception or disappearing toast.
Symbian Try Original remains a separate recovery action. Eight-language copy
is included. Retroid: 22 focused/lifecycle/UI checks plus two native UI flows
pass; the Snakes retry reaches its startup screen. Debug installed separately;
no public APK update. Native process crashes/hangs and arbitrary black screens
are not intercepted by this feature.
[Evidence and limits](checks/2026-11-02-launch-error-recovery.md).

**Unreleased screen-mode recovery (2026-11-02):** a rejected native Symbian
screen mode now offers Try Original directly from a centered confirmation.
Recovery changes only the screen preset as an unsaved preview; Keep saves it,
Close leaves settings untouched, and Undo returns to the library. Recovery has
no timeout that could restart the rejected mode; ordinary previews still expire.
All eight languages are included. Retroid: 32 focused checks and the real
EKA1 error/Close/recover/wait/Undo/recover/Keep path pass. Separate Debug installed,
no public APK update. This does not repair arbitrary black screens or crashes.
[Evidence and limits](checks/2026-11-02-symbian-screen-recovery.md).

**Unreleased phone-specific screen choices (2026-11-01):** the Symbian display
menu now offers only orientations discovered from that phone's native screen
configuration, in both the library and the running game. Capabilities are saved
separately and invalidated when the supplied configuration changes; unknown
phones stay on Original until prepared. N-Gage 2.0 game menus also use the
library title instead of a generic fallback. Retroid checks cover N95 and EKA1
menus, return to library, native orientation cycles and original-file hashes,
plus 22 focused Android checks. Separate Debug installed; no public APK update.
[Evidence and limits](checks/2026-11-01-symbian-screen-options.md).

**Unreleased Symbian screen-orientation trials (2026-11-01):** Symbian 9 phones
offer Original / Portrait / Landscape in their native screen dimensions, with
explicit restart confirmation and per-game Try/Keep/Undo. The engine accepts
only dimensions advertised by the supplied phone; EKA1/unknown generations
retain Original and the existing presentation controls. Retroid N95 checks
confirm real panel/mode/pitch changes between 320 x 240 and 240 x 320 and native
startup captures; Snakes checks confirm the EKA1 guard and unchanged original
phone files. This is **not arbitrary resolution or universal widescreen**:
unsafe experimental sizes were removed, and #50 stays open. No public APK has
been updated. [Evidence and limitations](checks/2026-11-01-symbian-screen-orientation.md).

**Unreleased EKA2L1 phone transfer (2026-11-01):** Library transfer and Phone
backups now offer folder/ZIP import of a registered virtual phone, including its
installed games, components and saves. Preview and confirm the copy; shared C/E
drives become private to it. Existing phones/source files are not overwritten,
and reimporting the same snapshot keeps newer destination saves. All eight UI
languages include the new flow. Retroid checks cover failure/rollback boundaries,
the native Snakes phone snapshot and the document-picker/cancel/import/library
path. This is unreleased source/Debug work, not complete EKA2L1 collection or
game compatibility acceptance. One phone per import; external mounts and Android
private-storage restrictions remain explicit limits. [Evidence](checks/2026-11-01-eka2l1-transfer.md).

**Unreleased library-transfer recovery (2026-11-01):** interrupted and partially
failed Java/Mophun library transfers now retain the remaining selection for
Retry > review > Import/Restore. Completed games and their newer destination
saves are excluded; shared-file failures can be retried separately. Backup
export prepares the ZIP locally before opening the selected document, and no
longer deletes that document on failure. Thirty-nine focused Android checks pass
on Retroid, including 15 new cases; final dark-theme result/retry screenshots were
inspected. Final provider writes are not atomic;
keep an earlier backup and use a new filename. See the
[implementation and verification record](checks/2026-11-01-library-transfer-recovery.md).
This is source/Debug work, not a new release or an EKA2L1 whole-library migration.

**Unreleased shared workflow repairs (2026-11-01):** settings trials now count
only active trial time, not menu/focus transitions or time in the background.
Failed Java restart handoff preserves the running trial; rejected pre-launch
handoffs remove their temporary settings file and retain a retryable UI.
Controller/header Back respects noncancelable game-menu states, and canceled
key releases cannot confirm actions or close the installer. On Retroid, 79
focused checks and three installed-game scenarios pass (Absorbed, Deep Abyss,
Snakes). No full-game or new compatibility claim; Asphalt/N95 work is deferred.
Only the separate Debug app is updated; no public release assets change.
[Evidence and limits](checks/2026-11-01-workflow-recovery.md).

**Unreleased Symbian pause repair (2026-11-01):** repeated Resume callbacks no
longer accumulate wakeups that can escape a newer pause. OS and graphics workers
recheck pause/quit state after each wake. Ten native helper executables and the
actual CPU/Dynarmic regression pass on Retroid. Final Debug Snakes passes moving
frames across Resume and three LCD choices; 12 focused Android checks pass,
including three restarts and background returns. N95/Asphalt cold launch still
fails before pause in the new retry. This is a shared runtime fix, not a completed
#48 compatibility fix. Only the separate Debug install changes; public assets
are unchanged and were not revalidated in this follow-up.
[Verification and limits](checks/2026-11-01-symbian-pause-wakeup.md).

**Unreleased Symbian runtime repairs (2026-11-01):** duplicated file handles now
keep independent cursors, without truncating created files or losing the donor
on failure. Invalid adoption/internal lookup is guarded. Dynarmic no longer
treats a cleared TLB slot as a valid zero-page mapping; unrecovered memory
callbacks stop the translated block, with a correctly sized ARM64 halt load.
Ten native ARM64 regression executables pass on Retroid, including an actual
CPU fixture that crashed before the repair. On the final Debug APK, Snakes
passes moving-frame checks across Resume, LCD Soft, LCD Classic and Original;
15 focused LCD/session checks pass (six optional cases skipped). Asphalt reaches
a race, but its post-Resume movement check fails and a second cold launch stalls
before the menu. This is not a complete startup or #48 fix. The public APK is unchanged.
[Verification, unsuccessful runs and limits](checks/2026-11-01-symbian-file-and-fault-safety.md).

**Unreleased source work (2026-11-01, #48):** native LCD preset previews no longer
query the paused guest. Nonblocking geometry snapshots preserve the last valid
viewport, including touch fallback; malformed/oversized LCD grids are bounded.
Menu pause also preserves the live native surface instead of queuing a detach
that Resume does not reverse. A new Snakes moving-frame check passes across
Resume / Soft / Classic / Original; N95/Asphalt startup failures prevented a
passing equivalent check and remain separate from LCD acceptance.
21 focused Android tests, 3 Snakes UI/export scenarios and native ARM64 checks
pass on Retroid. The old build also passes the Snakes preset scenario: the
community's exact N95/N-Gage 2.0 freeze is not reproduced and #48 was still open at this checkpoint.
Only the separate Debug app was updated; the public APK below is unchanged.
[Verification and limits](checks/2026-11-01-native-lcd-preview.md).

**Previous public beta: [0.7.0 Beta 1 Revision 1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.7.0-beta.1)**,
code **314**, APK uploaded **2026-10-28 at 21:08:31 UTC**. At the maintainer's
request this replaces code 313 on the same release page. Grid/Gallery game names
are centered; List stays start-aligned. Two focused Retroid tests and signed
three-view checks pass. All five asset digests/sizes and public APK/manifest
downloads match. Runtime/app-source tag `v0.7.0-beta.1-r1` identifies `d660ec38`.
[Revision checks](releases/v0.7.0-beta.1-r1-checks.md),
[current checksums](releases/v0.7.0-beta.1-r1/SHA256SUMS.txt),
[before/after captures](../screenshots/releases/v0.7.0-beta.1-r1/README.md).

**Original 0.7 Beta 1 baseline:**
code **313**, published **2026-10-28 at 20:51:18 UTC**. It includes the audio, touch
mapping and eight-language UI work below, plus the [#47 installer preflight
repair](checks/2026-10-28-ngage-platform-preflight.md). All 1518 canonical
resources are present in each advertised translated locale. Fresh isolated N95
setup passes on Retroid with the actual component preflight enabled, in both
Debug and optimized rehearsal. All five uploaded asset sizes/digests match;
unauthenticated APK/checksum downloads match too. Runtime tag and app-source ZIP
identify `4c0aacd1`. Signed in-place update preserves 329 readable external file
hashes; internal/inaccessible files were not hashed. Fresh checks: 419 JVM,
45 focused Retroid, 28 optimized installer and 216 final broad Retroid passes.
Java, Mophun and Snakes startup/menu smoke checks pass in the signed APK.
[Notes](releases/v0.7.0-beta.1.md), [verification](releases/v0.7.0-beta.1-checks.md),
[checksums](releases/v0.7.0-beta.1/SHA256SUMS.txt). Historical checkpoint text below
records availability at the time; these implementation batches are now released.

**#46 centered card titles is included in Revision 1.** It was missed in the
original code-313 APK, now replaced. This is separate from menu positioning.

**Previous public beta: [0.6.0-beta.1-r1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.6.0-beta.1)**,
code **312**, uploaded **2026-10-26 at 18:01 UTC** to the existing Beta 1 page.
It centers confirmations
and adapts ordinary panels to screen shape instead of forcing all handheld
menus to the right. Signed Retroid and emulator UI checks are recorded in
[revision verification](releases/v0.6.0-beta.1-r1-checks.md).
All nine release asset digests/sizes match, including preserved original assets;
unauthenticated r1 APK/checksum downloads also match. The r1 source tag and
app-source ZIP identify `98dc7095`; subsequent documentation commits do not
change the APK. 395 JVM tests pass, with 34 focused Android passes and seven
optional room skips on Retroid and the emulator retry. New
[dark screenshots](../screenshots/releases/v0.6.0-beta.1-r1/README.md)
include library views across four viewport shapes and both touch layouts.
[Revision notes](releases/v0.6.0-beta.1-r1.md) and
[checksums](releases/v0.6.0-beta.1-r1/SHA256SUMS-r1.txt).

**Original Beta 1 base: [0.6.0-beta.1](https://github.com/EriArk/JavaEmulator/releases/tag/v0.6.0-beta.1)**,
code **311**, published **2026-10-26 at 17:19:24 UTC**. It combines the
cumulative #40 redesign with early experimental multiplayer.
Common settings, account, transfers and native setup/archive pages now share
Soft Console materials. The existing encrypted two-player Java Bluetooth path
is enabled in Release and labeled low compatibility. No new networking service,
engine or universal game adapter was introduced in this final slice. One adaptive
APK includes Java, Mophun and experimental Symbian / N-Gage, Android 10+,
arm64-v8a. Games and firmware are not included. The former Phone app remains a
separate migration source, not a second download.
[Release notes](releases/v0.6.0-beta.1.md) and
[verification/publication record](releases/v0.6.0-beta.1-checks.md).

**Editorial direction after 0.6:** focus on polish, ordinary user journeys,
stability and compatibility instead of adding more major features. Online is
not a universal multiplayer solution: exact game versions are required, some
networks cannot connect, and long sessions/different-network acceptance remain
open. This is the wording boundary for website and announcement copy.

For the original code-311 base, all five asset digests and sizes matched. Unauthenticated public APK
and checksum downloads also matched. Runtime tag `v0.6.0-beta.1` points to
`664def5f`; the app-source ZIP uses `c63c4a0d`, whose sole subsequent change
corrects a source-build documentation command. No runtime differs. Later
handoff commits do not change the APK. The signed upgrade retained all 329
readable external files on Retroid; inaccessible/internal data was not hashed.
391 JVM checks passed. Retroid UI/lifecycle checks and the emulator retry,
paired launch/recovery and their limits are recorded in the release checks.
GitHub Actions remains disabled. No website or Nextcloud deployment here.
[Checksums](releases/v0.6.0-beta.1/SHA256SUMS.txt),
[sixteen signed-app captures with provenance](../screenshots/releases/v0.6.0-beta.1/README.md).

The previous [0.5.0-beta.1](releases/v0.5.0-beta.1-checks.md), code 310,
was published 2026-10-23 at 21:32:23 UTC with runtime tag `9c01d685`.
Its assets and all earlier tags remain unchanged.

Historical **0.3.0-beta.2** was withheld before publication after final provisioning
exposed a mixed SIS/N-Gage catalog defect; **0.3.0-beta.3** fixed it. These are
older 0.3 builds, not the current release series.

| Channel | Current identifier | Availability |
| --- | --- | --- |
| Public download | `0.7.0-beta.2`, code 315 | One signed adaptive ARM64 APK, with shared Java/Symbian compatibility, transfer, screen-mode and launch-recovery repairs. Matching app source and verified unchanged dependency/peer and Symbian source bundles. Earlier UI/audio/mapping features remain included. Experimental platforms and multiplayer retain their compatibility limits. |
| Development source | Runtime `cc698da3` plus publication documentation | Maintenance work through `42a94d08` is included in Beta 2. Fresh 424 JVM tests, release lint and artifact checks pass; the final signed APK has no fresh device smoke test because Retroid was reserved. Earlier Debug evidence is not signed-device acceptance. Remaining sample rendering/touch/tilt problems and N95/Asphalt reliability are deferred; no universal widescreen claim. [Release evidence](releases/v0.7.0-beta.2-checks.md), [sample matrix](checks/2026-11-02-game-sample.md) |
| Private historical snapshot | `0.1.0-beta.2-experimental.15`, 2026-10-11 | Old Java/Mophun test build, not the current beta |
| Local-only material | Game fixtures, firmware, diagnostics, device data and signing keys | Not in Git or public release assets; describing testing does not authorize redistribution |

<a id="stabilization-queue-2026-10-28"></a>

## Released Stabilization Work (2026-10-28; Remaining Acceptance Reviewed 2026-11-10)

Approved order: **#41 audio -> #42 menu handle/opacity -> #45 touch gamepad
mapping -> #43 localization**. **#44 new platforms is deferred**.
[Scope and acceptance boundaries](STABILIZATION_PLAN.md).

The implementation batches below are included in 0.7 Beta 1. Their original
checkpoint wording does not override the current release record. Remaining
acceptance: exact #41 games, #45 Treasure Towers, #43 low-level diagnostics and
translation review, and #47 reporter-specific confirmation. #46 is delivered in r1.

The first development batch repairs Nokia Sound gain and implements movable,
hideable Java Phone chrome plus independent opacity. It preserves existing
defaults, game pixels, physical mappings and Try/Keep/Undo. 395 JVM tests pass;
Retroid's focused run has 59 passes and one optional capture skip. Eight audio
tests include a real Android session-output measurement. These are not complete
game, subjective audio or gesture-navigation acceptance.

Locally available Avatar 1.0.6 and Cops 1.2.1 use MMAPI, not the repaired Nokia
path. Their captured music starts at level 100. The reported 1.1.6/1.2.3 quiet
music therefore remains open; no global boost or game-name workaround was added.

The subsequent audio batch repairs shared stream copying, failed-load recovery,
prefetch, seek/reset and cached duration; ADPCM keeps its original sample rate.
That checkpoint still used 8-bit conversion; the follow-up below removes it.
**398 JVM, 20 Retroid audio checks and two additional private MIDI comparisons
pass**, lint zero errors / 447 warnings. Cops 1.2.1, Bounce Tales and Splinter Cell
MIDI samples closely match direct Android playback; that is not original-phone
synth equivalence or acceptance of the reported editions. Five additional games
are installed in Debug only, with Rayman 3 reaching gameplay. Official app/data
are untouched. [Audio evidence and remaining work](checks/2026-10-28-audio-pipeline.md).

The next audio follow-up retains **16-bit ADPCM** through the existing decoder
and gives direct MIDI players independent synth/output sessions. Player gain,
mute and pan no longer rely on a shared driver; channel volume, event slices,
stop/deallocate and replay are covered. Instrument banks and file-MIDI balance
are unchanged. **402 JVM and 29 Retroid audio checks pass**; four native ABIs
compile, with runtime checks on arm64 only. Local combined Debug APK installed;
no signed/public release update. Exact #41 quiet-music editions, subjective
listening and headset routing remain open.
[Implementation, measurements and limits](checks/2026-10-28-audio-isolation.md).

A further unreleased lifecycle repair orders audio callbacks, preserves finite
loop counts on replay, retains completed media time and prevents old Nokia Sound
events from marking a replacement sound stopped. **408 JVM and 35 Retroid audio
checks pass**. #41's exact quiet-game editions remain open; gain and instruments
are unchanged. [Evidence](checks/2026-10-28-audio-lifecycle-settings.md).

**#43 has three language batches, now released in 0.7.** The preceding extraction
checkpoints below explain the foundation and their own verification. Settings,
library actions, shared Java/Mophun/Symbian game menus/display controls,
transfer/installer UI, physical/touch mapping, Social actions and system-file
requirements use resources/plurals. Selection values, mapping IDs, import state,
actor notices and styling no longer depend on translated labels. Explicit
message/channel kinds protect user text that matches an English UI placeholder.
Long menu titles wrap and large-font choices stack vertically. Native host,
archive queue, component menus, phone backup/restore and uninstall warnings now
use resources too; 218 app-owned backup/removal/import failures carry stable
keys with original causes and paths. New archive queue records preserve display
identities across reloads; old raw messages stay readable. Progress and native/
Mophun installer labels use resources. Cancelling a phone collection now stops
the import instead of being swallowed as a per-phone failure, and oversized
queue writes keep the previous readable journal intact.
Queue actions stack on compact/large-font layouts.
The native-import batch passed 410 JVM and 124 Retroid checks, with six optional
real-input skips; queue layout covered 144 combinations. The subsequent room/help
batch adds typed room/publication/contact notices, clears stale mailbox errors
when changing accounts, and replaces inherited About/Help with current product
guidance and support links. Game-information labels use resources without
translating vendor names or versions. Contact journals retain old raw messages.
**414 JVM and 29 focused Retroid checks pass in the room/help batch; seven
account-protected room tests were skipped.** About/Help covers 36 layout cases.
Fresh lint completes with **zero errors / 439 warnings**, not a clean-warning
claim. Expanded/RTL pseudolocales are not real-language or complete RTL acceptance.
Those earlier extraction checkpoints did not include a picker or new supported
language. Remaining backend/helper messages and network-game preparation errors
are still open; the subsequent language-selection implementation is described below.
[Scope and glossary](LOCALIZATION.md), [evidence](checks/2026-10-28-localization-journeys.md).
[Social/system follow-up and verification limits](checks/2026-10-28-social-system-localization.md).
[Native transfer implementation and current checks](checks/2026-10-28-native-transfer-localization.md).
[Native import persistence, cancellation and current checks](checks/2026-10-28-native-import-localization.md).
[Room/contact messages, product help and current checks](checks/2026-10-28-social-help-localization.md).

The first translation batch adds **Settings > Language** with native names,
System default, English, Spanish, Brazilian Portuguese and Russian. Each new
locale contains all **1505 canonical Android resources**. The picker shares
Android 13+ system selection; Android 10-12 persists through a non-exported
provider and refreshes app-owned processes. Game Activities handle locale
changes without locale-driven recreation. Java guest locale still comes from
the device or explicit game profile, not the chosen UI language. Selected rows
use a visible check mark plus checked accessibility state, separate from focus.
XML labels are now audited alongside Java literals and translation structure.
Final combined Debug assembly, **414 JVM tests and 53 focused Retroid tests pass**;
lint reports **zero errors / 565 warnings**. The two Retroid cold-update stages
also pass. Layout fixtures cover 288 queue cases and 180 lobby-seat cases;
these are not live import/network sessions. Actual development captures are
linked in the verification record.
Android 11 passed 13 checks and cold-update persistence at the earlier
English/Spanish checkpoint; its final three-language retry aborted when the
emulator's system process crashed, so it is not counted as a final-build pass.
This is development source and a local Debug build, not a public multilingual
APK. Other #43 languages and remaining raw/backend diagnostics are not complete.
[Language implementation, verification and limits](checks/2026-10-28-app-languages.md).

The subsequent French/German batch expands the selectable list and brings each
advertised translated locale to **1517 resources**. Twelve network-game
preparation errors now have localized recovery text and stable identities.
Long settings words trigger stacked rows; lobby initials adapt to large fonts;
archive summaries scroll without consuming the usable file list. Final checks:
**419 JVM passes, 55 Retroid passes and 55 Android 11 emulator passes**, plus
successful cold-update language checks on both targets. Lint has zero errors /
698 warnings. The earlier final-build API 30 gap is now covered for this
UI/lifecycle fixture set. These are shared layout repairs, not language-specific
exceptions. The broader language
rollout and remaining diagnostic extraction stay open. No signed APK update.
[Current checks, screenshots and limits](checks/2026-10-28-french-german-localization.md).

The Japanese/Simplified Chinese batch adds **Japanese (`ja`) and Simplified
Chinese (`zh-CN`)**, each with **1517 canonical resources** and native picker
names. Tests now cover CJK wrapping, reaching the new picker entries, updated
labels across processes, typed import messages, system-file guidance and
cold-update persistence for both new languages. English remains canonical;
game/user content and stored values are not translated. Further language
expansion, including Indonesian, Hindi and the second wave, is **deferred at
the maintainer's request**. No new signed APK or release update.
The same batch fixes shared menu resizing after Activity recreation, preserving
pending placement without sending updates to a detached window.
Combined Debug assembly, **419 JVM tests**, **75 focused tests on Retroid** and
**75 on Android 11** pass, along with both new languages' cold-update checks on
each target. Lint has zero errors and 802 warnings; native-speaker review and
broader real-game acceptance remain separate from resource/layout coverage.
[Japanese/Chinese verification and limits](checks/2026-10-28-japanese-chinese-localization.md).

The next batch implements **#45's general virtual Gamepad mapper** in the existing
Touch layout editor: select a drawn button, choose a phone key, or use the Native
arrows / Numpad template. Directions, fire, soft keys, action buttons and explicit
diagonal overrides are per game, shared across orientations. Literal Phone keys
and the Gamepad's 123 bank stay unchanged; physical bindings stay separate.
Positions and assignments reset independently. Try/Keep/Undo and profile reload
are covered, along with Java guest callbacks and native input adapters. Final
checks: **398 JVM passes, 72 Android passes on Retroid**, lint zero errors / 447
warnings. ADB-driven UI verifies Keep and relaunch, plus Avatar menu navigation;
this is not a complete-game or physical-button acceptance claim.
Treasure Towers was not found in the local filename search and is **not yet
reproduced**. #45 stays open for that acceptance gap and touch-phone accessibility
checks. At that earlier checkpoint #43 was queued; its current progress is above.
New mapping labels use English resources; this is
not whole-app localization. No new signed APK or public release assets.
[Mapping evidence and local captures](checks/2026-10-28-touch-gamepad-mapping.md).
[Changes, measurements, fixture identities and remaining checks](checks/2026-10-28-audio-and-phone-controls.md).

Public release asset names were rechecked on 2026-10-28; the signed r1 APK and
release tags were not changed. Asset hashes were not reverified in this pass.

## Library Refresh (#40, Released Scope and History)

The cumulative main library, game-menu, touch-deck and Social refresh below is
included in 0.6.0-beta.1. Final common settings/account/transfer/native-setup
polish and two lifecycle/layout fixes are documented in the release record.
The dated entries retain their original development status: "unreleased" and
"Release disabled" describe those earlier checkpoints, not current availability.
The epic remains open for remaining usability/accessibility validation and
inherited expert/engine dialog polish; this release does not claim every
acceptance box or long multiplayer session has been completed.

**Friends and Chats, 2026-10-26:** both use the Soft Console light/dark surfaces,
recessed lists, molded tabs/filters and contextual contact/delivery panels.
Incoming requests have a count; Social options retain room/account navigation and
chat history commands. Short-screen controls leave more space for contacts and
messages, with large-text-aware split panes and bounded composer growth. Drafts,
account fencing, explicit retry and destructive confirmations remain intact.
This is unreleased source and a separate local Debug installation, not a new
public APK. [Checks and captures](RETRO_LIBRARY_REFRESH.md#friends-and-chats-2026-10-26-unreleased).

**Game-aware public lobbies, 2026-10-26:** public Debug rooms now advertise the
verified Java game's title, exact edition/adapter, free seats and match state.
Privacy, closure and newer selections supersede pending updates; directory
confirmation still does not grant membership or press Ready. Room browsing now
uses Soft Console surfaces and contextual details, distinguishes loading/errors
from an empty result, and does not offer joining a full or playing room. Social
options keep narrow headers usable. Release online capabilities stay disabled.
391 JVM checks pass, plus 14 Android checks on each target and two focused
480x320dp / 150% text checks. A live Retroid/emulator pair verified BT Biplanes
publication, admission, seat changes, privacy/republishing and close, alongside
unchanged independent TrainerOS listings. No new gameplay/NAT acceptance, server
deployment, public APK or release update.
[Checks and captures](RETRO_LIBRARY_REFRESH.md#game-aware-directory-2026-10-26-unreleased).

**Native game settings, 2026-10-26:** Symbian/N-Gage cards now offer Display and
Controls in the same contextual panel as Java/Mophun. The engine-owned profile
remains isolated by phone identity and game UID. Try in game starts a reversible
trial; Keep confirms it, while Undo or an unconfirmed exit preserves the saved
configuration. Native display options match the runtime's actual capabilities,
not Java/Mophun-only GPU effects. Shared settings selectors use molded console
surfaces and tappable labels; Try stays pinned below scrolling edge-panel content.
This is unreleased source/development APK work, not an update to the public beta.
379 JVM checks pass; final Android suites pass 51 on Retroid and 49 on the phone
emulator, plus two focused 480x320dp / 150% text checks. Actual Snakes startup,
rotation trial, Undo and exit were checked on Retroid, not full-game acceptance.
[Implementation, checks and limits](RETRO_LIBRARY_REFRESH.md#native-library-settings-2026-10-26-unreleased).

**Social entry and light materials, 2026-10-26:** add Debug-only Play Together
from eligible Java cards into the existing room owner, and a cross-process-safe
Return to active room shortcut. Prepare the selected game after explicit Create;
keep Ready and launch explicit. Replace flat player rows with responsive seats,
initials and backed state; keep Ready/Start outside scrolling content. Light
Soft Console now uses near-white shell/cards, cleaner recess edges and softer
colored platform keys. No new public APK, online Release capability or change
to the physical mapper. Selected-game browsing accepts exact editions or rooms
still choosing; publishing was added in the later game-aware directory batch above.
Retroid and phone-emulator paired testing covers two BT Biplanes launches in one
private room, Social return without ending the session, canceled End confirmation
and recovery after game-process death. Preserve the original room screen beneath
the game; this does not establish full-match or different-network acceptance.
Final Debug verification: 379 JVM passes and 22 Android UI passes on each target,
plus the paired lifecycle run. [Nine labeled development captures](../screenshots/development/2026-10-26-social-console/README.md).
[Implementation, verification and limits](RETRO_LIBRARY_REFRESH.md#social-entry-player-seats-and-light-materials-2026-10-26-unreleased).

**First implementation slice, 2026-10-26:** replace the platform dropdown and
permanent details sidebar with Java ME / Mophun / Symbian / N-Gage tabs. Retain
Gallery/List/Grid and cover formats; remember view, collection, search, position
and selection per platform. Add circular, deduplicated L2/R2 switching, horizontal
swipes, direct Social access and temporary library action panels. Preserve
existing game identities, imports, artwork and engine settings.

**Soft Console materials, same date:** implement the approved softer molded
library treatment, inspired by TrainerOS dark materials without copying its
navigation. Add a recessed content well, muted glossy platform keys, shallow
contact edges and matching temporary library panels. Light and dark variants
retain readable focus; High contrast stays flat. Short landscape screens combine
tools into the header without dropping view controls. Artwork is not filtered or
replaced. Phone-control follow-up is described below.

**Contextual actions and shared game panels, same date:** extend the treatment
to Java, Mophun and Symbian game menus. Group primary commands separately from
More, add a small game-art header to library actions, restore page focus/scroll,
and reuse existing Social destinations with return to the panel. Java/Mophun
pre-game Display and Controls stay within the action panel; native system actions
retain their existing route. Fix the first tap merely selecting a library card
instead of launching it, while preserving hold and canceled-touch behavior.

The final combined Debug build passes 374 JVM checks. Each Android target runs
44 tests: Retroid 43 pass/1 optional capture skipped, phone emulator 42 pass/2
skipped (capture and physical-controller-only focus). Installed hashes match.
Retroid solo navigation covers Bounce Tales, Deep Abyss and Snakes, including
Social return and Resume/Exit. These are instrumented checks, not manual button
comfort or full-game acceptance. Java's local/network pause policy has regression
coverage, but paired network menu/Social acceptance remains open.

**Live picture and phone controls, same date:** add instantaneous supported preset
trials over the paused game, sticky Keep/Undo, visual-only saving and interruption
rollback. Add Phone Keypad Separate/Overlay with independent positions and refined
keycaps. Preserve physical mapping, Gamepad/Legacy and default Separate geometry.
Fix native LCD preview reconfiguring the paused surface; Symbian instant previews
are LCD-only, with size/rotation kept in Advanced for apply-on-resume. Java/Mophun
support live size/rotation. Tile motifs are illustrative, not game thumbnails.
Play Together/active-room shortcuts and lobby seats are covered by the later
social-entry batch above; wider acceptance remains open.
This follow-up passes 374 JVM tests and 89 Android tests per target, with six
optional fixture/capture scenarios skipped on each. Installed Debug hashes match.
Retroid verifies paused Mophun xBRZ and native LCD; the phone emulator verifies
Java CRT, keypad Separate/Overlay and persisted selection through the game menu.
No public APK or release update.
[Scope, screenshots, evidence and remaining work](RETRO_LIBRARY_REFRESH.md).

<a id="multiplayer-foundation-unreleased"></a>

## Multiplayer Foundation (Released in 0.6; Development History)

**Additional Bluetooth games and signaling order, 2026-10-26:** test locally
supplied 1916 Dogfight, 3D Constructo Combat and Absorbed on Retroid/emulator.
Dogfight and Constructo reach paired L2CAP gameplay; Constructo also returns
normally to the room. Absorbed exposes a shared signaling-order defect: snapshot
coalescing could move game authority after the peer offer. Fix that queue order
with a failing-before/passing-after regression test; three subsequent Absorbed room
preparations launch both games. Opening its server before guest discovery reaches
paired RFCOMM gameplay. Graphics/vendor-key compatibility remains open. This is local
Debug testing, not different-network or full-game acceptance. Pass 370 app JVM
tests and 65 Android network/bridge/lifecycle checks per target; installed Debug
hashes match. No new release.
[Exact fixture results and evidence](BLUETOOTH_GAME_SELECTION.md).

**Real Bluetooth game connection and repeat session, later 2026-10-25:** use
the unmodified, locally supplied BT Biplanes on Retroid and an emulator. Fix
shared small-write backpressure, consumed preparation surviving reentrant room
callbacks, and a late misleading Rejoin notice. The final pair connects through
the game's own Bluetooth menu twice in one room; normal exit by host, then guest,
returns both seats and requires fresh Ready. Pass 381 JVM tests and 65 Android
checks per target; installed APK hashes match. This is connection/return proof,
not complete-game or sustained movement synchronization acceptance. This edition
still has graphical artifacts. Release capabilities remain disabled; no public
APK/upload. [Fixture, exact checks and limits](BLUETOOTH_GAME_CHECK.md).

**Room-to-game workflow, later 2026-10-25:** Debug now connects installed-game
selection, exact-edition checks, Prepared/Ready, host launch, process attachment
and return. The room remains active while the game runs in another process.
Fix a live guest-return failure in the shared lifecycle rather than in a game.
378 JVM checks and 60 Android checks on each target pass. Paired dedicated-account
runs open Bounce Tales on Retroid and an emulator, in both host roles, and return
to the same room after process death. The final Debug artifact repeats the
Retroid-host scenario and both Android suites; installed hashes match.
This is startup/return proof, not a Bluetooth game match. Release capabilities
remain disabled; no public APK/upload. [Scope, artifacts and checks](ROOM_GAME_LAUNCH.md).

**Isolated game-process bridge, earlier 2026-10-25:** add a private, one-use launch
lease and bounded packet pipe into the separate game process. Verify installed
game bytes before attachment; wait before constructing the MIDlet; revoke the
connection on process death and keep a failed virtual adapter from falling back
to physical Bluetooth. Pass 361 JVM tests and 59 Android checks on each target,
including encrypted RFCOMM exchange with a separate-process fixture. Ordinary
Sudoku launch, restart and exit also work on Retroid through ADB input. This is
not a real multiplayer match: at this checkpoint the room's game picker,
coordinated launch and return were still missing. The later Debug workflow above
connects them; Release capabilities remain disabled. Debug
installs only; no public release/upload. [Evidence and limits](MIDLET_NETWORK_BRIDGE.md).

**Bluetooth peer bridge, later 2026-10-25:** connect the Java Bluetooth backend
to encrypted peer transport, including service metadata, multiple streams,
L2CAP framing, bounded receive credits and cancellation. Retroid and an emulator
exercise the actual game-facing APIs through two real Fluxer accounts in both
host roles, with a 256 KiB stream echo and packet/metadata checks. Room preparation
now requires an admitted current binding, exact local-content verification and
a successful transport handshake; Ready remains explicit. 353 JVM tests and
50 Android checks on each target pass. This is still not a real game match:
at that checkpoint the main-process room owner still needed the IPC bridge
recorded above, plus game selection, launch and return handling. Production
capabilities stay disabled. No release,
new screenshot or upload. [Implementation and device evidence](BLUETOOTH_PEER_BRIDGE.md).

**Secure peer core, 2026-10-25:** add a pinned Android ICE/DTLS/SCTP transport,
room/game/account/attempt binding, bounded fragmented signaling and explicit
disconnect/timeout handling. Retroid and an Android emulator exchange 100 ordered
binary packets each way using real dedicated Fluxer accounts for signaling only.
No gameplay packets pass through chat. Fix a real connection failure caused by
21-second device clock skew: use local monotonic attempt deadlines, not matching
wall clocks. 327 JVM tests and 33 Android checks on each target pass; native checks
also reject forged certificate fingerprints. Source preparation includes the dependency bundle and
APK license notices. This is a transport fixture, not a Java match: the production
room-to-game coordinator and virtual Bluetooth backend were not connected at
that checkpoint; the later bridge work is recorded above.
Production capabilities remain empty; no public release or Nextcloud upload.
[Exact build, tests and remaining limits](SECURE_PEER_TRANSPORT.md).

**Virtual Bluetooth adapter, later 2026-10-24:** implement Java-side discovery,
service metadata, RFCOMM streams and L2CAP packets behind the existing game APIs.
Add cancellation/lifetime fencing, bounded SDP copies and correct stream ownership.
312 JVM tests and 23 API/core checks on each of Retroid and an emulator pass.
At that checkpoint secure P2P and room-to-game launch were still missing. The
following transport work is recorded above; playable Internet multiplayer is still unavailable.
[Implementation, exact verification and remaining work](VIRTUAL_BLUETOOTH.md).

**Public directory deployment, later 2026-10-24:** the existing service now runs
v2 with a matching source/SQLite rollback snapshot; all 12 original records remain
unchanged. Public discovery/admission, guest departure, withdrawal, republishing
and close passed on Retroid plus an emulator, alongside two separate TrainerOS
test meetings. Fix stale-room joins and a merged service-source v1/v2 field leak.
294 JVM, four Retroid core and 26 service tests pass. Public release unchanged.
[Current evidence and captures](FLUXER_PUBLIC_DIRECTORY_CHECKPOINT.md).
The earlier checkpoint statements below about an undeployed service are historical.

**Directory coexistence and non-friend checkpoint, 2026-10-24:** the owner now
retains 32 TrainerOS listings and one independent AbyssME public room per account.
The isolated service patch preserves the actual deployed v1 meeting metadata and
passes 22 Python tests; it is not yet deployed. AbyssME also repairs slow inbox
polling starving queued controls and retains only safe provider error codes for
actionable delivery notices. After both accounts accessed the shared community,
the real non-friend pair passed admission, automatic friendship, cleanup and Keep
on Retroid plus an emulator (four successful role runs). Replayed admission/terminal history also consumes old
invitations without restoring membership. 292 JVM tests and four native core
checks passed.
[Current evidence and remaining gates](FLUXER_NONFRIEND_CHECKPOINT.md).

**Live pair checkpoint, 2026-10-24:** two authorized accounts exchanged messages
and established a friendship through the normal UI. Retroid and an Android
emulator then hosted/joined private rooms in both directions, retained membership
across activity recreation, exchanged heartbeats and completed leave/close.
The first run exposed a clock-skew defect: a roughly 22-second difference caused
valid invitations to be discarded. A shared bounded future-time tolerance fixes
room, directory, publication and contact deadline checks without accepting already
expired packets. Friends now displays its own contact status. **287 JVM tests,
12 Retroid chat/friend UI checks, one assisted sign-in and four live room role runs
passed.** No public APK/service update or playable-game claim.
[Evidence and remaining limits](FLUXER_LIVE_PAIR.md),
[real-account screenshots](../screenshots/development/2026-10-24-fluxer-live-pair/README.md).

**Live account checkpoint, 2026-10-24:** browser-approved sign-in succeeded on
Retroid with an email-verified test account. Two opt-in Android checks passed:
encrypted session restore in a new process/across activity recreation, and real
directory access. Opening Lobbies automatically joined the shared community;
membership was also visible in Fluxer's web client. The directory contained no
compatible rooms. This does not verify room publication, chat exchange, friends,
logout, physical gamepad input or online gameplay. The public APK and shared
service were not updated. [Evidence and reproduction](FLUXER_LIVE_ACCOUNT.md).

**Temporary room contacts** now connect the existing journal/negotiation actor to
admitted members, verified accounts and private messages. My room offers Keep as
friend and cleanup status. Manual Friends actions coordinate with automatic
ownership before their fresh GET/write, including delayed callbacks and full-tag
requests. A Keep acknowledgement cannot race a pending creation. Current-room
messages and directory replies have priority over unrelated recent conversations.
The final checkpoint passes **279 JVM tests and 34 Retroid Android checks**, plus
combined Debug builds/lint. [Implementation, two captures and limits](LOBBY_CONTACTS.md).
An initial disposable-mail registration failed. A later ordinary-mail test
account completed verification and the later pair checkpoint above covers real
friends/private rooms; the later non-friend checkpoint above verifies cleanup and Keep.
No release, server deployment, credentials or
private account material published.

**My room** now follows the directory: create an invite-only/open/approval room,
invite friends, accept/decline, approve requests, remove participants, leave/close
and share a credential-free locator with explicit join confirmation. The native
screen is bound to the room authority and provider DM transport. Readiness is
exact-game/generation gated; production online adapters remain empty, so Ready
is disabled rather than pretending a game is prepared. Public publication waits
for a correlated bot result and respects the AbyssME account quota. The server
result extension remains in PR #260, not deployed. The earlier room checkpoint passed 265 JVM,
32 Retroid Android and 19 shared-service checks, plus combined Debug builds/lint.
Room/provider data are fixtures; real two-account and physical-controller acceptance
remain open. [Implementation and limits](LOBBY_ROOMS.md),
[five labelled captures and exact artifacts](../screenshots/development/2026-10-24-lobby-rooms/README.md).

**Lobbies** now has a native directory screen with search, free-seat filtering,
expiry and account/error handling. First denied access automatically attempts to
join the verified shared lobby community; retry is explicit after a failed or
uncertain attempt. TrainerOS v1 and AbyssME v2 rooms are isolated. The updated
owner decision preserves 32 TrainerOS listings and one independent AbyssME room
per account, superseding the original shared single-room quota. The shared bot extension is
[TrainerOS PR #260](https://github.com/EriArk/TrainerOS/pull/260), not deployed.
Production game-adapter capabilities remain empty: game-free v2 rooms can appear,
with admission now handled by My room; no playable-game claim is enabled. The
initial directory checkpoint passed 222 JVM and 28 Retroid Android checks plus
15 shared-service tests. That suite used fixture memberships/rooms; the separate
live checkpoint above covers actual admission and an empty directory only.
[Evidence and limits](LOBBY_DIRECTORY.md),
[five device captures](../screenshots/development/2026-10-24-lobby-directory/README.md).

**Fluxer account** is now reachable from the Library menu and Settings in development
builds. It uses the official browser approval-code flow, remembers a verified
session in Android Keystore-encrypted, no-backup storage, and provides retry,
sign-out and explicit device-only removal. No app password form, embedded web
login or account requirement for single-player. Light/dark layouts and rotation
were checked on Retroid. [Account implementation and verification](FLUXER_ACCOUNT.md).

**Private text chats** are implemented in development: existing DM/group lists,
search, history paging, per-conversation memory-only drafts and explicit sending/
retry. Narrow screens use list-to-conversation navigation; wide landscape uses
two panes. Blocks, expired sessions, lost send responses and keyboard resize are
handled. [Chat implementation, evidence and limits](FLUXER_CHATS.md),
[fixture-labelled device screenshots](../screenshots/development/2026-10-24-fluxer-chats/README.md).

**Friends** now share the same account and chat screen: searchable Friends,
Requests and Blocked lists; add by full tag; accept/decline/cancel requests;
remove, block/unblock and open a direct conversation without sending a message.
Destructive actions require confirmation and a fresh relationship check. Lost
mutation replies trigger reconciliation, never automatic replay. Chat drafts
survive switching to Friends and back. [Implementation and limits](FLUXER_FRIENDS.md),
[fixture-labelled screenshots](../screenshots/development/2026-10-24-fluxer-friends/README.md).

The first Android Lobby Lite foundation reuses TrainerOS's temporary-friendship
protocol: admitted host/member pairs, account-private recovery journal, Keep as
friend and cautious bilateral cleanup. The host session model fences stale Ready
and preparation callbacks and produces a single launch attempt. A separate
L2CAP packet channel preserves message boundaries over a supplied ordered stream.

The room metadata and temporary-contact workflow are bound to account/UI/DM
delivery with Keep and manual-friend interlocks. See [contact evidence and limits](LOBBY_CONTACTS.md).
Virtual Bluetooth discovery and real online games remain unwired.
**Online multiplayer is not available.**
Existing physical Bluetooth and single-player launch paths are unchanged.
187 JVM tests and twenty-one Android instrumentation checks passed in the friends
checkpoint on Retroid, including a live anonymous Fluxer handoff/poll/cancel path.
Chat/friend device tests use an in-memory provider, not real contacts or message recipients.
Actual account approval and authenticated session restore now have the separate
live evidence above. Logout, chat exchange, friends and two-account gameplay have
**not** been verified live. Earlier account state-machine checks use fixtures;
the packet tests use loopback. A local Debug APK was installed separately; no public APK, bot,
server or Nextcloud deployment was changed. [Implementation, evidence and next
steps](MULTIPLAYER.md). Issues #34-37 remain open.

## Released in 0.5 Beta 1

The 0.5 release promotes the verified Java/Mophun enhancements from Debug-only
development to optional Release controls, while preserving existing defaults.
This includes xBRZ, CRT EasyMode, FSR, frame interpolation, Mophun CPU budget,
enhanced capture, Integer scaling and the shared Java cadence/input/import fixes.
Explicit experimental settings imported from a Debug profile now apply in
Release too. Symbian/N-Gage is retained without these new GPU options.

The following development sections record checks made before this promotion;
their Debug-only and unreleased wording describes those dated checkpoints,
not an additional feature gate in the 0.5 release. Signed upgrade verification
preserved all 327 readable external files on Retroid; internal data and two
inaccessible Mophun directories were not hashed. Java xBRZ, Mophun CRT and native
Snakes were checked in the signed app. No universal 60 FPS or complete-game claim.
See [release notes](releases/v0.5.0-beta.1.md).

## Development Evidence: Pixel-Aligned Scaling

Java and Mophun now offer **Display > Picture size > Integer**, also available
in Java's advanced scale selector. It uses the largest whole source-pixel
multiple that fits the available game area; if 1x does not fit, it falls back to
Fit downscaling instead of cropping. Filters, FSR, LCD effects, guest resolution
and emulation speed remain separate. Percentage scaling is inactive in Integer
mode. Existing modes/defaults and Symbian's native scale selector are unchanged.

Mophun's Canvas/GPU picture and LCD mask now share pixel-aligned geometry in
Integer mode, including odd sizes and rotations. Retroid checks include exact
GPU/Canvas pixel comparison, LCD boundaries, Java geometry/lifecycle, profile
serialization and live Deep Abyss touch layouts. This is unreleased source and
a locally installed Debug APK, not a public release update.
[Evidence and limits](checks/2026-10-23-integer-scaling.md).

## Development Evidence: Experimental Enhancements

xBRZ now performs expensive corner analysis at guest resolution and reuses the
decisions during enlargement, instead of repeating that work for every output
pixel. Retroid's paired captured-frame cost fell from about 44.2 to 6.9 ms;
this is GPU processing cost, not a claim of six times the game FPS. The selected
Deep Abyss frame matches exactly; synthetic comparisons differ by at most one
RGB code value. Defaults, CRT EasyMode and the Debug-only boundary are unchanged.
[Optimization checks and limits](checks/2026-10-23-xbrz-two-pass.md).

The owner selected **xBRZ and CRT EasyMode** from the standalone audition.
Both are now per-game presets in the Debug Java/Mophun Enhancements page, with
Try / Keep / Undo. Selecting either disables FSR, interpolation, smoothing and
LCD decoration without changing size, rotation, CPU/speed or controls. The
selected shader sources/notices are bundled; other audition shaders and game
captures remain local. Retroid verification covers GLES2 output, crop/rotation,
surface recovery, menu previews and persistence. Symbian and public release
APKs are unchanged; this is not a full-game compatibility or smoothness claim.
[Integration evidence and limits](checks/2026-10-23-retro-shader-integration.md),
[original 11-case audition](checks/2026-10-23-retro-shader-audition.md).

An owner visual-review set now compares the same frozen Deep Abyss first-level
frame through five Retroid GPU configurations: Pixel sharp, Smooth and FSR at
0/50/100% sharpness. Labelled full-frame sheets and matching crops remain local;
no commercial artwork is added to Git. Ten targeted Retroid checks passed.
These are diagnostic composites, not evidence of complete-game acceptance or
motion quality. Runtime/release gates are unchanged; owner visual review remains
open. [Reproduction and limits](checks/2026-10-23-visual-review.md).

Small sprites on verified uniform backgrounds can now occupy their intermediate
positions, including across flow-tile boundaries. Static HUD details remain fixed;
ambiguous directions, conflicting neighbors and occlusion prefer current real
pixels. This is bounded sparse-motion recovery, not general object segmentation.
Mophun GPU surface destruction also invalidates presentation/capture readiness and
old frame acknowledgements, preventing stale requests across recreation. The local
Debug build passed 102 selected Retroid checks, 49 emulator GPU checks and 75 JVM tests. No public APK
update. [Evidence, cost and limits](checks/2026-10-23-sparse-motion.md).

The shared Java/Mophun interpolator now uses one pixel-rounding decision for
both source frames, fixing wrong intermediate pixels on odd displacements.
It rejects nearly equal opposite-direction matches in repeating patterns instead
of guessing a direction. Live presentation also refreshes its interpolation
phase after motion-pass preparation, skipping a transition that has expired.
Both shader defects reproduced on Retroid before repair. The final local Debug
build passed 94 selected Retroid checks and 75 JVM tests; Deep Abyss reached its
first-level introduction with effects active. No end-to-end latency or complete-
game acceptance is claimed. [Evidence and limits](checks/2026-10-23-motion-rounding.md).

Debug builds now have a per-game **Display > Enhancements** page using Try /
Keep / Undo. Java OpenGL ES presentation supports an AMD FSR 1.0 EASU/RCAS
adaptation and a separate motion-estimated intermediate-frame prototype. Mophun
now has an optional GLES presentation adapter using the same pipeline and load
protection, with its existing Canvas output retained as the fallback.
The Debug Enhancements page now offers **Pixel sharp / Smooth / Enhanced (FSR)**
image presets and a separate Fine tuning page. Existing custom values are inferred,
not migrated or overwritten; motion interpolation and CPU/speed remain independent.
Same-frame GPU comparisons confirm that FSR can soften pixel art, so it is not
automatically enabled as a universal visual upgrade.
Mophun screenshots and automatic missing artwork can now capture that enhanced
image, or retain source pixels through the per-game Enhanced / Original choice.
Rotation is preserved without capturing control overlays; existing user-picked
artwork keeps priority. Capture does not advance interpolation history. Unavailable
GPU capture falls back to a completed source snapshot taken at the shutter.
Mophun supports an independent 100-300% instruction-slice budget; this is not a
calibrated phone CPU frequency. Java/ART has no emulated phone CPU clock.

All image effects default off. Release builds hide the page and ignore these
experimental runtime values, including imported profiles. No new APK was
published. No Symbian CPU change or Symbian GPU enhancement path is included.
Interpolation uses a source-paced presentation window capped at 50 ms and can introduce artifacts;
it does not improve logic/input rate. No universal 60 FPS or automatic game
enhancement profile is claimed. Retroid is available again. The existing public
Beta 3 Revision 1 release page was rechecked on October 23; no release mutation.

[Implementation and limits](EXPERIMENTAL_ENHANCEMENTS.md),
[initial device evidence](checks/2026-10-23-enhancements.md),
[latency, artifact and GPU refinement](checks/2026-10-23-enhancement-refinement.md),
[guest-buffer unlock and coherent submission checks](checks/2026-10-23-enhancement-upload.md),
[fused final sharpening](checks/2026-10-23-enhancement-presentation.md),
[EASU flat-region optimization and software-renderer fallback](checks/2026-10-23-easu-flat-regions.md),
[interpolation artifact guards](checks/2026-10-23-motion-guards.md),
[source-paced interpolation and submission timestamps](checks/2026-10-23-interpolation-cadence.md),
[interpolation load protection](checks/2026-10-23-interpolation-load.md),
[Mophun GPU presentation integration](checks/2026-10-23-mophun-gpu.md),
[enhanced/original screenshot and artwork export](checks/2026-10-23-mophun-capture.md),
[image presets and sharpness comparison](checks/2026-10-23-image-presets.md).

The enhanced Java path now releases the guest-buffer lock after texture upload;
motion/FSR work and presentation no longer hold it. Submitted geometry and frame
identity are captured together, without an extra CPU image copy. This allows
guest drawing/input to continue during effect processing, but does not remove
driver upload stalls or prove a game-wide FPS/input-latency gain.

Final sharpening now shares the Canvas presentation draw rather than using an
extra full-output texture and copy. The equations, guest resolution and effect
defaults are unchanged; quality is checked against the retained texture-output
path. This saves about 2.64 MiB of RGBA target storage at 720x960, not a promise
of an equivalent FPS increase.

EASU now avoids redundant sample-coordinate work and skips full filtering where
the nearest four colors are exactly identical. The hardware shortcut preserves
the original deringing result; software renderers use a branchless equivalent
to avoid a measured SwiftShader slowdown. Gains depend on scene content, and
detailed images can have a small overhead. This remains Debug-only development,
not a claim of higher guest FPS or universal GPU performance improvement.

Interpolation now checks diagonal patch details, rejects unsupported border
matches and verifies both motion endpoints before warping. A small GPU-only
scene-cut guard prevents accidental local matches from leaving ghosts after
broad transitions. New/disappearing pixels retain the current real image when
the block motion cannot explain them. These are shared image-based rules, not
game-specific fixes. Conservative fallbacks and the four-pixel search limit
remain; this is still an opt-in Debug prototype, not artifact-free frame generation.

Intermediate timing now follows the completed guest frame, not its later GPU
upload. At stable 20/25/30 FPS, interpolation spans the source interval instead
of accelerating then holding. The delay budget is now up to 50 ms rather than
33.3 ms; this is an explicit smoothness/latency tradeoff, not faster input or
game logic. Late rendering consumes the existing window, and variable cadence
does not rewind the presentation timeline. Real GPU stalls, sparse motion and
frame drops remain limits; no measured input-to-photon improvement is claimed.

Under detected rendering pressure, interpolation now temporarily yields to real
frames and stops its extra redraw chain. It returns after a cooldown and healthy
submissions, without changing the user's FSR/sharpness or saved settings. A
zero-timeout EGL completion probe supplements CPU submission timing where EGL
1.5 is available; unsupported devices keep CPU-only protection. This is not a
precise GPU timer or a guarantee against every slowdown. Effects remain opt-in
Debug development; no public APK update.

## Development Evidence: Twenty-game Java Sample

An Android-emulator sample of 20 supplied Java variants exposed shared problems:
short GameCanvas button taps could disappear between polls, interrupted prepared
installations could be reused despite empty files, and Canvas controls could
remain over native LCDUI menus. These paths have been corrected without
game-title exceptions. Reimporting the original source preserves the existing
game's settings and RMS data.

The sample includes MIDP 1.0, ordinary Canvas, GameCanvas, Nokia APIs and four
M3G-reference games. Checkpoints range from startup menus to running scenes;
this is not a claim that all 20 games are fully compatible. Fixed-resolution
variants still expose auto-size limitations. Retroid is unavailable, and audio,
full-game saves and physical-controller acceptance were not established.
See the [fixture matrix, fixes, checks and remaining findings](checks/2026-10-20-java-game-sweep.md).
No public APK update; these improvements are unreleased source.

## Development Evidence: Java Frame Cadence

Corrected accumulated scheduler oversleep in the shared Java frame limiter and
a lost-redraw race in parallel Canvas presentation. No new CPU-frequency setting,
default renderer change or guest-clock acceleration. The Retroid collection's
Metal Slug Mobile Impact has its own approximately 10 Hz loop; these corrections
do not remove that game-owned limit or claim 60 FPS support.

Fresh checks: 49 JVM passes and 37 Android 15 phone-emulator passes, including
live frame pacing, Canvas lifecycle and guest clocks. Retroid is unavailable.
See [fixture identity, before/after evidence and limits](checks/2026-10-20-java-frame-cadence.md).
No public APK update in this checkpoint; the release availability above was last
verified on 2026-10-19, not rechecked live in this investigation.

## Released in Beta 3 Revision 1: Fast-forward

Published as an update to Beta 3: temporary per-game 150/200/300/400% speed,
controller Hold/Toggle mapping including trigger axes, and optional touch
shortcut/direct game-menu command across all three engines. Original speed and
frame cap return on stop; activation is not persisted. Settings use Try/Keep/Undo.
Native clock/audio and Retroid shared checks passed, with live Java/Mophun/N-Gage
shortcut flows and phone-emulator checks. Final signed APK upgraded Retroid from
308 to 309; all 329 readable external-file hashes matched and the library reopened.
See [revision verification](releases/v0.4.0-beta.3-r1-checks.md) and
[behavior and limits](FAST_FORWARD.md). Requested 4x is not guaranteed gameplay
acceleration; Little Big City and Green Farm were not individually verified.

## Released in 0.4.0 Beta 3

**Published 2026-10-19:** signed `0.4.0-beta.3`, code 308,
combines the library, LCD/export and portable-title work below. Clean release,
APK guards and lint passed; 39 fresh JVM checks passed. Installed over signed
Beta 2 on Retroid, with all 329 readable external-file hashes preserved before
launch; the 40-game library reopened. Fresh phone-emulator checks: 21 passes,
one optional capture skip. The final committed-source APK also passed build,
guards, lint and 39 JVM checks, then installed over the candidate with all 329
readable file hashes retained. Published with three matching source bundles and
checksums. [Release notes](releases/v0.4.0-beta.3.md),
[evidence and limits](releases/v0.4.0-beta.3-checks.md).

**Portable native titles:** custom Symbian/N-Gage
titles now travel in phone backups, stay independent between restored phones,
and survive rescans and subsequent exports. Existing local names migrate;
older backup formats still restore. New version-3 archives require the updated
app on the receiving device. Retroid: 21 backup/artwork checks and the complete
restore/launcher-title/native-startup UI flow passed. See
[transfer evidence](checks/2026-10-19-phone-titles.md). These checks preceded
publication and used the isolated debug package, not the signed APK.

**Library navigation and card editing:**
Recent/Favorites now combine with a persisted platform filter. Library navigation
remembers a stable game/scroll anchor; Play last starts the latest recorded game
across platforms without claiming save-state resume. Java/Mophun favorites are
available directly in touch game options. Edit card groups title and artwork
actions across engines; native title overrides survive rescans without changing
guest files. Async filtering and late native-selection restoration were corrected.
The later [title transfer follow-up](checks/2026-10-19-phone-titles.md) adds native
title overrides to phone backups; both changes are included in Beta 3.
Retroid and phone-emulator checks/captures are documented in the
[library checkpoint](checks/2026-10-19-library-session.md).

**LCD effects and screenshot export:** included in Beta 3, not in Beta 2.
LCD Soft / LCD Classic effects now work on Java Canvas, Mophun and Symbian/N-Gage
presentation, with Off by default. Display offers one intensity slider, live
Try / Keep / Undo and per-game persistence. The original GPU optical mask follows
guest pixel size and rotation, excludes controls/letterboxing, and fades its grid
at small scales. No renderer replacement, frame history or GPU readback.
Retroid Mophun/native and emulator Java UI trials passed; each environment passed
34 focused checks. A short Mophun menu presentation sample showed no additional
jank, not a universal performance guarantee. A follow-up replaces the minified
repeating texture with pixel-aligned lines to remove uneven grid bands, and adds
per-game Clean / With LCD effect screenshot export. See the separate
[export and grid correction checkpoint](checks/2026-10-19-lcd-export.md) for its
verification and limits. No website or Nextcloud deployment in this release.
[Behavior](SCREEN_EFFECTS.md), [evidence](checks/2026-10-19-lcd-effects.md),
[captures](../screenshots/development/2026-10-19-lcd-effects/README.md).

## Released in 0.4.0 Beta 2

**2026-10-18: published in 0.4.0-beta.2, code 307.**
The signed APK passed an in-place Retroid upgrade and touch-layout persistence
checks. All 329 readable external files retained their hashes before first launch.
Fresh checks: 39 JVM passes, 66 Retroid and 36 emulator instrumentation passes
(one optional capture skipped on each device). Signed and debug evidence remain
separate. [Release verification](releases/v0.4.0-beta.2-checks.md) and
[fresh screenshots](../screenshots/releases/v0.4.0-beta.2/README.md).
No website or Nextcloud deployment. Earlier local-only checkpoints below are
historical evidence; these changes are now included in the public APK.

- **Visual styles:** Classic, Retro LCD and High contrast, independently of
  Light / Dark / System brightness. Shared palette roles cover the library,
  menus, mapper, installer and modern touch controls. Retro adds LCD colors and
  inset borders; High contrast uses flat controls and stronger outlines. Game
  pixels and imported artwork are unchanged. Engine activities refresh the main
  process appearance snapshot instead of relying on stale process preferences.
- **Touch layout editor:** Controls > Edit touch layout opens a detached preview.
  Choose Phone/Gamepad, preview either orientation, drag or nudge control blocks,
  resize them, and select button theme/opacity. Layout and orientation placements
  are separate and per-game. Cancel discards the draft; Use layout feeds the
  existing Try changes / Keep / Undo workflow. Controls remain in their lanes,
  outside the game area. Existing profiles without placements retain their layout.
- **Compact library:** near-square galleries can fit two complete artwork rows;
  header filters adapt to font size and remain available through Collection in
  the menu. Compact list rows and controller-only hints reduce wasted space.
  Selection is retained when rebuilding the view. The editor also adapts its
  split layout to available space and the user's text size.
- **Symbian/N-Gage artwork:** native game actions now expose the same Artwork
  menu with separate Icon / Cover selection and Use automatic. Overrides are
  stored by phone-system identity and game UID, outside generated artwork, so
  index refreshes and renaming do not replace them. Picker results support native
  negative IDs and activity recreation.
  [Implementation and checks](checks/2026-10-18-symbian-artwork.md).
- **Artwork in phone backups:** custom Symbian/N-Gage covers and icons now
  travel with each virtual phone. Restore keeps them inside the new phone's
  staged directory and binds them to its new identity; originals are unchanged.
  Re-export preserves edits and resets. New version-2 archives require the new
  implementation; existing version-1 backups still restore without artwork.
  Images and archive contents are validated before publication.
  [Verification and limits](checks/2026-10-18-symbian-artwork-backup.md).

Builds, automated checks and Retroid/emulator UI evidence are recorded in
[the visual polish checkpoint](checks/2026-10-18-visual-polish.md).
These results do not establish physical phone acceptance, full-game compatibility
or manual controller comfort. The old Java legacy keypad editor is unchanged.

## Released in 0.4.0 Beta 1

The following implementation checkpoints were originally recorded before
publication; their "no release" statements refer to those individual checks.
All changes in this section are now included in 0.4.0-beta.1.

October 18: prepare **0.4.0-beta.1**, code **306**, as one adaptive APK rather
than separate Handheld and Phone downloads. The primary `fdroid` artifact keeps
`io.github.eriark.abyssme`; library/settings screens no longer lock landscape.
Existing per-game orientation, mapping and presentation choices remain intact.
Connected controllers retain library focus behavior and compact fullscreen menus.
The legacy `phone` flavor remains for migration/testing, not public distribution.

All three engines share per-game **Control mode: Auto / Touch / Controller** and
**On-screen buttons: Auto / Always / Off**. Automatic visibility follows attached
gamepad/joystick devices, including built-in controls, without treating a mouse
or keyboard-only device as a gamepad. Hiding controls returns their screen area
to the game. Reconnection never automatically resumes a disconnected session;
removal releases input, cancels Select tracking and opens/defers the game menu.
Legacy Java touch cancellation also releases guest keys without activating its
menu key. Existing Java MIDlet lifecycle pause semantics remain unchanged.

**Library transfer > Move from AbyssME Phone** links the backup migration paths.
Java/Mophun and Symbian whole-phone backups remain separate. Original installs
are left intact; app-wide preferences and old Phone launcher shortcuts do not
transfer. No automatic access to another Android package's private files.

Combined and base unified debug builds, controller/overlay regressions, backup
round trips and real Java/Mophun/Snakes menu workflows were checked. The signed
release rehearsal now also passed the in-place code-305 upgrade and menu-driven
Phone Java migration: 324 pre-launch file hashes retained; both migrated RMS
files and all 55 previous profile values preserved. Physical Bluetooth/USB
unplug/replug remains unverified. Publication is recorded above.
[Signed release rehearsal](releases/v0.4.0-beta.1-checks.md).
[Verification, captures and limits](checks/2026-10-18-unified-apk.md).

October 18: replace the full-width settings preview strip with a compact
approximately 176x52 dp overlay shared by Java, Mophun and Symbian. A stable
countdown sits beside save/undo icons with 48 dp touch targets, accessible names,
tooltips and controller focus styling. The panel stays dark in either app theme,
does not resize the game or steal its focus, and leaves the shortcut row clear.
Keep/Undo remain available through the game menu as well.

Retroid and the Android emulator each passed 32 UI/settings checks, including
240x240 layouts and font scales up to 2x. Two real Java/Mophun display-trial
workflows passed on Retroid, with portrait/landscape captures inspected.
Both combined debug variants built; no new beta or APK distribution.
[Evidence and limits](checks/2026-10-18-compact-preview.md).

October 18: fix Java resize notification ordering when a frame is already queued,
coalesce stale resize notifications to the current dimensions, and defer pending
size callbacks while the game is in the background. On return, the game receives
its new size before show/paint, including GameCanvas buffer resizing.
Also fix GLES screenshots that could be black despite a visible game frame:
capture now explicitly renders before reading pixels and retains the captured
dimensions through conversion.

Three queue regressions and one screenshot regression failed before their fixes.
Afterward, Retroid and the Android 15 emulator each passed 61 checks. A real
Age of Empires II Deluxe workflow passed four resolution trials, Home/return,
game-image capture and Undo without restarting. Inspected captures show startup
and in-game pause screens, not gameplay acceptance. Both combined debug variants
built; no beta or APK distribution was performed.
[Evidence and limits](checks/2026-10-18-resize-resume.md).

October 18: preserve the last Java game frame when changing scale, rotation or
smoothing without changing the game's logical resolution. These host-only
changes previously called the game's paint callback and could overwrite a frame
submitted through direct-flush APIs with stale or empty graphics. Actual guest
resolution changes still receive resize/repaint callbacks. This is a shared
renderer fix, not a title-specific workaround or a claim that all black-screen
startup problems are solved.

Both new regressions failed before the fix. Afterward, 56 checks passed on
Retroid and 56 on the Android 15 emulator, covering software, GLES and hardware
surface rendering. Two real Java/Mophun display-trial workflows passed on
Retroid; the Java capture shows its own pause screen, not gameplay acceptance.
Both combined debug variants built, 38 JVM tests passed per variant and lint
reported no errors. No new release or APK distribution.
[Evidence and limits](checks/2026-10-18-display-presentation.md).

October 18: open Mophun games directly from **ZIP or 7z**, without extracting
them manually. Archives containing several JAR/MPN games use the existing game
chooser; only the selected payload is written out. Single-game archives skip
the chooser. The combined Symbian build now routes Java/Mophun 7z archives to
this installer instead of the native-game importer. Reimporting the same MPN
reuses its installed card and leaves saves/settings intact.

Bounded extraction rejects unsafe/duplicate paths, damaged inputs and oversized
payloads. Retroid passed 25 import/routing checks plus 31 existing folder/transfer/
source-alias regressions; the Android 15 emulator passed 17 import checks.
A real mixed ZIP on Retroid reached the selected Mophun game's rendered menu.
Both combined debug variants built; this is not full-game compatibility or a
public APK update. Nested archives, bulk installation and password-protected
archives are not added. [Evidence and limits](checks/2026-10-18-game-archives.md).

October 18: **Add folder** now discovers loose Mophun `.mpn`, Java `.kjx` and
standalone `.jad` files alongside JAR/ZIP/7z. Same-name JAR/JAD pairs produce one
entry. Scanning reports inaccessible subfolders and traversal limits instead of
quietly reporting an empty/successful scan. The completion count comes from the
committed database transaction, distinguishing new games from existing entries.
Rescans preserve installed cards, favorites, artwork and play history. Mophun
installation promotes its discovered card and remembers validated source copies;
it does not leave a second pending card or change installed saves/profiles.

Both Java/Mophun and combined debug variants built. Retroid and the Android 15
Phone emulator each passed 26 focused folder/import checks. The emulator also
passed system-picker folder selection, recursive MPN discovery, installation,
visible game-menu launch and repeat selection without a new pending card.
That earlier folder-only batch did not add archive extraction (now covered above), Symbian loose-file indexing, firmware
discovery, automatic folder watching or duplicate detection before reading game
bytes. [Evidence and boundaries](checks/2026-10-18-game-folders.md).
No new beta or distribution APK was published.

October 18: shared Java media/tone playback, session-owned Mophun MIDI and
Symbian's common PCM output now follow per-game emulation speed. Tempo and pitch
change together; this is not pitch-preserving time stretching. Changing settings
does not resume paused/prepared audio, and a rejected backend rate cannot block
return to normal. Java's MMAPI time base follows the guest clock; native media
positions account for previous speeds and paused output rather than jumping.
Normal 100% playback is preserved. No extra setting, title-specific timing rule,
newly enabled Mophun PCM support, save mutation or replacement release asset.

Both combined debug variants built; 32 JVM checks per variant passed and lint
reported zero errors (403/410 warnings remain). Retroid and the Android emulator
each passed 36 audio, guest-clock, FPS and settings checks; native helper suites
also passed on Retroid. Five live UI checks passed, including Deep Abyss/Snakes
speed trials and Snakes restart/background return; two opt-in fixtures were skipped.
Audio evidence is
measured playback position/duration and waveform output, not listening approval.
[Implementation, runtime checks and limitations](checks/2026-10-18-audio-speed.md).
These changes are not in the signed beta.6 downloads.

## Changes Released in Beta.6

October 18: Mophun and Symbian/N-Gage now expose **Frame rate limit** in
**Game menu > More** and **Display**, matching Java's presets: Unlimited,
15, 20, 25, 30, 50 and 60 FPS. Changes apply live through Try / Keep / Undo
and persist per game (also per virtual phone for Symbian). Old native profiles
retain 60 FPS. Java's existing saved limit remains independent.

Mophun uses the shared monotonic pacer instead of a second hidden 60 FPS cap.
Symbian applies the limit to swaps, window redraws and direct-framebuffer
polling; Unlimited avoids division by zero and unnecessary guest sleeps.
This controls frame pacing, **not emulation speed in percent**, and does not
promise that every game will reach the selected FPS or fix every fast game.
Both debug variants built, shared tests passed on Retroid and the Android
emulator, and Retroid live-menu checks passed in Deep Abyss and Snakes.
[Evidence and exact boundaries](checks/2026-10-18-native-frame-rate.md).
Included in beta.6; the older beta.5 APKs expose this setting only for Java.

October 18: separate per-game **Emulation speed** presets
50 / 75 / 100 / 125 / 150 / 200% are implemented for Java, Mophun and Symbian.
More and Display use live Try / Keep / Undo. Java's original installed files
and saves stay intact while guest timing hooks are prepared in private cache.
Resource-only imports need the original JAR to enable this control.
Retroid and Android 15 emulator each passed 29 timing/settings checks; Retroid
live menu trials passed in Java, Deep Abyss and Snakes. Native clock/FPS tests
also passed. **Audio remains at normal tempo**, and busy-loop/frame/audio-paced
games need not follow the percentage exactly. This is not a universal speed
fix. [Implementation evidence](checks/2026-10-18-emulation-speed.md).
Signed Beta 6 publication and upgrade checks are tracked in the
[release record](releases/v0.3.0-beta.6-checks.md). Final signed Handheld and
Phone launch/settings checks passed on Retroid. Its official Handheld is now
code 305; the temporary Phone installation was removed with its data retained.
All 323 readable external Handheld files kept their pre-upgrade hashes before
launch; protected/private files were not independently hashed.

October 18: bounded native Symbian file reads, section reads and writes by the
guest buffer and file length; removed an unsafe beyond-EOF write and retained
partial-read byte counts. Application lookup and launch now share the guest
kernel lock. These are shared engine changes, not title-specific settings.

Both combined debug variants built; 29 JVM tests per variant and lint passed
(zero errors, existing warnings remain). Retroid passed 86 native transfer
boundary cases, byte-transfer checks and the existing capture/card checks.
Snakes retained a visible title screen across a menu restart and returned to the
library. Native Asphalt 3 reached a race, but the same test caught a blank frame
after restart. **Asphalt cold/repeated launch stability is still unresolved.**
Audio, save round trips and complete-game compatibility are not claimed.
[Exact changes, checks and limitations](checks/2026-10-18-symbian-file-transfers.md).
Included in the combined beta.6 APKs. Debug artifacts remain local.

## Changes Released in Beta.5

Beta.5 repairs a reproduced Java startup deadlock: games
waiting for Canvas visibility inside startApp() can now proceed. Age of Empires
II Deluxe 02.00.35 reached Quick play on the Phone emulator and Retroid; physical
Retroid touch navigation, pause/resume and exit were checked. Six startup cases
and 21 existing Canvas cases passed on the emulator. Real Mophun Phone appearance
and Snakes shared-control UI checks passed on Retroid. This is not Android 16,
Deluxe 02.00.39, audio/save or full-campaign acceptance.
[Cause, regression coverage and limits](checks/2026-10-18-java-startup.md).

October 18: fixed shared Java drawing-buffer and GLES lifecycle problems during
live screen changes. Improved automatic setup for explicit LG width/height and
Nokia original-versus-target resolution declarations. Existing saved settings
stay unchanged. Transfer now retains chosen folders and pending access requests
across Android process recreation, without silently repeating an import.
Symbian session callbacks and background pause handling were hardened.
Stable-size Java GLES frames now reuse texture storage instead of reallocating
it every frame; a measured performance improvement has not been established.

Both base and combined developer variants built with zero lint errors. The final
Phone emulator suite passed 98 selected checks. A subsequent physical Retroid
run passed 100 checks including the final picker-result and texture-reuse changes.
Snakes passed two native UI checks, including three consecutive restarts and
Home/return cycles with guest-picture capture. These are development results,
not new release APKs or full-game
compatibility claims. The existing frame limiter gained additional actual
Canvas/GameCanvas-path checks, not a universal game-speed setting.
The emulator also recovered a real DocumentsUI save-folder selection after
process death and returned to review with saves included, without auto-importing.
Bounce Tales completed live size trials/Undo, restart and exit in the final Phone
emulator build and combined Handheld debug build on Retroid; inspected game
images remained visible. No full-playthrough claim.
[Details, local fixtures and limitations](checks/2026-10-18-runtime-transfer.md).

Phone touch controls now offer **Button theme: Follow app / Dark / Light** per
game, independently of the app's appearance. Top game shortcut buttons follow
the same selection; settings dialogs retain the app theme. The standard Phone keypad has
raised key faces, larger digit labels, alphabet legends and tactile marks on 5;
landscape navigation uses a connected D-pad. Gamepad controls share the theme
choice. Existing profiles keep Follow app; Legacy keyboard colors and Handheld
defaults are unchanged. These changes are included in beta.5, not beta.4 APKs.
[Verification](checks/2026-10-18-phone-touch-appearance.md).

Phone's top game shortcuts now open from a small edge arrow, overlay the game
and collapse after five seconds without use. The previous portrait shortcut-row
reservation is removed; normal gameplay taps do not open the panel. Handheld
behavior is unchanged. This is included in beta.5.
Final verification: 43 selected Phone emulator checks, 34 shared-component
checks on Retroid, and a real Phone settings/relaunch/auto-hide UI case passed.
Fresh development captures (local device capture)
show both touch layouts and orientations; they are not public-beta screenshots.

## Changes Released in Beta.4

October 17: **Library menu > Cover format** offers Automatic, Wide and Portrait.
Gallery uses aligned cards and fits complete covers, including wide banners,
without rewriting artwork files. Square and near-square screens use the compact
header and a game-focused layout without a squeezed detail pane. This changes
the launcher, not the emulated game's aspect ratio.

**Restart game** is available in the shared Java, Mophun and Symbian game menu.
It asks for confirmation, uses saved settings and discards unconfirmed previews.
It is a recovery shortcut, **not a fix for every black screen after display
changes**. Restart can lose unsaved progress. An old Symbian menu callback that
paused the replacement session was fixed during verification.

Both developer variants built; base JVM suites passed 29 tests each and lint
reported zero errors. Gallery/menu checks ran on Android emulators and the
physical Retroid Pocket Classic. Bounce Tales, Deep Abyss and Snakes returned to
their game menus after restarting on Retroid. This does not establish full-game,
audio or save-roundtrip compatibility. No physical RG Cube was available.
[Checks and limits](checks/2026-10-17-gallery-restart.md),
development screenshots (local device capture).
The development checks above preceded release packaging. Beta.4 is now published
as a new release; no older APK was overwritten. Final signed-build checks and
their distinct limits are recorded below.

## Changes Released in Beta.3

This is the concise handoff for website copy and announcements. The linked
development checks preserve their original dates, variants and limitations;
their counts are not new final-release test results.

| User-visible change | Evidence |
| --- | --- |
| Light, Dark and Follow system appearance; more readable narrow mapper | [Appearance](checks/2026-10-15-light-theme.md) |
| Phone can hide Display and Screenshot independently while retaining Menu | [Shortcuts and feedback](checks/2026-10-15-phone-shortcuts-feedback.md) |
| Tactile feedback for Phone/Gamepad touch keys across three engines, with Try / Keep / Undo | [Shared touch policy](checks/2026-10-15-phone-shortcuts-feedback.md); human perception remains unverified |
| Java screen startup, switching and pause/resume fixes without per-title exceptions | [Canvas lifecycle](checks/2026-10-15-canvas-lifecycle.md) |
| Original JAR filename size/phone hints supplement metadata without resetting existing profiles | [Automatic setup](checks/2026-10-15-source-hints.md) |
| Per-game FPS presets and monotonic frame pacing | [Java controls](checks/2026-10-15-frame-rate.md), [native controls released in beta.6](checks/2026-10-18-native-frame-rate.md); not a universal speed fix |
| Identical Java imports can reuse existing games/saves or create an intentional separate copy | [Duplicate imports](checks/2026-10-15-source-aliases.md) |
| Better external-launcher cancellation/exit paths and native `.abyssme` launch files | [Beacon](checks/2026-10-15-beacon-launcher.md), [other frontends](checks/2026-10-15-import-launchers.md); ES-DE unverified |
| ROM/RPKG ZIP/7z import, persistent errors and Java version/vendor information | [Import and information](checks/2026-10-15-import-launchers.md) |
| Guarded SIS/SISX removal from the exact virtual phone | [Native uninstall](checks/2026-10-15-symbian-uninstall.md); card-only/N-Gage 2.0 removal unsupported |
| N-Gage cards remain visible beside ordinary SIS games on the same phone | [Mixed-library fix and signed-device check](releases/v0.3.0-beta.3-checks.md) |

## Final Release Evidence and Post Assets

- Current 0.4.0 Beta 2 signed upgrade, touch persistence, build/source and
  download evidence is in the [verification record](releases/v0.4.0-beta.2-checks.md).
  [Five captures](../screenshots/releases/v0.4.0-beta.2/) show Retro Grid, visual
  styles, touch editor, mapper and the Java main menu above the numeric keypad.
  Retroid now has the unified code 307. Original game configuration was restored.
  The [Beta 1 migration evidence](releases/v0.4.0-beta.1-checks.md) remains valid
  as a dated earlier checkpoint, not a newly repeated migration test.
- [Beta 6 evidence](releases/v0.3.0-beta.6-checks.md) and its
  [captures](../screenshots/releases/v0.3.0-beta.6/) remain historical records.
- The following beta.5 checkpoints are retained as historical evidence, not
  relabeled as new beta.6 tests.
- Both signed beta.5 variants built cleanly and passed APK-content guards,
  29 JVM tests each and lint with zero errors (404/411 warnings remain).
- Both final signed variants installed on Retroid. Phone Deluxe 02.00.35
  reached Quick play, accepted touch navigation and portrait preview/Keep,
  and restarted in a new Java process. Its top shortcuts auto-hide without
  moving the game picture. Handheld Deep Abyss reached gameplay; native Snakes
  reached its Single Player menu. Full-game/audio/save acceptance is not claimed.
- At the beta.5 checkpoint, Retroid had Handheld code 304. The
  temporary production Phone package was removed with data retention; isolated
  developer packages were not purged. The Handheld library retained 39 entries
  and all 323 readable external files matched hashes across the upgrade. Two
  protected Mophun directories were not readable; this is not a full save audit.
- [Final APK checks and limits](releases/v0.3.0-beta.5-checks.md) distinguish
  signed-device checks from earlier debug/emulator regression coverage.
- On October 16, 30 more user-supplied Java games were installed on Retroid;
  the reopened library shows 39 entries. Gravity Defied reached its track and
  is favorited. This is device-only provisioning, not a release or a full-game
  compatibility claim. [Collection checks](checks/2026-10-16-retroid-collection.md).
- [Fresh beta.5 screenshots](../screenshots/releases/v0.3.0-beta.5/) contain seven
  real, unretouched final-APK captures for posts and the website. Old promotional
  folders were removed from the current tree; historical links use pinned commits.
  Earlier release/development evidence remains explicitly dated, not relabeled.

Remaining limits: intermittent Ghost Recon startup, native Asphalt cold relaunch,
automatic compatibility choices, broader Symbian support, ES-DE, Samsung Android
16 and human tactile/controller acceptance. Do not announce universal compatibility.

## Historical 0.1.0 Beta.2 Baseline

The older beta has Gallery/List/Grid, search, favorites, folders, per-game
settings, controller mapping, artwork, first-launch compatibility preparation,
and separate Handheld/Phone APKs. Phone provides virtual keys and direct touch.
It accepts JAR/JAD and archive sources through Android's file picker.

An Android launch-intent entry point exists for external frontends. Do not say
ES-DE or Beacon is fully verified: real cold/warm launch and return testing is
still tracked in [#7](https://github.com/EriArk/JavaEmulator/issues/7).
See [beta.2 release notes](releases/v0.1.0-beta.2.md) for the released scope.

<a id="included-in-the-current-beta"></a>

## Historical 0.4 Feature Baseline (Retained in Later Releases)

The 0.4 beta combines phone and controller use in one APK, retaining the shared
Java/Mophun/Symbian menu and embedded native integration. It requires arm64-v8a and
Android 10+. System files can be provided before games; setup explains missing
requirements, retains imports and reuses compatible components. Native games
join the common library. Numeric/Gamepad touch decks, controller mapping,
display controls, screenshots and whole-phone backups share the same app.
See [release notes](releases/v0.4.0-beta.2.md) for user-facing details and limits.

This historical feature summary includes retained 0.2/0.3 features and the 0.4/0.5 additions:

| Area | Current development behavior | Evidence / boundary |
| --- | --- | --- |
| Image presets and scaling | Released opt-in Java/Mophun Pixel sharp, Smooth, FSR, xBRZ and CRT EasyMode; separate Integer picture size and enhanced/original Mophun capture | [Options](EXPERIMENTAL_ENHANCEMENTS.md), [signed 0.5 checks](releases/v0.5.0-beta.1-checks.md); Java GLES required, no Symbian GPU integration |
| Experimental motion and CPU budget | Optional Java/Mophun frame interpolation; independent Mophun 100-300% instruction budget, original defaults retained | [Boundaries](EXPERIMENTAL_ENHANCEMENTS.md); not universal 60 FPS or cycle-exact CPU overclocking; November 16 adds approximate SDK-calibrated VM pacing |
| Adaptive APK | Auto / Touch / Controller, Auto / Always / Off screen buttons, disconnect pause and menu-based Phone migration | [Implementation](checks/2026-10-18-unified-apk.md), [signed upgrade and migration](releases/v0.4.0-beta.1-checks.md); physical unplug/replug remains unverified |
| Visual styles and touch editor | Classic / Retro LCD / High contrast, brightness independently; visual control-block editing with reversible per-game trials and separate orientation placements | [Implementation](checks/2026-10-18-visual-polish.md), [signed persistence and captures](releases/v0.4.0-beta.2-checks.md); legacy keypad editor unchanged |
| Native custom artwork | Separate covers/icons by virtual phone and UID; overrides survive refresh and whole-phone backup/restore | [Artwork](checks/2026-10-18-symbian-artwork.md), [backup coverage](checks/2026-10-18-symbian-artwork-backup.md); new version-2 archives need Beta 2 or newer |
| Library and small screens | Compact layouts, reachable menus, Gallery covers separate from List/Grid icons, controller focus, custom art and conservative automatic selection | [Compact UI](COMPACT_LIBRARY.md), [artwork](ARTWORK.md); not every tiny-screen/device combination is accepted |
| Controller mapping | Graphical phone keypad, per-game named schemes/presets, button identification, D-pad/stick directions and diagonal-to-single-key bindings, compact mapper pages | `c49fef57`, `ba252272`; physical-controller/disconnect acceptance remains open in #9 |
| Phone controls | Phone numeric keypad or virtual Gamepad, portrait game area above buttons, landscape side controls, size/opacity/position settings. Beta.3 adds per-game tactile feedback in the shared Controls page and feedback from new touch layouts | [Settings](SETTINGS_TRIALS.md), [haptic checks and limits](checks/2026-10-15-phone-shortcuts-feedback.md); perceived phone haptics remain unaccepted |
| Picture settings | Shared Display/Controls pages in library and game, live Java image rotation, size/smoothing, reversible Try/Keep/Undo preview | [Settings trials](SETTINGS_TRIALS.md); expert compatibility settings remain under Advanced |
| Quick presets | More > Screen presets applies virtual resolutions live; More > Phone profile offers Generic/vendor presets through Restart & try, with Keep / Undo | [Implementation and checks](GAME_PRESETS.md); restart loses unsaved game progress, presets are not full phone emulation |
| Release profile/import safety | Stable touch/preparation JSON keys prevent R8 field loss and restart-trial crashes; framed Java exception handlers no longer undercount stack during import | [Fixes and checks](RELEASE_PROFILE_SAFETY.md), [signed Phone upgrade](releases/v0.2.0-beta.1-checks.md); no recovery claim for already-lost values |
| Screenshots and shortcuts | Optional camera button and menu action; PNGs in Pictures/AbyssME. Beta.3 adds More / Playing > On-screen shortcuts, independent Java Phone Display toggle, Menu retained | [Shortcut checks](checks/2026-10-15-phone-shortcuts-feedback.md); existing defaults and camera preference retained |
| Transfer and backup | J2ME Loader import, selection/preview, AbyssME backup/restore through menus, copied saves and supported profiles, non-destructive migrations | [Transfer](LIBRARY_TRANSFER.md); source files remain intact, access restrictions still apply |
| Nested-folder permissions | Import pauses for the requested folder grant and resumes; wrong-folder/cancel recovery, readable messages, save-folder validation | `d39ed742`; pending access survives screen recreation, not process death |
| Installer | Compact scrolling details, persistent errors, archive recognition and mismatched JAD/JAR continuation. In beta.3, identical JARs from unfamiliar URIs offer reuse or a separate copy; confirmed choices are remembered | `696da084`, `7ba384b2`; [#20 checks and limits](checks/2026-10-15-source-aliases.md); no automatic merge of existing duplicates |
| Symbian uninstall | Remove a supported SIS/SISX package from its exact phone, with backup access, dependency/ownership checks and interrupted-operation reconciliation | [Checks and conservative limits](checks/2026-10-15-symbian-uninstall.md); not a hide-entry operation; no automatic rollback |
| Automatic preparation | Weak or conflicting vendor hints retain Generic; anonymous images alone no longer set display size. Existing settings and explicit display declarations remain preserved | [Preset checks](GAME_PRESETS.md), [checks](LOCAL_TESTING.md); static heuristics, not running multiple models or guaranteeing the best profile |
| Automatic game fonts | New profiles follow the prepared virtual resolution; Advanced font presets include Automatic. Existing explicit values are preserved | `9430cb0a`; four Android font tests, readable Constructo tutorial on Retroid |

## Experimental Mophun

The scope below was originally recorded from private builds on 2026-10-11.
On 2026-10-13 the runtime and 25 fixture-free checks were selectively promoted
to `engines/mophun`. Games, preview activities, keys and private diagnostics were
not promoted. Signed-build import and startup checks are recorded in the new
[production report](releases/v0.2.0-beta.1-checks.md). This is not broad platform
compatibility or a claim that the older beta.2 download contains Mophun.

- Direct `.mpn` import, game launch, per-game profiles and controls use the same
  AbyssME library and mapper. Reimport preserves the existing game data.
- Runtime work includes executable decoding, rendering, pause/resume, native
  game dialogs and input cleanup. Original game executables are not patched.
- Phone uses the shared numeric keypad and Gamepad layouts in both orientations.
  Physical and touch input ownership is tracked separately to avoid cancelling
  another held input. Handheld remains controller-only.
- Missing artwork can be captured from a presented game frame. Optional-engine
  folders are preserved even when the engine is absent from a later build.
- Deep Abyss 1.1 and the inspected 1.4 binary have targeted compatibility work.
  The known 1.4 invalid Level 0 state has a narrowly scoped, backed-up repair;
  it is not a universal save-file converter.
- Game-controlled quit/save/resume, readable system dialogs, sprite disposal
  and tile-map writes received fixes and focused checks. Leaving through the
  host Library action warns about progress; it is not automatic saving.
- MIDI playback is implemented for the verified Deep Abyss 1.4 profile.
  Playback preparation/start and lifecycle were checked programmatically.
  General Mophun audio and listening quality on a physical handheld are not accepted.
- The optional screenshot button captures Mophun frames without pausing its VM.

**Observed:** Deep Abyss menus, populated gameplay, movement/jumping, collection,
life loss, game-controlled save/resume and return to the library in recorded
emulator checks. Earlier Retroid checks cover startup, rendering and selected
instrumentation, not final physical-button ergonomics or the latest build.
The 2026-10-11 post pack contains a fresh first-level Deep Abyss 1.1 frame.

**Not confirmed / not implemented:** next-level completion/transition, full
playthrough, broad Mophun compatibility, general audio, robust model detection
for arbitrary files, `.mpn` folder indexing or compressed-container import,
and parity with Java's live picture settings. Do not turn one working game into
a platform-wide compatibility claim.

Maintainer evidence locators, relative to the local project or its sibling
test repository (not public download links):

- `local-games/wolphun-prototype/README.md`: dated implementation and runtime checks.
- `../testfiles/AbyssME/2026-10-07_v0.1.0-beta.2-experimental/README.md`: first combined snapshot.
- `../testfiles/AbyssME/2026-10-07_v0.1.0-beta.2-experimental.3/README.md`: Mophun touch snapshot.
- `../testfiles/AbyssME/2026-10-11_v0.1.0-beta.2-experimental.15/README.md`: current build evidence.

## Verification and Remaining Work

Build 15's recorded checks: **132 selected Android cases reported OK per
combined variant**, including 27 optional-engine checks, with variant-specific
skips. JVM suites passed 14 tests per variant. This is not every project test
and does not mean 132 physical-device or game-compatibility checks.

A genuine J2ME Loader 1.8.2-open library was imported through Android DocumentsUI
on the emulator after seven folder grants. Both imported RMS files matched
their original hashes and source files were unchanged. The reporter's Samsung
phones and every storage provider have not been verified.

Current open work, checked on GitHub on 2026-10-15:

- [#28](https://github.com/EriArk/JavaEmulator/issues/28): shared touch feedback is released in beta.3; perceived vibration on the reporter's phone remains unverified. Shortcut request #27 is closed and its released availability is recorded.
- [#22](https://github.com/EriArk/JavaEmulator/issues/22): frame-rate controls/pacing are improved in beta.3, but the exact fast-game report is not reproduced.
- [#24](https://github.com/EriArk/JavaEmulator/issues/24): Java ME VM research, not an integrated replacement runtime.
- [#15](https://github.com/EriArk/JavaEmulator/issues/15): historical intermittent Ghost Recon black screen; a shared Canvas lifecycle fix is implemented, but the original failure is not yet conclusively resolved.
- [#14](https://github.com/EriArk/JavaEmulator/issues/14): compatibility heuristics need broader validation.
- [#17](https://github.com/EriArk/JavaEmulator/issues/17), [#9](https://github.com/EriArk/JavaEmulator/issues/9), [#3](https://github.com/EriArk/JavaEmulator/issues/3): implemented UI/input/orientation changes still have acceptance or release follow-up; open does not mean no implementation.
- [#12](https://github.com/EriArk/JavaEmulator/issues/12): genuine Light appearance is included in beta.3; reporter/device acceptance remains separate.
- [#7](https://github.com/EriArk/JavaEmulator/issues/7): real external-launcher checks.
- [#4](https://github.com/EriArk/JavaEmulator/issues/4): broader regression coverage. Debug signing setup [#1](https://github.com/EriArk/JavaEmulator/issues/1) was fixed and closed on 2026-10-13.
- [#13](https://github.com/EriArk/JavaEmulator/issues/13): experimental Mophun; [#11](https://github.com/EriArk/JavaEmulator/issues/11): broader themes/skins/customization, not a shipped theme editor.

## Symbian Integration History

On 2026-10-11 the maintainer selected embedded Symbian / N-Gage support inside
the existing application, prioritizing a simple user experience over a quick
external-app handoff. The [source audit and staged plan](SYMBIAN_INTEGRATION.md)
pin EKA2L1 to `11f5b6cd141c0884a130ee45743f1f5e17bb1783`.

**Original planning checkpoint (superseded by the 0.3 integration above):**
The inspected Android bridge already exposes device setup, app lists/icons,
UID launch and input. It needs lifecycle, storage and UI adaptation; our optional
engine hook also needs to support more than one provider without breaking Mophun.
The proposed experience is one-time virtual-phone setup, a shared game library
and backups through the menu. Firmware is user-supplied, not bundled.

**Early checkpoint, 2026-10-13 (superseded by the current availability row):** the arm64 embedded-engine debug APK builds and
installs on Retroid Pocket Classic (Android 14). Four firmware-free checks pass:
asset preparation, repeated native prepare/stop without firmware, separate-
process environment-page reopen/return and safe card-package staging. The fifth,
private firmware/card check is skipped because firmware was not provisioned
during that run. Suitable-format system archives were located afterward in
the user's private Nextcloud folder, without installing them yet.
This is not graphics/audio/gameplay or save acceptance. Original N-Gage and
N-Gage 2 need separate compatible environments and checks; neither is shipped.
The old EPL M3G implementation is now removed in the production-switch batch;
EKA2L1 and its own dependencies still need a separate integration review.

The user supplied Snakes (original N-Gage), Asphalt 3 (`.n-gage`) and an N-Gage
2.0 v1.40.1557 SIS installer. They are ignored local inputs; the platform SIS is
not phone firmware. N-Gage/QD data trees and N95/5320 ROM/RPKG pairs were then
found in the user's Nextcloud `NGAGE` folder. The next step at that point was to import those inputs, prioritize
Snakes and then Asphalt gameplay/input/save checks, followed by shared-library
integration and dependency/asset review. Current work has moved to common setup,
controls and storage mechanics; see the latest integration evidence above.
#20 subsequently gained explicit existing-copy choices and remembered URI
associations in beta.3 on 2026-10-15; see the current availability
section and checks above. Existing duplicates are not merged. The maintainer
confirms each next implementation batch.

## M3G Development History

The dated entries below describe earlier isolated experiments, not the current
production configuration. On 2026-10-11 the maintainer retained the old engine
while developing a replacement separately. On 2026-10-13 the maintainer approved
removing it entirely. The ordinary build now uses `engines/m3g`; the old engine
remains only in Git history. See the production report above for current checks.

The initial branch work produced two standalone Android test APKs: one using pinned
FreeJ2ME-Plus M3G software-renderer sources, the other using the unchanged
tree-hash-pinned existing EPL Java/native engine. Neither APK contains the other
engine, updates either AbyssME app, or connects to the real MIDP game host.
Desktop-M3G/Java-M3G were inspected first but deprioritized after finding
unimplemented core immediate-rendering methods.

**Verified:** both diagnostic APKs built; Android lint finished with 0 errors
(candidate 5 warnings, baseline 23). The candidate passed 18 synthetic checks
on each of Retroid Pocket Classic (Android 14, arm64) and an Android 15 x86_64
emulator. The existing engine passed the 10 shared cases on Retroid. New cases
cover raw/zlib `.m3g` loading, multiple sections, offsets/truncation, translation,
rotation, morphing and single-bone animation. A generated-source loader fix
resolved premature multi-section termination in the candidate on both devices.

Seventeen Retroid frame pairs differ in about 0.70-0.86% of pixels, primarily
simple triangle edges; this is not exact parity or a game compatibility score.
The baseline emulator attempts stalled/exited without a completed report; the
cause remains unresolved and that target is not accepted. The emulator was
restored without wiping data. No current-engine changes were made to hide this.
Those initial probes did not test real games. Controllers, audio, sustained
performance and complete M3G coverage remain unverified. No replacement or
probe APK was released.

See the [dated reports, frames and hashes](https://github.com/EriArk/JavaEmulator/blob/9e758abe/docs/m3g-scenes-2026-10-11/README.md)
and [reproducible probe](https://github.com/EriArk/JavaEmulator/tree/9e758abe/experiments/m3g-probe).

### Real-host follow-up: 2026-10-11

The branch now also has opt-in AbyssME research builds with separate package
IDs, libraries and output directories. The candidate connects to the real
LCDUI bitmap, MIDlet resources and session-reset hook. Ordinary app builds
retain their existing engine; no production Java/native M3G source was edited.

**Verified:** six shared host checks pass for the candidate on Retroid and the
emulator, and for the unchanged baseline on Retroid. A regression test reproduced
Image2D corruption from reusing texture storage for the Android framebuffer;
a separate scratch buffer fixes it. Both full-host debug/test APKs build. The
standalone candidate still passes 18/18 emulator checks after build-script
refactoring; its rerun lint reports 0 errors and 6 warnings. Full-host lint and
the entire application suite were not rerun in this batch.

Deep: Submarine Odyssey 1.0.2 (Java, **not Mophun Deep Abyss**), Asphalt 3 3D
1.1.5 and Colin McRae DiRT 3D 1.0.6 reached gameplay on Retroid with both engines.
Asphalt also reached a moving race with the candidate in the emulator. These
are fixed-variant smoke checks, not complete-game or broad compatibility claims.
DiRT's auto-profile selected 128x128 on both engines; manual 320x240 rendered
the full race layout. The auto-profile heuristic remains unchanged, with no
per-title code patch. Initial Deep pause/resume observations belong to the
earlier candidate build, as distinguished in the capture report.

[Source, exact variants, artifact hashes and eight screenshots](https://github.com/EriArk/JavaEmulator/blob/d91321b0/docs/m3g-host-2026-10-11/README.md)
are public on the experimental branch; the APKs and game archives are not.
There is no mainline engine or licensing change.

### Runtime follow-up: 2026-10-11

Added identical opt-in host observation hooks and a bounded collector in the
experimental branch. Both measured builds pass six host checks on Retroid;
candidate also passes six on the emulator. Six collector parser checks pass.

One matched Retroid Asphalt pair (Honolulu, Mustang GT, 240x320) completed about
91 seconds per engine without collector rejection or process changes. The median
of window paint medians was 3.66 ms for the current engine and 8.74 ms for the
candidate. This measures host paint cost, not a game-speed ratio; it is one short
pair with uncalibrated observation overhead. Candidate shadows and filtering
visibly differ. Short PSS traces cannot establish absence of memory leaks.

The emulator candidate resumed Asphalt three times through Home/Recents in the
same process, then reached a DiRT race after confirmed host exit and switching.
DiRT still needs the manual 320x240 research profile. Emulator surface timing
was rejected because a polling delay could lose frames; that result is not an
accepted FPS figure. No native-baseline emulator rerun, full app suite, new lint,
physical control/audio acceptance or release APK in this batch.

[Report, raw windows, artifact identities and screenshots](https://github.com/EriArk/JavaEmulator/blob/08f38c78/docs/m3g-runtime-2026-10-11/README.md).
That batch proposed longer observations and isolation of rendering differences;
the following entry records the next bounded step, not complete acceptance.

### Filtering follow-up: 2026-10-11

An original public-API scene reproduced incorrect blending at clamped texture
edges. A guarded generated-source fix now clamps the continuous texel position
before interpolation; nearest/repeat behavior is covered. No per-game patch,
upstream checkout edit or mainline engine change was made.

Both isolated host builds compile. Six host plus eleven raster checks pass on
Retroid for both engines, and on the emulator for the candidate; six collector
checks pass. Ordinary alpha cases passed before the fix, so the darker Asphalt
shadow is still unresolved. Standalone probes, full app suite and lint were
not rerun in this batch.

DiRT and Deep reached gameplay in both approximately 90-second Retroid runs.
DiRT candidate presentation was 16.54 Hz; baseline surface timing was rejected
for a polling gap. Both Deep runs presented at 60.00 Hz, but measured paint
callbacks were absent, so renderer cost cannot be inferred. These are not
game-logic FPS, deterministic replays or broad compatibility results. Candidate
Deep returned through Home/Recents to its own pause menu in the same process;
continued gameplay after that return was not verified in this batch.

[Fix, tests, exact builds, limitations and screenshots](https://github.com/EriArk/JavaEmulator/blob/86d79068/docs/m3g-filtering-2026-10-11/README.md).
That batch proposed shading isolation and direct-flush timing; the following
entry records those checks without claiming complete replacement readiness.

### Shading and direct-flush follow-up: 2026-10-11

Two original scenes reproduced differences against the native baseline:
materials were ignored with no active lights, and parallel fog treated constant
clip W as camera distance. Generated-source fixes preserve emission/diffuse
alpha and recover parallel eye depth independently of depth-buffer state.
Neither fix is a per-game patch, and production engine sources remain unchanged.

Both measured host builds pass **32/32** checks on Retroid; candidate also passes
32/32 on the emulator. The standalone candidate retains 18/18 on the emulator;
six collector checks pass. Full app suite and lint were not rerun. New hooks
measure successful bind-to-release intervals for direct-flush games, including
intervening game code and release/readback, not isolated renderer cost.

Both Deep opening-gameplay runs completed about 45 seconds on Retroid. Median
of window target-session medians was 3.24 ms for baseline and 8.46 ms for the
candidate, despite 60.00 Hz surface presentation on both. These are moving,
non-synchronized scenes, not a renderer-speed ratio or game-logic FPS. Candidate
Deep resumed actual gameplay after Home/Recents in the same process, with two
post-resume captures showing progress. This is one cycle, not save/reload or
process-death acceptance. Asphalt reached a moving race but still shows the
hard black shadow; its cause remains unresolved.

[Source, failed fixtures, final reports and screenshots](https://github.com/EriArk/JavaEmulator/blob/044d9a28/docs/m3g-shading-2026-10-11/README.md).
That batch proposed tracing the remaining shadow and separating renderer/copy
cost. The following checkpoint records the outcome.

### Beta preparation and tone replacement: 2026-10-11

Maintainer authorization now covers finishing the engine, merging when ready,
choosing appropriate licensing and publishing a beta. The earlier per-batch
confirmation restriction is superseded; readiness and redistribution checks
remain required. Ordinary builds still use the existing engine.

The trace reproduced RGB texture replacement losing vertex/default alpha.
The alternative renderer now preserves it, handles color/alpha write masks
independently, and clips sprites outside camera near/far planes. Asphalt reached
a moving race with translucent shadows on Retroid in the combined host.
No game-specific rendering override was added. Six scene-graph/picking cases
and bounded phase timings were added; bitmap copying was not the dominant
measured cost in the recorded Asphalt sample.

An additional EPL dependency was found in the inherited tone compiler. The
candidate replaces it with original Apache-2.0 code for notes, rests, tempo,
resolution, volume, repeats and blocks. Direct game ToneControl calls and tone
streams now use timed Android MIDI playback, including completion and replay.

**Verified:** 61 focused candidate checks pass on Retroid and Phone emulator;
native Retroid baseline has 52 passes and two candidate-only skips. Independent
JDK MIDI parsing passes 14 checks, shared JVM tests pass 14 per variant, and the
standalone candidate passes 18 emulator cases. The full combined app suite has
132 cases per device with variant-specific assumptions, not 132 unconditional
passes. Thirteen blocking XML lint findings were corrected; warnings remain.

[Detailed results, APK identities, failures and screenshots](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/docs/m3g-beta-readiness-2026-10-11/README.md).
The current combined build remains local: private Mophun sources and ROMs are
not committed. Production source arrangement, complete dependency/source/notice
review and signed upgrade/save checks still precede the merge and public beta.
No root-license change or release has occurred at this checkpoint.

### Sparse textures and controlled performance: 2026-10-12

Fixed crashes when a game uses a later texture unit without an earlier one:
texture coordinates, transforms, wrapping and mip state now follow the same
packed layer order. Two regressions failed before the fix and pass on both
engines. The external angle approximation was replaced by platform `Math.atan2`,
with tests for ordinary and special values. This resolves that source-inventory
item, not the whole licensing/release review.

**Verified:** the final Java-only, non-debuggable candidate passes 58 focused
checks on Retroid and the Phone emulator, with zero skips; native Retroid passes
49 shared checks. Asphalt reaches a moving race and host exit. These are not
new combined-Mophun acceptance results. A repeatable eight-scene benchmark now
records images, wall/CPU timing, build identities and thermal status.

The matched non-debuggable runs still show roughly 3.3-4.8 ms per synthetic frame
for the candidate versus 0.85-0.94 ms for native. These costs are not game FPS or
total GPU time. Removing debug execution explains much of the earlier overhead;
it is not a newly delivered production speedup. A slower sampler experiment was
discarded, and no rendering-quality setting was reduced. All eight candidate
image CRCs remain unchanged across the compared builds.

[Code checkpoint, raw checks, benchmark data and screenshots](https://github.com/EriArk/JavaEmulator/blob/codex/m3g-replacement/docs/m3g-performance-2026-10-12/README.md).
Performance parity remained open. That checkpoint proposed GPU rasterization;
the implementation below instead accelerates CPU rasterization while preserving
the shared software buffers. Dependency, packaging, signed-upgrade and
save-preservation gates remain.
No production merge, root-license change or release APK was made in this batch.

### Native raster acceleration: 2026-10-12

Moved supported scanline/pixel work into a C++ implementation derived from the
pinned GPL FreeJ2ME-Plus renderer. Scene setup remains Java; unsupported drawing
states keep the existing Java path and see the same color/depth buffers. Fixed
mixed repeat/clamp texture axes in both host and standalone candidate preparation.
No legacy EPL rendering code was incorporated into the new native implementation.

**Verified:** 63 checks pass on each of Retroid Handheld arm64 and Phone emulator
x86_64, including exact native/Java pixels across 40 combinations, eight mixed-path
scenes and malformed-packet rejection. Asphalt reaches a moving Retroid race.
Same-APK non-debuggable benchmark comparisons reduce eight synthetic frame costs
from 3.23-4.67 ms to 1.69-2.56 ms, with identical CRCs and no quality reduction.
This is a rendering improvement, not a measured 1.74-2.02x game-FPS claim.

The earlier legacy GLES baseline remains faster (0.85-0.94 ms). Multitexturing,
mipmaps and exponential fog still use Java; full replacement acceptance and the
existing publication gates remain open. Ordinary builds, main's engine and
release APKs are unchanged. Next implementation work is to accelerate the remaining
common drawing paths without weakening their rendering behavior.
[Code, provenance, reproduction and artifact identities](https://github.com/EriArk/JavaEmulator/blob/1b302bb9/experiments/m3g-host/native/README.md).

### Layered textures and exponential fog: 2026-10-12

Extended native drawing to four texture layers with independent coordinates,
transforms, wrapping/filtering and blend colors, including ADD/BLEND/DECAL.
Exponential fog no longer forces Java rendering. Zero-density fog now leaves
both models and sprites unchanged, instead of introducing a tint. Mipmaps and
sprite rasterization still use Java. Shared-image arrays are pinned once;
unsupported or invalid native input leaves the Java fallback available.

**Verified:** 66 checks pass on Retroid Handheld and Phone emulator, including
400 layered combinations, 12 shared-image cases and zero-density mesh/sprite
regressions. Twelve same-APK benchmark scenes have identical pixels. Newly
accelerated fog/layered scenes cost about 1.7-1.9x less than Java. Specialized
single-layer loops and direct JNI reduce expansion overhead, but simple-scene
cost remains slightly above the narrower earlier checkpoint; legacy GLES is
still faster. Deep: Submarine Odyssey reaches gameplay on Retroid, responds
to direction input and returns from its pause menu. Audio and a full playthrough
are not accepted by this observation.

Next implementation work is mipmap selection and sprite acceleration, while
retaining their rendering behavior. Main's engine, licensing and release APKs
remain unchanged. [Implementation, checks and measured limits](https://github.com/EriArk/JavaEmulator/blob/3605df3a/experiments/m3g-host/native/README.md).

### Mipmaps and sprites: 2026-10-12

Moved mipmapped texture sampling and Sprite3D pixel rendering to native code,
preserving shared depth/color buffers, alpha, crop, filtering and Java fallback.
Fixed fractional-coordinate loss, width-only scaling of rectangular/NPOT levels,
and stale mipmaps after image edits or rendering into a texture. The pinned
upstream checkout remains unchanged; patches are applied during candidate preparation.

**Verified:** final Handheld Retroid and Phone emulator each pass 71 checks,
zero skips. Added 64 mipmapped scene comparisons, 160 sprite combinations,
fractional-sampling/cache invalidation regressions and malformed-packet checks.
All 18 same-APK benchmark scenes have identical pixels. Mipmap workloads cost
about 1.27-1.38x less than Java, sprites 1.57-1.65x less; these are synthetic
rendering costs, not game FPS. Asphalt 3 reaches a running race on Retroid.

The existing spatially dithered mip-level approximation is retained; this is
not true trilinear filtering. Legacy GLES remains faster, and complete-game,
audio and production-replacement acceptance are not established by this batch.
Next: improve remaining filtering/scene-processing gaps with fixes and focused
comparisons, not a per-title patch collection. Main's engine, licensing and
release APKs are unchanged.
[Implementation, artifact hashes and timings](https://github.com/EriArk/JavaEmulator/blob/b624a71e/experiments/m3g-host/native/README.md).

### Trilinear filtering and level selection: 2026-10-12

Replaced the mipmap checkerboard approximation with interpolation of neighboring
levels, including alpha, before material blending. Both Java and native paths
use the corrected calculation: strong compression on one axis no longer collapses
the requested detail level to the base image. Nearest-level filtering now selects
the closest level. No new end-user setting is needed; each game's requested
level/image filters remain independent.

**Verified:** final Retroid Handheld and Phone emulator each pass 74 checks,
zero skips. Added analytical/known-color regressions, not just agreement between
implementations. All 18 same-APK benchmark scenes match exactly; fourteen
non-mip workloads keep their preceding checkpoint pixels. Standalone probe builds.
This batch adds renderer evidence, not new complete-game/controller acceptance.

True trilinear workloads cost 5.017/6.286 ms natively versus 6.345/7.822 ms in
Java. They are more expensive than the old approximation; precomputed level
scales reduce overhead without reverting the quality improvement. Q8 LOD and
isotropic filtering remain explicit precision limits. This is not legacy-GLES
performance parity, anisotropic filtering or a game-FPS claim.

Next implementation target is geometry/lighting preparation and the remaining
renderer performance gap. Main's engine, licensing and release APKs are unchanged.
[Implementation, reference specifications and measurements](https://github.com/EriArk/JavaEmulator/blob/610302b1/experiments/m3g-host/native/README.md).

### Geometry and lighting preparation: 2026-10-12

Fixed shared vertices receiving the wrong side's lighting on two-sided polygons.
Colors are now reused across a draw with separate front/back entries, including
flat shading; subsequent material, light and transform changes invalidate them.
Packed transforms stop at the active vertex count instead of processing old
scratch-buffer tails. Sparse texture slots retain reusable coordinate buffers
without retaining inactive texture state; unlit models skip unused light setup.

**Verified:** final non-debuggable research APKs pass 81 checks each on Retroid
Handheld and Phone emulator, zero skips; both variants and standalone probe build.
Twenty same-APK native cache-on/off scenes retain exact pixels; all eighteen
preexisting workloads also keep the preceding checkpoint's pixels. A new
1,089-vertex lit grid costs 5.315/5.955 ms per frame with caching versus
6.276/7.379 ms without it (240x320 / 320x240). That is 15-19% less frame cost
than fully uncached lighting, **not** a comparison against the previous
adjacent-only cache or a game-FPS claim. Asphalt 3 reaches a moving Retroid
race with track, car and HUD; sound and full-game acceptance were not tested.

The larger remaining speed gap calls for GPU rasterization rather than further
small CPU-only tweaks. Next proposed implementation: a bounded GPU drawing path
with the software renderer retained as fallback/reference, preserving rendering
semantics and mixed 2D/3D output. No production switch, license change or release
is implied by this checkpoint.
[Implementation, regression scope and artifact hashes](https://github.com/EriArk/JavaEmulator/blob/197f9955/experiments/m3g-host/native/README.md).

### First GLES3 rendering path: 2026-10-12

Implemented opt-in hardware rasterization for prepared lit geometry and one
RGB/RGBA texture: perspective coordinates, nearest/bilinear filtering, alpha
rejection, write masks, viewport clipping and depth. Unsupported effects retain
the native-CPU/Java path. Both color and depth are exchanged transactionally,
so hardware and software draws can alternate without losing earlier content.
The caller's EGL context is restored. Root licensing and main's engine are
unchanged; GPU is off by default even in these research APKs.

Fixed an observed transfer bottleneck during implementation: bulk copies and
shader channel/depth packing replace Java per-pixel conversion. Linear-filter
samples fell from 4.935/4.718 ms to 2.107/2.052 ms without changing GPU pixels.
Compared with CPU in the final **same APK**, linear filtering costs
2.107/2.052 versus 2.802/2.241 ms, and the lit grid costs 5.122/5.642 versus
5.322/5.932 ms (240x320 / 320x240). Nearest-filter scenes remain slower on GPU.
This is not a general speedup or game-FPS claim: per-submesh buffer round trips
remain, and hardware coverage/interpolation differs from software scanlines.

**Verified:** both variants build and pass 87 checks each on Retroid and Phone
emulator, zero skips. The six GPU-specific checks require actual GPU execution;
the 81 earlier checks use the default CPU path. Six benchmark scenes record
Adreno GPU draws, while fourteen unsupported scenes retain exact CPU pixels.
Perspective-interior mean/max RGB differences are about 2.0/4 byte levels on
the two devices; this is a bounded fixture result, not global conformance.
No new real-game GPU, audio or physical-controller acceptance is claimed.

Next implementation: retain consecutive GPU draws until CPU access or target
release, reducing readback overhead, then extend effects such as blending/fog
while preserving mixed rendering. No release or engine switch yet.
[Code, driver evidence, limits and comparison images](https://github.com/EriArk/JavaEmulator/blob/5b777ae2/experiments/m3g-host/gpu/README.md).

### Resident GPU Frames and Effects: 2026-10-12

Implemented the next step above on the separate research branch. Consecutive
supported meshes share GPU color/depth until CPU rendering, sprites, clear,
bind/release or reset requires synchronization. Image2D targets commit immediately
to preserve image/texture visibility. Added ALPHA/ALPHA_ADD and linear/exponential
fog for both projection types. Other unsupported effects still use native CPU.

**Verified:** Handheld on Retroid and Phone on the emulator each pass 92 checks,
zero skips. In the same non-debuggable Retroid APK, the 16-mesh fixture drops
from 21.622/21.354 to 5.421/5.692 ms (240x320 / 320x240) when residence is enabled;
native CPU costs 5.930 ms at both sizes. Upload/readback pairs drop from 16 per
frame to one. All 22 residence-on/off images match exactly; all eight CPU-fallback
scenes match native reference images. Newly GPU-rendered alpha/fog cases have
bounded fixture differences, not general pixel-exact parity.

GPU remains off by default. Nearest filtering and landscape alpha still lose to
CPU in these samples. Context loss with pending GPU work aborts explicitly rather
than silently drawing on stale CPU buffers; transparent recovery/replay is not
implemented. No real-game GPU, audio or controller acceptance was added. Main's
engine, license, public APKs and private combined-build availability are unchanged.

Next proposed work: GPU mipmapping and multiple texture layers, followed by
representative real-game comparison and fixes. These are still implementation
tasks, not release readiness.
[Source, exact measurements and artifact hashes](https://github.com/EriArk/JavaEmulator/blob/88d48084/experiments/m3g-host/gpu/README.md).

### GPU Texture Layers and Mipmaps: 2026-10-12

Implemented four independent RGB/RGBA layers and all five texture combiners on
GLES3, including sparse original texture slots. Added base-level, nearest-mip
and trilinear sampling using the existing software-generated levels. Mutable
images and individual mip edits invalidate a bounded upload cache. Cached uniform
locations and unchanged uploads remove repeated work. Constant UV coordinates no
longer depend on undefined logarithm behavior in the shader.

**Verified:** final Handheld/Phone research builds pass 98 checks each, zero skips,
on Retroid Pocket Classic and the Android emulator. Twenty of 22 synthetic cases
now exercise GPU draws; both sprite fallback cases retain exact native-CPU pixels.
Same-APK texture-heavy cases cost about 1.7-2.9x less than native CPU, but simple
nearest-filter and lit-grid cases can still lose. All 22 before/after-cache images
match. These are bounded renderer timings, not overall game FPS or old-engine
performance parity. Timing runs preceded the final constant-UV guard; final
correctness checks include it.

A separate GPU-enabled Retroid build reaches Asphalt 3's moving race, including
lap 2/3, and Deep: Submarine Odyssey's first playable area after setup/intro.
Bounded diagnostic files confirm over 125,000 GPU draws per game session.
Unsupported draws still use CPU. Deep captures change after injected input;
audio was disabled and physical-button ergonomics/full playthroughs were not
tested. This Java Deep game is not Mophun's Deep Abyss. Screenshots, artifact
hashes and reproducible checks are recorded in the research documentation.

GPU stays off by default. Next implementation: depth offsets and remaining
framebuffer blend modes, plus reducing CPU/GPU transitions observed in games.
Context-loss recovery and broader performance/compatibility acceptance remain.
Main's engine, root license, public APKs and private combined build are unchanged.
[Source, screenshots and measured limits](https://github.com/EriArk/JavaEmulator/blob/5433c574/experiments/m3g-host/gpu/README.md).

### GPU Depth Bias and Framebuffer Blending: 2026-10-12

Added bounded depth offsets and MODULATE/MODULATE_X2 to the GPU backend, preserving
the CPU candidate's depth-bias formula, channel masks and alpha/fog behavior.
These effects can remain in the resident GPU frame without intermediate CPU
drawing. Unsupported ranges and nonfinite bias still fall back, not silently clamp.

Fixed two defects in this batch: fully clipped models no longer force readback
or access a nonexistent first renderable triangle; negative signed depth written
by extreme CPU bias no longer becomes incorrect unsigned GPU depth. The latter
was reproduced as a failing Retroid regression and repaired. Affected buffers
remain on CPU until their depth is safe again, including after clear. Ordinary
buffers do not incur the added signed-depth scan.

**Verified:** final Handheld/Phone research builds pass 104 checks each, zero skips,
on Retroid and the emulator. Added six focused checks and extended existing
fog/alpha/mask cases to both multiplication modes. Six visible draws separated
by clipped models and blend changes retain one upload/readback pair. All 22
preceding GPU-run benchmark images are unchanged; 26 of 28 current scenes use
GPU, and both sprite fallbacks retain exact native CPU images. Isolated effects
are not uniformly faster than CPU; no new whole-game speedup is claimed.

A fresh GPU-enabled Retroid build reaches a moving Asphalt race with visible
car, track, shadow and HUD. The recorded session reaches 64,513 GPU draws,
including 5,740 biased draws; 56,101 empty meshes skip the CPU barrier. These
are diagnostic checkpoints, not FPS. Sound was disabled and input injected;
RTX media decoding errors in the log remain outside this renderer verification.
No complete-game, audio or physical-controller acceptance is implied.

Next implementation: remaining texture formats and GPU Sprite3D, then context
loss recovery and wider compatibility/performance checks. GPU remains opt-in;
main's engine, license and release APKs are unchanged.
[Source, fresh screenshot, checks and timing limits](https://github.com/EriArk/JavaEmulator/blob/333dd8a0/experiments/m3g-host/gpu/README.md).

### GPU Sprites and Image Formats: 2026-10-12

Source checkpoint: [`285d26ce`](https://github.com/EriArk/JavaEmulator/commit/285d26ce),
**research branch only; GPU off by default**.

- Sprite3D now shares the GPU color/depth buffers with meshes. Invisible sprites
  no longer force a frame readback; CPU fallbacks and image-target visibility are
  preserved. Exact row/column indices retain software crop/flip and fractional
  scaling behavior without a CPU pixel-render loop or sprite mipmap generation.
- Added ALPHA, LUMINANCE and LUMINANCE_ALPHA texture combiners. Sprite images
  preserve raw image/zero-alpha behavior rather than using mesh combiner rules.
- Final isolated Handheld and Phone builds each pass **112 checks, zero skips**
  on Retroid arm64/Android 14 and emulator x86_64/Android 15. Tests cover mutable
  textures, transparency/depth, aliases, oversized fallback, invisible sprites
  and 160 combinations of projection, crop, reflection, fog and blending.
- All **28 benchmark scenes** now require real GPU calls. The other 26 scene
  images are unchanged from the previous GPU checkpoint. Sprites differ from
  CPU by at most four channel levels in these benchmark images due to repeated
  normalized blending. This does not claim general pixel identity.
- Standalone three-sprite scenes are **slower on GPU**: 2.781/2.618 ms versus
  native CPU 2.175/1.780 ms at portrait/landscape sizes. Their three draws share
  one upload/readback pair. Removing mixed-backend barriers is useful coverage,
  not proof that complete games are faster.
- A fresh GPU-enabled Deep session on Retroid reaches an in-game tutorial
  dialogue over visible moving 3D scenery. Its bounded log records 128,001 GPU
  calls but zero Sprite3D calls, so game-level sprite usage is not claimed.
  Controls were ADB-injected; audio/full-game acceptance remains unverified.

Evidence, exact APK hashes and screenshots:
[GPU report](https://github.com/EriArk/JavaEmulator/blob/285d26ce/experiments/m3g-host/gpu/README.md).
No APKs or games are committed. Remaining engine work includes context-loss
recovery, lower per-draw overhead and broader real-game/performance acceptance.
Main's engine, root licensing and public beta APKs are unchanged.

### GPU Context Recovery: 2026-10-12

Source checkpoint: [`52ec72d0`](https://github.com/EriArk/JavaEmulator/commit/52ec72d0),
**research branch only; GPU off by default**.

The renderer now reconstructs its pending frame after loss of its private GPU
context, preserving texture versions, geometry, transparency, fog and depth.
Color and depth commit together only after successful readback and restoration
of the caller's EGL context. Repeated loss is bounded and explicit, not silent
continuation with missing objects. A journal checkpoints at 8 MiB of accounted
payload or 256 draws; the direct-buffer reuse pool is capped at 4 MiB/64 buffers.
These are not application-wide memory limits.

Removed redundant framebuffer, vertex-layout and sampler setup. Fixed an initial
allocation regression in the journal: the 16-mesh fixture fell from 6.179/6.373
to 5.626/5.823 ms at portrait/landscape sizes. A same-device rerun of the previous
checkpoint gave 5.573/5.798 ms. All 28 benchmark images remain unchanged and
require real GPU calls. This is not a general speedup or game-FPS claim.

Seven added regression cases destroy the private context before/after drawing
and during readback, comparing complete color/depth with uninterrupted output.
They cover changed textures/mips, reused geometry, fog, sprites, journal limits,
caller EGL state, persistent failure and reset. This does not reproduce a real
system-wide graphics-driver reset. Whole-game/audio/controller acceptance and
an automatic choice of the fastest renderer remain open.

Final Handheld and Phone artifacts each pass **119 checks, zero skips**, on
Retroid Pocket Classic arm64/Android 14 and the Phone emulator x86_64/Android 15.
The final setup/error-classification guards are included in these verified builds;
timed and final artifacts are identified separately in the report.

[Implementation, artifact hashes, measurements and verification](https://github.com/EriArk/JavaEmulator/blob/a7b5d204/experiments/m3g-host/gpu/README.md).
Next implementation target: batch GPU submission to reduce per-object context
switching, then compare representative game scenes and fix observed mismatches.
Main's application code, root licensing and published APKs are unchanged.

### Batched GPU Submission: 2026-10-13

Source checkpoint: [`492d3bc0`](https://github.com/EriArk/JavaEmulator/commit/492d3bc0),
**research branch only; GPU off by default**.

The renderer now sends queued meshes and sprites together, sharing a graphics
context switch and vertex upload. The first draw remains immediate for safe
startup fallback. Target changes, CPU rendering, clear/release and reset commit
pending work in order; context recovery replays submitted and queued commands
without doubling transparency or losing depth.

Added five focused checks for queued mutable state, actual submission counts,
target changes, reset, repeated failure and translated/clipped LCDUI/3D paint
order. Final Handheld/Retroid and Phone/emulator builds each pass **124 checks,
zero skips**. Same-APK immediate/batched comparisons on Retroid preserve all
**28 image CRCs**. For the 16-mesh scene, graphics-context scopes fall from 17
to 2 and geometry uploads from 16 to 2 per frame. Measured cost drops from
5.929 to 4.394 ms at 240x320 and 5.808 to 4.498 ms at 320x240. Sprite scenes
also improve modestly; single-mesh CPU lighting work does not. This is not a
general game-FPS gain or performance parity with the original engine.

A separate GPU-enabled build reaches moving Asphalt 3 gameplay with car,
shadow, track and HUD, and Deep's animated 3D menu/player setup. Original-engine
sessions were captured too. These are visual smoke checks at different tracks
or camera positions, not frame-matched comparison. Deep tutorial progression,
audio, camera and physical button operation were not accepted in this follow-up;
input was injected through ADB. The earlier Deep tutorial evidence remains a
separate dated result. Normal app data was not changed.

[Source, raw benchmark reports, exact APK identities and fresh screenshots](https://github.com/EriArk/JavaEmulator/blob/33619e43/experiments/m3g-host/gpu/README.md).
Remaining work includes production-source/build packaging, common rendering
costs and game parity, dependency/source notices and signed upgrade/save checks.
Main's application code, root licensing, private combined build and public APKs
are unchanged. This does not announce a new beta or finished replacement.

### Texture Reuse and Reproducible Source Inputs: 2026-10-13

Source checkpoints: `b79fb6b4` and `3f2feddd`, **research branch only**.
The GPU path retains textures across material switches instead of overwriting
one slot on every draw. Per-layer ownership preserves independent filtering and
queued mutable images. Retained texture storage is capped at 8 MiB across four
units; large images use transient slots. This is not a total process-memory cap.
An Asphalt smoke run exposed the initial eight-image limit as too restrictive;
the final cache allows 32 entries per unit within the same byte limit, and the
regression fixture now covers twelve alternating images.

On Retroid, the same-APK material-switching benchmark drops from 4.750 to
4.294 ms at 240x320 and 5.115 to 4.556 ms at 320x240. Texture-level uploads fall
from 3,584 to four across each fixture's run. All 30 images match with the cache
on/off; this is not a general FPS claim. Final Handheld passes 129 checks with
zero skips. Phone emulator passes 129 on the initial cache build and all five
affected cache checks after capacity tuning; the latter was a focused rerun.
A slow emulator attempt hit the runner timeout, then completed with a larger
limit. No timed-out run is counted as a pass.

A separate GPU-enabled APK reached a moving Asphalt race on Retroid. The final
bounded diagnostic sample has 64,513 accepted GPU commands, 30 texture uploads,
zero evictions and about 177 KiB of retained textures. The earlier small-cache
session used a different track, so these are not controlled game-FPS comparisons.
No new full-game, audio or physical-button acceptance is claimed.

Candidate builds now fetch a revision-pinned archive with SHA-256 verification,
extract only allowlisted engine source/license files, and embed the source lock.
Both variants build offline after caching dependencies. All 34 prepared Java
files match the checkout workflow after newline normalization. Bad hashes and
missing offline archives fail explicitly. At this checkpoint ordinary builds
still had signing issue #1; the subsequent fix is recorded below.

[Source, measured results, APK identities and fresh screenshot](https://github.com/EriArk/JavaEmulator/blob/a7a54bc3/experiments/m3g-host/gpu/README.md).
Next proposed work: remaining original-engine compatibility/performance gaps
and the production build transition, including signing setup and complete
source/dependency notices. GPU is still opt-in; main's engine, root licensing
and public APKs are unchanged. No new beta or completed replacement is announced.

### Scene Copies and Contributor Builds: 2026-10-13

Research checkpoint `68866a93` fixes shared resources disappearing from reference
traversal after one slot is cleared, unnecessary animation-track cloning, lost
alignment links in copied scenes (including skeletons), and camera validation.
Initially camera-less worlds still load and duplicate correctly. No title-specific
override was added. Eleven new API checks also pass against the original engine.

Final Retroid: **140/140**, no skips. Phone emulator: **139/139** before the last
loader guard, then **62/62 shared checks** including all eleven new cases on the
final APK. The unchanged candidate-only GPU cases were not repeated on final
Phone. These are API/rendering checks, not new physical-control, audio or full-game
acceptance. [Evidence and exact artifacts](https://github.com/EriArk/JavaEmulator/blob/68866a93/experiments/m3g-host/scene-copies-20261013.md).

Independent build fix `b7501f17` is on **main**: no release credentials are needed
for debug builds. Both ordinary debug APKs, both 14-case JVM suites and both lint
tasks completed without `keystore.properties`. Release assembly without credentials
fails explicitly before packaging; issue #1 is closed. Existing keys and package
IDs are unchanged. No release APK was published.

User-provided N-Gage Asphalt 3 and Snakes inputs were archived and extracted into
ignored local test storage, not Git or APKs. They were not executed; embedded
Symbian/N-Gage support remains unimplemented. Next renderer work is animation,
transform and remaining loader compatibility, with fixes in the same batch.
Production merge, dependency/license review and upgrade/save acceptance remain
separate gates.

### Animation Compatibility: 2026-10-13

Research checkpoint `beff7fc9` fixes missing smooth-curve calculations, broken
loop transitions and circular key ranges, incorrect long rotations and unwanted
normalization of weighted animation tracks. Edited curves invalidate their
caches. Reverse/fractional playback no longer reports an unsafe long pause
between updates, and invalid sequence files are rejected at load time.
These are shared engine fixes, not per-game exceptions.

Final candidate: **163/163 on Retroid**, and **85/85 shared/animation checks on
the Phone emulator**, no skips. The 23 new public-API cases also ran on the
unchanged native engine: 19 passed, four comparison differences remain recorded.
This is not a native-baseline pass. The candidate's 78 other implementation/GPU
cases were included on Retroid but not repeated on the final Phone build.

A separate GPU-enabled candidate reached a moving Asphalt 3 Java race on Retroid,
with two fresh captures showing the starting camera and later gameplay. Sound
was disabled; no new audio, physical-control, full-race or FPS acceptance is
claimed. Ordinary packages and saves were not replaced or cleared.
[Fixes, raw checks, screenshots and exact artifacts](https://github.com/EriArk/JavaEmulator/blob/beff7fc9/experiments/m3g-host/animation-20261013.md).

Next implementation work: animated hierarchy/deformation and remaining loader
contracts, followed by real-game comparison. Production merge, dependency/license
review and upgrade/save acceptance remain separate gates. Main's renderer,
root license and public APKs are unchanged.

### Mutable Geometry and Skeletal Deformation: 2026-10-13

Code checkpoint `139aa143` corrects cached morph/skin poses that could ignore
changed vertex data, colors or layouts. Bone queries now combine overlapping
ranges, repeated ranges share one bind pose, invalid overflowing ranges are
rejected, and scaled bones use correct normal transforms for lighting.
Twenty-one original API cases also cover animated ancestors, attached meshes,
independent duplicate poses and loaded morph/skin records.

Final Retroid candidate: **184 passed, no skips**. Final Phone emulator:
**106 shared/animation/deformation checks passed, no skips**. The remaining
78 implementation/GPU checks were not rerun on Phone this checkpoint. The
unchanged native comparison has six failures in a bounded 15-case subset and
crashed on an overflowing range in an earlier interrupted run; its separate
normal-transform comparison passed. These are recorded differences, not a
claim of complete replacement parity.

The final GPU-enabled Retroid build reached actual **Deep: Submarine Odyssey
(Java)** gameplay, with fresh intro/game screenshots. Music was off: no audio,
mission-completion, sustained-FPS or physical-controller acceptance is implied.
Ordinary app packages were untouched. No APK was published, and main's engine
and root licensing remain unchanged.

[Implementation, raw evidence, screenshots and APK identities](https://github.com/EriArk/JavaEmulator/blob/139aa143/experiments/m3g-host/deformation-20261013.md).
Next: scene-wide light/camera/culling and complex-model loading contracts,
then broader parity and production-switch acceptance.

### Scene, Loader and Raster Compatibility: 2026-10-13

Research code checkpoint:
[`a9f51dbe`](https://github.com/EriArk/JavaEmulator/commit/a9f51dbe).
The candidate preserves objects when scene queues grow, respects camera ranges,
corrects spotlight animation and disabled light ancestors, and consistently
handles animated colors and fragment transparency. Pixel-center sampling now
agrees across Java/native/GPU fixtures, including clipped triangle edges.
Nested references have isolated path context; section framing, checksums,
compression and record bounds are checked before interpreting model data.

Both final research variants pass **260 checks without skips**, on Retroid
Pocket Classic and the Android 15 Phone emulator. This includes prior animation
and deformation coverage, 76 additional scene/loader/alpha checks and actual GPU
draw assertions. A final test-only root-order correction passes the 21 loader
checks on both targets. The unchanged native engine passes 40 of the 47 new
shared fixtures; the seven differences include nonvisual API return values and
file-loading behavior, not seven proven visual defects.

All **70 standalone M3G resources from eight supplied games** load through the
host. This is not eight fully working games. Fresh Retroid runs reached Asphalt
races on CPU and GPU-enabled builds, plus DiRT racing and Deep: Submarine
Odyssey gameplay on the GPU-enabled build. No full playthrough, audio-quality or
sustained-FPS claim. GPU fallback remains possible. Main's engine/license and
public APKs are unchanged; performance after these fixes and publication
readiness remain open.

[Implementation, limits, hashes, logs and screenshots](https://github.com/EriArk/JavaEmulator/blob/a9f51dbe/experiments/m3g-host/scene-contracts-20261013.md).

## Distribution and Licensing Status

The Wolphun author welcomed use of the project and, in a later response,
reaffirmed GPL 3.0. The linked thread does not yet record an explicit resolution
of the requested additional permission for the existing M3G combination.
See the [latest reply](https://github.com/jamisson2006/wolphun-a-Mophun-emulator/issues/1#issuecomment-6100316305)
and [maintained licensing record](LICENSING.md).

Public Java/UI source development continues. Combined-source/APK publication
remains gated by the recorded scope and release review. Do not say "GitHub is
not updating", "all permissions are settled", or "Mophun is in the public beta".
This page records project status, not new license terms or a legal opinion.

## GPU Submission and Dependency Checkpoint, 2026-10-13

Research implementation: [`81c8b2d8`](https://github.com/EriArk/JavaEmulator/commit/81c8b2d8).
Bulk vertex packing and scoped GPU state reuse reduce synthetic geometry/many-draw
frame costs by roughly 14-21% in repeated Retroid measurements. All 30 before/after
image checksums are unchanged. New mixed-material tests exposed a color-mask
state regression on Retroid that the emulator and benchmark images missed;
the implementation was fixed before this checkpoint.

Both final variants pass **262 checks without skips**, on Retroid and the Phone
emulator. An earlier exhaustive-prefix emulator attempt timed out and is retained
as an incomplete run. Two attempted sprite optimizations did not help and were
removed; rebuilt APKs match the accepted artifacts byte for byte.

Constructo Combat and Tower Bloxx reached gameplay on candidate CPU and GPU
paths; Tower Bloxx dropped a block, counted occupants and produced the next
floor. These are bounded game checks, not full-playthrough, audio or FPS claims.
The original engine also reached Constructo gameplay. Oversized tutorial fonts
in its detected small-screen profile remain a separate host/profile concern.

The portrait sprite fixture remains about 6% slower than the preceding candidate,
and the original native engine is still substantially faster. Do not describe
this as complete performance parity or a universal speedup. A larger GPU
geometry/presentation redesign is under discussion, not implemented.

The inherited compact MobileFFmpeg AAR was matched exactly to a pinned upstream
binary/source repository; inspected native configuration identifies its codec
set and LGPLv3-or-later marking. Complete dependency/source/notice packaging and
signed release checks remain open. Production engine, root license and public
APKs are unchanged; no new beta was published.

[Timings, checks and screenshots](https://github.com/EriArk/JavaEmulator/blob/81c8b2d8/experiments/m3g-host/submission-20261013.md).
[Dependency provenance and remaining scope](https://github.com/EriArk/JavaEmulator/blob/81c8b2d8/experiments/m3g-host/dependencies-20261013.md).

## Hardware Geometry Checkpoint, 2026-10-13

Research implementation: [`0dbea9db`](https://github.com/EriArk/JavaEmulator/commit/0dbea9db).
An early GPU stage now handles vertex transforms, clipping and smooth lighting,
instead of receiving only CPU-prepared triangles. Immutable geometry snapshots
are cached within a fixed memory budget, and target release no longer copies
depth data that the next bind will clear. CPU fallback still preserves depth.
The original engine was studied for architecture, not copied into the replacement.

Both final variants pass **301 checks, zero skips**, on Retroid and the Phone
emulator. Repeated same-APK measurements show 60-66% less time for dense lighting,
23-29% for multi-object/material scenes and 14-17% for sprites. These are
synthetic frame costs, not measured game FPS. The earlier portrait sprite
regression is absent in this fixture. Native reference timings are still lower.

Fresh Retroid runs reach an Asphalt race, a Constructo round and the next floor
in Tower Bloxx. Logs confirm actual hardware geometry use. This is not full-game,
manual-controller or audio acceptance. Small rounding differences and the
up-to-four-channel-level dense-lighting difference are documented, not hidden
behind a claim of pixel-identical output.

At this checkpoint hardware geometry remained separately opt-in. Flat/two-sided
shading, four textures and depth-offset cases kept their existing preparation
path; CPU posing and color readback also remained. Indexed/reused buffers and
four-texture coverage are addressed by the follow-up below. Main's engine, root license
and release process have not changed; no public APK was published. Live GitHub
release state was not re-queried during this renderer checkpoint.

[Architecture, measurements, artifact hashes and screenshots](https://github.com/EriArk/JavaEmulator/blob/0dbea9db/experiments/m3g-host/hardware-20261013.md).

## Indexed GPU Geometry Checkpoint, 2026-10-13

Research implementation:
[`0697d76c`](https://github.com/EriArk/JavaEmulator/commit/0697d76c).
Meshes now reuse compact indexed buffers in video memory across frames, bounded
to 4 MiB / 64 entries, instead of re-uploading expanded triangles on every
submission. Immutable revisions preserve queued mutations and context recovery.
A separate normal attribute allows all four texture units on the hardware path.

Both variants build; **311 checks pass with zero skips** on Retroid and the
Android 15 Phone emulator. Two before/after pairs retain all 30 fixture images
exactly. Dense-lighting fixture cost drops 13.7-14.6%; multiple objects and
alternating materials drop 6.5-8.2%, relative to the immediately preceding GPU
checkpoint, not the original native engine. One fixture reused a single upload
across 3584 draws.

No universal speedup is claimed. Portrait depth-offset fallback was 8.4% slower
with short warmup; with the same longer-warmup harness on both builds, the stable
repeat was about 1-2% slower. One long run had unexplained timing excursions and
is preserved in the evidence. These are synthetic costs, not measured game FPS.

Fresh ADB-driven Retroid checks reached the Asphalt race, Constructo gameplay
and Tower Bloxx construction, with actual hardware-stage execution recorded.
Screenshots are genuine device captures; audio, physical controls and full-game
acceptance were not established. Existing Constructo tutorial-font/side-face
issues are not claimed fixed.

The implementation and evidence are on the research branch; APKs stay local.
Main's engine and root license remain unchanged. Next engineering targets are
flat/two-sided lighting coverage and the remaining fallback/bitmap-transfer
costs, not per-game special patches. Live public-release state was not rechecked.

[Code, measurements, limitations, hashes and screenshots](https://github.com/EriArk/JavaEmulator/blob/0697d76c/experiments/m3g-host/indexed-20261013.md).

## Hardware Shading Checkpoint, 2026-10-13

Research implementation:
[`64c4f866`](https://github.com/EriArk/JavaEmulator/commit/64c4f866).
Flat and two-sided lighting now use indexed GPU geometry instead of CPU
preparation. Flat colors retain the third vertex through clipping, including
unlit vertex colors that the inherited renderer previously interpolated.
Separate ordinary/extended shaders avoid most of the overhead introduced by
an intermediate combined shader. Immutable uniform groups are reused; oversized
transient meshes no longer evict reusable small meshes.

A Phone-emulator failure exposed inconsistent face selection after GL winding
changes. The renderer now uses a fixed GL convention with explicit M3G facing
and culling, without device-name workarounds. A separate nearest-texel boundary
comparison was made unambiguous and supplemented with exact expected-color
checks; cross-driver boundary identity is not claimed.

Final Retroid Pocket Classic: **325 checks passed, zero skips**. Android 15
Phone emulator: **13 lighting checks and one winding/culling check passed**;
the full Phone suite was not completed in this batch. Both APK variants build.
Retroid remains the primary hardware verification target.

Two specialized-shader benchmark repeats cut flat/two-sided fixture costs
51-63% relative to the preceding CPU-prepared lighting path. The final portable
renderer repeat retains that improvement. This is synthetic frame cost, not
game FPS: ordinary fixtures show small mixed changes, not universal acceleration.
The 30 pre-existing images match the control; four newly accelerated fixtures
have small color differences and one high-contrast edge sample. The final
portability correction preserves all 34 specialized-shader images exactly.

Fresh Retroid checks reached Asphalt racing, Constructo gameplay and Tower
Bloxx construction. Asphalt was checked again after the portable-facing fix,
with road/car/HUD visible and the speedometer at 95 km/h. These are ADB-driven
device checks, not manual-controller, audio or complete-game acceptance.

Code and evidence are public on the research branch; game archives and local
APKs are not published. Main's engine, root license and release APKs are unchanged;
live release state was not rechecked. Remaining engineering work includes
CPU-prepared depth-offset draws and the LCDUI bitmap transfer, followed by
native-engine parity and release acceptance.

[Changes, artifact hashes, raw tests, timings and screenshots](https://github.com/EriArk/JavaEmulator/blob/64c4f866/experiments/m3g-host/lighting-20261013.md).

## Retroid Gameplay and Font Defaults: 2026-10-13

The replacement and original M3G engines were compared on the physical Retroid
in Asphalt races (40 seconds each), Constructo's first level and Deep: Submarine
Odyssey Java's opening gameplay (35 seconds each). All six captures delivered
about 60 surface buffers/s without presentation gaps over 100 ms. This is not
60 unique game frames or logic ticks: repeated surface contents and multiple
game flushes remain possible. Captures and host timings are recorded separately.

Asphalt selected different tracks, and Constructo's candidate player was down
while other helicopters remained active. Deep was checked at the same opening
location with matching ADB turn inputs, not a frame-identical replay. Candidate
host-update throughput remains lower in Constructo and Deep; no overall native
speed parity is claimed. Black Constructo cliff sides also occur on the original.
Audio, manual controller use, sustained thermal behavior and full-game acceptance
were not established by these runs.

Fixed oversized fonts at their shared cause: newly prepared profiles now use
the existing resolution-derived sizing. Old explicit sizes remain untouched;
Advanced provides an Automatic preset. A Retroid before/after capture shows
Constructo's tutorial text fitting. This independent fix is on `main`
(`9430cb0a`), with both ordinary debug variants built and 14 unit tests passed
per variant. Those APKs were not distributed or installed over the normal app.

Research GPU diagnostics now use application context instead of requiring an
initialized Activity. Non-debuggable research APKs can export cadence through
app-specific external storage. Final measured GPU build passes 332 Retroid
checks (325 renderer/host plus seven meter checks). Focused font, compatibility
and meter checks pass 31/31 on Retroid and 31/31 on the Phone emulator; this is
not a full Phone renderer-suite pass. The pre-fix failure remains documented.

No production engine switch, root license change or release APK. Live release
state was not rechecked. Next work targets remaining framebuffer transfer and
CPU-prepared draw costs, followed by matched gameplay/native-parity acceptance.
[Fixes, limits, timings, screenshots and raw checks](https://github.com/EriArk/JavaEmulator/blob/01a8837b/experiments/m3g-host/gameplay-20261013.md).

## M3G Throughput and Compatibility: 2026-10-13

The research renderer now avoids unnecessary LCDUI copies, reads opaque Android
bitmaps through an NDK bridge and submits warmed GPU frames in one scope. Full
solid clears avoid framebuffer uploads; larger bounded small-mesh caches and
conservative off-camera rejection reduce repeated setup. Transparent pixels,
partial clips and CPU fallback retain their preservation/conversion behavior.

Read-only comparison with the original engine informed these changes and
exposed compatibility fixes: truthful RGB888 quality hints, immutable/background
validation, meaningful depth-offset units and independent depth testing/writing
for both meshes and sprites. No EPL implementation was copied into the candidate.

On Retroid, 34 synthetic fixtures cost 17-34% less than the preceding candidate,
with identical before/after pixel CRCs. Candidate frame costs remain 19-83%
higher than the original engine in these synthetic fixtures; native
parity is not reached, particularly in extended lighting and sprites.

Deep: Submarine Odyssey Java's final gameplay sample records a largest-window
target P95 of 4.186 ms versus 4.010 ms in a fresh original sample. Bitmap import
falls from 0.370 to 0.096 ms/update against the intermediate candidate. These
are different camera/particle states, not a controlled game-FPS ratio. Asphalt
also reaches the second lap with visible track movement and smoke. Both final
35-second captures maintain about 60 surface buffers/s without >100 ms gaps;
repeated buffers prevent treating that as 60 unique game frames.

Final measured research APK passes 361 checks on physical Retroid with no skips.
Phone emulator passes all 36 focused new renderer/meter checks; its earlier full
attempt exceeded 600 seconds and is not reported as a full pass. Both app/test
variants build. Manual buttons, audio, sustained thermal and full-game acceptance
remain open. No APK distribution, production engine switch or license change;
live public release state was not rechecked.

[Implementation, raw checks, artifact identities, timing tables and screenshots](https://github.com/EriArk/JavaEmulator/blob/525ab8a4/experiments/m3g-host/throughput-20261013.md).

## Specialized Shaders and Partial Readback: 2026-10-13

The research renderer now reuses compact GPU programs for the actual texture
count and sprite/mesh path instead of always executing the generic four-texture
program. Color readback covers only the union of color-writing scissors;
depth-only passes do not copy color. Sprite lookup packing uses bulk copies
while preserving exact fractional sampling. These are automatic renderer changes,
not extra user settings, resolution reductions or per-game patches.

Same-APK Retroid comparison records 22-34% lower flat/two-sided lighting costs,
9-14% lower sprite costs and usually 5-13% lower ordinary-scene costs. All 34
fixture pixel CRCs match the reference and preceding checkpoint. Four-texture
fixtures change little. Original-engine cost is still lower: candidate overhead
ranges from 12% to 57% in the 32 comparable synthetic fixtures. Sequential
timings are not unique game FPS or native-parity acceptance.

Final Handheld research suite passes 370 checks on Retroid with no skips.
Phone emulator passes 22 focused lighting/transfer/variant checks across two
test runs, not a full Phone suite. Coverage includes all ten mesh variants,
sparse texture slots, program reuse, disjoint rectangles, alpha/color masks,
depth-only updates and real context-loss recovery. Both app/test variants build.
The initial recovery-test setup failure and corrected run remain documented.

Fresh Retroid captures show Deep Java opening gameplay with camera movement and
Tower Bloxx dropping/stacking blocks through its result screen. Deep's separate
sample is not faster than the preceding checkpoint; no general game-FPS gain
is inferred from synthetic improvements or 60 surface buffers/s.

No ordinary engine switch, root license change or APK distribution. Live release
state was not rechecked; full-game, manual controller/audio and sustained thermal
acceptance remain open. [Implementation, measurements and captures](https://github.com/EriArk/JavaEmulator/blob/8d43830f/experiments/m3g-host/shaders-20261013.md).

## DiRT and PGR on Retroid: 2026-10-13

Two additional Java M3G games reach moving races on the physical Retroid Pocket
Classic with both the replacement and original engines. DiRT 3D runs at about
16.6 surface buffers/host updates per second on both; PGR 3D runs at about 13.3
on both. These are short ADB-driven captures, not independently counted unique
game FPS or full-game/controller/audio acceptance. PGR still costs more renderer
time on the candidate; equal observed update rates do not prove universal parity.

Testing also exposed and fixed PGR's cropped menus: anonymous 128x128 car/city
textures were being mistaken for the display size. The general preparation fix
is on main as `a82c0378`, separately from the renderer experiment. Explicit
screen declarations and named screen artwork remain supported; existing profiles
are preserved. Fresh research preparation now keeps the readable 240x320 default.
Four new regression cases bring focused compatibility checks to 24/24 on Retroid
and 24/24 on the Phone emulator. Ordinary main Handheld/Phone builds and 14 fresh
JVM tests per variant pass. The full renderer suite was not rerun for this fix.

Mophun uses its own framebuffer, not this M3G renderer, so it was intentionally
excluded from these checks. No engine/license switch or APK distribution.
See [racing evidence and screenshots](https://github.com/EriArk/JavaEmulator/blob/e9cea5c6/experiments/m3g-host/racing-20261013.md).

## Images and Writing Guidance

- **Use for current posts:** [0.6.0 Beta 1 captures](../screenshots/releases/v0.6.0-beta.1/README.md), 2026-10-26: sixteen signed-build Retroid screenshots covering light/dark library and settings, style picker, account, transfer, experimental Social and Java/Mophun/native game menus. Captions identify the exact build and device. Older 0.4/0.5 packs remain historical evidence, not current redesigned UI.
- [0.2.0-beta.1 release captures](releases/v0.2.0-beta.1.md#captures), 2026-10-13: signed Handheld Asphalt/Deep Abyss on Retroid and signed Phone Deep Abyss in the emulator. Short ADB-driven checks, not whole-game/audio acceptance.
- [Archived development screenshots, 2026-10-11](https://github.com/EriArk/JavaEmulator/blob/23da5d4b/screenshots/post-2026-10-11/README.md): 12 real emulator PNGs, ZIP, captions and hashes. Label as **development / experimental.15**.
- [Archived beta.2 screenshots](https://github.com/EriArk/JavaEmulator/blob/23da5d4b/screenshots/website-beta2/manifest.json): older UI, not current captures.
- Gallery covers in the archived October 11 / website-beta2 packs were manually curated. Grid/List show native icons or fallbacks. No games are bundled; artwork is not evidence of gameplay compatibility.
- For a website, lead with the product and user experience; distinguish **available now** from **in development**. Do not link a public beta download as though it contained the experimental features pictured.
- For a progress post, select the dated changes since the previous report. Use plain language about user benefits, not test harnesses or implementation details. Include meaningful limitations without overwhelming the post.
- Never equate "built", "automated tests passed", "seen in an emulator", "tested on a device" and "accepted by users". Keep evidence attached to its build/date.
- This page may be summarized publicly, including the local-only progress. Do not copy private ROMs, source experiments, credentials, server details or private download links into posts.
- Repository updates do not automatically update another chat or website. That workflow must read this file again; stale cached context is not the source of truth.

## Maintenance Contract

After each meaningful feature/fix, test-build distribution, acceptance result
or release: update this snapshot, append a dated CHANGELOG entry, and keep the
release/source/private distinction accurate. Add evidence links and update the
verified date only for facts actually rechecked. Preserve dated history rather
than rewriting a failed check into success. Follow [contributor guidance](../CONTRIBUTING.md).
