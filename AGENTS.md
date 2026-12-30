# Project Handoff and Status Documentation

For website copy, announcements, release summaries or "what is done" questions,
read `docs/PROJECT_STATUS.md` first, then `CHANGELOG.md`. Follow their evidence
links rather than relying on chat history or commit subjects alone.

After a meaningful implementation, verified result, test-build distribution or
release, update the relevant status rows and dated changelog entry. Include
local-only work as a factual summary with explicit availability and evidence;
do not force-add ignored engine sources, ROMs, credentials or private artifacts.
Do not treat documentation of a private build as authorization to publish it.

Keep public release APKs, unreleased public source, private combined test builds
and local experiments distinct. Check dates and live release state before
calling something latest. State which facts were not rechecked. Never convert
emulator/automated evidence into physical-device or complete-game acceptance.

For a release, read `docs/RELEASING.md`, `docs/REMOTE_BUILDS.md` and the last
distribution reports for **each** channel. See the RC 10 Nextcloud checks
in `docs/checks/2026-12-19-rc10.md`, RC 11 tester in
`docs/checks/2026-12-20-rc11.md` and ARM64 RC 12 in
`docs/checks/2026-12-30-rc12-signed.md`. Compare the requested platform
count with the actual build flags and APK before publication. Report any
shortfall first. Track public ARM64, ARMv7, private tester, signed update
feeds and website separately. A joint debug APK is never a tester update.
The tester must retain the full 90-platform inventory including Siemens.
Any smaller public selection applies only to the public APK.
The tester uses the existing private Nextcloud file and feed IDs. Verify
the download before updating the signed feed. Keep private links out of Git.

Use descriptive commit subjects and, for substantial changes, a body explaining
user-visible changes, important limits and checks performed. Do not rewrite
published history merely to expand old commit messages.

Keep app UI and repository documentation in English. Read `CONTRIBUTING.md`
and `docs/LICENSING.md` before implementation, publication or licensing work.
GitHub Actions remains disabled; do not add automatic publishing as a side effect.

For maintainer APK builds, use the server workflow in `docs/REMOTE_BUILDS.md`
by default (`tools/remote-build/Invoke-RemoteBuild.ps1`). Keep heavy SDK, Gradle
and native compilation caches on the server. For RC 12 onward, follow the
owner-approved server signing boundary in `docs/REMOTE_BUILDS.md`. Keep all
signing material outside compilation. Do not silently fall back to a heavy local build if the server is
unavailable. Remote build success is not device or release acceptance.

On the Linux workstation, run APK preparation, transfer, alignment and signing
inside `tools/remote-build/test-build.py`. The default run directory is on the
Data checkout under `build/test-runs`. Stage final APKs in `ABYSSME_ARTIFACTS`
and write reports and captures to `ABYSSME_EVIDENCE`. Use
`tools/remote-build/package-tester.sh` for a prepared combined tester APK.
Historical scripts under `build/checks` which hard-code RAM paths are evidence
from old runs. Use the current disk-backed workflow for subsequent builds.

Keep one current AbyssME installation on the Retroid Pocket Classic. Update
the combined test build in place using its existing application ID
(`io.github.eriark.abyssme.dingoocheck.debug`) and signing key. Remove temporary
instrumentation packages after testing. Use the existing Git branch for
ongoing platform work.

Complete each new platform in one pass, from finding game and system files through integration and in-app verification on Retroid. Search local collections and upstream or homebrew sources yourself. Ask the owner for a file only after those searches fail, and finish independent work while waiting.

For platform development, follow the platform lifecycle checks in
`docs/PLATFORM_ISSUES.md`. On Retroid, check that existing games and saves
remain visible after updating the installed app.

For every new platform, wire and verify the shared Show FPS overlay as part of the platform lifecycle checks in `docs/PLATFORM_ISSUES.md`.

Verify each change as part of the same implementation task. Prioritize checks that exercise the changed user workflow.

For each interface change, compare the affected screen with its approved design
reference when available. Inspect rendered screens in the same pass, including
a narrow phone, square handheld and landscape layout when geometry changes.
Check artwork proportions, text wrapping, spacing, contrast and controller
focus. Exercise the main action by touch and controller where supported, and
correct visible defects before recording the result.

## Museum research and translations

Read archive/editorial/README.md, archive/editorial/PROGRESS.md and the
relevant evidence ledger first. Do not restore copy from old snapshots.
Preserve stable exhibit, route, stop, game and journal IDs. For a factual
edit, open the relevant passages in original-market sources, check the
specific edition or model and update the claim locators and limitations.
Keep the short label, longer reading, exhibit facts and tour scenes distinct.
Do not add guesses as facts or claim a source was read via a second-hand
description. Keep credits, image rights, game licences and history separate.

Apply approved copy to the canonical data, manuscripts, all eight shared
locales and both additional web languages. Check names, quantities, dates
and attribution across languages. Verify the compiled edition, content
updates over an existing cache and direct links on the built site. Exercise
a stop, exhibit, references, return and optional game with and without a
local copy. Run the historical checks in archive/editorial/README.md and
record coverage, unresolved questions, build and deployment separately.
