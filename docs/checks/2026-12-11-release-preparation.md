# Museum and Archive release preparation

The local combined ARM64 tester ran on Retroid Pocket Classic. These changes have not been distributed as a public release.

## Reader and catalogue

- The history validator counted 90 distinct records with eight complete editions each. LavaX on the Wenquxing NC3000 has its own exhibit in Calculators. The curated English and Russian changes affect 21 records. Casio's fx-CG50 represents the later 2017 Prizm model. Gamebuino META retains a period for the family, since a crowdfunding announcement alone does not establish first shipment.
- The museum lists decades and regions. On Retroid the first decade opened a one-exhibit shelf and Brazil opened a one-exhibit shelf. The mobile-phone hall displayed 17 entries. Opening the Java ME gallery showed its credited offline photo. Seven photographs are packaged with verified hashes and individual [credits](../../archive/guided-tours/photos/credits.json).
- The guide illustration was generated from the owner's approved Museum design. It appears on the home and tour reader and can be toggled in Appearance. On Retroid the home displayed the guide portrait and its entry point.
- Archive catalogue revision 6 includes Donut Clicker 2.5 with its original script and license. In the local tester the edition showed its localized synopsis, version, author, license and Play after import. Play opened the Thumby engine and the game screen retained its existing donut count. The importer records original file identity even when a platform normalizes its installed format.
- The Museum home and Donut Clicker edition were inspected at 400 × 752, 480 × 432 and 640 × 432 CSS pixels using the Retroid WebView. The document had no horizontal overflow in all six captures. The compact landscape hall layout was adjusted so names can use the tile width. [Layout comparison](../../screenshots/development/2026-12-11-archive/museum-edition-layouts.webp)
- Menu music uses Cleyton Kauffman's Exploration Theme and four short Kenney interface effects. Both sources are CC0, credited in the [packaged notice](../../app/src/main/assets/licenses/menu-audio.txt). Appearance exposes separate enable switches and volumes. The Retroid speaker was kept muted.
