# AbyssME — Platform History Cards

**An Interactive Archive of Pocket Gaming History.**

**Editorial edition of 20 December 2026.** All 90 exhibits have a concise label, a separate reading and a [record of the evidence and limits](../editorial/evidence). The eight app languages also appear on the site, with [Arabic and Hebrew](../editorial/web) in addition. The same [compiler](../../tools/archive/museum_edition.py) prepares both products. See the [editorial guide](../editorial/README.md) before changing the text.

Layout changes use the authored headline and article in full in the selected language. The exhibit view reads the same record as the quick history card. Revise editorial copy only as a separate, explicitly requested edit.

Keep device illustrations at their original aspect ratio. Filtering a shelf should preserve its column widths even for a single result. Check portrait, landscape, 4:3 and square layouts.

**2026-12-11 inventory.** All 90 tester shelves have historical exhibits in eight languages (720 articles). The current public ARM64 distribution includes 59 platforms.

**2026-12-04 inventory.** The NC1020 and Sharp Zaurus bring the gallery to 77 exhibits in eight languages (616 localized articles).

**2026-12-03 inventory.** BBK A-Series brings the gallery to 75 exhibits in eight languages (600 localized articles).

**2026-12-01 inventory.** The gallery contains 74 exhibits in eight languages (592 localized articles). The original 32 retain their historical copy. The [canonical manuscript](EDITORIAL_REPLACEMENTS_2026-11-29.md) and [editorial addendum](EDITORIAL_AUDIT_AND_EXPANSION_2026-11-30.md) supply the new narratives. LavaX awaits confirmation of the runtime’s historical provenance. See the [baseline historical review](HISTORICAL_REVIEW.md).

Museum halls are curated in [halls.json](halls.json). Each exhibit ID belongs to one hall. The asset build checks for duplicates, missing entries and unknown IDs. Hall membership changes how visitors browse the collection and does not change platform IDs or available engines.

## The collection

| File | Covered platforms | Cards |
| --- | --- | ---: |
| [01-public.json](01-public.json) | Nokia 6230, Sony Ericsson T610, Nokia 6600, Nokia N-Gage | 4 |
| [02-phone-runtimes.json](02-phone-runtimes.json) | Samsung Anycall Yuna’s Haptic, Nokia 215, Nokia 6300, Palm Pre, ZTE Open, Nokia 8110 4G, Sharp J-SH51, NEC N503i, Samsung Z1, Fujitsu F-01A, Casio A3012CA, HTC Smart, BlackBerry Bold 9700, Siemens S65, Nokia Lumia 800, Samsung Wave S8500, T-Mobile Sidekick II, SnowFish / STEP, K-Touch E329, Nicai i9, Sagem myX-6, BlackBerry Z10, Adobe Flash Player, Motorola ROKR E6, Motorola ROKR Z6 | 25 |
| [03-pocket-computers.json](03-pocket-computers.json) | Palm III, HP iPAQ h4150, Apple iPhone (first generation), Atari Portfolio, Psion Series 3, Newton MessagePad, Zodiac, Nokia 9000 Communicator, Nokia N900, Nokia N9, Jolla Phone, BBK A-Series, Wenquxing NC1020, Sharp Zaurus SL-C3000, Casio fx-9860GII, Casio fx-CG50 (Prizm family), TI-Nspire CX II CAS, Wenquxing NC3000 | 18 |
| [04-handhelds-a.json](04-handhelds-a.json) | Dingoo A320, Gemei A330, Aquaplus P/ECE, GamePark GP32, Watara Supervision, Mega Duck / Cougar Boy, GP2X F-100, GP2X Wiz, Caanoo, GVM / GNEX, Letcool N350JP | 11 |
| [05-handhelds-b.json](05-handhelds-b.json) | Cybiko Classic, Bit Corporation Gamate, TimeTop GameKing GM-218, Tiger Telematics Gizmondo, Hartung Game Master, Epoch Game Pocket Computer, Milton Bradley Microvision, E-23 Plus Mark II 96 in 1, Tamagotchi P1 / P2, Game & Watch Donkey Kong II (JR-55), Batman: The Animated Series (72-505), R-Zone HeadGear (71-201), Game.com (71-516), Playdate, VTech V.Smile Cyber Pocket, LeapFrog Leapster, Zeebo, LeapFrog Didj, Leapster Explorer, Microsoft Zune HD | 20 |
| [06-maker-handhelds.json](06-maker-handhelds.json) | Arduboy / Arduboy FX, Gamebuino Classic, Pokitto, Original Thumby, Thumby Color, ESPboy (Little Game Engine), Adafruit PyBadge, PewPew Lite FeatherWing, Picopad, Pimoroni PicoSystem, Gamebuino META, Tiny Arcade | 12 |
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

The quick label uses `copy[locale].headline` and `copy[locale].article`. Each section has a purpose, heading, paragraphs in each language and references into the same ordered list. The label and fact panel have their own citations. Translate source subjects in `sourceTopics`, preserving the source's original title in its bibliography. Keep the labels, countries and descriptive technical values in `localization.json`. Consult a current record before adding fields to the abbreviated example.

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
