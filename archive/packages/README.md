# AbyssME package catalogue

The Android client loads the signed baseline without a network connection. The local Museum, Archive and game library use the same edition and engine-owned installations. Handheld catalogue fingerprints must describe the original package bytes. An engine directory name is only usable for that purpose if the importer defines it as the package SHA-256.

## Playable Museum coverage

**Revision 13 compatibility.** Before promoting a catalogue with J-SKY, Star i-appli, DoJa or KDDI EZplus games, make sure recipients have the shared app repository lookup fix. Older clients can lose Play and Install across the Archive when they try to index these games as external handhelds. Keep a compatible catalogue available to them.

The [candidate list](MUSEUM_GAME_CANDIDATES.md) records rights and engineering work in progress. The [generated inventory](museum-coverage.json) matches signed games to stable shelf and exhibit IDs. Its build flags refer to the platform registry. They do not indicate that a particular public APK has received these editions. The deficit is computed per shelf so an extra game for Java ME cannot fill a missing slot elsewhere.

Keep each package and its LICENSE under `archive/games/<last ID component>/` (the original Sudoku JAR remains in `test-games/sudoku-j2me/`). Set `"delivery": "remote"` on every game. The APK carries the signed baseline and notices. Gradle checks the package digests and excludes the games. The Archive downloads a package only when requested. Existing library entries remain playable independently of catalogue updates.

For new entries, commit the reviewed package and two to eight numbered game captures under its `frames/` folder. Run `python3 tools/archive/edition-media.py <directory-name> <full-commit-id>` and merge the resulting thumbnail and frame records into the game object. The signed thumbnail is available offline. The edition page loads the full captures over HTTPS and verifies size and SHA-256 before displaying them. Earlier galleries use the existing APK assets. Keep the signed envelope within 4 MiB.

For engines and formats the client already supports, new games and their media can reach the Archive and Museum together without rebuilding Android. Publish the pinned files first, then serve a newer signed catalogue as described below. Committing a catalogue alone does not deploy it. Refresh in the Archive or enable the optional daily check.

Update candidate statuses, capture two frames per package and add device evidence. Run `python3 tools/archive/museum-coverage.py --write` and review the diff. Run the same command without `--write` to detect drift.

## Reviewing a revision

1. Identify the exact version, binary and asset grants. Record the author, license notice and a pinned official source. For an original game, retain its complete build inputs and license alongside the package. Check compatibility, dependencies and data retention on an installed game.
2. Edit baseline.json and increment the integer revision, including for removals. Game IDs persist across editions. The games array contains the shelf, title, version, author, license, notice, HTTPS source and artifact addresses, filename, byte size and SHA-256. The asset preparation task reads package names and delivery modes from this file.
3. Validate any systemResources against engine code and an actual APK. These entries describe engine-owned defaults and the path of a user override relative to the active library. The Archive checks the bundled bytes and validates original Thumby and PicoSystem overrides with the same format rules as the system picker. The first screen explains which firmware is in use or names the file needing attention. File details shows the individual checks, license and provenance. It does not copy firmware over the override.
4. For an updates entry, inspect the exact published APK using apksigner verify --print-certs and aapt dump badging. Record channel, application ID, version code, display version, ABI, minimum SDK, signer certificate SHA-256, size, artifact digest, official HTTPS address and release notes. Read each asset's download URL from the published release and fetch that exact URL before signing the catalogue. GitHub draft assets can have temporary untagged URLs. Keep private tester URLs out of the public baseline. Ordinary game packages cannot invoke the Android package installer.
5. Run tools/archive/sign-catalogue.py with the reviewed baseline, output envelope and --key pointing to the maintainer's separate catalogue key. The private PEM stays outside the repository and the build host. Keep a protected backup. Only the public DER and signed JSON are committed. A key change requires a trusted client update with an explicit migration before publishing revisions signed solely by the new key.
6. The Android build verifies the payload against the exact baseline bytes, its RSA/SHA-256 signature and the packaged game checksums. Run the catalogue instrumentation and the game archive service tests. Publishing is separate from signing and building.

The envelope fields are key (SHA-256 of the DER-encoded SubjectPublicKeyInfo), payload (base64 of the exact JSON bytes) and signature (base64 RSA PKCS#1 v1.5/SHA-256 over those bytes). Schema 1 uses a monotonically increasing version. The client rejects rollback, conflicting equal revisions and unknown signing keys. Failed refreshes retain the previously accepted file, with a bundled fallback if the local cache becomes unreadable. Removing an item from discovery leaves installed copies and saves alone.

## Museum text updates

Each optional `museum` entry identifies one bundled exhibit by shelf ID and supplies its title, HTTPS artifact URL, size and SHA-256. Publish the article at an immutable URL before adding its digest to the next signed revision. The article is a UTF-8 JSON object with the matching `id` and a `notes` map of locale to plain text. English is the fallback. Each file is limited to 256 KiB. Include only changed or new material for that exhibit. A revised article replaces the previous note after verification, with the built-in history always available.

## Serving a catalogue

The existing archive service serves GET /v1/packages/catalogue when ARCHIVE_SIGNED_CATALOGUE points to a readable envelope. Replace the reviewed file atomically, then verify its bytes over the intended HTTPS route. Keep the signing key off the web server. This route is independent of the on-demand metadata POST /v1/card and has no AI or account dependency.

## Private updates and scheduled checks

A combined tester can enter the HTTPS address of a separately signed tester catalogue under App updates. Use the same signature format and pinned key, an independent increasing version, an empty games list, and update entries with the tester channel, its actual package ID and certificate. The public catalogue contains no private distribution addresses. The client verifies the selected APK again before opening Android's update confirmation.

Check daily opts in to Android's periodic scheduler. It refreshes signed metadata using the download network preference. Private installations also check their configured tester channel when selected. Installing an offered app update still requires an explicit action.

The edition cards use artwork from the exact games where available: the Sudoku J2ME icon, a Pocket Lights board capture, Donut Clicker's original 32 × 32 sprite, the original Retro Snake and Lost Keep icons and crops of the Tiny Annelid and Beacon Run screens. The edition's license panel links to its upstream source. The Donut Clicker thumbnail is distributed under the game's CC BY-SA 4.0 license.
