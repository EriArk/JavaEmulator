# AbyssME — complete Museum guided tour cover redesign

**Owner-approved production specification, December 12, 2026.** This document supersedes the earlier interactive approval workflow in [tour-cover-redesign-map.md](tour-cover-redesign-map.md). The owner has delegated the complete cover collection to Codex rather than generating one cover at a time in chat. Use the map as visual planning material, not as a per-cover approval blocker. The previous map's statuses describe an earlier discussion, not current deliverable status. Produce the complete result, not a sample or prototype.

## Goal

Replace all 36 existing guided tour covers with a restrained, trustworthy museum-editorial visual family. The old illustrations tend to be overly painterly, crowded and repetitive, with sometimes inaccurate device details. The new covers should evoke a contemporary museum booklet, industrial design catalogue or editorial exhibition graphic. Preserve the charming existing mascot as a separate optional visual layer; the owner will supply new mascot poses independently.

## Source of truth

- [Actual tour catalogue](../../archive/guided-tours/catalog.json): stable IDs, localized titles, stop sequences and exhibit IDs.
- [Cover redesign map](tour-cover-redesign-map.md): per-tour concept directions, superseded workflow only as described above.
- [Existing cover documentation](tour-covers.md) and [previous complete contact sheet](../../screenshots/development/2026-12-11-archive/guided-tour-covers.webp).
- [Historical records](../../archive/platform-history/README.md), [credited device art](../platform-stickers/README.md), [licensed tour photo credits](../../archive/guided-tours/photos/credits.json), existing images, device-specific references and real gameplay screenshots.
- Inspect the actual Museum home, tour list, reader and their responsive layout/CSS/Java code before finalizing crop and overlay zones. Preserve existing localized text, IDs, narration, progress, accessibility and controller navigation.

## Shared art direction and generation prompt

Apply the following shared visual prompt to every individual brief below (one separately composed cover per stable tour ID):

> Full-bleed 3:2 landscape editorial cover for a contemporary pocket-gaming museum catalogue. Warm off-white or lightly tinted paper, subtle restrained paper texture, clean industrial-design layout, two to four large recognizable historical objects when useful, carefully balanced negative space, simple geometric accent derived from the specific tour concept, limited muted colors, crisp readable silhouettes and soft realistic contact shadows. Use actual credited device photographs or precise source-based device artwork as reference; retain hardware proportions, controls, hinge, stylus, crank, displays and authentic markings. Vary composition according to the subject. No title, captions, floating text, progress, badges, border, UI mockup, character, mascot, fantasy scene, busy scenery, random decorative objects, excessive glow or overprocessed painterly illustration. Never invent a historical photograph, hardware model, logo or gameplay screen. When an authentic screen reference is unavailable, use a neutral inactive display or an explicitly abstract graphic outside the screen. Make the main subject recognizable at small thumbnail sizes and keep optional overlay space away from the device focal point.

Use the actual author-supplied generation capability where available; if image generation is unavailable in the Codex environment, use a high-quality deterministic editorial composition of real licensed photographs or existing credited isolated device artwork with original vector geometry. Do not silently substitute generic placeholders or fabricate assets. Report the exact blocker if neither route is available. Do not send unrelated repo files or user data to external services. Preserve per-image provenance, including which photographs/art were used, licensing and modifications, and whether an image is generated editorial art or a source-based composition. Do not label generated artwork as archival evidence.

The approved first-cover direction is cream textured paper, rust-red circle and stripe, a small set of devices with clear silhouettes and a simple horizontal visual rhythm. The second direction uses olive LCD-segment geometry. Match the spirit rather than cloning a single template. The two example images generated in the chat were not committed to the repository; the briefs describe their approved direction, and Codex must produce the complete usable collection.

## Per-cover generation specifications (36 of 36)

The English/Russian titles below identify the cover only: **do not render them into the image**. Route exhibit IDs are extracted from the current catalogue; use them to resolve exact device models and reference assets. Palette and overlay positions are proposed design defaults, not mandatory positions if actual crop tests suggest a better arrangement. All covers must work without the mascot.

