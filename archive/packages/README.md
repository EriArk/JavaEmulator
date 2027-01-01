# AbyssME package catalogue

The Android client loads the signed baseline without a network connection. The local Museum, Archive and game library use the same edition and engine-owned installations. Handheld catalogue fingerprints must describe the original package bytes. An engine directory name is only usable for that purpose if the importer defines it as the package SHA-256.

## Reviewing genres

Check the developer materials and the actual rules for each edition. Add
a nonempty `genres` array using the [shared IDs](../../design-concepts/game-genre-taxonomy.json)
before signing. Include a broad ID only when needed. Filtering by the group
already includes its descendants. For example, `["sudoku", "logic-puzzle"]`
also matches `puzzle`. The signer rejects unknown, repeated or missing IDs.
The game platform and SHA-256 still identify downloaded editions.

English names and aliases come from the taxonomy. [Other locales](genre-labels.json)
use the same keys. A semicolon separates the displayed label from optional
local search aliases. Retain existing IDs and add every new ID to each locale.
Run the service tests and refresh the coverage inventory before publication.

## Playable Museum coverage

**Revision 27, local baseline.** The replacement catalogue key starts with no app offers. The first APK using this key must be downloaded manually. The museum edition introduced in revision 25 includes 90 readings, 36 tours and a Playdate note. It also updates all 45 game descriptions. A public RC 10 installation can download the short text. The [RC 11 reader](../../docs/checks/2026-12-20-rc11.md) displays the chapters as well.

Use the shared app repository lookup for J-SKY, Star i-appli, DoJa and KDDI EZplus. Older clients can misclassify these games as external handhelds and lose Play and Install actions. The current Archive targets updated clients and uses one catalogue.

The [candidate list](MUSEUM_GAME_CANDIDATES.md) records rights and engineering work in progress. The [generated inventory](museum-coverage.json) matches signed games to stable shelf and exhibit IDs. Its build flags refer to the platform registry. They do not indicate that a particular public APK has received these editions. The deficit is computed per shelf so an extra game for Java ME cannot fill a missing slot elsewhere.

Keep each package and its LICENSE under `archive/games/<last ID component>/` (the original Sudoku JAR remains in `test-games/sudoku-j2me/`). Set `"delivery": "remote"` on every game. The APK carries the signed baseline and notices. Gradle checks the package digests and excludes the games. The Archive downloads a package only when requested. Existing library entries remain playable independently of catalogue updates.

For new entries, commit the reviewed package and two to eight numbered game captures under its `frames/` folder. Run `python3 tools/archive/edition-media.py <directory-name> <full-commit-id>` and merge the resulting thumbnail and frame records into the game object. The signed thumbnail is available offline. The edition page loads the full captures over HTTPS and verifies size and SHA-256 before displaying them. Earlier galleries use the existing APK assets. Keep the signed envelope within 4 MiB.

For engines and formats the client already supports, new games and their media can reach the Archive and Museum together without rebuilding Android. Publish the pinned files first, then serve a newer signed catalogue as described below. Committing a catalogue alone does not deploy it. Refresh in the Archive or enable the optional daily check.

Update candidate statuses, capture two frames per package and add device evidence. Run `python3 tools/archive/museum-coverage.py --write` and review the diff. Run the same command without `--write` to detect drift.

Before distribution, run `python3 tools/archive/museum-coverage.py --apk public.apk --apk tester.apk` with the actual artifact paths. This checks the signed catalogue against the checkout and scans ZIP entries for exact game package bytes, even under another name. A newer cached catalogue on a test device can hide a stale APK baseline.

## Reviewing a revision

1. Identify the exact version, binary and asset grants. Record the author, license notice and a pinned official source. For an original game, retain its complete build inputs and license alongside the package. Check compatibility, dependencies and data retention on an installed game.
2. Edit baseline.json and increment the integer revision, including for removals. Game IDs persist across editions. The games array contains the shelf, title, version, author, license, notice, HTTPS source and artifact addresses, filename, byte size and SHA-256. The asset preparation task reads package names and delivery modes from this file.
3. Validate any systemResources against engine code and an actual APK. These entries describe engine-owned defaults and the path of a user override relative to the active library. The Archive checks the bundled bytes and validates original Thumby and PicoSystem overrides with the same format rules as the system picker. The first screen explains which firmware is in use or names the file needing attention. File details shows the individual checks, license and provenance. It does not copy firmware over the override.
4. For an updates entry, inspect the exact published APK using apksigner verify --print-certs and aapt dump badging. Record channel, application ID, version code, display version, ABI, minimum SDK, signer certificate SHA-256, size, artifact digest, official HTTPS address and release notes. Read each asset's download URL from the published release and fetch that exact URL before signing the catalogue. GitHub draft assets can have temporary untagged URLs. Keep private tester URLs out of the public baseline. Ordinary game packages cannot invoke the Android package installer.
5. Run `tools/archive/sign-catalogue.py` in the isolated signing environment with the reviewed baseline, output envelope and `--key` pointing to the separate catalogue key. For encrypted input, supply `--pass-file` with the protected local path. Keep private signing material outside source trees, build jobs and web roots. Only the public DER and signed JSON belong in Git. A key change needs a manually installed client with the new public key.
6. The Android build verifies the payload against the exact baseline bytes, its RSA/SHA-256 signature and the packaged game checksums. Run the catalogue instrumentation and the game archive service tests. Publishing is separate from signing and building.

