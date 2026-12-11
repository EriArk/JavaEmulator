# Guided tour covers

A hall groups exhibits by category. A guided tour is a particular sequence of exhibits with its own story. Generate a distinct editorial cover for each tour from its actual stops. Check the route against the bundled device records before composing the image.

| Tour | Cover direction |
| --- | --- |
| Japanese mobile games | Show the Sharp J-SH51, NEC N503i and Casio A3012CA as recognizable carrier-era handsets. Keep the phones visible when the illustrated guide is hidden. |
| Pocket organizers and computers | Show the shift from pocket keyboard to stylus with the Atari Portfolio and a Newton MessagePad or Palm III. The route also includes the HP iPAQ h4150 and Zodiac. |
| Games on calculators | Use the distinctive keypad and display shapes of the Casio fx-9860G, TI-Nspire CX II CAS and Casio Prizm. The contrast between monochrome and color belongs to this route. |

Use the credited device references for shape, controls and screen proportions. Compose the main subjects to survive a shallow landscape crop as well as a phone cover. Keep titles in the app so they localize and remain readable. Treat generated covers as editorial illustrations. Keep source and artwork credits with the assets.

## Bundled cover artwork

The organizer and calculator covers combine generated editorial backgrounds with the existing credited device stickers. The planner and stylus background frames the Atari Portfolio and Newton MessagePad. The graph-paper background frames all three calculators on their route. Device artwork is rendered separately at the original aspect ratio. The titles and visit counts are live local UI. Tour narration is reserved for the owner’s manuscripts.

[Organizer background](../../app/src/main/res/drawable-nodpi/museum_tour_organizers.webp) · [Calculator background](../../app/src/main/res/drawable-nodpi/museum_tour_calculators.webp) · [Device artwork credits](../platform-stickers/README.md)


## Authored collection

All 36 Modern tours have individual offline cover illustrations. The image name follows the catalogue ID: `tour-01` uses `app/src/main/res/drawable-nodpi/museum_tour_01.webp`. The six section tiles feature the opening tour in each section. Titles and progress are drawn by the interface. The paintings are editorial illustrations; use the credited exhibit records for actual device identification.

Built-in ImageGen prompt template (one request per tour, numbered in [catalogue order](../../archive/guided-tours/catalog.json)):

> Landscape full-bleed 3:2 editorial cover illustration for a premium pocket-gaming history museum. One sophisticated screen-printed gouache scene, rich analogue print textures, clear bold silhouettes, visually engaging light and shadow. Show the historical theme as a tangible vignette using the listed objects and period cues, without legible typography or invented logos. No letters, borders, grids, collage panels or UI. Central composition readable in a small landscape thumbnail. Avoid pretending to be an archival photo.  {English tour title}. {English narration of the first stop} Route: {first exhibit ID of each stop, comma-separated}.

[Preview of the complete set](../../screenshots/development/2026-12-11-archive/guided-tour-covers.webp)