### tour-01 — When games became pocket-sized / Когда игры стали карманными

- **Route reference:** `microvision`, `gamewatch`, `epoch`, `gamate`, `supervision`, `playdate`.
- **Individual generation direction:** Chronological still life: Microvision, dual-screen Game & Watch, Playdate; restrained cream paper, rust-red circle and baseline.
- **Palette accent:** rust red with subdued paper neutrals.
- **Optional mascot zone:** right edge, not covering Playdate; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_01.webp`.

### tour-02 — A world without pixels / Мир без пикселей

- **Route reference:** `gamewatch`, `tigerlcd`, `rzone`, `brick`, `tamagotchi`, `microvision`.
- **Individual generation direction:** Macro editorial comparison of fixed LCD segments: Game & Watch, Tiger LCD, Tamagotchi; one enlarged authentic-style segment pattern as a graphic accent, muted olive and graphite. No invented screenshots.
- **Palette accent:** olive green and graphite with subdued paper neutrals.
- **Optional mascot zone:** upper left or right margin, clear of LCD faces; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_02.webp`.

### tour-03 — The birth of mobile gaming / Рождение мобильного гейминга

- **Route reference:** `java-me`, `mophun`, `doja`, `brew`, `symbian`, `iphone-os`.
- **Individual generation direction:** Early mobile-game era: three distinct keypad phones from actual Java ME/DoJa/Mophun exhibit references; handset sizes staggered, restrained dot-matrix graphic.
- **Palette accent:** muted petrol blue with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_03.webp`.

### tour-04 — A computer that fit in a pocket / Компьютер, который помещался в кармане

- **Route reference:** `atari-portfolio`, `psion3`, `newton`, `palm-os`, `pocket-pc`, `nokiageos`.
- **Individual generation direction:** Atari Portfolio, Psion Series 3 and Newton or Palm: open keyboards contrasted with a stylus, sparse ruled paper layout.
- **Palette accent:** dusty slate blue with subdued paper neutrals.
- **Optional mascot zone:** upper right, clear of stylus; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_04.webp`.

### tour-05 — The last years of the keypad / Последние годы кнопок

- **Route reference:** `java-me`, `jsky`, `star`, `blackberry`, `symbian`, `kaios`.
- **Individual generation direction:** Late keypad era: Japanese flip phone, BlackBerry keyboard and KaiOS candybar; staggered silhouette rhythm, no invented app interfaces.
- **Palette accent:** muted plum with subdued paper neutrals.
- **Optional mascot zone:** left or upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_05.webp`.

### tour-06 — The road to the modern phone / Дорога к современности

- **Route reference:** `symbian`, `palm-os`, `pocket-pc`, `blackberry`, `iphone-os`, `palm-webos`.
- **Individual generation direction:** Symbian-era phone, Palm or Pocket PC and first iPhone: transition from keypad/stylus to touch, clear device geometry.
- **Palette accent:** soft steel blue with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_06.webp`.

### tour-07 — The Japan we missed / Япония, которую мы пропустили

- **Route reference:** `doja`, `jsky`, `ezplus`, `star`, `piece`, `zaurus`.
- **Individual generation direction:** Japanese carrier phones: NEC N503i, Sharp J-SH51, Casio A3012CA; quiet Japanese print-design rhythm, one restrained red disc, no tourist clichés.
- **Palette accent:** vermillion and cream with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_07.webp`.

### tour-08 — The Korean path / Корейский путь

- **Route reference:** `wipi-skvm`, `gnex`, `gp32`, `gp2x`, `wiz`, `caanoo`.
- **Individual generation direction:** Korean handheld ecosystem: GP32, GP2X and Caanoo with a GNEX-era phone if useful; blue-grey geometric accents.
- **Palette accent:** muted blue-grey with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_08.webp`.

### tour-09 — China's pocket worlds / Карманный мир Китая

