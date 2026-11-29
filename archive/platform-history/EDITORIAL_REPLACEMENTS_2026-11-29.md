# AbyssME — Editorial replacement manuscript / Новые исторические карточки

**Editorial decision:** 2026-11-29 (Israel local date).  
**Baseline:** [21a56f3](https://github.com/EriArk/JavaEmulator/commit/21a56f3b0b021c797ae765b2463ee897d6cf2695), 60 existing platform-history records.  
**Scope:** replace the 28 later cards and the subsequently added Siemens card; retain the original 32 unchanged. Appendix A supplies ready-authored copy for the remaining concrete roadmap candidates, including conditional scope-review profiles. Appendices B–C distinguish backend extensions and unidentified research leads. This is the authored manuscript, not a prompt to invent another version.

## Editorial intent

AbyssME is an interactive archive of pocket gaming history. Treat every platform as a museum exhibit, in the spirit of Gran Turismo 7's readable historical portraits. The visitor should understand the device or ecosystem's reason for existing, what made it different, its historical setting, and why it is interesting today. Write with curiosity and respect for forgotten systems, not hype.

The texts below are the canonical Russian and English copy. Use the exact headline and article in the corresponding JSON record, keyed by its stable ID. Translate them faithfully and naturally into Spanish, Brazilian Portuguese, French, German, Japanese and Simplified Chinese; do not replace the authored narrative with a fresh article or compress away historical facts. Translators may reorder sentences when the target language requires it. Do not copy testing notes into any locale.

### Implementation rules

- Keep device name, year, country, manufacturer, image, attribution, specs, stable ID, gallery behavior and game compatibility separate from the editorial copy. Do not silently change metadata; document any verified factual correction separately.
- Preserve existing source links and add the relevant supplementary historical sources below. Validate specific claims against the linked sources (or better primary/archival sources); flag genuine discrepancies rather than inventing a replacement story. Sources are editorial metadata, not part of the on-screen article. This manuscript is not a certification that all pre-existing references have been independently audited.
- The original 32 are outside the rewrite scope. No automatic rephrasing of unaffected records. No emulator status, fixture-driven narratives, test titles, FPS results, controller mapping guides, launch instructions, or arbitrary lists of controls. A particular original game is appropriate only if it illustrates a genuinely historically interesting feature, not because it appeared in a device test.
- Keep all 8 locales complete, 2–4 metadata facts, and English articles within the existing 60–100 word validator bounds. Update hard-coded catalog counts (currently 59), README tables and dates to reflect the actual catalog, not a stale snapshot. If additional platforms have been added since the baseline, preserve them and do not regress their count or overwrite unrelated work.
- Run the repository's history validator, Android asset packaging and existing Gallery tests; verify the 28 exact EN/RU manuscript pairs, translation completeness, and that the original 32 copy records remain unchanged. Check real rendered cards in portrait and landscape; don't truncate the narrative to fit. No new emulator/feature work or APK release is requested here.

## Replacement inventory

- `02-phone-runtimes.json` — `jsky`, `doja`, `tizen`, `star`, `ezplus`, `brew`, `blackberry`
- `03-pocket-computers.json` — `psion3`, `newton`, `zodiac`
- `04-handhelds-a.json` — `gp2x`, `wiz`, `caanoo`, `gnex`
- `05-handhelds-b.json` — `microvision`, `brick`, `tamagotchi`, `gamewatch`, `tigerlcd`, `rzone`, `gamecom`, `playdate`, `vsmile`, `leapster`, `zeebo`
- `06-maker-handhelds.json` — `makecode`, `pewpew`, `picopad`

The links in the existing JSON records remain the baseline sources. Additional references are listed under the relevant cards where available. The following copy is ready to transfer; these are not examples or suggestions.

## 1. J-SKY / J-PHONE — `jsky`

### RU — Японский карманный автомат

В начале 2000-х японские мобильные операторы наперегонки превращали телефоны в полноценные развлекательные устройства. J-PHONE предложила собственную разновидность мобильной Java, а производители вроде Sharp снабжали аппараты цветными экранами и специальными графическими возможностями. Игры распространялись через операторские сервисы и создавались с оглядкой на конкретное поколение телефонов. Так возникла самостоятельная японская игровая сцена, которую невозможно полностью восстановить с помощью обычного эмулятора Java ME.

### EN — Japan’s pocket arcade

At the beginning of the 2000s, Japanese mobile operators competed to turn ordinary telephones into entertainment devices. J-PHONE developed its own flavour of mobile Java, while manufacturers such as Sharp equipped handsets with colour screens and specialised graphics capabilities. Games circulated through carrier services and developers worked within the particular possibilities of each handset generation. The result was a distinct chapter of Japanese mobile gaming that cannot be reconstructed through standard Java ME alone.

**Supplementary source references:**
- https://www.itmedia.co.jp/mobile/0203/08/n_j1.html

## 2. DoJa / i-mode — `doja`

### RU — Интернет, который помещался в кармане

Задолго до появления современных магазинов приложений NTT DoCoMo создала в Японии собственный мир мобильного интернета. В 2001 году сервис i-appli позволил загружать Java-программы для телефонов с профилем DoJa. Крупные издатели и независимые авторы получили новую площадку для карманных игр. Особые программные интерфейсы и меняющиеся поколения аппаратов сделали эту культуру самобытной. За пределами Японии о многих её играх почти не знали.

### EN — An internet that fitted in a pocket

Long before modern app stores, NTT DoCoMo had built a world of mobile internet services in Japan. In 2001, i-appli introduced downloadable Java applications for phones equipped with the DoJa profile. Established publishers and independent creators gained a new place to make pocket games. Distinctive software interfaces and successive generations of handsets gave the platform a character of its own. Much of the resulting game library remained unfamiliar to audiences outside Japan.

**Supplementary source references:**
- https://www.docomo.ne.jp/english/binary/pdf/corporate/technology/rd/technical_journal/bn/vol10_4/vol10_4_051en.pdf

## 3. Tizen Mobile — `tizen`

### RU — Смартфон по другому сценарию

В середине 2010-х рынок смартфонов уже складывался вокруг Android и iOS, но Samsung продолжала экспериментировать с альтернативной системой Tizen. В 2015 году компания представила недорогой Z1 в Индии, рассчитывая в том числе на покупателей первого смартфона. Веб-технологии позволяли создавать приложения и игры без привычного для других систем набора инструментов. Tizen не стала третьей массовой мобильной платформой, но сохранила след ещё одной попытки сделать смартфоны иными.

### EN — A different script for the smartphone

By the mid-2010s, Android and iOS were shaping the smartphone market, yet Samsung was exploring another direction with Tizen. Its affordable Z1 appeared in India in 2015, with first-time smartphone buyers among its intended audience. Web technologies offered one route for developers to create applications and games without adopting the familiar tools of rival platforms. Tizen never became a third mainstream phone ecosystem, but its mobile software preserves evidence of another possible future for the smartphone.

**Supplementary source references:**
- https://news.samsung.com/global/samsung-z1-makes-strong-statement-in-indian-market

## 4. Star i-appli — `star`

### RU — Второе дыхание i-mode

К концу 2000-х японские кнопочные телефоны стали куда мощнее своих предшественников. В 2008 году NTT DoCoMo представила Star — новое поколение Java-платформы i-appli, развивавшее возможности DoJa. Такие аппараты, как Fujitsu F-01A, сочетали привычную клавиатуру с новыми способами взаимодействия. Для разработчиков это означало более широкие возможности, а для игроков — продолжение необычайно богатой культуры i-mode. Даже в эпоху первых современных смартфонов японская мобильная Java продолжала идти своим путём.

### EN — A second life for i-mode

By the late 2000s, Japanese feature phones had become considerably more capable than their predecessors. In 2008, NTT DoCoMo introduced Star, a new generation of the i-appli Java platform that built upon DoJa. Handsets such as the Fujitsu F-01A combined familiar physical keys with newer forms of interaction. Developers gained room to explore more ambitious software, while players remained part of a remarkably rich i-mode culture. Japanese mobile Java was still evolving as modern smartphones arrived.

**Supplementary source references:**
- https://www.docomo.ne.jp/english/binary/pdf/corporate/technology/rd/technical_journal/bn/vol10_4/vol10_4_051en.pdf

## 5. KDDI EZplus — `ezplus`

### RU — Одна страна — несколько игровых миров

В 2001 году японский оператор KDDI запустил EZplus для телефонов au. Это была собственная ветвь мобильной Java, существовавшая рядом с i-appli и J-SKY. На первый взгляд аппараты и игры могли казаться похожими, но различия в программных интерфейсах и форматах распространяемых приложений заставляли разработчиков учитывать особенности каждой сети. Япония оказалась целой страной параллельных игровых платформ, и EZplus занимала в этом необычном мире своё место.

### EN — One country, several gaming worlds

In 2001, Japanese operator KDDI introduced EZplus for its au handsets. It formed a separate branch of mobile Java alongside i-appli and J-SKY. Phones and games might look familiar at first glance, yet different software interfaces and application formats required developers to take each carrier's ecosystem into account. Japan was home to several parallel mobile gaming cultures rather than a single universal platform. EZplus represents one of those distinctive worlds, shaped by its own network and devices.

## 6. Qualcomm BREW — `brew`

### RU — Игры за пределами Java

В начале 2000-х Qualcomm предложила производителям и операторам альтернативу мобильной Java: среду BREW, позволявшую распространять приложения с нативным кодом на совместимых телефонах. Игры могли использовать возможности конкретного железа и существовали в отдельной системе доставки контента. С развитием платформы появились и сенсорные аппараты, такие как HTC Smart. Сегодня BREW напоминает о времени, когда одинаковые с виду телефоны могли скрывать совершенно разные игровые миры.

### EN — Beyond mobile Java

In the early 2000s, Qualcomm offered handset makers and mobile operators an alternative to Java through BREW, an environment for delivering applications containing native code to compatible phones. Games could draw on device capabilities within a separate system of software distribution. The platform later evolved towards touch-oriented products, including the HTC Smart. BREW belongs to an era when two outwardly similar telephones could contain very different software worlds, with their own games, editions and communities of players.

## 7. BlackBerry OS 4–7 — `blackberry`

### RU — Игры под деловым костюмом

BlackBerry канадской компании Research In Motion стала символом мобильной почты и делового общения. Однако за строгим обликом этих аппаратов скрывался и самостоятельный мир развлечений. Собственная Java-платформа RIM и формат COD позволяли создавать игры, рассчитанные на характерные клавиатуры и средства навигации BlackBerry. В 2009 году появился магазин BlackBerry App World. С уходом классической системы этот необычный пласт мобильного гейминга остался в тени гораздо более известных платформ.

### EN — Games in a business suit

Research In Motion's BlackBerry became a symbol of mobile email and business communication. Behind that sober exterior, however, lay a distinct world of entertainment. RIM's Java platform and COD format gave developers a way to create games for the characteristic keyboards and navigation controls of BlackBerry handsets. BlackBerry App World arrived in 2009, bringing software discovery onto the device. As the classic operating system receded, this unusual chapter of mobile gaming was overshadowed by better-known platforms.

**Supplementary source references:**
- https://www.sec.gov/Archives/edgar/data/1070235/000107023509000021/pr040109.htm

## 8. Psion — `psion3`

### RU — Карманный компьютер до смартфонов

В 1991 году британская Psion выпустила Series 3 — складной карманный компьютер с клавиатурой и собственным языком OPL. Владельцы могли не только работать с документами, но и создавать программы и игры, которыми обменивались с другими энтузиастами. Поздние Series 5 развили эту идею на новой версии EPOC, из которой впоследствии выросла Symbian OS. История Psion связывает культуру карманных компьютеров с будущим поколением смартфонов.

### EN — A pocket computer before smartphones

In 1991, Britain's Psion released the Series 3, a folding pocket computer with a keyboard and its own OPL programming language. Owners could do more than manage documents: they could create applications and games to share with fellow enthusiasts. The later Series 5 continued this tradition on a new generation of EPOC, which would become the foundation of Symbian OS. Psion's story connects the independent culture of pocket computing with the next generation of mobile phones.

## 9. Apple Newton — `newton`

### RU — Будущее, написанное от руки

В 1993 году Apple представила Newton MessagePad — попытку создать персональный цифровой помощник, который можно было носить с собой. Вместо мыши и клавиатуры пользователь получил стилус и систему, пытавшуюся понимать рукописный текст. Newton не стал массовым продуктом, но вокруг него сформировалось сообщество разработчиков, создававших самые разные программы, включая игры. Его история показывает, как задолго до iPhone Apple искала естественный способ общения человека с карманным компьютером.

### EN — A future written by hand

In 1993, Apple introduced the Newton MessagePad as an attempt to make a personal digital assistant that people could carry with them. In place of a mouse and keyboard came a pen and software designed to recognise handwriting. Newton never became a mass-market success, but it attracted developers who created an assortment of applications, including games. Long before the iPhone, Apple was already exploring how people might interact more naturally with a computer held in their hands.

## 10. Tapwave Zodiac — `zodiac`

### RU — Когда органайзер стал консолью

В 2003 году американская Tapwave предложила необычный ответ на вопрос о будущем карманных устройств. Zodiac объединяла возможности Palm OS с игровым управлением, широким цветным экраном и мультимедийными функциями. На одном аппарате соседствовали деловые приложения, независимые проекты и специально разработанные консольные игры. Компания прекратила работу уже в 2005 году, но Zodiac осталась свидетельством времени, когда граница между КПК и игровой приставкой могла исчезнуть совсем иначе.

### EN — When an organiser became a console

In 2003, American company Tapwave offered an unusual answer to the future of pocket computing. The Zodiac combined Palm OS with dedicated game controls, a landscape colour display and multimedia features. Productivity tools, independent software and console-oriented game releases could coexist on one device. Tapwave discontinued the product in 2005, but the Zodiac remains a striking example of an era when the distinction between personal digital assistants and gaming handhelds might have disappeared along a very different path.

**Supplementary source references:**
- https://www.gamespot.com/articles/tapwave-terminates-zodiac/1100-6129949/
- https://www.palminfocenter.com/news/5898/more-on-the-tapwave-zodiac/

## 11. GP2X — `gp2x`

### RU — Linux вместо закрытого мира

В 2005 году южнокорейская GamePark Holdings выпустила GP2X — портативную систему на Linux, открывшую широкие возможности для независимых разработчиков. Игры, эмуляторы, утилиты и экспериментальные программы распространялись среди энтузиастов, а обычная SD-карта служила удобным мостом между компьютером и приставкой. GP2X привлекала не только готовым каталогом, но и возможностью самостоятельно определять, чем станет устройство. Именно такие проекты заложили культурную основу открытых игровых портативок.

### EN — Linux instead of a closed world

In 2005, South Korea's GamePark Holdings released the GP2X, a Linux handheld that gave independent developers considerable room to experiment. Games, emulators, utilities and unusual programs circulated among enthusiasts, with an ordinary SD card serving as a convenient bridge between computer and console. Its attraction was not limited to a finished catalogue: owners could help determine what their machine would become. Devices like the GP2X helped establish the culture of open gaming handhelds.

**Supplementary source references:**
- https://www.gp2x.dev/

## 12. GP2X Wiz — `wiz`

### RU — Новая жизнь открытой портативки

В 2009 году GamePark Holdings продолжила историю GP2X выпуском Wiz. Более компактный корпус, яркий сенсорный OLED-экран и обновлённое железо придали знакомой Linux-платформе новый облик. Её привлекательность заключалась не в попытке повторить каталог Nintendo или Sony, а в собственной сцене независимых авторов и портов. Wiz принадлежала поколению устройств, для которых сообщество разработчиков было важной частью самой идеи портативной консоли.

### EN — An open handheld finds a new form

In 2009, GamePark Holdings continued the GP2X story with the Wiz. A more compact body, an OLED touchscreen and updated hardware gave its familiar Linux approach a new form. Rather than relying on the libraries of Nintendo or Sony, the device attracted its own community of independent creators and software ports. The Wiz belonged to a generation of handhelds in which the people writing and sharing software were central to the appeal of the machine itself.

**Supplementary source references:**
- https://www.gp2x.dev/

## 13. Caanoo — `caanoo`

### RU — Последняя глава GamePark Holdings

Caanoo появилась в 2010 году, продолжив линию южнокорейских Linux-портативок GP2X и Wiz. Аналоговый стик, сенсорный экран и привычная для сообщества открытая среда сделали её удобной площадкой для независимых игр. Однако рынок быстро менялся, а небольшим производителям становилось труднее удерживать аудиторию. Caanoo стала последней игровой портативкой GamePark Holdings. В ней сохранилась целая эпоха домашних портов, любительских проектов и свободы распоряжаться собственным устройством.

### EN — GamePark Holdings' final chapter

The Caanoo appeared in 2010, continuing the South Korean lineage of GP2X and Wiz Linux handhelds. An analog stick, a touchscreen and a development environment familiar to the community made it another home for independent games. The market was changing quickly, however, and smaller manufacturers struggled to sustain an audience. The Caanoo became GamePark Holdings' final gaming handheld, preserving the character of an era defined by homemade ports, community projects and the freedom to experiment with one's own machine.

**Supplementary source references:**
- https://ris.utwente.nl/ws/portalfiles/portal/253066749/Zaggl_2020_The_dynamics_of_openness_and_the_ro.pdf

## 14. GVM / GNEX — `gnex`

### RU — Корейский мир Mobile C

Пока во многих странах мобильные игры ассоциировались прежде всего с Java, в Южной Корее развивались и другие среды. GVM и её преемница GNEX от Sinjisoft позволяли создавать программы на Mobile C для совместимых телефонов. Небольшие игры, собственные форматы и локальная культура разработки существовали рядом с более известными платформами. Сохранившиеся SGS-файлы и исходники отдельных проектов сегодня открывают окно в историю мобильного гейминга, которую за пределами Кореи почти не замечали.

### EN — Korea's Mobile C world

While mobile gaming in many countries was closely associated with Java, South Korea developed other approaches. Sinjisoft's GVM and its successor GNEX let developers create software in Mobile C for compatible handsets. Small games, distinctive package formats and a local programming culture flourished alongside better-known environments. The surviving SGS files, together with source code preserved by some creators, offer a window into a part of mobile gaming history that attracted little attention outside Korea.

## 15. Milton Bradley Microvision — `microvision`

### RU — Приставка, спрятанная в картридже

В 1979 году Milton Bradley предложила одну из первых портативных приставок со сменными играми. Необычность Microvision заключалась в том, что процессор находился в каждом картридже, который одновременно заменял почти всю лицевую панель. Для каждой игры можно было подобрать собственную раскладку кнопок. Скромный экран в шестнадцать на шестнадцать точек не помешал появлению самостоятельного каталога. Задолго до Game Boy Microvision показала, что одна карманная игрушка может вмещать несколько игровых миров.

### EN — A console hidden inside the cartridge

In 1979, Milton Bradley introduced one of the earliest handheld systems with interchangeable games. The Microvision's remarkable idea was to place the processor inside each cartridge, which also replaced most of the front of the machine. Each game could therefore present its own labelled controls. A modest sixteen-by-sixteen display still supported a distinct catalogue. Long before the Game Boy, Microvision offered an early glimpse of how a single pocket device could become several different gaming worlds.

**Supplementary source references:**
- https://www.computinghistory.org.uk/det/60105/Microvision/

## 16. Brick Game — `brick`

### RU — Тетрисная эпоха в одном корпусе

В 1990-х недорогие электронные Brick Game стали отдельным явлением карманной игровой культуры. Вместо сменных картриджей они предлагали встроенные наборы игр, часто с огромным числом вариантов на упаковке. Падающие фигуры, гонки и простые аркады приспосабливались к одному клеточному экрану и нескольким кнопкам. Такие устройства выпускались под множеством названий. Конкретная модель E-23 Plus Mark II — один из уцелевших примеров этой массовой, но удивительно плохо задокументированной ветви электроники.

### EN — The falling-block era in one shell

In the 1990s, inexpensive Brick Game devices became a pocket gaming culture of their own. Instead of interchangeable cartridges, they offered built-in collections, often advertised with enormous numbers of game variations. Falling blocks, racing games and simple action titles shared a grid of LCD cells and a handful of controls. Many versions appeared under different names. The E-23 Plus Mark II is one surviving example of this widespread yet surprisingly poorly documented branch of electronic entertainment.

## 17. Tamagotchi P1 / P2 — `tamagotchi`

### RU — Игра, которая не ждала игрока

В ноябре 1996 года Bandai выпустила в Японии Tamagotchi — маленького цифрового питомца, живущего по собственным часам. В отличие от обычной игры, которую можно отложить до следующего свободного вечера, питомец требовал внимания и тогда, когда хозяин был занят другими делами. Простые пиксельные существа неожиданно стали частью повседневной жизни миллионов людей. Tamagotchi превратила заботу о виртуальном персонаже в самостоятельный вид развлечения и наглядно показала, как мало железа нужно для эмоциональной связи.

### EN — The game that would not wait

In November 1996, Bandai released Tamagotchi in Japan: a tiny digital pet with a clock of its own. Unlike an ordinary game that could wait until a free evening, the creature might demand attention while its owner was busy elsewhere. Simple pixel characters unexpectedly became part of everyday life for millions of people. Tamagotchi turned caring for a virtual creature into a form of entertainment in its own right, demonstrating how little hardware an emotional connection could require.

**Supplementary source references:**
- https://tamagotchi-official.com/jp/history/
- https://www.bandainamco.co.jp/en/ir/library/2026_feature_07.html

## 18. Nintendo Game & Watch — `gamewatch`

### RU — До того, как игры стали картриджами

В 1980 году Nintendo начала выпуск Game & Watch — тонких электронных устройств, совмещавших игру и часы. Каждая модель была спроектирована под конкретную игровую идею, а готовые сегменты дисплея становились персонажами и декорациями. Серия Multi Screen добавила второй экран и складной корпус: в Donkey Kong II приключение буквально продолжалось по другую сторону шарнира. Задолго до Game Boy эти маленькие устройства помогли Nintendo сформировать собственный язык портативных игр.

### EN — Before games lived on cartridges

In 1980, Nintendo introduced Game & Watch, a series of slim electronic devices combining a game with a clock. Each machine was designed around a particular idea, with fixed display segments becoming characters and scenery. The Multi Screen series introduced folding cases and a second display: in Donkey Kong II, the adventure literally continued across the hinge. Long before the Game Boy, these carefully designed little devices helped Nintendo establish its own language of portable play.

**Supplementary source references:**
- https://nintendogameandwatch.com/about/

## 19. Tiger LCD — `tigerlcd`

### RU — Целый мир за одним стеклом

В эпоху домашних приставок Tiger Electronics предложила собственный способ переносить знакомые фильмы и видеоигры в карман. Каждый небольшой электронный аппарат создавался под одну игру: цветной печатный фон изображал мир, а фиксированные сегменты LCD оживляли персонажей. Batman: The Animated Series — один из примеров того, как сложные приключения превращались в игру на нескольких кнопках. Такие устройства были не заменой полноценной консоли, а самостоятельной формой доступного электронного развлечения.

### EN — A world behind a single pane of glass

During the rise of home consoles, Tiger Electronics offered another way to carry familiar films and video games in a pocket. Each small electronic device was designed for one title: a printed backdrop provided the setting, and fixed LCD segments brought the characters to life. Batman: The Animated Series is one example of how elaborate adventures were reduced to a handful of actions. These machines formed their own kind of accessible electronic entertainment rather than simply replacing conventional consoles.

**Supplementary source references:**
- https://code198x.com/vault/companies/tiger-electronics/

## 20. Tiger R-Zone — `rzone`

### RU — Виртуальная реальность на одном глазу

В 1995 году Tiger Electronics попробовала придать привычным LCD-играм совершенно новый облик. R-Zone HeadGear переносила красное изображение с картриджа на отражатель перед одним глазом игрока, а управление оставалось в руках. Это не было стереоскопической виртуальной реальностью, но необычная конструкция отражала интерес девяностых к новым способам погружения в игру. R-Zone осталась причудливым мостом между простыми электронными игрушками и мечтами о будущем игровых дисплеев.

### EN — A virtual world for one eye

In 1995, Tiger Electronics tried to give its familiar LCD games an entirely different form. The R-Zone HeadGear directed a red image from a cartridge towards a reflector in front of one eye, leaving the controls in the player's hands. It was not stereoscopic virtual reality, but the unusual construction captured the decade's fascination with new ways of entering a game. R-Zone sits somewhere between simple electronic toys and the ambitious dreams of future gaming displays.

## 21. Tiger Game.com — `gamecom`

### RU — Интернет до эпохи смартфонов

В 1997 году Tiger Electronics выпустила Game.com — попытку объединить портативную приставку и карманный органайзер. Сенсорный экран, два разъёма для картриджей и возможность подключения к интернету через дополнительный модем выглядели смело для своего времени. Знакомые игровые серии соседствовали с календарём и записной книжкой. Консоль не смогла стать серьёзным конкурентом Game Boy, но её сочетание игр, сенсорного управления и сетевых возможностей удивительно близко к идеям последующих мобильных устройств.

### EN — An internet before the smartphone

In 1997, Tiger Electronics released the Game.com, an attempt to combine a portable games console with a pocket organiser. A touchscreen, two cartridge slots and optional dial-up internet access were ambitious features for the time. Familiar game series shared the machine with a calendar and address book. The console never became a major rival to the Game Boy, yet its combination of games, touch input and online functions anticipated ideas that would later become familiar in mobile devices.

**Supplementary source references:**
- https://obsoletemedia.org/game-com/

## 22. Playdate — `playdate`

### RU — Против течения

Когда портативные приставки вновь стремились приблизиться к мощности домашних консолей, компания Panic выбрала другой путь. Вышедшая в 2022 году Playdate сочетала монохромный экран с необычной вращающейся ручкой и компактным корпусом. Первые игры распространялись сезонами, постепенно открывая владельцам новые эксперименты. Playdate предложила авторам не гонку за техническими характеристиками, а новые творческие ограничения. Она напомнила, что даже в зрелой игровой индустрии совершенно свежая идея может начаться с одной дополнительной ручки.

### EN — Against the current

As portable consoles increasingly pursued the power of their living-room counterparts, Panic chose another direction. Released in 2022, the Playdate paired a monochrome screen and a compact body with an unusual rotating crank. Its initial games arrived in a season, gradually introducing owners to new experiments. Rather than competing through specifications, Playdate offered creators a fresh set of constraints. It demonstrated that even in a mature gaming industry, an unfamiliar idea can begin with a single new control.

**Supplementary source references:**
- https://panic.com/blog/playdate/
- https://play.date/

## 23. VTech V.Smile Cyber Pocket — `vsmile`

### RU — Мультфильмы, которые учили играть

В 2000-х VTech развивала семейство V.Smile, соединяя видеоигры с обучением маленьких детей. Знакомые персонажи из мультфильмов превращали упражнения на счёт, чтение и логику в небольшие приключения. Cyber Pocket 2008 года перенесла эту идею с телевизора в портативный складной корпус, сохранив совместимость с картриджами семейства. Это была особая ветвь игровых устройств, где главной задачей разработчиков было не бросить игроку вызов, а помочь ему освоить что-то новое.

### EN — Cartoon worlds that teach through play

During the 2000s, VTech developed the V.Smile family around a marriage of video games and early childhood learning. Familiar cartoon characters turned exercises in counting, reading and reasoning into small adventures. The Cyber Pocket of 2008 brought that approach from the television into a folding handheld while retaining compatibility with the family's cartridges. It represents a distinct branch of games hardware in which the central design challenge was helping a young player discover and understand something new.

## 24. LeapFrog Leapster — `leapster`

### RU — Приставка, с которой взрослеют

В 2003 году LeapFrog представила Leapster — портативную игровую систему, построенную вокруг детского обучения. Сенсорный экран и стилус позволяли совместить рисование, письмо и привычные игровые действия, а сменные картриджи открывали новые приключения. Знакомые персонажи сопровождали ребёнка в заданиях по чтению, математике и другим предметам. Leapster показала, что образовательная электроника может быть не просто электронным учебником, а полноценной игровой платформой со своей аудиторией и собственной библиотекой.

### EN — A console to grow up with

In 2003, LeapFrog introduced the Leapster, a handheld gaming system built around children's learning. A touchscreen and stylus allowed drawing and writing to become part of play, while interchangeable cartridges opened up new adventures. Familiar characters guided young players through reading, mathematics and other subjects. Leapster demonstrated that educational electronics could be more than a digital textbook: it could become a distinct gaming platform with an audience, a catalogue and its own approach to game design.

**Supplementary source references:**
- https://www.sec.gov/Archives/edgar/data/1138951/000119312504018516/dex991.htm
- https://artsandculture.google.com/asset/electronic-game-leapster-leapfrog-enterprises-inc/xAHRlnuCZZmF2A?hl=en

## 25. Zeebo — `zeebo`

### RU — Игровая приставка для другого рынка

В 2009 году Zeebo, созданная при участии бразильской Tectoy и Qualcomm, попыталась сделать консольные игры доступнее на развивающихся рынках. Вместо дисков и дорогих физических копий она использовала встроенную сотовую связь для загрузки игр. В основе системы лежала знакомая по мобильным телефонам технология BREW. Проект оказался недолговечным, но оставил необычную библиотеку и свидетельство того, как мобильные технологии могли изменить не только карманный, но и домашний гейминг.

### EN — A console for a different market

In 2009, Zeebo, developed with the involvement of Brazil's Tectoy and Qualcomm, sought to make console gaming more accessible in emerging markets. Instead of discs and costly physical distribution, it used an integrated cellular connection to deliver games. The familiar mobile-phone technology BREW powered this unusual home system. The venture was short-lived, but it left a distinctive catalogue and a fascinating example of how mobile technology could reshape not only pocket games, but also the living-room console.

**Supplementary source references:**
- https://www.gamedeveloper.com/game-platforms/interview-making-plans-for-zeebo
- https://gamesbeat.com/zeebo-ships-game-consoles-to-stores-in-brazil/

## 26. MakeCode Arcade — `makecode`

### RU — Приставка начинается с собственного проекта

MakeCode Arcade предложила начинающим разработчикам путь от первых строк кода до настоящей карманной игры. В браузере можно собрать проект из блоков или написать его на TypeScript, а затем перенести на совместимое устройство, например Adafruit PyBadge. Игровой картридж здесь может выглядеть как обычная PNG-картинка, внутри которой спрятан проект. Эта экосистема особенно интересна тем, что граница между игроком и создателем игры оказывается удивительно тонкой.

### EN — A console begins with your own game

MakeCode Arcade offered beginners a path from their first lines of code to a game running on a real handheld. Projects could be assembled from visual blocks or written in TypeScript, then transferred to compatible hardware such as Adafruit's PyBadge. Even a game cartridge could take the form of an ordinary PNG image carrying its project inside. This ecosystem is particularly interesting because the distance between playing a game and becoming its creator is surprisingly small.

## 27. PewPew / Lite — `pewpew`

### RU — Шестьдесят четыре точки для воображения

PewPew — семейство маленьких устройств, созданных для знакомства с программированием и электроникой. Вместо привычного дисплея PewPew Lite использует матрицу из шестидесяти четырёх светодиодов. В таких условиях разработчику приходится переосмысливать даже простейшие игровые идеи: персонаж, препятствие или цель могут занимать одну светящуюся точку. Здесь ограничения становятся частью замысла. PewPew напоминает, что научиться создавать игры можно и без сложного железа, если устройство оставляет достаточно пространства для воображения.

### EN — Sixty-four points of imagination

PewPew is a family of small devices designed to introduce people to programming and electronics. Instead of a conventional display, the PewPew Lite uses a matrix of just sixty-four LEDs. Those constraints invite developers to reconsider even the simplest game ideas: a character, obstacle or objective might occupy a single point of light. The limitations become part of the design itself. PewPew demonstrates that learning to create games does not require complex hardware, only room to imagine.

**Supplementary source references:**
- https://certification.oshwa.org/ch000013.html

## 28. PicoPad / picogame — `picopad`

### RU — Игровая мастерская на микроконтроллере

PicoPad появился в Чехии в 2023 году как ещё один пример того, что портативку можно создать вокруг недорогого микроконтроллера. Цветной дисплей и обычные игровые кнопки превращают плату на RP2040 в небольшую площадку для экспериментов. Библиотека picogame позволяет писать игры на Python и переносить их на устройство вместе с графикой. В таких проектах важен не только готовый каталог: сама возможность понять, изменить и дополнить программу становится частью удовольствия.

### EN — A game workshop on a microcontroller

PicoPad appeared in the Czech Republic in 2023, another example of how an inexpensive microcontroller can become the heart of a gaming handheld. A colour screen and familiar buttons turn its RP2040 board into a compact place for experimentation. The picogame library lets creators write Python games and transfer them to the device together with their artwork. In projects like this, the pleasure lies not only in the finished games, but also in understanding and changing them.


---

# Appendix A — Historical narratives for the remaining roadmap / Истории оставшихся платформ

**Scope review:** 2026-11-30, after the native Siemens CX70 integration. The current 61-shelf catalogue is not the same as the candidate roadmap. Below are 32 additional authored EN/RU pairs: one replacement for the already integrated Siemens shelf and 31 future or conditional exhibit profiles. Together with the 28 preceding pairs, this manuscript contains 60 pairs. These numbers count manuscript entries, **not supported platform shelves**.

Read [roadmap #44](https://github.com/EriArk/JavaEmulator/issues/44), [platform issue index](../../docs/PLATFORM_ISSUES.md) and the individual candidate issues, including #112–129 and #139. The newer issues contain candidates not yet incorporated into the old index.

## Integration and scope rules for this appendix

- **existing:** transfer the replacement copy into the current card as part of the editorial correction.
- **planned:** use the ready-authored text only when that platform is actually integrated and meets its existing acceptance gates.
- **planned-profile:** separate historical narratives are provided for distinct generations/runtime profiles; the eventual shelf grouping must follow the established product decision, not this manuscript. If one shelf covers both profiles, choose the appropriate narrative for the representative device, or ask the maintainer which to display. Do not create additional shelves for copy alone.
- **scope-review / scope-review-profile:** historical drafts are ready in case the maintainer approves the candidate. They do not change the roadmap's eligibility decision. GameTank and Tiny Arcade have unusual form factors; WonderSwan remains scope-review only; GCW Zero and Pyra require a verified distinctive library; Casio is a feasibility candidate.
- **provisional:** evidence is incomplete. The language is deliberately restrained. Resolve vendor/handset identity and original package evidence before treating the record as finalized.
- Proposed IDs below are editorial identifiers only unless already present in the app. Preserve actual stable IDs when the engine has selected them. Representative hardware notes are not final metadata; do not fabricate artwork, year, maker, country or device-specific facts when the sources do not establish them.
- The EN and RU narrative pairs are ready to use without creative rewriting; translate faithfully into the other six locales at integration. Preserve existing sources and corroborate new claims with the supplied references. Some references are preservation/community leads or issue records rather than primary historical documentation; an independent audit remains an explicit requirement, especially for rare Chinese platforms.
- No placeholder Android shelves, fake support claims, forced new runtime work, or changes to the 32 original texts are authorized by this appendix. Do not count future candidates in the live catalogue validator or public release descriptions.
- Palm webOS native PDK (#69/#115) and Tizen native TPK (#76) are further compatibility paths for existing historical ecosystems, not automatically new exhibits. The same rule applies to J-SKY's later Vodafone/SoftBank editions, Asha/S40, Psion variants, Cybiko, Newton/eMate, Game.com Pocket Pro, Leapster 2 and other device revisions already represented by an existing family card. Do not duplicate a historical platform merely because it has several backends. The optional companion text in Appendix B may be used if the maintainer explicitly approves a separate exhibit.
- Iava (.IAV), possible UMI (.JRA), WGE, TMC and the spelling “yumi” are identification leads, not established platforms with reliable historical profiles. See Appendix C. Do not assign made-up dates, vendors or device art.
- Explicitly excluded platforms stay excluded (Pokémon Mini, PocketStation, Dreamcast VMU, Neo Geo Pocket/Color, Atari Lynx; no generic JXD, HarmonyOS or mainstream console shelves). Uncommitted examples in older roadmap discussion (TI calculators, Casio Pocket Viewer, Sharp Zaurus) are not accepted tasks; this document follows the concrete tracked candidates, including #118 Casio graphing calculators.

## Appendix inventory

| Editorial ID | Platform | Issue | Status |
| --- | --- | --- | --- |
| `pmb887x` | Siemens / BenQ-Siemens / LG PMB887x | [#81](https://github.com/EriArk/JavaEmulator/issues/81) | existing |
| `mrp` | Mythroad / Sky-Mobi MRP | [#59](https://github.com/EriArk/JavaEmulator/issues/59) | planned |
| `exen` | In-Fusio ExEn | [#60](https://github.com/EriArk/JavaEmulator/issues/60) | planned |
| `bb10` | BlackBerry 10 | [#71](https://github.com/EriArk/JavaEmulator/issues/71) | planned |
| `bada` | Samsung bada | [#75](https://github.com/EriArk/JavaEmulator/issues/75) | planned |
| `wp7` | Windows Phone 7 | [#77](https://github.com/EriArk/JavaEmulator/issues/77) | planned-profile |
| `wp8` | Windows Phone 8 | [#77](https://github.com/EriArk/JavaEmulator/issues/77) | planned-profile |
| `maemo` | Maemo | [#78](https://github.com/EriArk/JavaEmulator/issues/78) | planned-profile |
| `meego` | MeeGo Harmattan | [#78](https://github.com/EriArk/JavaEmulator/issues/78) | planned-profile |
| `sailfish` | Sailfish OS | [#79](https://github.com/EriArk/JavaEmulator/issues/79) | planned |
| `danger` | Danger Hiptop / T-Mobile Sidekick | [#80](https://github.com/EriArk/JavaEmulator/issues/80) | planned |
| `geos-communicator` | Nokia 9000 / 9110 Communicator GEOS | [#103](https://github.com/EriArk/JavaEmulator/issues/103) | planned |
| `p2k` | Motorola P2K / ElfPack | [#105](https://github.com/EriArk/JavaEmulator/issues/105) | planned |
| `motoezx` | Motorola MotoEZX | [#117](https://github.com/EriArk/JavaEmulator/issues/117) | planned-profile |
| `motomagx` | Motorola MotoMAGX | [#117](https://github.com/EriArk/JavaEmulator/issues/117) | planned-profile |
| `picosystem` | Pimoroni PicoSystem | [#112](https://github.com/EriArk/JavaEmulator/issues/112) | planned |
| `gamebuino-meta` | Gamebuino META | [#113](https://github.com/EriArk/JavaEmulator/issues/113) | planned |
| `tiny-arcade` | TinyCircuits Tiny Arcade | [#113](https://github.com/EriArk/JavaEmulator/issues/113) | scope-review |
| `casio-fx9860g` | Casio fx-9860G family | [#118](https://github.com/EriArk/JavaEmulator/issues/118) | scope-review-profile |
| `casio-prizm` | Casio Prizm / fx-CG family | [#118](https://github.com/EriArk/JavaEmulator/issues/118) | scope-review-profile |
| `psm` | PlayStation Mobile | [#119](https://github.com/EriArk/JavaEmulator/issues/119) | planned |
| `ipod-clickwheel` | iPod Click Wheel | [#120](https://github.com/EriArk/JavaEmulator/issues/120) | planned |
| `zune-hd` | Microsoft Zune HD | [#121](https://github.com/EriArk/JavaEmulator/issues/121) | planned |
| `coolbar` | Coolbar / CBE | [#122](https://github.com/EriArk/JavaEmulator/issues/122) | planned |
| `zmaee` | ZMAEE / 掌盟 | [#123](https://github.com/EriArk/JavaEmulator/issues/123) | provisional |
| `snowfish` | SnowFish / STEP / 雪鲤鱼 | [#124](https://github.com/EriArk/JavaEmulator/issues/124) | planned |
| `gcw-zero` | GCW Zero / OpenDingux | [#125](https://github.com/EriArk/JavaEmulator/issues/125) | scope-review |
| `pandora` | OpenPandora | [#126](https://github.com/EriArk/JavaEmulator/issues/126) | planned |
| `pyra` | DragonBox Pyra | [#126](https://github.com/EriArk/JavaEmulator/issues/126) | scope-review |
| `gametank` | GameTank | [#129](https://github.com/EriArk/JavaEmulator/issues/129) | scope-review |
| `wonderswan` | Bandai WonderSwan | [#96](https://github.com/EriArk/JavaEmulator/issues/96) | scope-review |
| `adobe-flash` | Adobe Flash (browser games) | [#139](https://github.com/EriArk/JavaEmulator/issues/139) | planned |

## 29. Siemens / BenQ-Siemens / LG PMB887x — `pmb887x`

**Editorial scope:** existing · [#81](https://github.com/EriArk/JavaEmulator/issues/81).  
**Representative hardware note (not display copy):** Siemens S65 (2004); distinguish representative artwork from CX70 and other boards.

### RU — Когда игры жили в прошивке

В начале 2000-х Siemens стремилась сделать обычный мобильный телефон небольшим мультимедийным устройством. Цветные экраны, полифония и появление трёхмерной графики постепенно меняли представление о том, во что можно играть на кнопочном аппарате. Помимо загружаемых Java-игр, отдельные модели имели развлечения, встроенные в собственное программное обеспечение телефона. Поэтому история Siemens и родственных аппаратных платформ сохранилась не только в архивах игр, но и в самих прошивках.

### EN — When games lived in the firmware

In the early 2000s, Siemens sought to make the ordinary mobile phone a small multimedia device. Colour displays, polyphonic sound and emerging three-dimensional graphics were changing expectations of what could be played on a handset with physical keys. Alongside downloadable Java games, some models offered entertainment embedded in the phone's own software. The history of Siemens and related hardware platforms therefore survives not only in game archives, but also in the original handset firmware.

**Historical references / verification leads:**
- https://github.com/siemens-mobile-hacks/pmb887x-emu
- https://mobile.softpedia.com/phones/Siemens/Siemens-CX70.shtml

## 30. Mythroad / Sky-Mobi MRP — `mrp`

**Editorial scope:** planned · [#59](https://github.com/EriArk/JavaEmulator/issues/59).  
**Representative hardware note (not display copy):** K-Touch E329 as representative only; verify exact MRP profile.

### RU — Магазин приложений для миллиона разных телефонов

Пока мир привыкал к смартфонам, китайская Sky-Mobi развивала собственную экосистему приложений для недорогих кнопочных телефонов. Платформа Mythroad и сервис Maopao позволяли распространять игры и программы среди владельцев аппаратов разных производителей. Для миллионов пользователей мобильные развлечения вовсе не начинались с Android или iPhone. Сохранившиеся MRP-пакеты открывают малоизвестную за пределами Китая историю цифровой дистрибуции, выросшей вокруг доступного и очень разнообразного железа.

### EN — An app store for a world of different phones

While the world was getting used to smartphones, China's Sky-Mobi developed an application ecosystem for affordable feature phones. Its MRP platform and Maopao service brought games and other software to handsets made by many manufacturers. For a vast audience, mobile entertainment did not begin with Android or the iPhone. Surviving MRP packages reveal a chapter of digital distribution that grew around inexpensive, varied hardware and remains little known beyond its original market.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1500252/000095012311028529/h04940exv99w1.htm
- https://www.sec.gov/Archives/edgar/data/1500252/000095012311007604/h04820exv99w1.htm

## 31. In-Fusio ExEn — `exen`

**Editorial scope:** planned · [#60](https://github.com/EriArk/JavaEmulator/issues/60).  
**Representative hardware note (not display copy):** Sagem myX-6 sticker; verify supported edition before assigning model metadata.

### RU — Французский путь к карманной аркаде

На рубеже тысячелетий французская In-Fusio предложила операторам ExEn — среду, специально созданную для мобильных игр. Владельцы совместимых телефонов могли загружать новые развлечения, уровни и персонажей, а затем играть без постоянного соединения с сетью. Для эпохи маленьких экранов и медленного мобильного интернета это была смелая идея. ExEn существовала рядом с Java и другими телефонными платформами, оставив самостоятельный каталог игр, многие из которых сегодня непросто даже отыскать.

### EN — A French route to the pocket arcade

Around the turn of the millennium, French company In-Fusio introduced ExEn, an environment designed specifically for mobile games. Owners of compatible phones could download entertainment, levels and characters, then play locally without keeping a network connection open. It was an ambitious idea in an age of small displays and slow mobile internet. ExEn flourished alongside Java and other handset platforms, leaving a catalogue of distinctive game editions, many of which are now difficult even to locate.

**Historical references / verification leads:**
- https://www.channelweb.co.uk/news/1888189/phones-mobile-games-consoles
- https://www.lightreading.com/business-management/panasonic-plays-with-in-fusio
- https://wakkatobakka.github.io/exen-game-archive/

## 32. BlackBerry 10 — `bb10`

**Editorial scope:** planned · [#71](https://github.com/EriArk/JavaEmulator/issues/71).  
**Representative hardware note (not display copy):** BlackBerry Z10 (2013); distinct from classic COD/Java.

### RU — Новая жизнь под старым именем

В 2013 году BlackBerry попыталась заново изобрести собственный смартфон. Вместо привычной Java-системы появилась BlackBerry 10 на основе QNX, а Z10 сделал ставку на сенсорный экран и жесты. Разработчикам предложили новую нативную среду, рядом с которой существовал слой совместимости с Android-приложениями. Прежний мир COD-игр и новое поколение программ оказались двумя разными эпохами под одним брендом. BlackBerry 10 стала одной из последних крупных попыток изменить сложившийся порядок рынка смартфонов.

### EN — A new life under an old name

In 2013, BlackBerry attempted to reinvent its smartphone. The familiar Java-based system gave way to BlackBerry 10, built on QNX, while the Z10 embraced touch and gesture navigation. Developers received a new native environment alongside a compatibility layer for Android applications. The old world of COD games and the new generation of software were two distinct eras under the same brand. BlackBerry 10 became one of the final major attempts to challenge the established smartphone market.

**Historical references / verification leads:**
- https://github.com/EriArk/JavaEmulator/issues/71

## 33. Samsung bada — `bada`

**Editorial scope:** planned · [#75](https://github.com/EriArk/JavaEmulator/issues/75).  
**Representative hardware note (not display copy):** Samsung Wave S8500 (2010).

### RU — Волна, которая могла стать океаном

В 2010 году Samsung представила Wave — первый смартфон на собственной системе bada. Название платформы означало «океан», а её замысел заключался в том, чтобы предложить возможности смартфона широкой аудитории. Яркий Super AMOLED и магазин Samsung Apps открывали дорогу нативным играм и приложениям. У bada было несколько поколений телефонов, но долгосрочное будущее компании оказалось связано с другими системами. Сохранившиеся игры Wave рассказывают о смартфоне, который мог пойти совершенно иным путём.

### EN — A wave that might have become an ocean

In 2010, Samsung introduced the Wave, the first smartphone running its own bada platform. The name means ocean, and the ambition was to bring smartphone capabilities to a broad audience. A vivid Super AMOLED display and Samsung Apps provided a stage for native games and other software. Several Wave handsets followed, but Samsung's future became associated with other operating systems. Surviving bada games belong to an alternative chapter in the evolution of the smartphone.

**Historical references / verification leads:**
- https://www.samsungmobilepress.com/articles/samsung-delivers-brilliant-new-smart-phone-experience-with-launch-of-samsung-wave
- https://www.samsungmobilepress.com/articles/new-samsung-wave-family-smartphones-make-social-networking-and-apps-easy

## 34. Windows Phone 7 — `wp7`

**Editorial scope:** planned-profile · [#77](https://github.com/EriArk/JavaEmulator/issues/77).  
**Representative hardware note (not display copy):** Nokia Lumia 800 (2011); software generation began in 2010. Separate editorial profile if separate shelf is approved.

### RU — Xbox в кармане

В 2010 году Microsoft отказалась от привычного облика Windows Mobile и представила Windows Phone 7 с живыми плитками и новой программной платформой. Одним из её отличий стала связь с Xbox Live: достижения, аватары и знакомые игровые серии теперь могли сопровождать владельца телефона. Среда XNA привлекала разработчиков, уже знакомых с игровыми инструментами Microsoft. Для мобильной индустрии это был любопытный эксперимент: построить смартфон вокруг связанной игровой культуры, а не только вокруг магазина приложений.

### EN — Xbox in a pocket

In 2010, Microsoft left the familiar Windows Mobile design behind and introduced Windows Phone 7, with live tiles and a new software platform. One distinctive feature was its connection to Xbox Live: achievements, avatars and familiar game series could accompany their owners beyond the living room. XNA also appealed to developers familiar with Microsoft's game tools. It was an unusual experiment in building a smartphone around a connected gaming culture rather than merely an application store.

**Historical references / verification leads:**
- https://news.microsoft.com/source/2010/08/16/with-xbox-live-and-a-blockbuster-title-lineup-windows-phone-7-marks-a-new-era-in-mobile-gaming/

## 35. Windows Phone 8 — `wp8`

**Editorial scope:** planned-profile · [#77](https://github.com/EriArk/JavaEmulator/issues/77).  
**Representative hardware note (not display copy):** Nokia Lumia 920 (2012); do not assume WP7 and WP8 require two visible shelves.

### RU — Телефон с родословной настольной Windows

В 2012 году Windows Phone получила новую основу, связанную с ядром настольной Windows. Восьмое поколение платформы расширило возможности разработчиков, в том числе за счёт нативного кода и Direct3D. Такие смартфоны, как Lumia 920, представляли собой уже совсем другой технический мир, хотя сохранили узнаваемые живые плитки. Игровой каталог продолжал расти, но соперничество с Android и iOS оказалось трудным. Windows Phone 8 сохранила след попытки Microsoft соединить карманные игры с большой экосистемой Windows.

### EN — A phone with desktop Windows in its ancestry

In 2012, Windows Phone acquired a new foundation related to the kernel used by desktop Windows. The eighth generation expanded developers' options with native code and Direct3D support. Smartphones such as the Lumia 920 represented a rather different technical world, despite retaining the familiar live tiles. Its game catalogue grew, but competing with Android and iOS proved difficult. Windows Phone 8 preserves an attempt to connect pocket gaming with the much larger Windows software ecosystem.

**Historical references / verification leads:**
- https://github.com/EriArk/JavaEmulator/issues/77

## 36. Maemo — `maemo`

**Editorial scope:** planned-profile · [#78](https://github.com/EriArk/JavaEmulator/issues/78).  
**Representative hardware note (not display copy):** Nokia N900 (2009); distinct Maemo 5 profile.

### RU — Карманный Linux, который ещё умел звонить

В 2009 году Nokia выпустила N900, продолжив линию интернет-планшетов Maemo. Вместо привычной телефонной системы пользователь получил карманный Linux-компьютер с выдвижной клавиатурой и возможностью устанавливать программы, созданные сообществом. Для любителей игр особенно интересны нативные проекты, порты и эксперименты с открытым программным обеспечением. N900 занимала промежуточное положение между смартфоном и миниатюрным компьютером — устройством, которое владельцы могли не только использовать, но и самостоятельно переделывать.

### EN — A pocket Linux computer that could make calls

In 2009, Nokia released the N900, extending the Maemo internet tablet lineage into a cellular device. Instead of a conventional phone operating system, owners received a pocket Linux computer with a sliding keyboard and access to community-developed applications. Native games, ports and experiments with open software were especially interesting parts of its culture. The N900 occupied a space between smartphone and miniature computer: a machine its owners could not only use, but also actively change.

**Historical references / verification leads:**
- https://sailfishos.org/info/
- https://github.com/EriArk/JavaEmulator/issues/78

## 37. MeeGo Harmattan — `meego`

**Editorial scope:** planned-profile · [#78](https://github.com/EriArk/JavaEmulator/issues/78).  
**Representative hardware note (not display copy):** Nokia N9 (2011); distinguish Harmattan from generic MeeGo.

### RU — Смартфон, который остался альтернативой

Nokia N9 вышла в 2011 году с необычным для своего времени интерфейсом: привычную кнопку возврата домой заменили жесты от краёв экрана. Внутри работала Linux-система MeeGo Harmattan, а инструменты Qt позволяли создавать собственные приложения и игры. Nokia уже выбрала другое направление развития, поэтому N9 не стала началом большого семейства. Её программное наследие особенно интересно именно этим: оно показывает, каким мог стать смартфон Nokia, если бы компания продолжила собственный путь.

### EN — The smartphone that remained an alternative

Nokia's N9 arrived in 2011 with an interface unusual for its time, replacing the familiar home button with gestures from the edges of the display. Inside was the Linux-based MeeGo Harmattan environment, where Qt tools provided a path to native applications and games. Nokia had already chosen another strategic direction, so the N9 never became the start of a large family. Its surviving software offers a glimpse of the smartphone future Nokia might have pursued.

**Historical references / verification leads:**
- https://sailfishos.org/info/
- https://github.com/EriArk/JavaEmulator/issues/78

## 38. Sailfish OS — `sailfish`

**Editorial scope:** planned · [#79](https://github.com/EriArk/JavaEmulator/issues/79).  
**Representative hardware note (not display copy):** Jolla Phone (2013); native games, not Android APKs.

### RU — Парус, поднятый после кораблекрушения

Когда Nokia свернула развитие MeeGo, часть команды решила не оставлять идею независимой мобильной системы. Так появилась финская Jolla, выпустившая первый смартфон с Sailfish OS в 2013 году. Жестовый интерфейс, Linux и инструменты Qt продолжили традицию, начатую ещё в Maemo. Наряду с совместимостью с Android вокруг Sailfish развивалась собственная культура нативных приложений. Она стала примером того, как мобильная экосистема может жить благодаря небольшому сообществу, даже не соревнуясь с крупнейшими магазинами мира.

### EN — A sail raised after the storm

When Nokia stepped away from MeeGo, some of its developers decided not to abandon the idea of an independent mobile operating system. Finland's Jolla emerged from that decision and released its first Sailfish phone in 2013. Gestures, Linux and Qt tools continued a tradition that reached back to Maemo. Alongside Android application compatibility, Sailfish developed its own native software culture. It illustrates how a mobile ecosystem can endure through a dedicated community without matching the world's largest app stores.

**Historical references / verification leads:**
- https://sailfishos.org/info/
- https://blog.jolla.com/happy-birthday-jolla-phone/

## 39. Danger Hiptop / T-Mobile Sidekick — `danger`

**Editorial scope:** planned · [#80](https://github.com/EriArk/JavaEmulator/issues/80).  
**Representative hardware note (not display copy):** T-Mobile Sidekick II (2004); Hiptop family began in 2002.

### RU — Сообщения, игры и экран, который поворачивался

В 2002 году Danger предложила Hiptop — устройство, которое сделало постоянное общение частью мобильной жизни задолго до современной эпохи смартфонов. Под поворотным экраном скрывалась клавиатура, а программы и сервисы были тесно связаны с инфраструктурой компании. В каталоге приложений нашлось место и играм. Sidekick особенно запомнился своей необычной формой и молодёжной культурой. Зависимость от давно изменившихся сетевых сервисов делает его программное наследие одной из непростых задач цифрового сохранения.

### EN — Messages, games and a swivelling screen

In 2002, Danger introduced the Hiptop, a device that made continuous mobile communication part of everyday life long before the modern smartphone era. A swivelling display concealed a keyboard, while software and services were closely connected to Danger's infrastructure. Its application catalogue also made room for games. The Sidekick became memorable for its unusual shape and its place in youth culture. Dependence on services that have since changed makes its software heritage an especially interesting preservation challenge.

**Historical references / verification leads:**
- https://github.com/EriArk/JavaEmulator/issues/80

## 40. Nokia 9000 / 9110 Communicator GEOS — `geos-communicator`

**Editorial scope:** planned · [#103](https://github.com/EriArk/JavaEmulator/issues/103).  
**Representative hardware note (not display copy):** Nokia 9000 Communicator (1996), 9110 as related hardware.

### RU — Телефон, раскрывавшийся в компьютер

В 1996 году Nokia представила Communicator 9000. В закрытом состоянии он выглядел как большой телефон, но стоило раскрыть корпус — появлялись широкий экран и полноценная клавиатура. Внутри работала PEN/GEOS, позволявшая использовать почту, факс, документы и дополнительные программы. Небольшая библиотека нативных игр существовала рядом с деловыми инструментами. Эти аппараты напоминают, что объединение компьютера, телефона и развлечений началось ещё до Symbian, сенсорных экранов и привычного понятия смартфона.

### EN — A phone that opened into a computer

In 1996, Nokia introduced the Communicator 9000. Closed, it resembled a rather large telephone; opened, it revealed a wide display and full keyboard. PEN/GEOS powered email, fax, documents and installable software. A small library of native games existed alongside its business tools. These unusual devices remind us that the convergence of computing, communication and pocket entertainment began well before Symbian, touchscreen interfaces and the familiar modern idea of what a smartphone should look like.

**Historical references / verification leads:**
- https://collection.sciencemuseumgroup.org.uk/objects/co8439032/nokia-9000-communicator-mobile-phone
- https://ithistory.org/hardware/nokia-9000-communicator
- https://www.mgroeber.de/nokia.html

## 41. Motorola P2K / ElfPack — `p2k`

**Editorial scope:** planned · [#105](https://github.com/EriArk/JavaEmulator/issues/105).  
**Representative hardware note (not display copy):** Motorola ROKR E1 (2005); native ELF community, not iTunes or Java games.

### RU — Телефон, который переписали энтузиасты

В середине 2000-х кнопочные Motorola были узнаваемой частью мобильной культуры. Однако для сообщества любителей модификаций их ценность заключалась не только в заводском программном обеспечении. Эксперименты с прошивками семейства P2K привели к появлению ElfPack и возможности запускать нативные программы. Среди утилит, технических демонстраций и модификаций возникли собственные игры. Сохранившиеся ELF-проекты показывают, как закрытый массовый телефон мог неожиданно стать площадкой для независимой разработки.

### EN — The phone enthusiasts rewrote

In the mid-2000s, Motorola feature phones were a familiar part of mobile culture. For modification enthusiasts, however, their appeal extended beyond the original factory software. Experiments with the P2K firmware family led to ElfPack and the ability to run native programs. Games appeared alongside utilities, technical demonstrations and modifications. Surviving ELF projects show how an ordinary, tightly controlled consumer phone could unexpectedly become a playground for independent software development long after its designers had finished with it.

**Historical references / verification leads:**
- https://github.com/EXL/P2kElfs
- https://github.com/MotoFanRu/P2K-ELF-SDK

## 42. Motorola MotoEZX — `motoezx`

**Editorial scope:** planned-profile · [#117](https://github.com/EriArk/JavaEmulator/issues/117).  
**Representative hardware note (not display copy):** Motorola A780 or E680; select verified representative model.

### RU — Linux под крышкой телефона

Ещё до распространения Android Motorola экспериментировала с телефонами на Linux. Аппараты семейства EZX, среди которых были A780 и E680, сочетали мобильную связь, сенсорное управление и программную среду, неожиданно близкую любителям обычных компьютеров. Вокруг этих телефонов сложилось сообщество, распространявшее нативные приложения и игры, включая проекты на SDL. EZX сохранила особую страницу истории, в которой Linux-телефон был не привычным смартфоном, а своеобразным карманным компьютером для экспериментов.

### EN — Linux beneath the phone's shell

Before Android became widespread, Motorola was already experimenting with Linux phones. Devices from the EZX family, including the A780 and E680, combined cellular communication, touch interaction and an environment surprisingly familiar to computer enthusiasts. A community grew around these handsets, distributing native applications and games, including SDL-based projects. EZX belongs to an unusual chapter of mobile history, when a Linux phone was less a familiar modern smartphone than a miniature computer inviting experimentation.

**Historical references / verification leads:**
- https://www.linux-magazin.de/ausgaben/2006/08/smart-zusammenmixen/
- https://github.com/EriArk/JavaEmulator/issues/117

## 43. Motorola MotoMAGX — `motomagx`

**Editorial scope:** planned-profile · [#117](https://github.com/EriArk/JavaEmulator/issues/117).  
**Representative hardware note (not display copy):** Motorola Z6 or ZN5; native MAGX profile separate from EZX.

### RU — Вторая жизнь Linux-телефона Motorola

В конце 2000-х Motorola продолжила эксперименты с мобильным Linux в семействе MotoMAGX. В отличие от ранних сенсорных аппаратов EZX, многие телефоны нового поколения сохранили облик привычной кнопочной модели. Энтузиасты исследовали возможности системы, создавали пакеты нативных программ и переносили игры. За внешней простотой телефонов скрывался целый мир независимого программного обеспечения. MotoMAGX интересна не как ещё один Java-телефон, а как наследница необычной традиции открывать возможности закрытого потребительского устройства.

### EN — Motorola's Linux phone finds a second life

In the late 2000s, Motorola continued its mobile Linux experiments with the MotoMAGX family. Unlike the earlier touch-oriented EZX devices, several of the newer handsets retained the appearance of conventional keypad phones. Enthusiasts explored the system, packaged native software and brought games to it. Behind the familiar exterior was a surprising world of independent development. MotoMAGX is interesting not simply as another Java phone, but as a continuation of the tradition of unlocking possibilities in a closed consumer device.

**Historical references / verification leads:**
- https://forum.motofan.ru/index.php?showtopic=170514
- https://motoezx.at.ua/
- https://github.com/EriArk/JavaEmulator/issues/117

## 44. Pimoroni PicoSystem — `picosystem`

**Editorial scope:** planned · [#112](https://github.com/EriArk/JavaEmulator/issues/112).  
**Representative hardware note (not display copy):** Pimoroni PicoSystem (RP2040); verify commercial year and art.

### RU — Маленькая консоль из большой идеи Raspberry Pi

Появление недорогого микроконтроллера RP2040 вдохновило множество необычных электронных проектов. Британская Pimoroni превратила его в PicoSystem — компактную игровую портативку, рассчитанную на собственные программы и эксперименты разработчиков. Цветной квадратный экран и простое управление задают условия, в которых особенно заметна изобретательность автора игры. PicoSystem принадлежит к современной культуре маленьких независимых приставок: здесь устройство интересно не только тем, во что на нём можно играть, но и тем, что можно создать самостоятельно.

### EN — A little console from a big Raspberry Pi idea

The arrival of the inexpensive RP2040 microcontroller inspired a variety of unusual electronics projects. Britain's Pimoroni turned it into PicoSystem, a compact gaming handheld intended for original programs and developers' experiments. A square colour display and simple controls create constraints that make a game's design especially visible. PicoSystem belongs to the modern culture of small independent consoles, where a device is interesting not only for the games it plays, but for what its owners can create themselves.

**Historical references / verification leads:**
- https://github.com/Daft-Freak/DERP
- https://github.com/EriArk/JavaEmulator/issues/112

## 45. Gamebuino META — `gamebuino-meta`

**Editorial scope:** planned · [#113](https://github.com/EriArk/JavaEmulator/issues/113).  
**Representative hardware note (not display copy):** Gamebuino META; separate from Classic, verify metadata.

### RU — Когда учебная приставка обрела цвет

После успеха монохромной Gamebuino Classic французский проект получил новое воплощение — Gamebuino META. Цветной экран, обновлённое железо и световые эффекты расширили пространство для творчества, но главная идея осталась прежней: человек должен иметь возможность сам написать игру для своей приставки. Библиотека и открытые инструменты сделали освоение программирования частью игровой культуры. META показывает, как маленькая образовательная консоль может развиваться вместе со своим сообществом, не превращаясь в уменьшенную копию больших игровых систем.

### EN — When a learning console gained colour

After the monochrome Gamebuino Classic, the French project took a new form with Gamebuino META. A colour display, updated hardware and lighting effects expanded the space for creative experiments, while the central idea remained intact: owners should be able to write games for their own console. Libraries and open development tools made programming part of the play culture. META shows how a small educational handheld can evolve with its community without becoming a miniature imitation of mainstream games hardware.

**Historical references / verification leads:**
- https://gamebuino.com/
- https://github.com/EriArk/JavaEmulator/issues/113

## 46. TinyCircuits Tiny Arcade — `tiny-arcade`

**Editorial scope:** scope-review · [#113](https://github.com/EriArk/JavaEmulator/issues/113).  
**Representative hardware note (not display copy):** Tiny Arcade; tabletop/keychain-size cabinet form, not an ordinary handheld.

### RU — Аркадный зал размером с игрушку

TinyCircuits переосмыслила знакомый силуэт аркадного автомата, уменьшив его до устройства, которое можно поставить на ладонь. Tiny Arcade сохранила характерный корпус, миниатюрный джойстик и экран, но внутри скрывалась программируемая электронная платформа. Независимые авторы создавали для неё собственные игры и делились проектами. Это любопытное возвращение к истории аркад: вместо попытки воспроизвести каждый знаменитый автомат маленький аппарат предлагает придумать новые игры для самого крошечного игрового зала.

### EN — An arcade hall the size of a toy

TinyCircuits reimagined the familiar silhouette of an arcade cabinet as something small enough to sit in a person's palm. Tiny Arcade retained the characteristic cabinet, tiny joystick and display, but concealed a programmable electronics platform inside. Independent creators could make games for it and share their projects. It is an unusual return to arcade history: rather than simply reproducing every famous machine, this miniature cabinet invites people to invent new games for the smallest of arcade halls.

**Historical references / verification leads:**
- https://learn.tinycircuits.com/Kits/Tiny-Arcade-All-Games/
- https://github.com/EriArk/JavaEmulator/issues/113

## 47. Casio fx-9860G family — `casio-fx9860g`

**Editorial scope:** scope-review-profile · [#118](https://github.com/EriArk/JavaEmulator/issues/118).  
**Representative hardware note (not display copy):** Monochrome fx-9860G family; separate metadata if accepted.

### RU — Игры между формулами

Графические калькуляторы Casio предназначались для учёбы и сложных вычислений, но возможность устанавливать дополнительные программы открыла неожиданную сторону этих устройств. На монохромных экранах семейства fx-9860G независимые разработчики создавали аркады, головоломки и технические эксперименты. Маленькая память и непривычная клавиатура заставляли искать особые игровые решения. Так рядом с математическими инструментами выросла собственная культура программирования, в которой даже калькулятор мог стать полноценной карманной игровой машиной.

### EN — Games between the equations

Casio's graphing calculators were designed for education and complex calculations, but installable programs revealed another side of these devices. On the monochrome screens of the fx-9860G family, independent developers created action games, puzzles and technical experiments. Modest memory and an unconventional keyboard encouraged inventive approaches to game design. A distinctive programming culture grew alongside the mathematical tools, demonstrating how even a calculator could become a pocket gaming machine with a library of its own.

**Historical references / verification leads:**
- https://github.com/joserodpt/emuCasioCalc
- https://github.com/EriArk/JavaEmulator/issues/118

## 48. Casio Prizm / fx-CG family — `casio-prizm`

**Editorial scope:** scope-review-profile · [#118](https://github.com/EriArk/JavaEmulator/issues/118).  
**Representative hardware note (not display copy):** fx-CG10/20 or fx-CG50; verify representative model and year separately.

### RU — Цвет по ту сторону школьной парты

С появлением цветных графических калькуляторов Casio семейства Prizm привычный мир функций и графиков получил новое измерение. Энтузиасты быстро увидели в этом возможность создавать более выразительные игры: цвет позволял различать персонажей, окружение и эффекты без увеличения физического размера устройства. Собственные нативные дополнения стали частью культуры программирования калькуляторов. Эта маленькая игровая сцена интересна тем, что выросла не вокруг коммерческой приставки, а вокруг инструмента, созданного прежде всего для изучения математики.

### EN — Colour on the other side of the school desk

With Casio's colour graphing calculators of the Prizm family, the familiar world of functions and graphs gained another dimension. Enthusiasts saw an opportunity to make more expressive games: colour could distinguish characters, environments and effects without enlarging the device itself. Native add-ins became part of the calculator programming culture. This small gaming scene is particularly interesting because it grew not around a commercial games console, but around an instrument designed primarily for learning mathematics.

**Historical references / verification leads:**
- https://github.com/joserodpt/emuCasioCalc
- https://github.com/hexbinoct/casio-cg50
- https://github.com/EriArk/JavaEmulator/issues/118

## 49. PlayStation Mobile — `psm`

**Editorial scope:** planned · [#119](https://github.com/EriArk/JavaEmulator/issues/119).  
**Representative hardware note (not display copy):** Software platform, representative certified Android handset or PS Vita; no implication of Vita-native emulation.

### RU — PlayStation за пределами приставки

В начале 2010-х Sony попыталась сделать PlayStation не только названием игровых консолей, но и мобильной программной платформой. PlayStation Mobile позволяла выпускать игры для совместимых Android-устройств и PS Vita, используя общую среду разработки на основе .NET. Независимые авторы получили возможность создавать небольшие проекты для нескольких видов железа. После закрытия сервиса в 2015 году этот каталог оказался в необычном положении: игры принадлежали PlayStation, но не были обычными играми ни для Vita, ни для Android.

### EN — PlayStation beyond the console

In the early 2010s, Sony tried to make PlayStation more than the name of a family of consoles. PlayStation Mobile offered a shared .NET-based development environment for games on compatible Android devices and the PS Vita. Independent creators could build small projects for different kinds of hardware. After the service closed in 2015, its catalogue occupied an unusual position: these were PlayStation games, but they were neither conventional native Vita games nor ordinary Android applications.

**Historical references / verification leads:**
- https://github.com/OpenPSS/SnowPME
- https://github.com/EriArk/JavaEmulator/issues/119

## 50. iPod Click Wheel — `ipod-clickwheel`

**Editorial scope:** planned · [#120](https://github.com/EriArk/JavaEmulator/issues/120).  
**Representative hardware note (not display copy):** iPod fifth generation, late 2006; not iPod touch.

### RU — Когда музыкальное колесо стало контроллером

В 2006 году Apple начала продавать в iTunes игры, специально созданные для iPod пятого поколения. На музыкальном плеере появились версии Pac-Man, Tetris и другие развлечения, но разработчикам пришлось приспособить их к круглому сенсорному колесу вместо обычных игровых кнопок. Так хорошо знакомое управление музыкой стало основой совершенно иной игровой механики. Эта небольшая коллекция принадлежит отдельной эпохе Apple — времени до App Store, когда даже музыкальный плеер мог обрести собственный игровой мир.

### EN — When the music wheel became a controller

In 2006, Apple began selling games specifically designed for the fifth-generation iPod through iTunes. Pac-Man, Tetris and other titles reached the music player, but their designers had to adapt them to a circular touch wheel rather than ordinary game controls. A familiar way of navigating music became the basis of unfamiliar gaming interactions. This small catalogue belongs to a distinct Apple era before the App Store, when even a music player could have a gaming world of its own.

**Historical references / verification leads:**
- https://www.apple.com/newsroom/2006/09/12Apple-Introduces-the-New-iPod/
- https://support.apple.com/en-us/103823

## 51. Microsoft Zune HD — `zune-hd`

**Editorial scope:** planned · [#121](https://github.com/EriArk/JavaEmulator/issues/121).  
**Representative hardware note (not display copy):** Zune HD (2009); XNA and separate native OpenZDK research.

### RU — Музыкальный плеер с наследием Xbox

В 2009 году Microsoft выпустила Zune HD — мультимедийный плеер с сенсорным OLED-экраном и новой аппаратной основой. В отличие от традиционных MP3-плееров, устройство привлекало внимание и как площадка для игр. Технология XNA, знакомая разработчикам по Xbox и Windows, позволяла создавать проекты для семейства Zune. Музыка, видео и небольшие игры соседствовали в одном устройстве. Эта история осталась в тени будущих Windows Phone, хотя Zune сама по себе была отдельным экспериментом в карманном гейминге.

### EN — A music player with an Xbox heritage

In 2009, Microsoft released the Zune HD, a multimedia player with a touch-sensitive OLED display and updated hardware. Unlike a conventional MP3 player, the device also attracted interest as a home for games. XNA, familiar to developers working with Xbox and Windows, offered a way to create projects for the Zune family. Music, video and small games shared the same device. Its story was overshadowed by Windows Phone, although Zune represented a separate experiment in pocket entertainment.

**Historical references / verification leads:**
- https://wiki.zune.moe/device/
- https://github.com/project-dorado/dorado-emu
- https://github.com/EriArk/JavaEmulator/issues/121

## 52. Coolbar / CBE — `coolbar`

**Editorial scope:** planned · [#122](https://github.com/EriArk/JavaEmulator/issues/122).  
**Representative hardware note (not display copy):** Representative handset not yet established; do not invent one.

### RU — Китайский мир за пределами Java

Китайские кнопочные телефоны могли скрывать игровые платформы, совершенно незнакомые владельцам европейских аппаратов. Одной из таких сред была Coolbar, созданная в Шанхае для приложений на телефонах с разным железом. Вместо привычных JAR-файлов её игры распространялись в собственных пакетах CBE, объединявших программный код и ресурсы. Уцелевшие файлы напоминают, насколько разнообразной была мобильная индустрия до распространения нескольких универсальных систем. Даже похожие телефоны могли открывать доступ к совершенно разным каталогам развлечений.

### EN — A Chinese world beyond Java

Chinese feature phones could conceal software platforms unfamiliar to owners of European handsets. One such environment was Coolbar, developed in Shanghai for applications on a variety of hardware. Instead of familiar JAR files, its games circulated in distinctive CBE packages containing executable code and resources. Surviving files reveal how varied the mobile industry was before a handful of universal systems became dominant. Even outwardly similar phones could open the door to entirely different catalogues of entertainment.

**Historical references / verification leads:**
- https://cloud.tencent.cn/developer/article/2122482
- https://docs.libretro.com/library/coolbaremu/

## 53. ZMAEE / 掌盟 — `zmaee`

**Editorial scope:** provisional · [#123](https://github.com/EriArk/JavaEmulator/issues/123).  
**Representative hardware note (not display copy):** Vendor identity, representative hardware and release dates require historical corroboration.

### RU — Игры, спрятанные в китайских APP-файлах

В архивах программ для китайских кнопочных телефонов сохранилось название 掌盟, известное исследователям также как ZMAEE. Эта среда использовала собственные приложения в формате APP, а вокруг неё существовала коллекция небольших игр. Несмотря на одинаковое расширение, такие программы не следует путать с другими китайскими мобильными платформами. История ZMAEE ещё складывается из разрозненных пакетов, материалов сообщества и следов прежних каталогов. Именно подобные находки позволяют увидеть, сколько игровых миров существовало вне привычной истории смартфонов.

### EN — Games hidden inside Chinese APP files

Archives of Chinese feature-phone software preserve the name 掌盟, also known to researchers as ZMAEE. This environment used its own APP packages and had a collection of small games. Despite sharing a file extension, these applications should not be confused with other Chinese mobile ecosystems. The history of ZMAEE is still being pieced together from surviving packages, community documentation and traces of former catalogues. Such discoveries reveal the extent of gaming culture beyond the familiar history of smartphones.

**Historical references / verification leads:**
- https://gitcode.com/z9426q74/zm_emu
- https://www.renrendoc.com/p-55862934.html

## 54. SnowFish / STEP / 雪鲤鱼 — `snowfish`

**Editorial scope:** planned · [#124](https://github.com/EriArk/JavaEmulator/issues/124).  
**Representative hardware note (not display copy):** No verified representative handset yet; STEP commercial launch in 2008 is software history, not a device year.

### RU — Игровая сцена, выросшая между телефонами

Китайская компания SnowFish развивала собственные мультимедийные технологии для недорогих мобильных телефонов. В 2008 году её платформа STEP вышла в коммерческое использование, предлагая производителям способ расширять возможности аппаратов с разным железом. Игры и приложения этого мира распространялись отдельно от привычной Java. Сохранившиеся APP-пакеты показывают, что развитие мобильных развлечений шло не только через знаменитые международные бренды. В Китае существовали самостоятельные программные экосистемы, о которых сегодня известно гораздо меньше, чем они заслуживают.

### EN — A gaming scene between handsets

Chinese company SnowFish developed multimedia technologies for affordable mobile phones. Its STEP platform entered commercial use in 2008, offering manufacturers a way to extend the capabilities of handsets with different hardware. Games and applications from this world circulated separately from familiar Java software. The surviving APP packages show that mobile entertainment did not develop solely through famous international brands. China was home to independent software ecosystems whose histories are now much less visible than they deserve to be.

**Historical references / verification leads:**
- https://vip.stock.finance.sina.com.cn/corp/view/vCB_AllBulletinDetail.php?id=2465635&stockid=002231
- https://jingyan.baidu.com/article/e73e26c0ce691624adb6a7dc.html

## 55. GCW Zero / OpenDingux — `gcw-zero`

**Editorial scope:** scope-review · [#125](https://github.com/EriArk/JavaEmulator/issues/125).  
**Representative hardware note (not display copy):** GCW Zero; do not treat later generic handheld ports as distinct new libraries.

### RU — Приставка, построенная вокруг сообщества

В начале 2010-х GCW Zero предложила любителям портативных игр устройство, тесно связанное с открытой Linux-средой OpenDingux. Независимые авторы могли распространять программы в собственных пакетах, а сообщество переносило игры, создавало инструменты и совершенствовало систему. Многие проекты имели версии для других устройств, однако сама культура домашней разработки стала неотъемлемой частью этой портативки. GCW Zero продолжила традицию Dingoo, в которой владельцы приставки оставались не просто покупателями игр, но и участниками её развития.

### EN — A handheld built around its community

In the early 2010s, GCW Zero offered portable gaming enthusiasts a device closely connected to the open Linux environment OpenDingux. Independent creators distributed applications in packages, while the community ported games, created tools and improved the system. Many projects also existed on other machines, yet homebrew development became an integral part of the handheld's character. GCW Zero continued a tradition associated with Dingoo, in which owners were not merely customers but participants in the machine's evolution.

**Historical references / verification leads:**
- https://github.com/retrogamehandheld/OpenDingux
- https://github.com/inferno986return/gcw-software-list

## 56. OpenPandora — `pandora`

**Editorial scope:** planned · [#126](https://github.com/EriArk/JavaEmulator/issues/126).  
**Representative hardware note (not display copy):** Pandora (first shipments 2010); independent of Pyra eligibility.

### RU — Карманный компьютер, построенный самими игроками

Pandora выросла из сообщества энтузиастов, желавших объединить полноценный карманный Linux-компьютер и игровую портативку. Первые устройства начали поступать владельцам в 2010 году. Складной корпус скрывал клавиатуру и специальное игровое управление, а независимые разработчики наполняли каталог собственными проектами и портами. У Pandora возникла даже культура игр, создававшихся специально для неё. Этот необычный аппарат показывает, как игровое сообщество может не только писать программы, но и влиять на само устройство, для которого они создаются.

### EN — A pocket computer built by its players

Pandora grew from a community of enthusiasts who wanted to combine a full pocket Linux computer with a gaming handheld. The first devices reached owners in 2010. A folding case concealed a keyboard and dedicated gaming controls, while independent developers filled its catalogue with original projects and ports. Some games were made specifically for Pandora itself. This unusual machine shows how a gaming community can shape not only the software, but also the physical device on which it plays.

**Historical references / verification leads:**
- https://pandorawiki.org/Games
- https://pokeparadox.itch.io/pandora-panic
- https://pyra-handheld.com/boards/threads/pandora-launch-titles-as-of-24-may-2010-pandora-misc.50347/

## 57. DragonBox Pyra — `pyra`

**Editorial scope:** scope-review · [#126](https://github.com/EriArk/JavaEmulator/issues/126).  
**Representative hardware note (not display copy):** DragonBox Pyra; verify commercial year and genuinely distinct catalogue before any shelf.

### RU — Наследница карманного компьютера

DragonBox Pyra продолжила идею Pandora: складное устройство, в котором полноценная клавиатура, игровое управление и Linux существуют рядом. Вместо закрытой среды авторы выбрали Debian, а конструкция позволяла рассчитывать на развитие и ремонт аппаратной части. Проект вырос из небольшого сообщества, заинтересованного не только в играх, но и в свободе управления собственным компьютером. Pyra интересна как продолжение этой инженерной культуры, хотя её собственную игровую библиотеку важно отличать от обычных портов Linux.

### EN — The heir to the pocket computer

DragonBox Pyra continued Pandora's idea of a folding device in which a full keyboard, gaming controls and Linux coexist. Its developers chose Debian rather than a closed software environment, and its design considered future hardware maintenance and upgrades. The project grew from a small community interested in both games and control over its own computers. Pyra is an intriguing continuation of that engineering culture, although its specifically targeted game library must be distinguished from ordinary Linux ports.

**Historical references / verification leads:**
- https://pyra-handheld.com/boards/threads/faq-dragonbox-pyra.75902/
- https://github.com/EriArk/JavaEmulator/issues/126

## 58. GameTank — `gametank`

**Editorial scope:** scope-review · [#129](https://github.com/EriArk/JavaEmulator/issues/129).  
**Representative hardware note (not display copy):** Open-hardware home console, not portable; explicit scope decision required.

### RU — Восьмибитная приставка из настоящего будущего

GameTank — современная независимая игровая система, созданная вокруг идеи, что даже сегодня можно проектировать новое восьмибитное железо и собственные игры для него. Вместо воспроизведения старых приставок она предлагает собственную архитектуру на базе семейства 6502, специальные графические возможности и картриджи. Авторы игр осваивают совершенно новые ограничения, пользуясь знакомой эстетикой прошлого. GameTank показывает, что интерес к ретро может стать не только способом сохранить старые игры, но и отправной точкой для создания новых игровых миров.

### EN — An eight-bit console from the present day

GameTank is a contemporary independent system built around the idea that new eight-bit hardware and games can still be created today. Rather than reproducing an older console, it offers its own architecture based on the 6502 family, dedicated graphics hardware and cartridges. Game designers encounter new constraints while drawing on a familiar aesthetic. GameTank demonstrates how enthusiasm for retro computing can become not only a way to preserve old games, but also a starting point for creating entirely new ones.

**Historical references / verification leads:**
- https://gametank.zone/games/
- https://gametank.zone/manual/
- https://wiki.gametank.zone/

## 59. Bandai WonderSwan — `wonderswan`

**Editorial scope:** scope-review · [#96](https://github.com/EriArk/JavaEmulator/issues/96).  
**Representative hardware note (not display copy):** WonderSwan (1999), family includes Color and SwanCrystal; not approved.

### RU — Приставка, которая меняла направление

В 1999 году Bandai выпустила в Японии WonderSwan, созданную при участии Гумпэя Ёкои и его компании Koto Laboratory. Необычное расположение кнопок позволяло держать консоль как горизонтально, так и вертикально, выбирая форму игры вместе с её ориентацией. Позднее появились цветные модели, а японский каталог пополнился играми известных издателей. WonderSwan сохранила особое место между простотой ранних портативок и более сложными игровыми мирами следующего поколения.

### EN — A handheld that changed direction

In 1999, Bandai released the WonderSwan in Japan, developed with the involvement of Gunpei Yokoi and his company Koto Laboratory. Its unusual arrangement of buttons allowed players to hold the system either horizontally or vertically, making orientation part of a game's design. Colour models followed, and the Japanese catalogue included games from well-known publishers. WonderSwan occupies a distinctive place between the simplicity of early handhelds and the more elaborate game worlds that came with the next generation.

**Historical references / verification leads:**
- https://docs.libretro.com/library/beetle_wswan/
- https://github.com/EriArk/JavaEmulator/issues/96

## 60. Adobe Flash (browser games) — `adobe-flash`

**Editorial scope:** planned · [#139](https://github.com/EriArk/JavaEmulator/issues/139).  
**Representative hardware note (not display copy):** Software exhibit; no arbitrary handset or release year; distinguish from Flash Lite.

### RU — Игровые миры внутри веб-страницы

В 2000-х Flash превратил веб-браузер в неожиданную игровую платформу. Независимые авторы публиковали небольшие проекты на порталах, обменивались экспериментами и создавали игры, которые можно было открыть почти без установки. Эта свобода породила собственную культуру юмора, головоломок, анимации и необычных механик. После прекращения поддержки Flash Player многие игры оказались недоступны привычным способом. Сохранять Flash — значит помнить эпоху, когда целая игровая индустрия выросла прямо внутри веб-страниц.

### EN — Game worlds inside a web page

In the 2000s, Flash turned the web browser into an unexpected gaming platform. Independent creators published small projects on game portals, shared experiments and made games that could be opened with almost no installation. That freedom encouraged a culture of humour, puzzles, animation and unconventional mechanics. When Flash Player reached the end of its life, many titles became inaccessible through familiar means. Preserving Flash recalls an era when an entire creative gaming scene grew inside ordinary web pages.

**Historical references / verification leads:**
- https://www.adobe.com/products/flashplayer/end-of-life.html
- https://ruffle.rs/
- https://github.com/EriArk/JavaEmulator/issues/139


---

# Appendix B — Optional companion narratives for existing ecosystems

These are conditional texts, NOT two new platform candidates and NOT instructions to change an existing card automatically. Use only if the owner chooses to distinguish the native and web branches editorially. The original webOS card stays untouched unless expressly approved; the canonical Tizen card above already covers the main historical story. Prefer a single card if the native backend simply extends the existing shelf.

## Palm webOS native PDK (#69, #115)

### RU — За пределами колоды карточек

Palm Pre появилась в 2009 году как попытка переосмыслить смартфон вокруг жестов и многозадачности. Первоначально webOS ассоциировалась прежде всего с приложениями на веб-технологиях, но позднее инструменты PDK открыли разработчикам путь к нативным играм на C и C++. Рядом с лёгкими веб-программами возникли более сложные графические проекты. Эти две ветви программного обеспечения принадлежали одному необычному миру Palm, в котором смартфон мог быть одновременно удобным органайзером и серьёзной площадкой для мобильных развлечений.

### EN — Beyond the deck of cards

The Palm Pre arrived in 2009 as an attempt to rethink the smartphone around gestures and multitasking. Initially, webOS was closely associated with web-based applications, but the later PDK gave developers a route to native games written in C and C++. More graphically ambitious projects appeared alongside lightweight web software. Both branches belonged to the same unusual Palm ecosystem, where the smartphone could be a practical organiser and a more substantial mobile gaming device.

References: https://github.com/EriArk/JavaEmulator/issues/115 · https://www.palminfocenter.com/news/9666/palm-announces-the-palm-webos/

## Tizen Mobile native games (#76)

### RU — Другая дорога для мобильных игр

Samsung развивала Tizen в эпоху, когда большинство мобильных игр уже выходило для Android и iOS. Помимо приложений, созданных на веб-технологиях, система предлагала инструменты для нативной разработки. Это позволяло авторам иначе распоряжаться аппаратными возможностями смартфона и создавало отдельную ветвь программного наследия. Даже при знакомых названиях игр их издания для Tizen принадлежали другой программной экосистеме. История этих телефонов напоминает, что рынок смартфонов ещё некоторое время оставлял пространство для конкурирующих технических подходов.

### EN — Another road for mobile games

Samsung developed Tizen at a time when most mobile games were already being released for Android and iOS. Alongside applications created with web technologies, the system provided tools for native development. This offered creators a different route to the hardware capabilities of the smartphone and left a distinct branch of its software heritage. Even familiar game names could represent editions belonging to another ecosystem. These phones recall a period when the smartphone market still had room for competing technical approaches.

References: https://github.com/EriArk/JavaEmulator/issues/76 · https://docs.tizen.org/application/native/

---

# Appendix C — Unidentified leads: hold for evidence, not display copy

| Lead | Known evidence | Why no historical card can yet be finalized |
| --- | --- | --- |
| Iava / IAV (#127) | Forum reports associate the name with .IAV files on feature phones. | Original vendor, runtime identity, model, period and surviving authentic games require confirmation. |
| UMI / JRA (#127) | Forum references to .JRA, distinct spelling from .JAR. | Establish actual format and creator; the suggested name “yumi” may or may not refer to UMI. |
| WGE (#82) | A term reported by preservation communities. | Determine whether a distinct executable ecosystem, middleware, or a brand label. |
| TMC / “yumi” (#82) | Community suggestions. | No verified platform identity. Do not substitute unrelated acronyms. |

Sources: https://github.com/EriArk/JavaEmulator/issues/127 · https://github.com/EriArk/JavaEmulator/issues/82 · https://4pda.to/forum/index.php?showtopic=501783&st=1060 · https://gsmforum.ru/threads/mre-sdk.206452/

Editorial handling: keep these leads in the research register. Once original device/package evidence establishes an identity, add an authored historical narrative with real sources; never fill missing history with generic boilerplate. The above are archival research notes, not short descriptions to publish as if the platform had been identified.