The envelope fields are key (SHA-256 of the DER-encoded SubjectPublicKeyInfo), payload (base64 of the exact JSON bytes) and signature (base64 RSA PKCS#1 v1.5/SHA-256 over those bytes). Schema 1 uses a monotonically increasing version. The client rejects rollback, conflicting equal revisions and unknown signing keys. Failed refreshes retain the previously accepted file, with a bundled fallback if the local cache becomes unreadable. Removing an item from discovery leaves installed copies and saves alone.

## Museum updates

Each item in the signed `museum` list names an independent JSON object. The record contains `id`, `title`, immutable HTTPS `url`, byte `size` and lowercase `sha256`. The ID in the object must match the record. The Android client reads only local files and packaged resources when browsing.

The asset compiler records the size and SHA-256 of each individual text in
`platform-history/materials.json`. On an exact match the signed record can
open the corresponding text in the APK immediately. A different digest
still requires a verified download. Only after authenticating the current
feed may an upgrade retire an obsolete selection covered by the APK.
The existing files and visitor journal stay on disk.

| ID example | Contents |
| --- | --- |
| `playdate` | Extra exhibit note. Localised `notes`, optional source labels and topics and a positive `revision`. A missing revision means 1. Limit 256 KiB. |
| `card-java-me` | The `copy` map contains localized `headline` and `article` text. New readers can apply complete chapters with device facts, citations, all source topics and their edition digest. Pre-chapter clients can read the label and links and keep their original metadata. |
| `photo-doja` | One gallery photograph with base64 `jpeg`, `author`, `license` and HTTPS `source`. The photo and its credit change together. |
| `tour-07` | A route in an existing group with a localized title, stable stop IDs, narration, sources and one to three known exhibits per stop. Keep the IDs of all bundled stops for the journal. Supply a base64 3:2 WebP `cover` for a new tour. Existing tours use their packaged cover if omitted. |

Card, tour and photo files are limited to 2 MiB each including any embedded image. Images are limited to 4 megapixels and 4096 pixels on either axis. Use reviewed credits and editorial text. Missing translations fall back to the bundled language for matching entries, then English. A new route uses the shared scenery until a custom panorama is added to the app.

Export only the changed objects from the repository sources. Example commands from the checkout root follow.

```sh
python3 tools/archive/museum-material.py card-java-me build/museum
python3 tools/archive/museum-material.py photo-doja build/museum
python3 tools/archive/museum-material.py tour-07 build/museum --cover app/src/main/res/drawable-nodpi/museum_tour_07.webp
```

Publish each reviewed file first, then rerun its command with `--url` and the pinned address. Verify the remote bytes and insert or replace the printed record in the next catalogue. Keep unchanged offers so new installations can find them. Increase the catalogue revision and use the normal signing and promotion procedure. If the same material previously shipped with a downloaded cover or translation, keep that content in its replacement. Removing an offer does not delete an owner's downloaded copy.

Archive → Museum content checks the catalogue manually and offers single or batch downloads. The separate daily Museum switch is off by default. Enabling it schedules a network-constrained catalogue check and queues missing or changed objects through the existing transfer manager. Paused transfers stay paused. Games and app updates still require user action. Transfers stage by digest, verify before activation and retain the prior selection for recovery. An interrupted download leaves the current selection in place. A damaged active object falls back to the previous valid object or the APK baseline.

## Serving a catalogue

The existing archive service serves GET /v1/packages/catalogue when ARCHIVE_SIGNED_CATALOGUE points to a readable envelope. Replace the reviewed file atomically, then verify its bytes over the intended HTTPS route. Keep signing keys inaccessible to the web service. This route is independent of the on-demand metadata POST /v1/card and has no AI or account dependency.

## Private updates and scheduled checks

The [combined tester packager](../../docs/REMOTE_BUILDS.md#linux-workstation-test-apks)
can supply the initial private catalogue address with the tester APK.
Archive and the daily job use it only if this installation has never set
an address. An edited or explicitly cleared address stays in effect.
The asset does not enable scheduled checks or change the signing key.
RC 13 and local builds without the asset need the address once.

Use `tools/archive/sign-catalogue.py --tester` for the private feed. Omit
`--tester` for the public catalogue. The signing tool checks the selected
channel, package and APK certificate and compares the catalogue key with
`catalogue-key.der`. The two independent revision sequences share this
trust anchor. A replacement APK signer cannot sign catalogues for existing
installations. Keep tester inputs and outputs outside the public tree.

A combined tester can enter the HTTPS address of a separately signed tester catalogue under App updates. Use the same signature format and pinned key, an independent increasing version, an empty games list, and update entries with the tester channel, its actual package ID and certificate. The public catalogue contains no private distribution addresses. The client verifies the selected APK again before opening Android's update confirmation.

Check daily opts in to Android's periodic scheduler. It refreshes signed metadata using the download network preference. Private installations also check their configured tester channel when selected. Installing an offered app update still requires an explicit action.

The edition cards use artwork from the exact games where available: the Sudoku J2ME icon, a Pocket Lights board capture, Donut Clicker's original 32 × 32 sprite, the original Retro Snake and Lost Keep icons and crops of the Tiny Annelid and Beacon Run screens. The edition's license panel links to its upstream source. The Donut Clicker thumbnail is distributed under the game's CC BY-SA 4.0 license.