- **Route reference:** `mrp`, `snowfish`, `coolbar`, `bbk`, `wqx`, `dingoo-a320`, `gemei-a330`, `spmp8000`.
- **Individual generation direction:** Chinese pocket worlds: electronic dictionary, MRP phone and Dingoo A320; modular arrangement with muted cinnabar accent, no stereotyped scenery.
- **Palette accent:** cinnabar with subdued paper neutrals.
- **Optional mascot zone:** left edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_09.webp`.

### tour-10 — European experiments / Европейские эксперименты

- **Route reference:** `psion3`, `mophun`, `exen`, `pmb887x`, `n-gage`, `symbian`.
- **Individual generation direction:** European experiments: Psion, Nokia N-Gage and Siemens handset; rational grid and understated blue accent.
- **Palette accent:** navy blue with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_10.webp`.

### tour-11 — The pocket-sized American dream / Американская мечта в кармане

- **Route reference:** `newton`, `palm-os`, `danger`, `brew`, `zodiac`, `zune`.
- **Individual generation direction:** American pocket devices: Newton, Palm, Sidekick or Zune; understated industrial-design catalogue, no flag backdrop.
- **Palette accent:** muted indigo with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_11.webp`.

### tour-12 — Games for a different market / Игры для другого мира

- **Route reference:** `supervision`, `mega-duck`, `gamate`, `mrp`, `mre`, `zeebo`.
- **Individual generation direction:** Alternative regional markets: Gamate, Mega Duck and Supervision; optionally a Zeebo controller if supported by references; minimal comparative layout.
- **Palette accent:** warm ochre with subdued paper neutrals.
- **Optional mascot zone:** upper left; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_12.webp`.

### tour-13 — A phone or a game console? / Телефон или игровая консоль?

- **Route reference:** `symbian`, `n-gage`, `zodiac`, `iphone-os`.
- **Individual generation direction:** Nokia N-Gage beside a Symbian phone and early iPhone or Zodiac, one diagonal division separating phone and console forms.
- **Palette accent:** cool violet with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_13.webp`.

### tour-14 — The challengers to Game Boy / Убийцы Game Boy

- **Route reference:** `gamate`, `supervision`, `mega-duck`, `hartung`, `gameking`, `epoch`.
- **Individual generation direction:** Game Boy challengers only: Gamate, Supervision, Mega Duck and/or GameKing; authentic controls, front-facing comparative product lineup.
- **Palette accent:** ochre and graphite with subdued paper neutrals.
- **Optional mascot zone:** lower right only if outside device silhouettes; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_14.webp`.

### tour-15 — Too much ambition / Слишком много амбиций

- **Route reference:** `gamecom`, `zodiac`, `gizmondo`, `n-gage`.
- **Individual generation direction:** Tiger Game.com, Tapwave Zodiac and Gizmondo; three distinctive devices, asymmetric composition emphasizing their ambitions.
- **Palette accent:** muted burgundy with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_15.webp`.

### tour-16 — The mobile operating system wars / Война мобильных операционных систем

- **Route reference:** `palm-webos`, `bb10`, `bada`, `tizen`, `firefox-os`, `maemo`, `meego`, `sailfish`, `wp7`.
- **Individual generation direction:** Mobile OS wars: Palm webOS, BlackBerry 10, Maemo/MeeGo or WP7 devices selected from actual route; avoid fabricated UI or brand symbols.
- **Palette accent:** muted violet and slate with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_16.webp`.

### tour-17 — Freedom in a pocket / Свобода в кармане

- **Route reference:** `gp32`, `gp2x`, `wiz`, `caanoo`, `dingoo-a320`, `zaurus`.
- **Individual generation direction:** Open handhelds: GP32, GP2X and Caanoo or Dingoo; visible physical controls, calm modular grid, subtle technical-paper accents.
- **Palette accent:** sage green with subdued paper neutrals.
- **Optional mascot zone:** left edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_17.webp`.

### tour-18 — More than music / Не только музыка

- **Route reference:** `zune`, `wp7`, `iphone-os`, `playdate`.
- **Individual generation direction:** Zune HD as hero object with first iPhone or Playdate secondary; spare audio-wave motif, focus on games beyond music.
- **Palette accent:** dusty teal with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_18.webp`.

