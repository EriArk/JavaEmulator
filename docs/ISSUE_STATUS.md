# Issue Status and Remaining Work

## December 11 touch and LCD triage

Closed [#48](https://github.com/EriArk/JavaEmulator/issues/48) as not planned. The reported freeze after switching LCD presets could not be reproduced. The separate cold-start observation is recorded in the November checkpoint. Closed [#179](https://github.com/EriArk/JavaEmulator/issues/179) after rapid name entry passed on Retroid with the UNO Free touch profile. The fix is in source and the locally installed tester. [Retroid results](checks/2026-12-11-iphone-symbian-touch.md)

## December 3 triage after 0.9.0 Beta 3

Closed 19 issues. The completed work covers orientation and small-screen layouts (#3, #17, #31, #107, #108), input and appearance (#9, #28, #42, #53, #54, #55, #138), ARMv7 distribution (#29), the N-Gage installer (#47), and library storage (#106, #160). Remaining device-specific observations can come from players. Beacon was tested on Retroid and ES-DE was reported working by users (#7). The maintainer identified a damaged game file in #52. The GP2X Wiz request in #153 duplicates #88.

Letcool xrick now reaches the first cavern on Retroid. TGEmu r163 also reaches gameplay with a PC Engine cartridge and restores a checkpoint on the private build. [Letcool #143](https://github.com/EriArk/JavaEmulator/issues/143) · [December 3 checks](checks/2026-11-30-spmp8000.md#december-3-tgemu-r163).

**#29 updated 2026-11-13:** Beta 5 publishes both signed APKs; see the
[release report](releases/v0.7.0-beta.5-checks.md). Broader issue review below
retains its November 10 scope.

Reviewed **2026-11-10** against live issues/comments and the published
[0.7.0 Beta 3](https://github.com/EriArk/JavaEmulator/releases/tag/v0.7.0-beta.3).
The release uses runtime revision `658cb164`; build, upgrade, signature and public
download verification are recorded in the [release report](releases/v0.7.0-beta.3-checks.md).
Earlier test counts retain their dates and scope. Full-game, physical-input,
audible-audio and live multiplayer-service acceptance were not repeated at publication.

An open issue can mean an unresolved defect, unfinished implementation, or missing
acceptance for an already released feature. Original issue descriptions and
comments remain historical evidence; the dated status at the top identifies the
current remainder. Unchecked original checklists do not mean every feature is absent.

## November 14 release: #53 and #54

- [#53](https://github.com/EriArk/JavaEmulator/issues/53): global defaults and named
  linked touch/LCD profiles are released in both Beta 6 APKs, including
  per-game exceptions, bulk assignment, migration and backup conflict handling.
- [#54](https://github.com/EriArk/JavaEmulator/issues/54): extra Gamepad touch buttons
  are released in the existing editor and can be included in shared profiles.

Both release targets pass 424 JVM tests; fresh ARMv7 checks and real-game/signed
update verification are recorded in the [release report](releases/v0.7.0-beta.6-checks.md).
Broader user/device acceptance remains open. This documentation update does not
change live issue state. [Usage](SHARED_PROFILES.md) describes the shipped scope.
The older issue review and release records below keep their original dates.

## Development Focus

Current priority (2026-11-28): [#116, compact in-game controls](https://github.com/EriArk/JavaEmulator/issues/116). The maintainer removed Asphalt 3 from planned work.

The maintainer approved this **functionality-first order on November 10**:

1. **#49:** multi-phone EKA2L1 selection, a retained queue, cancellation and
   retry of unfinished phones without replacing imported saves.
2. **#40 / #43 / #51:** remaining helper diagnostics, accessible recovery/cancel
   flows and verified Website/Discord actions in Help/About.
3. **#11:** coordinated built-in styles, retaining readable light/dark palettes;
   imported skins are outside this pass.
4. **#33–#37:** existing Java multiplayer lifecycle using a synthetic test app:
   readiness, start, disconnect, return and rejoin. No new Symbian/Mophun adapter.
5. **#29:** an explicit adaptive ARMv7 Java/Mophun target without Symbian.
6. Assemble a candidate, then test real games and devices, including exact-edition
   #52 reproduction.

#50 remains bounded research alongside this work, without arbitrary-resolution
claims. #44 new platforms, #24 replacement Java VM and additional languages stay
deferred. Existing released implementations are not to be rebuilt merely because
historical issue checklists remain unchecked.

Local compilation was explicitly authorized for this session. This is an exception
to the default server workflow, not a change to release signing or publication policy.

The real-game phase is now active on the emulator while the maintainer is away.
[The local checkpoint](checks/2026-11-10-real-games.md) records exact editions,
Mophun lifecycle/save preservation, and the N95 ARM-translation startup blocker.
Physical tests were deferred at that checkpoint; the later authorized Retroid
check is recorded below. These observations do not close #48 or #52.
[Real-game backup checks](checks/2026-11-10-real-game-backups.md) now cover the
production archive/importer cycle, save hashes, duplicate rejection and fresh
Java/Mophun launches. These remain local-only emulator checks.
The [mixed-library DocumentsUI journey](checks/2026-11-10-library-journey.md)
adds real picker export/restore, cancel/retry, metadata/shared files and corruption
recovery using synthetic saves. The [in-place Debug update](checks/2026-11-10-in-place-upgrade.md)
now preserves three entries, 19 file hashes and remembered settings across a
Beta 2 runtime snapshot and the candidate. The later signed Beta 3 checks cover
the official Retroid upgrade and an API 30 Beta 2 fixture;
[SimCity now retains a constructed Townhouse and its budget after restoration](checks/2026-11-10-simcity-progress.md).
[Paired Absorbed checks](checks/2026-11-10-paired-real-game.md) now pass two short
level launches, host-process disconnect/revocation and fresh binding across two
emulators (one scenario per endpoint, 246.246s / 242.226s). Admission/signaling
remain fixtures. Next: diagnose the observed connection banner/rendering/input,
verify sustained synchronization and actual room rejoining; complete-game,
different-network and physical acceptance stay open.

The [Retroid checkpoint](checks/2026-11-10-retroid.md) now covers native ARM64
Deep Abyss resume/save backup, Diamond Rush RMS preservation, DocumentsUI and
seven UI regressions in a separate package. N95/Asphalt reaches a moving race
through LCD Soft / Classic Keep/Resume and Original/Undo. Library reopening
retains the native process; a separate cold launch remains blank/white on Original
with a responsive host menu. Cold startup and broader #48 acceptance remain open.
The original Debug app is preserved because its signing certificate differs.

## Accepted Transfer Outcome

**#39 is closed for the accepted whole-phone transfer workflow.** The original
reporter [confirmed Beta 2 on November 4](https://github.com/EriArk/JavaEmulator/issues/39#issuecomment-6621282605).
This resolves importing installed games without individual SIS reinstalls through
the complete-phone copy workflow. It does not implement standalone Drive E scanning
or direct mounting. Broader collection migration and coverage remain in #49.

The reconciliation updated all 33 reviewed issues; 32 remain open.

## Issue-by-Issue Record

| Issue | Current state / delivered scope | Remaining work or closure boundary | Evidence |
| --- | --- | --- | --- |
| [#52: Crash Bandicoot: launch crash — exact edition and diagnostics needed](https://github.com/EriArk/JavaEmulator/issues/52) | **Needs reproduction.** The November 7 report says Crash Bandicoot crashes on launch. The engine, exact game edition, app version and device are unknown; this is not a confirmed Java or Symbian diagnosis. Local Java Twinsanity 1.7.1 and Titans 1.0.1 reach menus/intro; neither identifies the reporter's edition. | Identify the exact title/edition, engine, AbyssME version and Android device from available maintainer evidence or voluntarily supplied diagnostics. Reproduce in an isolated library and capture the launch error before choosing a shared fix. | Issue report / requirements; [local game sample](checks/2026-11-10-real-games.md) |
| [#48: Symbian/N-Gage: game freezes or crashes when enabling LCD Soft / LCD Classic display presets](https://github.com/EriArk/JavaEmulator/issues/48) | **Partial repair released; N95 failure unresolved.** Beta 2 includes nonblocking LCD geometry sampling, retained pause surfaces, file/fault safety and pause-wakeup repairs. Snakes passed the recorded preset/resume checks. Earlier N95/Asphalt cold startup failed before filter changes; broader reporter acceptance remains open. Fresh x86_64 emulator startup fails in ARM translation before LCD checks. A later local Retroid run reaches moving Asphalt gameplay through Soft/Classic Keep/Resume and Original/Undo; a separate cold-process launch stays blank/white on Original. | Closed December 11 after the reported preset freeze could not be reproduced. | [Retroid checkpoint](checks/2026-11-10-retroid.md); [2026-11-01-native-lcd-preview](checks/2026-11-01-native-lcd-preview.md); [2026-11-01-symbian-pause-wakeup](checks/2026-11-01-symbian-pause-wakeup.md); [v0.7.0-beta.2-checks](releases/v0.7.0-beta.2-checks.md) |
| [#50: Symbian/N-Gage: investigate true guest resolution and aspect-ratio changes for landscape fullscreen](https://github.com/EriArk/JavaEmulator/issues/50) | **Bounded feature released; wider research open.** Beta 2 offers phone-supported initial screen-mode choices and rejected-mode recovery. The final implementation selects an existing mode without rewriting the physical panel or compatibility-mode table. Games may choose another mode. On N95 the [December 3 gameplay comparison](checks/2026-12-03-symbian-gameplay-geometry.md) shows Frozen Bubble and 3D Minigolf clipping in Landscape. Original restores the complete golf scene. | Prove adaptive guest rendering on supported OS/game combinations before adding resolutions or widescreen claims. Keep arbitrary dimensions and EKA1 overrides unavailable until supported by evidence; verify touch, restart and data preservation. | [2026-11-02-game-sample](checks/2026-11-02-game-sample.md); [2026-11-02-symbian-screen-recovery](checks/2026-11-02-symbian-screen-recovery.md) |
| [#39: EKA2L1: import installed games through whole-phone transfer (reporter confirmed)](https://github.com/EriArk/JavaEmulator/issues/39) | **Completed through the accepted whole-phone transfer workflow.** Import from EKA2L1 is included in Beta 2. It copies an accessible complete phone folder/ZIP with installed games, components and saves, avoiding individual SIS reinstalls. The original reporter confirmed the Beta 2 implementation on November 4. | Closed for the reporter-accepted transfer outcome. Standalone Drive E scanning/direct mounting is not implemented or claimed. Broader collection migration and external-storage coverage remain tracked in #49; Beta 3 adds multi-phone selection. | [2026-11-01-eka2l1-transfer](checks/2026-11-01-eka2l1-transfer.md); [v0.7.0-beta.2](releases/v0.7.0-beta.2.md) |
| [#49: EKA2L1: broader collection migration beyond one-phone import](https://github.com/EriArk/JavaEmulator/issues/49) | **Multi-phone queue released in Beta 3.** Selection/review, retained snapshot/results, cancellation and retry of unfinished copies/indexing preserve newer saves. | Physical UI and representative collection/external-storage acceptance remain. Standalone Drive E and guest Mophun launchers becoming native entries are not implemented. | [2026-11-10 local checks](checks/2026-11-10-phone-transfer-queue.md); [released transfer](checks/2026-11-01-eka2l1-transfer.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#51: Add AbyssTail website and Discord links to AbyssME help/about](https://github.com/EriArk/JavaEmulator/issues/51) | **Website action released in Beta 3; Discord destination pending.** About/Help has a localized Website button and missing-handler fallback. The product page responds; both old/site-linked Discord invitations are invalid/expired and the proposed first-party redirect is absent. | Obtain a valid official invitation or an implemented redirect, add the Discord action and complete external-app return checks. The Website action is public; Discord remains deferred. | [2026-11-10 local checks](checks/2026-11-10-phone-transfer-queue.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#47: Symbian/N-Gage 2.0: investigate 'Duplicate embedded component UID' during installer preflight](https://github.com/EriArk/JavaEmulator/issues/47) | **Matching failure repaired and released; reporter confirmation open.** The repeated-UID partial-update failure was reproduced with the supplied 1.40.1557 platform installer and repaired in 0.7 Beta 1. ComponentPlan preserves valid partial updates and rejects conflicting full/identical controllers. The production-equivalent fresh N95 preflight test was corrected. | Confirm the original reporter's exact installer and outcome; it remains unidentified. Retain invalid-package rejection and installed-phone preservation. Do not remove duplicate validation wholesale. | [2026-10-28-ngage-platform-preflight](checks/2026-10-28-ngage-platform-preflight.md); [v0.7.0-beta.1-checks](releases/v0.7.0-beta.1-checks.md) |
| [#41 Java ME low volume](https://github.com/EriArk/JavaEmulator/issues/41) | Closed as completed on December 2 after maintainer confirmation. Shared audio repairs shipped in 0.7.0 Beta 1. | None. The recorded checks used different Avatar and Cops editions. | [Audio device checks](checks/2026-10-28-audio-lifecycle-settings.md) |
| [#42: Phone UX: move or hide the GameChrome down-arrow handle and improve on-screen button opacity](https://github.com/EriArk/JavaEmulator/issues/42) | **Implemented and released; device acceptance open.** 0.7 Beta 1 includes movable/hideable menu handles, Back recovery and independent shortcut/touch opacity with reversible previews. | Verify cutouts, gesture navigation and touch-phone accessibility across engines and orientations. | [2026-10-28-audio-and-phone-controls](checks/2026-10-28-audio-and-phone-controls.md); [v0.7.0-beta.1-checks](releases/v0.7.0-beta.1-checks.md) |
| [#45: Treasure Towers on-screen controls](https://github.com/EriArk/JavaEmulator/issues/45) | The released mapper steers the W810 edition in both Android orientations. Fresh installs in the unreleased source and private Retroid build detect its required 176 × 220 canvas. | The reporter did not identify the handset edition. For an existing W810 profile, set 176 × 220 and select Portrait inside the game for upright controls. | [Retroid checks](checks/2026-10-28-touch-gamepad-mapping.md#december-3-treasure-towers) |
| [#43: Localization: translate the full AbyssME interface into major languages with an in-app language picker](https://github.com/EriArk/JavaEmulator/issues/43) | **Eight languages and additional recovery text released.** 0.7 Beta 1 includes English, Spanish, Brazilian Portuguese, Russian, French, German, Japanese and Simplified Chinese plus System default. Language expansion was paused by the maintainer; the original rollout list is not an active commitment. | Beta 3 queue/import/backup recovery covers known helper failures; review unknown backend diagnostics and translations with native speakers. Complete broader game/import/network and accessibility acceptance; defer additional languages until reprioritized. | [local recovery checks](checks/2026-11-10-library-transfer-messages.md); [LOCALIZATION](LOCALIZATION.md); [v0.7.0-beta.1-checks](releases/v0.7.0-beta.1-checks.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#40: Epic: Retro-modern AbyssME UI/UX refresh — platform library, overlays and Phone controls](https://github.com/EriArk/JavaEmulator/issues/40) | **Core refresh released; remaining acceptance epic.** The core library/menu/Phone/Social refresh shipped in 0.6, with panel placement in its r1 update. Beta 2 adds trial/restart/menu cancellation and transfer recovery. Original P1-P5 implementation checklists are historical, not instructions to rebuild shipped UI. | Complete the outstanding physical controller, touch, viewport, large-text and upgrade acceptance matrix. Track concrete failures separately; preserve the combined four-platform library, engine-capable navigation and reversible settings behavior. | [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md); [2026-11-01-workflow-recovery](checks/2026-11-01-workflow-recovery.md); [2026-11-01-library-transfer-recovery](checks/2026-11-01-library-transfer-recovery.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#33: Epic: AbyssME Multiplayer — Fluxer Lobby Lite, P2P, future TrainerOS support](https://github.com/EriArk/JavaEmulator/issues/33) | **Experimental multiplayer released; compatibility epic.** The social/rooms stack and two-player Java Bluetooth adapter shipped in 0.6 with low compatibility. Earlier foundation-only and Release-disabled statements describe historical checkpoints. | Expand actual game/session and different-network acceptance through #34-#37. Keep Mophun/Symbian adapters, TrainerOS cross-play and universal connectivity unadvertised until verified. | [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md); [BLUETOOTH_GAME_SELECTION](BLUETOOTH_GAME_SELECTION.md) |
| [#34: Multiplayer: Fluxer sign-in, lobby discovery and invitations](https://github.com/EriArk/JavaEmulator/issues/34) | **Account/directory flow released; broader acceptance open.** Fluxer account, discovery, invitations and room admission are part of the experimental 0.6 release. The shared directory was deployed and live public admission checked on October 24. Later approved Social/Friends/Chats work supersedes the original minimal-UI exclusions. | Verify approval/privacy/error cases across additional accounts and networks. Recheck live service health when testing; this documentation pass does not establish current service availability. | [FLUXER_PUBLIC_DIRECTORY_CHECKPOINT](FLUXER_PUBLIC_DIRECTORY_CHECKPOINT.md); [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md) |
| [#35: Multiplayer: Lobby Lite room UX, text chat, preparation and Ready](https://github.com/EriArk/JavaEmulator/issues/35) | **Room preparation/Ready flow released; acceptance open.** Experimental 0.6 includes rooms, exact-edition preparation, explicit Ready, game launch and return. The initial foundation-only comment is superseded by the release record; later approved Social scope supersedes original exclusions. | Complete sustained two-user sessions, reconnect/decline/wrong-edition and compact controller/touch acceptance. Keep room membership, chat permissions and game-session authority separate. | [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md); [BLUETOOTH_GAME_CHECK](BLUETOOTH_GAME_CHECK.md) |
| [#36: Multiplayer: direct P2P transport with Fluxer signaling (no gameplay relay)](https://github.com/EriArk/JavaEmulator/issues/36) | **Secure peer transport released; network acceptance open.** The native ICE/DTLS/SCTP core and game-session binding are included in experimental 0.6. The original transport is implemented; the outstanding gate is broader real-network validation. | Demonstrate the requested genuinely separate-network route on two Android devices and characterize failures. Verify strict NAT, handover, stale authorization and sustained disconnect behavior without promising a relay fallback. | [SECURE_PEER_TRANSPORT](SECURE_PEER_TRANSPORT.md); [BLUETOOTH_PEER_BRIDGE](BLUETOOTH_PEER_BRIDGE.md); [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md) |
| [#37: Multiplayer: virtual legacy game-network adapters and compatibility profiles](https://github.com/EriArk/JavaEmulator/issues/37) | **Java Bluetooth adapter released; compatibility open.** Experimental 0.6 includes two-player virtual JSR-82 RFCOMM/L2CAP support. Dated checks reached paired gameplay in selected editions. November 10 local two-emulator checks add short Absorbed launches, host-process disconnect/revocation and fresh binding; they do not establish complete matches or all legacy network APIs. | Diagnose Absorbed connection-banner/rendering/input observations; complete sustained synchronized play, actual room exit/rejoin and edition-specific compatibility records. Keep Mophun/Symbian network adapters as separate unproven work. | [2026-11-10 paired check](checks/2026-11-10-paired-real-game.md); [BLUETOOTH_GAME_SELECTION](BLUETOOTH_GAME_SELECTION.md); [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md) |
| [#13: Research: investigate Mophun support (Deep Abyss request)](https://github.com/EriArk/JavaEmulator/issues/13) | **Mophun integrated and released; broader compatibility open.** Mophun has been public since 0.2, with loose-file discovery and ZIP/7z import added later. The old private-only/licensing blocker is resolved; existing component terms remain intact. | Deep Abyss 1.4 now preserves a nonempty guest resume save through backup/restore and offers Resume game on relaunch. The later native ARM64 Retroid checkpoint also passes resume and backup checks. Version 1.1 persistence, later-level progress, broader games, audible sound and physical-button acceptance remain. | [Retroid checkpoint](checks/2026-11-10-retroid.md); [local backup checks](checks/2026-11-10-real-game-backups.md); [local lifecycle checks](checks/2026-11-10-real-games.md); [LICENSING](LICENSING.md); [v0.2.0-beta.1-checks](releases/v0.2.0-beta.1-checks.md); [2026-10-18-game-archives](checks/2026-10-18-game-archives.md) |
| [#14: Automatic profile and screen selection](https://github.com/EriArk/JavaEmulator/issues/14) | Verified on Retroid with two touch games. LG metadata took priority over a conflicting filename. The landscape edition used its filename hint. Both preserved a manual canvas after recheck. | Track future mismatches by game edition. | [Touch-game checks](checks/2026-10-15-source-hints.md#december-3-touch-game-checks) |
| [#15: Game: Ghost Recon 2 SE 128x160 starts with a black screen](https://github.com/EriArk/JavaEmulator/issues/15) | **Shared lifecycle repair released; intermittent report open.** The shared Canvas startup/lifecycle repair has shipped. Ghost Recon 2 reached gameplay in the recorded Retroid check, but the historical intermittent failure also failed to reproduce in the pre-patch comparison. | Run repeated controlled launches of the same edition before declaring the intermittent black screen resolved. | [2026-10-15-canvas-lifecycle](checks/2026-10-15-canvas-lifecycle.md) |
| [#22 Java ME speed and FPS limiting](https://github.com/EriArk/JavaEmulator/issues/22) | Closed as completed on December 2. Per-game FPS limits persist, and timer-driven games have a separate emulation speed control. | None. The original report did not identify the game. | [Canvas and GameCanvas checks](checks/2026-10-18-runtime-transfer.md) · [Guest timing checks](checks/2026-10-18-emulation-speed.md) |
| [#26: Enhancement Engine: per-game FPS improvements, frame generation and FSR 1.0 upscaling](https://github.com/EriArk/JavaEmulator/issues/26) | **Experimental effects released; broader enhancement research open.** FSR, bounded image-based interpolation and Mophun CPU budget shipped in 0.5; xBRZ/CRT and image presets are also present. These Java/Mophun presentation features do not establish higher game-logic FPS, universal 60 FPS or Symbian enhancement support. | Measure unique game frames, logic speed, latency, audio and thermal behavior on exact editions. Treat broader timing recipes, native M3G resolution and additional engine adapters as separate research; do not reimplement shipped effects. | [EXPERIMENTAL_ENHANCEMENTS](EXPERIMENTAL_ENHANCEMENTS.md); [v0.5.0-beta.1-checks](releases/v0.5.0-beta.1-checks.md) |
| [#11: Customization: interface, buttons, themes and skins](https://github.com/EriArk/JavaEmulator/issues/11) | **Ocean and Amber released in Beta 3.** Ocean and Amber each include light/dark palettes and localized picker names. Checked accessibility state is separate from focus. Existing appearance controls remain released. | Physical controller/TalkBack-user review remains; imported skins are explicitly outside this approved pass. Imported skins are not included in Beta 3. | [local style checks](checks/2026-11-10-built-in-palettes.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#3: Phone: honor per-game orientation during preparation and launch](https://github.com/EriArk/JavaEmulator/issues/3) | **Orientation implemented; physical-phone acceptance open.** Saved per-game orientation and preparation behavior are implemented. The product now uses adaptive APKs per architecture; the original Handheld-only-landscape description is historical. | Complete explicit recreation/rotation checks with touch controls on/off and physical-phone verification. | [Retroid checkpoint](checks/2026-11-10-retroid.md); [LOCAL_TESTING](LOCAL_TESTING.md); [PROJECT_STATUS](PROJECT_STATUS.md) |
| [#9: Controls: map controller diagonals to single MIDP keys per game](https://github.com/EriArk/JavaEmulator/issues/9) | **Diagonal mapping implemented; physical-controller acceptance open.** Named per-game diagonal mappings are implemented. Existing automated input checks do not complete physical controller acceptance. | Verify cardinal/diagonal/neutral transitions on sticks, hats and D-pads. Verify disconnect, focus loss and profile changes without duplicate or stuck keys. | [LOCAL_TESTING](LOCAL_TESTING.md) |
| [#17: UX: compact landscape library for very small handheld screens](https://github.com/EriArk/JavaEmulator/issues/17) | **Compact layout implemented; small-device acceptance open.** Compact library, menus and mapper were implemented and subsequently incorporated into the adaptive UI refresh. The original toolbar redesign request is not a new implementation task. | Verify visual/controller acceptance at actual small usable viewports, retaining font scaling and readable targets. | [COMPACT_LIBRARY](COMPACT_LIBRARY.md); [v0.6.0-beta.1-checks](releases/v0.6.0-beta.1-checks.md) |
| [#31: UX: responsive library and controller navigation on 1:1 square handheld screens](https://github.com/EriArk/JavaEmulator/issues/31) | **Responsive layout released; RG Cube acceptance open.** Square/near-square library behavior shipped in 0.3 Beta 4 and remains part of the adaptive library. Retroid/emulator evidence does not establish physical RG Cube acceptance. | Collect actual RG Cube results and broader split-screen/large-text/controller checks. | [2026-10-17-gallery-restart](checks/2026-10-17-gallery-restart.md); [v0.3.0-beta.4-checks](releases/v0.3.0-beta.4-checks.md) |
| [#28: Phone controls: restore tactile feedback for new on-screen keypad layouts](https://github.com/EriArk/JavaEmulator/issues/28) | **Touch feedback released; perceived haptics open.** The Phone/Gamepad feedback path shipped in 0.3 Beta 3. Android service evidence confirms a pulse request, not how it feels; guest vibration and touch feedback remain separate. | Verify perceived feedback on a physical phone and recheck Legacy behavior; no controller rumble is implied. | [2026-10-15-phone-shortcuts-feedback](checks/2026-10-15-phone-shortcuts-feedback.md) |
| [#7: Launchers: verify ES-DE and Beacon cold/warm launch and return flow](https://github.com/EriArk/JavaEmulator/issues/7) | **Beacon/Pegasus/Daijisho checked; ES-DE acceptance open.** Dated real frontend launch/return checks exist for Beacon, Pegasus and Daijisho, with shared cancellation fixes. They do not certify ES-DE discovery/configuration or all signed-release paths. | Verify actual ES-DE discovery, custom-system rules and content-URI grants. Complete signed current-APK cold/warm/return and save-preservation cases. | [LAUNCHER_INTEGRATION](LAUNCHER_INTEGRATION.md); [2026-10-15-beacon-launcher](checks/2026-10-15-beacon-launcher.md) |
| [#4: Testing: expand local regression coverage for AbyssME workflows](https://github.com/EriArk/JavaEmulator/issues/4) | **Ongoing regression and acceptance tracker.** The November 10 Beta 3 release reports 424 fresh JVM tests, signed upgrade preservation and a bounded final Retroid gameplay smoke. Older 14/29-test and 101-case baselines are historical subsets, not current complete-suite counts. | Select checks appropriate to each change and record exact artifact, device, command, skips and failures. Keep physical input, full-game, audio and different-network acceptance separate from automated tests. | [Retroid checkpoint](checks/2026-11-10-retroid.md); [LOCAL_TESTING](LOCAL_TESTING.md); [2026-11-02-remote-build](checks/2026-11-02-remote-build.md); [Beta 3 verification](releases/v0.7.0-beta.3-checks.md) |
| [#29: Release: adaptive ARMv7 Java + Mophun APK without Symbian/N-Gage](https://github.com/EriArk/JavaEmulator/issues/29) | **ARMv7 beta released in Beta 5 (319).** Android 10+, Java/Mophun only; combined ARM64 remains available. Native 32-bit Retroid execution passes 78 targeted tests and bounded game/save checks; signed ABI switches preserve all 329 readable external file hashes. | Older exclusively 32-bit/low-memory phones, sustained performance, broader game/audio/controller/network acceptance and a remote-server target round trip remain unverified. Keep this issue open for that coverage. | [Beta 5 evidence and limits](releases/v0.7.0-beta.5-checks.md); [initial target checks](checks/2026-11-10-armv7-target.md) |
| [#44: Research & roadmap: missing mobile platforms — BREW, DoJa/i-mode, ExEn, Zeebo](https://github.com/EriArk/JavaEmulator/issues/44) | **Deferred by maintainer.** New BREW/DoJa/ExEn/Zeebo integration was deferred in the October 28 stabilization decision. Existing upstream links are research leads, not shipped engines or a current license audit. | Resume only after reprioritization, starting with the feasibility/licensing dossier in the original scope. | [STABILIZATION_PLAN](STABILIZATION_PLAN.md) |
| [#24: Research: evaluate SquirrelJME / dedicated Java ME VM ideas for AbyssME](https://github.com/EriArk/JavaEmulator/issues/24) | **Research only; no replacement commitment.** The dedicated Java VM/SquirrelJME proposal remains a research task. No engine replacement or imported upstream code is established by this issue. | If prioritized, produce the architecture/license/compatibility report before proposing an isolated prototype. | [PROJECT_STATUS](PROJECT_STATUS.md) |

## November 10 local multiplayer verification

The approved synthetic lifecycle stage for #33–#37 passes 52 Android cases,
including a separate Java game process and native encrypted transport. Existing
JVM coverage also verifies cancellation, backgrounding, stale authority and fresh
attempts. No production repair was needed; the live/network/game acceptance in
the rows above remains open. [Evidence](checks/2026-11-10-multiplayer-lifecycle.md).

## Functionality candidate handoff

The approved sequence now has a local combined/ARMv7 candidate and dated evidence
for each stage. The Discord destination and handheld USB-debug authorization
remain pending; no real-game or physical-device acceptance is inferred.
[Candidate and next matrix](checks/2026-11-10-functionality-candidate.md).
GitHub issue summaries reflect local availability; original reports are preserved
and acceptance issues remain open. No implementation commit or new APK is public.

## Maintenance

After an implementation or release, update the affected issue's current summary,
this record, [PROJECT_STATUS](PROJECT_STATUS.md) and [CHANGELOG](../CHANGELOG.md).
Keep original reports/comments and dated checks intact. Close only the evidenced
scope; broader testing is not automatically a new defect, and a passing synthetic
test is not reporter-specific or complete-game acceptance. No private games,
phone data or credentials belong in these records.
