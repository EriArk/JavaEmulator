# RC 13 ARM64 candidates, 31 December 2026

## Selection and replacement evidence

The [settings](../../settings.gradle) at `3118bf03` select the new RC 13
candidates separately from the [previous debug integration](2026-12-31-joint-apk.md).
The public candidate uses the RC 12 application ID with version code 356.
The combined tester uses the [new tester ID](2026-12-31-signing.md).
Neither candidate changes the separate ARMv7 target.

* The settings and build script projection exercised 49 rejection cases.
  It produced 59 IDs for the prior ARM64 selection, 89 for the preview,
  89 for the release candidate and 90 for the combined tester. The public
  candidate keeps every prior ID. Only ID 61 (Siemens) differs between
  the candidates. The 11 joint and 9 matrix tests passed.
* Both [offline WinCE replacement builds](../../engines/wince-portable/RELINK.md)
  passed, including the changes to both Gizmondo fonts. The modified
  libraries stay outside the APKs.
* [Source sampling](../../tools/portable-distribution/review.py) found 657/657
  files and 32/32 images across both selections. The 1,144 screened names
  passed. The revision-specific [source supplement](2026-12-30-joint-sources.md)
  contained 3,403 entries and excluded the superseded ExEn archive. SHA-256
  `7039007896a48ec3406ec18b6bba00675f2601ca1df5d398ca0e4cce8e22e325`.
  The separate application archive at this revision had 9,479 ZIP members
  and passed CRC checks. A sample cannot establish complete redistribution
  rights or game compatibility.

## Siemens process for the tester

The offline QEMU build initially failed on nine GICv5 references. The
[preparation step](../../engines/pmb887x/portable/sources.py) now leaves the
upstream conditional CPU interface selection in place and removes its
unconditional duplicate. The incremental relink at `1326a90e` checked
56 devices, 1,177 objects, 840 source files and 69 PMB files. It produced
11 ARM64 binaries and 52 assets. The input ZIP had 6,954 files. No user
firmware, flash, boot ROM or game was supplied to this build.

The [build receipt](../../tools/pmb887x-probe/receipt.py) identified seven
source packages for the dynamic runtime. All nine report hashes, including
the parent object and link report, matched. The retained source metadata
uses the signed Debian and security snapshot indexes from the
[image recipe](../../engines/pmb887x/portable/Dockerfile). The 26 downloaded
files matched the indexed SHA-256 values for device-tree-compiler, gcc-14,
glib2.0, glibc, pcre2, pixman, zlib, cross-toolchain-base and gcc-14-cross.
The last two supply the cross-build recipes. The static launcher has
a separate link check below. A link check does not
establish a working phone, independent cold build or permission to distribute.

## Builder