### tour-19 — Fewer pixels, more imagination / Меньше пикселей — больше фантазии

- **Route reference:** `microvision`, `gameking`, `pewpew`, `thumby`, `arduboy`, `playdate`.
- **Individual generation direction:** Microvision or GameKing, PewPew, Thumby/Arduboy: increasingly tiny monochrome displays; restrained pixel-grid motif, accurate scale cues.
- **Palette accent:** olive and charcoal with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_19.webp`.

### tour-20 — The magic of a few kilobytes / Магия нескольких килобайт

- **Route reference:** `microvision`, `java-me`, `psion3`, `brick`, `arduboy`, `pewpew`.
- **Individual generation direction:** Small memory: one keypad phone and Arduboy or Psion, cropped memory-chip/pixel motif as abstract editorial geometry, no invented numbers.
- **Palette accent:** muted copper with subdued paper neutrals.
- **Optional mascot zone:** upper left; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_20.webp`.

### tour-21 — A third dimension in your pocket / Третье измерение в кармане

- **Route reference:** `mophun`, `java-me`, `brew`, `n-gage`, `symbian`, `iphone-os`.
- **Individual generation direction:** Early pocket 3D: N-Gage, Symbian and iPhone era devices; restrained wireframe cube as abstract graphic, no fake gameplay.
- **Palette accent:** petrol blue with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_21.webp`.

### tour-22 — The art of awkward controls / Искусство неудобного управления

- **Route reference:** `java-me`, `psion3`, `newton`, `palm-os`, `n-gage`, `playdate`.
- **Individual generation direction:** Controls as subject: Nokia keypad, Psion keyboard, Newton stylus and Playdate crank; cropped details in a clean editorial arrangement.
- **Palette accent:** graphite and terracotta with subdued paper neutrals.
- **Optional mascot zone:** side margin away from control details; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_22.webp`.

### tour-23 — Games that sounded different / Игры, которые звучали иначе

- **Route reference:** `gamewatch`, `tigerlcd`, `java-me`, `mophun`, `symbian`, `arduboy`.
- **Individual generation direction:** Game & Watch, keypad phone and Arduboy; understated waveform or sound-pulse motif, no pseudo-technical data.
- **Palette accent:** muted amber with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_23.webp`.

### tour-24 — One game, ten devices / Одна игра — десять устройств

- **Route reference:** `java-me`, `doja`, `brew`, `blackberry`, `n-gage`, `gp2x`, `caanoo`.
- **Individual generation direction:** Portability of games: three or four actual phones/handhelds with distinct control layouts; repeated abstract square motif, no fabricated identical screenshot.
- **Palette accent:** sage and muted blue with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_24.webp`.

### tour-25 — Before app stores / До магазинов приложений

- **Route reference:** `palm-os`, `java-me`, `doja`, `brew`, `gp32`, `iphone-os`.
- **Individual generation direction:** Pre-app-store distribution: keypad phone, Palm PDA, GP32; authentic removable media only where verified; clean archival desk layout.
- **Palette accent:** warm tan with subdued paper neutrals.
- **Optional mascot zone:** upper left; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_25.webp`.

### tour-26 — Shall we play over Bluetooth? / Поиграем по Bluetooth?

- **Route reference:** `palm-os`, `cybiko`, `java-me`, `n-gage`, `danger`.
- **Individual generation direction:** Local multiplayer: two actual N-Gage/Cybiko or Java ME handsets facing each other, simple radio-link line, no invented UI.
- **Palette accent:** muted blue with subdued paper neutrals.
- **Optional mascot zone:** lower right outside both handsets; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_26.webp`.

### tour-27 — Big adventures on small screens / Большие приключения на маленьких экранах

