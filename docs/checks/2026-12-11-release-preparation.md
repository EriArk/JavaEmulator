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
