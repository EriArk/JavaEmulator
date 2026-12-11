# Museum and Archive release preparation

The local combined ARM64 tester ran on Retroid Pocket Classic. These changes have not been distributed as a public release.

## Reader and catalogue

- The history validator counted 90 distinct records with eight complete editions each. LavaX on the Wenquxing NC3000 has its own exhibit in Calculators. The curated English and Russian changes affect 21 records. Casio's fx-CG50 represents the later 2017 Prizm model. Gamebuino META retains a period for the family, since a crowdfunding announcement alone does not establish first shipment.
- The museum lists decades and regions. On Retroid the first decade opened a one-exhibit shelf and Brazil opened a one-exhibit shelf. The mobile-phone hall displayed 17 entries. Opening the Java ME gallery showed its credited offline photo. Seven photographs are packaged with verified hashes and individual [credits](../../archive/guided-tours/photos/credits.json).
- The guide illustration was generated from the owner's approved Museum design. It appears on the home and tour reader and can be toggled in Appearance. On Retroid the home displayed the guide portrait and its entry point.
- Archive catalogue revision 6 includes Donut Clicker 2.5 with its original script and license. In the local tester the edition showed its localized synopsis, version, author, license and Play after import. Play opened the Thumby engine and the game screen retained its existing donut count. The importer records original file identity even when a platform normalizes its installed format.
- The Museum home and Donut Clicker edition were inspected at 400 × 752, 480 × 432 and 640 × 432 CSS pixels using the Retroid WebView. The document had no horizontal overflow in all six captures. The compact landscape hall layout was adjusted so names can use the tile width. [Layout comparison](../../screenshots/development/2026-12-11-archive/museum-edition-layouts.webp)
- Menu music uses Cleyton Kauffman's Exploration Theme and four short Kenney interface effects. Both sources are CC0, credited in the [packaged notice](../../app/src/main/assets/licenses/menu-audio.txt). Appearance exposes separate enable switches and volumes. The Retroid speaker was kept muted.

## Update and audio checks

In a temporary Android user on the Retroid, a release-signed ARM64 rehearsal (version code 337) opened Archive → App updates. It offered the published 146 MB ARM64 Beta 5. The shared queue downloaded it, Android prompted for installation from this source, and the system installer upgraded the package to code 338. The temporary user was removed. The original user's combined tester and sampled save inventory remained intact. The earlier [ARMv7 check](2026-12-11-archive-museum.md#in-app-upgrade-on-retroid) also covers preservation of an in-game save through an upgrade. This rehearsal downloaded the already published APK.

The Archive service passed 13 host tests. Eight Android catalogue tests passed, including a separate signed tester manifest, rollback rejection and scheduling of optional daily checks with the selected network constraint. The on-device menu audio test exercised channel independence, zero volume and pause/resume. The music loop is 134.4 seconds long. Its first and last mono samples differ by approximately 0.0002 at 16 kHz. The speakers and a physical headset were not auditioned.

The Classic gallery instrumentation opened every available combined-tester shelf and verified its article, eight localized entries and credited illustration. The 0.9.0 Beta 6 combined candidate (339) passed all eleven instrumentation tests in one Retroid run. The tour test loaded all 216 stops and their sources through Android resources in each of the eight selected languages. Updating the existing tester retained the sampled save inventory. The 21 English and Russian headline/article pairs match the supplied manuscript verbatim, and a comparison with the preceding revision found all 69 other exhibit records unchanged.

## Signed Beta 6 candidates

The application source and the signed local candidates use commit [ba02525f](https://github.com/EriArk/JavaEmulator/commit/ba02525ff4cffe7aa711872f91a3ca03669c8934), version code 339. Both public variants passed Gradle's production payload checks. Their certificate matches Beta 5 and their generated shelf registries resolve to 59 platforms on ARM64 and two on ARMv7. The private ARM64 tester resolves to 90. All three APKs contained the eight tour editions, seven verified museum photographs and the byte-identical licensed game samples.

The final signed ARM64 candidate updated Beta 5 in place and reached the Classic library on Retroid. The temporary Android user was removed and the owner's combined tester and sampled saves were checked again. The final ARMv7 candidate was verified by its signed package, ABI and payload checks. The physical ARMv7 installer rehearsal earlier used the published Beta 5.

The candidate bundle includes the application source, platform inputs, pinned native sources, 125 ARM64 and 118 ARMv7 dependency entries, and the 49 locked Symbian source components. Those components were restored into an empty directory from the candidate bundle and their pinned revision was verified. [Candidate checksums](../releases/v0.9.0-beta.6/SHA256SUMS) · [Candidate release notes](../releases/v0.9.0-beta.6.md)

Publication remains a separate step. Publish the signed catalogue offers after the listed downloads are live and their hashes match. Historical photo coverage and downloadable Museum material are still expanding under #184. A production-to-tester channel update was not exercised using the owner's private server; tester metadata was checked in instrumentation.