- **Route reference:** `java-me`, `doja`, `wqx`, `bbk`, `n-gage`, `symbian`.
- **Individual generation direction:** Pocket adventures: Wenquxing/BBK dictionary and N-Gage or Symbian handset; a small abstract map motif, authentic gameplay only if sourced.
- **Palette accent:** ochre and sage with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_27.webp`.

### tour-28 — Just five minutes / Всего пять минут

- **Route reference:** `gamewatch`, `tamagotchi`, `java-me`, `palm-os`, `adobe-flash`, `playdate`.
- **Individual generation direction:** Short play sessions: Game & Watch, Tamagotchi and Playdate; restrained clock-circle composition, no people needed.
- **Palette accent:** warm coral with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_28.webp`.

### tour-29 — A pocket pet / Карманный питомец

- **Route reference:** `tamagotchi`, `gamewatch`, `java-me`.
- **Individual generation direction:** Virtual pets: representative original Tamagotchi variants and one associated Game & Watch/phone only if supported by references; egg silhouette and minimal geometry.
- **Palette accent:** muted rose with subdued paper neutrals.
- **Optional mascot zone:** left edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_29.webp`.

### tour-30 — Lost digital worlds / Исчезнувшие цифровые миры

- **Route reference:** `doja`, `brew`, `n-gage`, `adobe-flash`, `mrp`, `gp2x`.
- **Individual generation direction:** Lost ecosystems: DoJa carrier handset, N-Gage and MRP phone; subdued palette, negative space suggesting disappearance, not ruined fantasy landscape.
- **Palette accent:** slate grey with subdued paper neutrals.
- **Optional mascot zone:** right edge; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_30.webp`.

### tour-31 — Don't let the teacher find out / Учитель не должен узнать

- **Route reference:** `casio-fx9860g`, `casio-prizm`, `nspire`, `psion3`, `makecode`.
- **Individual generation direction:** Calculator gaming: Casio fx-9860G, Prizm, TI-Nspire; understated graph-paper geometry, no fabricated formulas or gameplay.
- **Palette accent:** muted blue-green with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_31.webp`.

### tour-32 — Adventures inside a dictionary / Приключения внутри словаря

- **Route reference:** `bbk`, `wqx`.
- **Individual generation direction:** Dictionary gaming: BBK A-series and Wenquxing NC1020, open/closed forms per credited references; understated dictionary-page motif.
- **Palette accent:** warm ochre with subdued paper neutrals.
- **Optional mascot zone:** side margin away from keyboards; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_32.webp`.

### tour-33 — Learning through play / Играя, учись

- **Route reference:** `leapster`, `vsmile`, `didj`, `explorer`, `makecode`, `pewpew`.
- **Individual generation direction:** Educational handhelds: Leapster, V.Smile Pocket, Didj or Explorer; controlled primary-color accents, true hardware forms.
- **Palette accent:** muted coral and blue with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_33.webp`.

### tour-34 — Make your own console / Сделай свою консоль

- **Route reference:** `gamebuino`, `arduboy`, `pokitto`, `espboy`, `makecode`, `picopad`, `picosystem`, `gamebuino-meta`.
- **Individual generation direction:** Maker consoles: Arduboy, Gamebuino, Pokitto and/or PicoPad; orderly components and geometric electronics motifs, no fake circuit markings.
- **Palette accent:** sage and graphite with subdued paper neutrals.
- **Optional mascot zone:** upper left; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_34.webp`.

### tour-35 — The tiniest game worlds / Самые маленькие игровые миры

