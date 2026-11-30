# AbyssME — Platform History Cards

**An Interactive Archive of Pocket Gaming History.**

Short, readable historical portraits for AbyssME's platform gallery. The style is deliberately restrained: **one device image, one headline, one compact paragraph, and a few facts** — closer to a *Gran Turismo 7* vehicle description than an encyclopedia page.

**Editorial snapshot: 2026-11-22.** The initial collection covers **32 existing development platform shelves**, with **8 complete locale versions per card (256 articles)**. The private 2026-11-27 combined build displays these records in the native Gallery layout. See [issue #114](https://github.com/EriArk/JavaEmulator/issues/114).

The 2026-11-28 private build adds J-SKY, DoJa / i-mode, Tizen Mobile, MakeCode Arcade, Microvision and Brick Game, bringing the collection to 38 shelves and 304 localized articles. The 2026-11-29 catalog had 59 shelves and 472 localized articles. On 2026-11-30 the catalog reached 65 shelves and 520 localized articles.

**Historical fact-check:** [2026-11-22 editorial review](HISTORICAL_REVIEW.md) covers every existing card, source upgrades, chronology corrections, and unresolved ambiguities. Core historical facts have been cross-checked, but native-speaker proofreading and image licensing remain separate acceptance steps.

## The collection

| File | Covered platforms | Cards |
| --- | --- | ---: |
| [01-public.json](01-public.json) | Java ME, Mophun, Symbian/S60, N-Gage | 4 |
| [02-phone-runtimes.json](02-phone-runtimes.json) | WIPI/SKVM, MRE, Flash Lite, webOS, Firefox OS, KaiOS, J-SKY, DoJa / i-mode, Tizen Mobile, Star, EZplus, Qualcomm BREW, BlackBerry OS, Siemens / BenQ-Siemens, SnowFish / STEP, Mythroad / Sky-Mobi MRP, Coolbar / CBE, In-Fusio ExEn | 18 |
| [03-pocket-computers.json](03-pocket-computers.json) | Palm OS, Pocket PC, early iPhone OS, Atari Portfolio, Psion, Newton, Zodiac, Nokia Communicator, Maemo 5, MeeGo Harmattan | 10 |
| [04-handhelds-a.json](04-handhelds-a.json) | Dingoo A320, Gemei A330, P/ECE, GP32, Supervision, Mega Duck, GP2X, Wiz, Caanoo, GVM / GNEX | 10 |
| [05-handhelds-b.json](05-handhelds-b.json) | Cybiko, Gamate, GameKing, Gizmondo, Hartung, Epoch, Microvision, Brick Game, Tamagotchi, Game & Watch, Tiger LCD, R-Zone, Game.com, Playdate, V.Smile, Leapster, Zeebo | 17 |
| [06-maker-handhelds.json](06-maker-handhelds.json) | Arduboy, Gamebuino, Pokitto, Thumby, Thumby Color, ESPboy, MakeCode Arcade, PewPew, PicoPad, Pimoroni PicoSystem | 10 |
| [localization.json](localization.json) | UI labels, country names, translated specifications and date-period labels | — |

The remaining planned platforms can use **the same format** once their exact representative devices and source materials are settled. Nokia Asha/Series 40 is intentionally represented by the existing Java ME shelf rather than counted as an extra platform.

## Languages

The set matches `app/src/main/java/ru/playsoftware/j2meloader/util/AppLanguage.java` and `app/src/main/res/xml/app_locales.xml`:

| Tag | Language |
| --- | --- |
| `en` | English |
| `es` | Español |
| `pt-BR` | Português (Brasil) |
| `ru` | Русский |
| `fr` | Français |
| `de` | Deutsch |
| `ja` | 日本語 |
| `zh-CN` | 简体中文 |

Every card stores `copy[locale].headline` and `copy[locale].article`, with no English placeholders in the other locales. Generic UI words and **descriptive technical values** are translated separately in `localization.json`. Model names, CPU identifiers, file extensions, numerical dimensions and other genuine technical names remain unchanged.

## Format and example

Each group file has `schemaVersion`, `editorialStatus`, `snapshot`, `group`, `locales` and `cards`. A record looks like this (abridged):

```json
{
  "id": "n-gage",
  "device": "Nokia N-Gage",
  "year": "2003",
  "maker": "Nokia",
  "country": "FI",
  "image": "app/src/main/res/drawable-nodpi/sticker_ngage.webp",
  "imageAttribution": "design-concepts/platform-stickers/README.md",
  "sources": ["https://wakkatobakka.github.io/ngage-archive/history/index.html"],
  "specs": {
    "display": "176 × 208 px",
    "media": "MMC",
    "connectivity": "Bluetooth"
  },
  "copy": {
    "en": {
      "headline": "The phone that wanted to be a console",
      "article": "…"
    },
    "ru": {
      "headline": "Телефон, мечтавший стать приставкой",
      "article": "…"
    }
  }
}
```

**All media paths are repository-root-relative.** They point to images already in the AbyssME sticker collections; this content addition does not duplicate or alter artwork. Consult [sticker catalog credits](../../design-concepts/platform-stickers/README.md) and source records before packaging or redistributing photographs and derived art.

The `device` is an **illustrative historical device**, not an assertion that it is the only device for that software family or that every game has been verified on it.

The `year` is the year the **representative hardware first became commercially available**, not necessarily the first prototype, crowdfunding announcement or first appearance of the software ecosystem. The `maker` and `country` describe the pictured device's manufacturer/brand origin, not every company involved in its operating system or the country where each unit was physically assembled. Qualified exceptions and uncertain details are documented in [HISTORICAL_REVIEW.md](HISTORICAL_REVIEW.md). For broad runtimes such as WIPI or MRE, one representative handset is pictured, clearly described as such in the underlying data. Similarly, a shelf such as N-Gage can cover more than one generation.

### Android Gallery layout

- The launcher maps its numeric shelf ID to the stable archive ID in `PlatformHistoryActivity`. New platforms can use the same layout and illustration resources.
- Long-press a tile or press **X** with a tile focused to open a compact responsive surface with the device image, localized headline, paragraph and at most **2–4 facts**. Do not turn it into a multi-screen presentation.
- Select the configured AbyssME locale; if that locale is unknown, fall back to English. Resolve labels, countries, descriptive specs and non-numeric year periods through [localization.json](localization.json).
- Keep the existing normal tap-to-open-library action unchanged. Close/Back returns focus to the original platform tile.
- The Gradle asset task packages the articles, glossary, source links and illustration credits. The card uses the same bundled sticker as the tile. Reading the article works offline.
- Provide a small **Sources / Image credits** affordance without overwhelming the card.

### An example, in Russian

**Nokia N-Gage — 2003 · Nokia · Финляндия**

**Телефон, мечтавший стать приставкой**

> В 2003 году Nokia выпустила N-Gage — телефон с играми на картах памяти и мультиплеером по Bluetooth. Первая модель прославилась необычной формой и слотом для игр, спрятанным под аккумулятором. В 2004-м появилась исправленная N-Gage QD. Позднее имя N-Gage вернулось как игровой сервис для других телефонов Symbian. Одно название, два разных поколения и смелый эксперимент в истории портативных игр.

**Экран:** 176 × 208 · **Носитель:** MMC · **Связь:** Bluetooth

## Editorial and technical safeguards

1. **Historical accuracy.** These are editorial drafts, not certified reference articles. Check device dates, origin, representative models, hardware specifications and primary/archival sources before final publication. Some sources currently point to project research issues; replace or supplement those with historical primary evidence when available.
2. **Image rights.** A linked sticker and its attributed source do not automatically permit every repackaging or redistribution method. Retain source credits and review license obligations, especially ShareAlike works and photographs adapted with generative tooling.
3. **Concise copy.** Keep each English original around 60–100 words; translated lengths may differ naturally. Prefer a real fact or an interesting design story over marketing hype. Avoid repeating the same boilerplate across all cards.
4. **Existing translations.** Preserve eight-language completeness when changing text. Historical product names and personal names must remain accurate.
5. **Release boundaries.** The catalog includes private development platforms. Check the dated availability records in [project status](../../docs/PROJECT_STATUS.md) before using these entries for a release announcement.
6. **No game/firmware content.** These records only describe history. No ROM, game, BIOS or proprietary firmware is included.

Run `node archive/platform-history/validate.mjs` from the repository root to check the collection's structure, locale coverage, image path existence and basic editorial length constraints.

**Related:** [history-card UI issue #114](https://github.com/EriArk/JavaEmulator/issues/114) · [platform roadmap](../../docs/PLATFORM_ISSUES.md) · [current test evidence](../../docs/PROJECT_STATUS.md).

Two reference photographs are available in the maintainer's private collection. Their cards carry `imageAvailability: private`. A source checkout validates their text and attribution without requiring the local photographs.

The November 30 WP7 XNA shelf promotes the Windows Phone 7 card and its existing Lumia 800 illustration. The collection now contains 66 cards in eight locales.

The Samsung bada shelf adds the Wave S8500 card and credited device illustration, bringing the archive to 67 cards in eight locales.

The Sidekick II illustration and history bring the archive to 68 cards in eight locales. Shelf 68 uses the existing Danger sticker.

The PicoSystem shelf adds card 69 in all eight locales on 30 November 2026.
