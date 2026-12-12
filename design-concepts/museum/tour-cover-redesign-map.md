# Museum guided tour cover redesign — art direction and production map

Owner discussion: 2026-12-12. Source of truth: [authored guided tours](../../archive/guided-tours/catalog.json), [existing cover directions](tour-covers.md), and [credited device records](../../archive/platform-history/README.md).

## Approved visual direction

- Modern editorial museum catalogue; restrained cream/paper backgrounds, subtle texture, large authentic-looking device silhouettes, limited color accents and clean geometric compositions. Avoid repetitive crowded painterly scenes, overdecorated lighting, fantasy environments and fake historical photographs.
- Vary the composition according to the tour's story: product lineup, macro details, contrast, asymmetry, abstract geometric motifs. Each cover must be individually discussed with the owner before generation and approved before inclusion.
- Use credited photos and device references for accurate shapes, buttons, proportions and screen content. Prefer real licensed photographs or source-based composites for historical evidence. Generated imagery is clearly editorial artwork, not archival documentation or gameplay evidence; do not invent screens, logos or hardware details. Retain credits and provenance.
- Full-bleed 3:2 landscape, target 960 × 640 WebP (matching existing covers); central composition must survive the shallow banner crop and thumbnail sizes. No text, labels, border, interface or baked-in mascot. Existing localized title and progress are rendered by the app.
- Mascot remains separate, composited by the application as an optional overlay, not baked into each cover. Preserve the existing mascot and appearance option; avoid covering device focal points or titles.
- Use stable tour IDs and eventual asset names `museum_tour_01.webp` through `museum_tour_36.webp`. Do not replace existing live resources until the complete approved collection is ready. Stage new assets separately. Record actual approval and repository asset availability individually. Create a single implementation issue only after the full collection is completed, as requested by the owner.

The table below is a proposed composition map, not 36 preapproved generation prompts. Select and discuss each row before generating; actual route/exhibit references take precedence over visual suggestions. Tour 01 has owner approval of the overall look; its generated image has not yet been uploaded to this repository.

## Through time / Сквозь время

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-01 | When games became pocket-sized / Когда игры стали карманными | Chronological still life: Microvision, dual-screen Game & Watch, Playdate; restrained cream paper, rust-red circle and baseline. Approved generated cover; binary staging pending. | Approved design; asset pending repository upload |
| tour-02 | A world without pixels / Мир без пикселей | Macro editorial comparison of fixed LCD segments: Game & Watch, Tiger LCD, Tamagotchi; one enlarged authentic-style segment pattern as a graphic accent, muted olive and graphite. No invented screenshots. | To discuss |
| tour-03 | The birth of mobile gaming / Рождение мобильного гейминга | Early mobile-game era: three distinct keypad phones from actual Java ME/DoJa/Mophun exhibit references; handset sizes staggered, restrained dot-matrix graphic. | To discuss |
| tour-04 | A computer that fit in a pocket / Компьютер, который помещался в кармане | Atari Portfolio, Psion Series 3 and Newton or Palm: open keyboards contrasted with a stylus, sparse ruled paper layout. | To discuss |
| tour-05 | The last years of the keypad / Последние годы кнопок | Late keypad era: Japanese flip phone, BlackBerry keyboard and KaiOS candybar; staggered silhouette rhythm, no invented app interfaces. | To discuss |
| tour-06 | The road to the modern phone / Дорога к современности | Symbian-era phone, Palm or Pocket PC and first iPhone: transition from keypad/stylus to touch, clear device geometry. | To discuss |

## Gaming geography / Игровая география

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-07 | The Japan we missed / Япония, которую мы пропустили | Japanese carrier phones: NEC N503i, Sharp J-SH51, Casio A3012CA; quiet Japanese print-design rhythm, one restrained red disc, no tourist clichés. | To discuss |
| tour-08 | The Korean path / Корейский путь | Korean handheld ecosystem: GP32, GP2X and Caanoo with a GNEX-era phone if useful; blue-grey geometric accents. | To discuss |
| tour-09 | China's pocket worlds / Карманный мир Китая | Chinese pocket worlds: electronic dictionary, MRP phone and Dingoo A320; modular arrangement with muted cinnabar accent, no stereotyped scenery. | To discuss |
| tour-10 | European experiments / Европейские эксперименты | European experiments: Psion, Nokia N-Gage and Siemens handset; rational grid and understated blue accent. | To discuss |
| tour-11 | The pocket-sized American dream / Американская мечта в кармане | American pocket devices: Newton, Palm, Sidekick or Zune; understated industrial-design catalogue, no flag backdrop. | To discuss |
| tour-12 | Games for a different market / Игры для другого мира | Alternative regional markets: Gamate, Mega Duck and Supervision; optionally a Zeebo controller if supported by references; minimal comparative layout. | To discuss |

