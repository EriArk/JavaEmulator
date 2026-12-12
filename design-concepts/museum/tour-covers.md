# Guided tour covers

## Modern Museum collection, December 12, 2026

[All 36 prints](generated-tour-covers-v2/contact-sheet.webp) · [Production brief](tour-cover-redesign-spec.md) · [Sources and per-tour placements](generated-tour-covers-v2/manifest.json) · [Retroid screenshots](../../docs/checks/2026-12-12-tour-covers.md)

Each catalogue entry has its own 960 × 640 WebP. The six groups use their first tour. The home carousel starts with Japan and includes five other tours. The six opening tiles and each group of six tours use all six gestures once. The carousel keeps at least two intervening slides between repeated poses, including across the wrap, so other tours with the same pose as Japan remain eligible. The cards draw titles, progress, paging and the optional [guide](mascot-poses/README.md) separately. The artwork has no baked captions or characters.

The prints are editorial compositions. To preserve hardware details, the designs use the project's isolated [device artwork](../platform-stickers/README.md) over custom geometric drawings. The manifest records the source file and hash, the credit row from that index (relative links refer to the index), the credit and terms for each reference, and the objects used on each print. The original credits and asset terms continue to apply. These are illustrations, not archival photographs or gameplay evidence. Tour 02 uses Brick Game and tour 34 uses Gamebuino Classic from the respective routes in place of Tiger LCD and PicoPad references marked for private use.

ImageGen supplied the shared [paper stock](generated-tour-covers-v2/paper.png) with this prompt:

> Generate one pristine high resolution 3:2 horizontal flatbed photograph of plain unprinted warm ivory off-white uncoated Japanese paper stock, fills the image completely edge to edge, refined fine fibres, subtly flecked linen pulp and tactile tooth with a hint of natural irregularity visible up close, low contrast, completely uniform diffuse scan, seamless even neutral exposure. No objects, no text, no symbols, no marks, no creases, no composition, no margins, no shadows. A quiet material swatch for use as a print substrate.

[Layout](generated-tour-covers-v2/layout.cjs) follows catalogue order. Each object specifies a source key, centre coordinates, long side in pixels and clockwise rotation in degrees. The renderer scales uniformly and adds a contact shadow. It compares the visible pixels of the actual pose against each individual device silhouette. At the owner's request, a small overlap at the edge is allowed. Both masks count pixels with alpha above 80/255. The renderer picks the largest width in eight-pixel steps from 360 down to 296 that overlaps less than 0.9% of each device. The current widths range from 304 to 360. Check controls and screens visually when editing a layout. The app anchors an unmodified 512 × 512 guide to that corner inside the fitted 3:2 image. A missing pose falls back to the original reader guide at a conservative 20% of the print width. Tiny slots and browsers without container units can show the print alone.

From the repository root with Node.js and `@napi-rs/canvas` 1.2.1 available, verify the shipped files with `node design-concepts/museum/generated-tour-covers-v2/install.cjs --check`. To revise the set, edit the layout, run `print.cjs` in that directory from the repository root and inspect the contact sheet and manifest. Then run `install.cjs` without the flag to copy the verified collection, six supplied sprites and placement metadata together. Only the runtime files under `app/src/main` go into the app.

## Previous artwork and early directions

The notes and previews below describe the earlier designs.

A hall groups exhibits by category. A guided tour is a particular sequence of exhibits with its own story. Generate a distinct editorial cover for each tour from its actual stops. Check the route against the bundled device records before composing the image.

| Tour | Cover direction |
| --- | --- |
| Japanese mobile games | Show the Sharp J-SH51, NEC N503i and Casio A3012CA as recognizable carrier-era handsets. Keep the phones visible when the illustrated guide is hidden. |
| Pocket organizers and computers | Show the shift from pocket keyboard to stylus with the Atari Portfolio and a Newton MessagePad or Palm III. The route also includes the HP iPAQ h4150 and Zodiac. |
| Games on calculators | Use the distinctive keypad and display shapes of the Casio fx-9860G, TI-Nspire CX II CAS and Casio Prizm. The contrast between monochrome and color belongs to this route. |

Use the credited device references for shape, controls and screen proportions. Compose the main subjects to survive a shallow landscape crop as well as a phone cover. Keep titles in the app so they localize and remain readable. Treat generated covers as editorial illustrations. Keep source and artwork credits with the assets.

### Bundled cover artwork

The organizer and calculator covers combine generated editorial backgrounds with the existing credited device stickers. The planner and stylus background frames the Atari Portfolio and Newton MessagePad. The graph-paper background frames all three calculators on their route. Device artwork is rendered separately at the original aspect ratio. The titles and visit counts are live local UI. Tour narration is reserved for the owner’s manuscripts.

[Organizer background](../../app/src/main/res/drawable-nodpi/museum_tour_organizers.webp) · [Calculator background](../../app/src/main/res/drawable-nodpi/museum_tour_calculators.webp) · [Device artwork credits](../platform-stickers/README.md)


### Authored collection

All 36 Modern tours have individual offline cover illustrations. The image name follows the catalogue ID: `tour-01` uses `app/src/main/res/drawable-nodpi/museum_tour_01.webp`. The six section tiles feature the opening tour in each section. Titles and progress are drawn by the interface. The paintings are editorial illustrations; use the credited exhibit records for actual device identification.

Built-in ImageGen prompt template (one request per tour, numbered in [catalogue order](../../archive/guided-tours/catalog.json)):

> Landscape full-bleed 3:2 editorial cover illustration for a premium pocket-gaming history museum. One sophisticated screen-printed gouache scene, rich analogue print textures, clear bold silhouettes, visually engaging light and shadow. Show the historical theme as a tangible vignette using the listed objects and period cues, without legible typography or invented logos. No letters, borders, grids, collage panels or UI. Central composition readable in a small landscape thumbnail. Avoid pretending to be an archival photo.  {English tour title}. {English narration of the first stop} Route: {first exhibit ID of each stop, comma-separated}.

[Preview of the complete set](../../screenshots/development/2026-12-11-archive/guided-tour-covers.webp)