Use the [joint ARM64 inputs](../REMOTE_BUILDS.md#joint-arm64-integration-preview)
and portable engine options from the [builder](../../tools/remote-build/container-build.sh).
Replace the preview switch with exactly one selection.

| Selection | Additional options | Tasks |
| --- | --- | --- |
| Public | `-PportableCandidate=public -PunsignedRelease=true` | `:app:assembleFdroidRelease :app:verifyProductionApks` |
| Tester | `-PportableCandidate=tester -Ppmb887xProbe=true -PpmbCore=portable` | `:app:assembleFdroidDebug` |

Both use `-PsymbianRelease=true` and the restored Symbian source directory.
The tester additionally requires the verified Siemens stage in
`build/pmb887x-portable`. Keep signing separate. The isolated builder checked
98 cached native outputs and reports from `87eddba6` before reuse. It restored
the pinned shared inputs and reused the RC 12 peer source checkouts and
Symbian native cache. It did not extract libraries from APKs.

Use `-PblackberryWheels=/wheels` for the offline build. The [BlackBerry
bridge](../../engines/blackberry/bridge/build.gradle) pins all three files
from Chaquopy pypi-13.1. The retained Pillow 11.0.0 files matched RC 12.
The offline install resolved FreeType 2.9.1, libjpeg 1.5.3 and Pillow.

## Signed ARM64 artifacts

This section records the original private stage. See [publication](#publication-and-download-verification) for availability. Both builds use
`3118bf033a527ce637c33dc74d1010c60cea936c`, version 1.0.0-rc.13 (356),
minimum SDK 29 and target SDK 34. The builder ran one job at a time.
Signing used the separate [identities](2026-12-31-signing.md). Both v3
signatures passed. The following sizes and SHA-256 values refer to the
signed files installed on the device.

| Channel | Android package | IDs / installer classes | Bytes | SHA-256 |
| --- | --- | ---: | ---: | --- |
| Public candidate | `io.github.eriark.abyssme.app` | 89 / 80 | 175603707 | `3f6678711f75e742b136f36c02ba17a09e6c87d05bea8b3217ac3dea18f5b5ca` |
| Combined tester | `io.github.eriark.abyssme.app.dingoocheck.debug` | 90 / 81 | 217135854 | `ca0d667bf658566c6cc17d1178a618cf33e38374cadf050d78cac4c5daad4c3e` |

The extracted public IDs include all 59 [RC 12 IDs](../catalogue/published.json).
All 89 names and IDs matched the corresponding tester entries. The tester
alone adds Siemens / BenQ-Siemens. Both packages passed the 48-file
Symbian and native board checks, including ESPboy and Thumby Color. The
museum scanner read revision 27 in both and found no matching game packages.
Its published ARM64 total still describes RC 12.

AAPT2 shortened the production sticker paths. The updated
[checker](../../tools/portable_cores.py) reads the compiled drawable table
while retaining physical names for exclusion checks. The existing public
output passed without recompiling. Signing preserved all 4,522 unsigned
entry payloads. The 37 portable and 11 joint checks passed. The historical
SDL2 alignment warning remains. No general 16 KiB support claim.

All 352 public license files were byte-identical in the tester. It adds
19 Siemens notices. All 63 Siemens stage hashes matched the packaged
files, including all 11 ARM64 binaries, and none of those paths were in
the public build. The static launcher used libc6-dev-arm64-cross
2.41-11cross1. Its glibc 2.41-11 source descriptor and both archives
matched the signed [Debian source index](https://snapshot.debian.org/archive/debian/20250728T000000Z/dists/sid/main/source/).
This is distinct from the shared glibc 2.41-12+deb13u6.

In the original isolated toolchain image, recompiled
[launch.c](../../engines/gp2x/launch.c) from the frozen commit and
traced the static link. Eight distinct files came from
`libc6-dev-arm64-cross` and `libgcc-14-dev-arm64-cross`. Both the
object and unstripped executable were byte-identical to the original
outputs. Repeating the strip step gave the installed tester's launcher
hash `5f99cb364fdbdbaa47c4d5508cf22f2cd95c04bed1cab0cbc524380289418087`.
The private input archive retains the pinned source ZIP, four checked
manifests, 6,926 files in the prepared QEMU tree and the launcher link
records. A comparison against the QEMU build tree found no differences.
The independent clean build of the complete phone emulator is still open.

### Frozen public source set

| Archive suffix | SHA-256 |
| --- | --- |
| app-source.zip | `0eb53e7a113dcc1678c037cfcb038f3d5313a0407004dc0111636874fb4cd840` |
| dependency-sources.zip | `7f3445113033b3f62e06307188d54c2ce8a55e4c68e775df036d1eaa4441797c` |
| platform-sources.zip | `7039007896a48ec3406ec18b6bba00675f2601ca1df5d398ca0e4cce8e22e325` |
| symbian-sources.zip | `37fc5b31f03739cb0b82764b69387e6bc52d150e74114f110c3062cd9a9731b8` |

The dependency inventory matched 125 binaries and 5,253 peer files.
The [Symbian source restore](2026-12-30-joint-sources.md#separate-symbian-source-check)
uses the same archive as RC 12. The public group excludes the private
tester, raw builder inputs and the obsolete ExEn archive. This staging
does not establish that a new checkout can reproduce all linked code
solely from these archives.

## Retroid Pocket Classic

Used an ephemeral guest on the physical device. All touch and controller
input below came from ADB. The owner retained the original tester (350).
These [dark screenshots](../../screenshots/development/2026-12-31-rc13/)
come from the signed public candidate on that device.

1. In signed RC 12, installed the original Last Move test MIDlet, saved
   X7 in RMS, marked it as a favorite, saved PilotRC13 with a raised R
   as the default, and moved L for this game only. Library transfer
   exported one game. Installing the public candidate over RC 12 retained
   the same UID across 355 → 356. Cold launch took 1,713 ms. The game
   restored X7, remained a favorite and kept both placements. The
   [default dialog](../../screenshots/development/2026-12-31-rc13/rc13-global.png)
   showed PilotRC13 selected and the option to restore previous defaults.
2. Added a folder containing two authorized [handheld inputs](2026-12-31-joint-apk.md#retroid-pocket-classic).
   The [folder dialog](../../screenshots/development/2026-12-31-rc13/rc13-index.png)
   offered two new items. D-pad center installed both. The
   [result](../../screenshots/development/2026-12-31-rc13/rc13-count.png)
   showed two installed, zero skipped and zero failed. Last Move remained
   the recent game. After restarting, both items were already installed.
3. Started Gtris on GP32 from yAnl.gxb. Used 270° rotation, saw FPS
   readings of 45 and 41, saved a position, played on and left without
   saving again. After force-stop and a cold start (1,525 ms), loading
   the state restored the earlier board. The preview thumbnail remained
   sideways. PicoSystem Formula 1 accepted A, B and Left. The counters
   reached 20 and 20. After exiting and cold starting (1,393 ms) a new
   race showed 20 best and 0 current. Readings of 3–6 FPS during the
   run warrant performance work.
4. The signed tester installed separately and started in 2,107 ms.
   Restored the RC 12 ZIP through Library transfer. One game imported
   with saves. After a cold start (2,030 ms), Favorites opened Last Move,
   which restored X7. Both button placements survived. PilotRC13 remained
   the selected default, but a second definition detached this game from
   that default. See the follow-up below. The Siemens shelf opened the
   picker. No handset image, boot or gameplay was tested.
5. Removed the five guest packages and the guest. Compared the user list,
   owner AbyssME package and version, internal and external file path
   lists, one matched save/config digest and owner night mode with their
   original values. All matched. No full owner library audit or old
   tester replacement was performed.

Private records under the disk-backed build directories include public
verification `20261231-092948-eur4l9c7`, signing `20261231-093007-pfc1j_em`,
tester assembly `20261231-093119-soimmzw9`, signing `20261231-094149-bgxssg_u`
and public staging `20261231-095259-oac6n7ez`. The local continuation
directory retains `paired.log`, `museum-pair.log`, `retroid-IyV1oq/captures.sha256`
and `retroid-IyV1oq/owner-check.log`.

## After the signed build

* `38572c5a` reproduces and corrects the imported profile duplicate. The
  RC 12 backup held one profile. A float coordinate compared unequal to
  its own decimal serialization. The [regression test](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchInheritanceTest.java)
  failed before the fix. All 12 inheritance tests passed on the host
  with Android stand-ins. Replaying the actual guest backup on the host
  yielded one profile instead of two. A changed coordinate still gets
  its own profile. Existing definitions are never merged retroactively.
* `4d56f552` counts the merged game list in the home menu. On device it
  had shown five for three distinct games. A focused host check now
  reports three with zero, one and two installed folder entries. The
  empty Siemens shelf now describes the ZIP companions needed to start
  the phone. The fragment compiled against the local UI harness and
  AAPT2 compiled the string. Neither correction was rebuilt or seen on
  the device.

## Before publication

The live [product page](https://abysstail.art/en/projects/abyssme)
initially linked ARM64 RC 12 and ARMv7 RC 11. The ten language pages
were checked after deployment, including both downloads, manual migration
and the RC 12 Symbian warning. No RC 13 tag, GitHub release, Nextcloud
replacement, catalogue update or Discord announcement was made.

Include the restore fix in the next pinned builds.
Replay only the affected transfer and menu checks, then finish the
[distribution review](2026-12-30-distribution-review.md) against the
final archives and the [hardware checks](../PLATFORM_ISSUES.md). Physical
buttons, actual audio, the remaining replacements and real Symbian and
Siemens sessions are outstanding. The two APK inventories alone do not
establish playable platform counts. Both audiences will need manual
downloads for the [key change](2026-12-31-signing.md).

## Publication and download verification

On 31 December 2026 the maintainer approved public testing of the signed
snapshots described above. The [GitHub prerelease](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.13)
went live at 08:08:20 UTC. The tag points to `3118bf03`. All six asset
names, sizes and GitHub SHA-256 digests matched the staged set before and
after publication. A fresh public download matched the installed public
APK. The three post-build corrections above are absent from both downloads.

The tester download and its separate feed retained their existing Nextcloud
file IDs. A fresh download from the established link matched the signed
90-platform tester. The downloaded tester feed matched signed revision 22
(SHA-256 `67646df12ef58580d1fec3335f2e4dfec6fa2e32ca39b0653297f80f6cfbd184`).
The public catalogue moved from 26 to 28. Other than the revision and APK
offers, its payload was unchanged. The live response matched the signed
envelope (`dfd45733fd177dd443b356e20adbb806c464ac4dba6c922bcb455a501b44d3bf`).
Both channels require a manual download for this transition. The new
offers were checked over HTTPS. An in-app refresh against the new live feeds
has not been exercised on Android.

The [product page](https://abysstail.art/en/projects/abyssme) now lists
89 ARM64 platforms. All ten localized pages passed isolated rendering
and HTTP checks and the two public download routes selected ARM64 RC 13
and ARMv7 RC 11 after deployment. No tester URL is on the website.
The [source and build details](../releases/v1.0.0-rc.13.md) and the
[checksums](../releases/v1.0.0-rc.13/SHA256SUMS) accompany this report.
The remaining hardware and independent build work is tracked separately
from release availability.

## Discord release posts

On 31 December, the [AbyssME development post](https://discord.com/channels/1479953345388089457/1557414047144738926/1588111591696760936) linked to
the public ARM64 release and the existing Nextcloud tester. It covered
the ESPboy and Thumby Color runtimes, shared touch profiles, folder
installation and the limits of the Retroid checks.

The [announcement](https://discord.com/channels/1479953345388089457/1479953346453573696/1588113893304180737) linked to the product page and showed four
[dark screenshots from the public APK](#retroid-pocket-classic). The
platform grid, default layout, folder installation choices and home
screen appeared together. Both posts asked players to download manually
and keep their old installation until they checked their saves.
We verified the rendered messages in Discord and copied their permalinks.