- **Route reference:** `tiny-arcade`, `thumby`, `thumby-color`, `pewpew`, `arduboy`.
- **Individual generation direction:** Tiny game worlds: Tiny Arcade, Thumby, Thumby Color or PewPew; close-up composition emphasizing tiny scale and accurate controls.
- **Palette accent:** muted orange with subdued paper neutrals.
- **Optional mascot zone:** right edge, avoid hiding the tiniest device; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_35.webp`.

### tour-36 — The old rules no longer apply / Правила больше не действуют

- **Route reference:** `rzone`, `cybiko`, `n-gage`, `playdate`, `makecode`, `arduboy`.
- **Individual generation direction:** Unconventional designs: R-Zone, Cybiko, N-Gage and Playdate; bold but minimal geometric contrast, not another generic timeline.
- **Palette accent:** muted violet and charcoal with subdued paper neutrals.
- **Optional mascot zone:** upper right; adjust per crop and title placement. Reserve negative space rather than inserting a placeholder.
- **Output:** `museum_tour_36.webp`.

## Output and implementation

- All 36 final images: landscape 3:2, 960 × 640 WebP, full bleed. Use the existing stable resource names `museum_tour_01.webp` through `museum_tour_36.webp`. Optimize size while retaining legibility, no embedded title or mascot. Authentic markings already present on the hardware may remain; do not add decorative lettering.
- Stage the entire collection in `design-concepts/museum/generated-tour-covers-v2/` (not an Android resource directory with invalid qualifiers). Keep existing live resources unchanged while producing the collection. Review the full set, correct mistakes, then replace the live assets in `app/src/main/res/drawable-nodpi/` together when ready; do not leave a half-replaced collection. Preserve the current route/resource lookup and any required resource keep rules.
- Provide the actual per-cover generation prompts or reproducible composition inputs, a manifest of tour ID → asset → source/credits/license → creation method → optional overlay placement, and a complete contact sheet in catalogue order, organized into the six existing groups. Record dimensions and asset hashes; validate there are exactly 36 correctly mapped production covers and no missing files.
- Update the old cover documentation to reflect the new art direction and any legacy fallback covers. Inspect the featured Japanese-phone banner and section thumbnails so they use the appropriate new artwork rather than silently retaining the old inconsistent style. Preserve actual article and screenshot/gallery content, which is separate from cover art.

## Mascot as a separate layer

**Do not generate, redesign or bake the mascot into any cover.** The owner is generating a separate collection of poses/expressions, to be supplied as transparent assets. Codex must prepare the cover composition and per-tour placement metadata now; when the supplied poses are available, use the existing optional guide behavior to composite them separately above selected covers, without regenerating the covers.

- Preserve mascot identity and transparency; select suitable poses by subject, scale and safe zone rather than stamping one fixed pose everywhere. Keep the mascot behind or clear of the localized title and controls, with no obstruction of important devices. Respect the existing guide on/off setting. The title, progress and controls stay live UI.
- Implement a safe absent-asset/no-mascot fallback. Cover replacement must not be blocked by the separate mascot asset production. Do not fabricate substitute poses or claim the final mascot composition is complete before the owner-supplied assets exist. The same implementation can receive the pose set later; the owner will supply it separately.
- Verify overlay enabled/disabled, responsive crop, title contrast and focus with portrait, landscape 16:9/16:10, 4:3 and 1:1 layouts; maintain touch and controller navigation. Use a restrained UI-level contrast treatment if needed rather than baking text treatments into the art.

## Acceptance checklist

- [ ] 36 individual, finished covers, each corresponding to the correct actual tour, with no missing or duplicate IDs.
- [ ] Recognizable, historically appropriate devices checked against credited references; no fabricated gameplay evidence or unrelated systems.
- [ ] Consistent calm editorial style with distinct individual compositions; no crowded AI-generic scenes.
- [ ] Production 960 × 640 WebP, correct filenames, good thumbnail and shallow-banner crops; no baked titles, UI, borders or mascots.
- [ ] Complete contact sheet and committed per-tour generation/composition specification, provenance/credits and asset manifest.
- [ ] Complete reviewed collection applied together to the existing Museum UI; no changes to the narratives, translation, progress, existing library, emulator or navigation behavior.
- [ ] Separate optional mascot overlay path and per-cover placement metadata ready for supplied poses; cover-only mode works. Final pose integration when owner supplies assets, not a reason to hold the covers.
- [ ] Check real application screenshots in all supported screen shapes and both orientations; record actual tests, remaining blockers and any reference limitations truthfully.

This is a complete 36-cover redesign, not a request to produce a small proof of concept. The separate mascot sprite artwork is the only intentionally owner-supplied input to the later compositing work.