## Futures that might have been / Несбывшееся будущее

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-13 | A phone or a game console? / Телефон или игровая консоль? | Nokia N-Gage beside a Symbian phone and early iPhone or Zodiac, one diagonal division separating phone and console forms. | To discuss |
| tour-14 | The challengers to Game Boy / Убийцы Game Boy | Game Boy challengers only: Gamate, Supervision, Mega Duck and/or GameKing; authentic controls, front-facing comparative product lineup. | To discuss |
| tour-15 | Too much ambition / Слишком много амбиций | Tiger Game.com, Tapwave Zodiac and Gizmondo; three distinctive devices, asymmetric composition emphasizing their ambitions. | To discuss |
| tour-16 | The mobile operating system wars / Война мобильных операционных систем | Mobile OS wars: Palm webOS, BlackBerry 10, Maemo/MeeGo or WP7 devices selected from actual route; avoid fabricated UI or brand symbols. | To discuss |
| tour-17 | Freedom in a pocket / Свобода в кармане | Open handhelds: GP32, GP2X and Caanoo or Dingoo; visible physical controls, calm modular grid, subtle technical-paper accents. | To discuss |
| tour-18 | More than music / Не только музыка | Zune HD as hero object with first iPhone or Playdate secondary; spare audio-wave motif, focus on games beyond music. | To discuss |

## Game engineering / Игровая инженерия

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-19 | Fewer pixels, more imagination / Меньше пикселей — больше фантазии | Microvision or GameKing, PewPew, Thumby/Arduboy: increasingly tiny monochrome displays; restrained pixel-grid motif, accurate scale cues. | To discuss |
| tour-20 | The magic of a few kilobytes / Магия нескольких килобайт | Small memory: one keypad phone and Arduboy or Psion, cropped memory-chip/pixel motif as abstract editorial geometry, no invented numbers. | To discuss |
| tour-21 | A third dimension in your pocket / Третье измерение в кармане | Early pocket 3D: N-Gage, Symbian and iPhone era devices; restrained wireframe cube as abstract graphic, no fake gameplay. | To discuss |
| tour-22 | The art of awkward controls / Искусство неудобного управления | Controls as subject: Nokia keypad, Psion keyboard, Newton stylus and Playdate crank; cropped details in a clean editorial arrangement. | To discuss |
| tour-23 | Games that sounded different / Игры, которые звучали иначе | Game & Watch, keypad phone and Arduboy; understated waveform or sound-pulse motif, no pseudo-technical data. | To discuss |
| tour-24 | One game, ten devices / Одна игра — десять устройств | Portability of games: three or four actual phones/handhelds with distinct control layouts; repeated abstract square motif, no fabricated identical screenshot. | To discuss |

## The culture of pocket games / Культура карманных игр

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-25 | Before app stores / До магазинов приложений | Pre-app-store distribution: keypad phone, Palm PDA, GP32; authentic removable media only where verified; clean archival desk layout. | To discuss |
| tour-26 | Shall we play over Bluetooth? / Поиграем по Bluetooth? | Local multiplayer: two actual N-Gage/Cybiko or Java ME handsets facing each other, simple radio-link line, no invented UI. | To discuss |
| tour-27 | Big adventures on small screens / Большие приключения на маленьких экранах | Pocket adventures: Wenquxing/BBK dictionary and N-Gage or Symbian handset; a small abstract map motif, authentic gameplay only if sourced. | To discuss |
| tour-28 | Just five minutes / Всего пять минут | Short play sessions: Game & Watch, Tamagotchi and Playdate; restrained clock-circle composition, no people needed. | To discuss |
| tour-29 | A pocket pet / Карманный питомец | Virtual pets: representative original Tamagotchi variants and one associated Game & Watch/phone only if supported by references; egg silhouette and minimal geometry. | To discuss |
| tour-30 | Lost digital worlds / Исчезнувшие цифровые миры | Lost ecosystems: DoJa carrier handset, N-Gage and MRP phone; subdued palette, negative space suggesting disappearance, not ruined fantasy landscape. | To discuss |

## Games against the odds / Игры вопреки всему

| ID | Tour / Экскурсия | Visual brief | Status |
|---|---|---|---|
| tour-31 | Don't let the teacher find out / Учитель не должен узнать | Calculator gaming: Casio fx-9860G, Prizm, TI-Nspire; understated graph-paper geometry, no fabricated formulas or gameplay. | To discuss |
| tour-32 | Adventures inside a dictionary / Приключения внутри словаря | Dictionary gaming: BBK A-series and Wenquxing NC1020, open/closed forms per credited references; understated dictionary-page motif. | To discuss |
| tour-33 | Learning through play / Играя, учись | Educational handhelds: Leapster, V.Smile Pocket, Didj or Explorer; controlled primary-color accents, true hardware forms. | To discuss |
| tour-34 | Make your own console / Сделай свою консоль | Maker consoles: Arduboy, Gamebuino, Pokitto and/or PicoPad; orderly components and geometric electronics motifs, no fake circuit markings. | To discuss |
| tour-35 | The tiniest game worlds / Самые маленькие игровые миры | Tiny game worlds: Tiny Arcade, Thumby, Thumby Color or PewPew; close-up composition emphasizing tiny scale and accurate controls. | To discuss |
| tour-36 | The old rules no longer apply / Правила больше не действуют | Unconventional designs: R-Zone, Cybiko, N-Gage and Playdate; bold but minimal geometric contrast, not another generic timeline. | To discuss |

## Completion checklist

36 individually approved images with exact file-to-tour mapping; check visual consistency and historical device accuracy, record artwork provenance, validate dimensions and app crop behavior, verify separate optional mascot composition, leave localization and tour content unchanged. Final issue to be created after the collection is complete.
