# AbyssME — Editorial replacement manuscript / Новые исторические карточки

**Editorial decision:** 2026-11-29 (Israel local date).  
**Baseline:** [21a56f3](https://github.com/EriArk/JavaEmulator/commit/21a56f3b0b021c797ae765b2463ee897d6cf2695), 60 existing platform-history records.  
**Scope:** replace the 28 later cards, retain the original 32 cards unchanged. This is the authored replacement manuscript, not a prompt to invent another version.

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

