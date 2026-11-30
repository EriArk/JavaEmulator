# AbyssME — Editorial audit and new platform narratives (2026-11-30)

This is an authored addendum to [EDITORIAL_REPLACEMENTS_2026-11-29.md](EDITORIAL_REPLACEMENTS_2026-11-29.md), not a request to invent new copy. Related: [#141](https://github.com/EriArk/JavaEmulator/issues/141), [#142](https://github.com/EriArk/JavaEmulator/issues/142), [#82](https://github.com/EriArk/JavaEmulator/issues/82).

## Audit at pinned main revision 6737e6ede6677b238c2c53e16c14fd6c213a6693

Compared all six history JSON groups against the current canonical manuscript and the protected original 32 against 21a56f3b0b021c797ae765b2463ee897d6cf2695.

- 74 launcher entries (excluding All platforms), 73 authored/packaged history JSON records (group counts 4, 21, 11, 10, 17, 10). Letcool/SPMP8000 has no corresponding history JSON record at this revision.
- All 73 records have eight locale keys. This is a structural observation, not native-speaker proofreading.
- All 32 original records have exactly unchanged copy in all eight languages compared to the protected baseline. Do not rewrite them.
- **29 existing records still differ from the canonical manuscript.** Their headlines/articles describe test games, buttons or package details rather than the platform's historical place. Transfer the existing canonical EN/RU copy verbatim and faithfully translate the other six locales. No new rewrites needed.
- **12 later records match the existing canonical manuscript exactly in both EN and RU**: wp7, bada, danger, snowfish, mrp, coolbar, exen, nokiageos (manuscript geos-communicator), maemo, meego, sailfish, picosystem. Preserve these EN/RU texts. Review other locales for fidelity without gratuitous rewording.

### Replacement checklist (29)
| Group | Stable IDs |
| --- | --- |
| 02-phone-runtimes | jsky, doja, tizen, star, ezplus, brew, blackberry, pmb887x |
| 03-pocket-computers | psion3, newton, zodiac |
| 04-handhelds-a | gp2x, wiz, caanoo, gnex |
| 05-handhelds-b | microvision, brick, tamagotchi, gamewatch, tigerlcd, rzone, gamecom, playdate, vsmile, leapster, zeebo |
| 06-maker-handhelds | makecode, pewpew, picopad |

Examples: DoJa currently describes a two-file package and airplane test; Caanoo describes the Xump puzzle; Tiger LCD describes Batman's buttons; PicoPad describes a particular racing test. These are not museum articles. Use the original manuscript's corrected copy instead. Do not remove historically relevant games when they illustrate the platform's significance.

### Acceptance
- Re-read current main before editing; preserve any newer additions and any corrected descriptions. Use stable IDs, not section numbers or headings, for reconciliation.
- Add the Letcool record using the text below. All other new text is future or conditional material, not an instruction to add platform shelves. Do not change runtime implementation, count unreleased platforms as public, or duplicate device families.
- Use exact EN/RU headlines and paragraphs below and from the original manuscript. Translate faithfully into es, pt-BR, fr, de, ja and zh-CN. Prefer human, concise, historically meaningful headings; no test reports, emulator feature lists, compatibility claims, or marketing filler.
- Source URLs are editorial metadata. Preserve actual approved artwork and verified device metadata. Dates, makers, catalog claims, and representative models need separate verification; weak or conflicting evidence is flagged below.
- Run validator, verify all eight locales and exact EN/RU equality across all authored active IDs (alias map where required), protect the original 32, refresh README counts/table/validator using actual complete inventory, run asset packaging and gallery tests, inspect portrait and landscape. Report any factual conflicts with sources rather than silently rewriting prose. This addendum itself does not execute Android tests or modify production assets.

## New canonical narratives

10 new primary profiles: Letcool, LavaX, BBK, Wenquxing, TI-Nspire, Zaurus, Didj, Leapster Explorer, RockIt Twist, WGE. Four conditional LeapFrog profiles follow. Additional LeapPad models and Leapster L-MAX are grouped with their established families unless an independent library justifies a separate exhibit. Casio nX-U8/U16, unidentified IAV/JRA/TMC/Yumi and provisional ZMAEE remain evidence-gated: do not fabricate new histories, brands, dates or distinct catalogues. The existing ZMAEE draft retains its provisional status. WGE is now identified but not playable.

## 1. Letcool / Sunplus SPMP8000 — `spmp8000`

**Editorial scope:** Integrated shelf 74; use the existing stable ID if different. Representative: Letcool N350JP; verify exact manufacturer attribution and year metadata separately.

### RU — Не только эмуляция

На рубеже 2000-х и 2010-х годов недорогие китайские портативки часто продавались как универсальные мультимедийные устройства: для музыки, видео и старых консольных игр. Letcool N350JP была одной из таких моделей. Однако у аппаратов на Sunplus SPMP8000 существовала и собственная библиотека игр в нативном формате NGame. Помимо знакомых консольных хитов владельцы могли обнаружить небольшие аркады и головоломки, созданные для самой портативки. Именно эта менее известная часть её библиотеки делает Letcool интересной для истории игр.

### EN — More than emulation

At the turn of the 2010s, inexpensive Chinese handhelds were often sold as all-purpose multimedia devices for music, video and older console games. The Letcool N350JP belonged to this generation. Yet devices based on the Sunplus SPMP8000 also had a library of their own, distributed as native NGame programs. Alongside familiar console titles, owners could discover small arcade games and puzzles made for the handheld itself. This less familiar side of its library is what makes Letcool interesting today.

**Historical references / verification leads:**
- https://archive.org/details/LetCoolN350JPpreloadedgames
- https://archive.org/details/SP3052
- https://handheldsarena.com/devices/letcool/n350jp/
- https://github.com/EriArk/JavaEmulator/issues/143


## 2. LavaX — `lavax`

**Editorial scope:** Planned runtime; publication conditional on establishing original hardware, developer, chronology and relationship to dictionary families. Software exhibit if representative hardware cannot be justified.

### RU — Игры за пределами обычных консолей

LavaX — одна из малоизвестных программных сред, в которых карманные устройства обрели собственные игровые библиотеки. Сохранившиеся программы LAV и сборники PAC включают не только простые головоломки, но и ролевые приключения, стратегии и настольные игры. Их авторы создавали целые игровые миры для небольших экранов и ограниченной памяти. Эта коллекция напоминает, что история портативных игр складывалась не только вокруг специализированных приставок. О происхождении самой среды известно пока меньше, чем о некоторых сохранившихся играх.

### EN — A gaming world beyond consoles

LavaX belongs to the lesser-known software environments through which pocket devices acquired game libraries of their own. Surviving LAV programs and PAC packages include not only simple puzzles, but also role-playing adventures, strategy titles and board games. Their creators built miniature worlds within the constraints of small displays and limited memory. This collection recalls a side of portable gaming that developed away from dedicated consoles. Less is presently known about the environment's origins than about some of the games that survive.

**Historical references / verification leads:**
- https://github.com/AloysHF/LavaXEmu
- https://github.com/AloysHF/LavaXEmu/blob/master/docs/Game-Corpus-Audit.md
- https://github.com/EriArk/JavaEmulator/issues/144


## 3. BBK electronic dictionaries — `bbk-dictionary`

**Editorial scope:** Planned; A4980/A4988 family, not generic BBK phones. Verify date and artwork; technical preservation source rather than manufacturer history.

### RU — Игры в электронном словаре

Китайские электронные словари были прежде всего помощниками в изучении языков, но некоторые модели обладали весьма неожиданными возможностями. В словарях BBK серии A, в том числе A4980 и A4988, можно было запускать собственные программы в формате GAM. За небольшим монохромным экраном скрывалась ещё одна игровая среда со своими программами и ограничениями. Сохранившиеся игры показывают, как устройство, приобретённое ради учёбы, могло стать карманным развлечением, совсем не похожим на привычную игровую приставку.

### EN — Games inside a dictionary

Chinese electronic dictionaries were primarily tools for learning languages, but some models offered rather unexpected possibilities. BBK's A-series dictionaries, including the A4980 and A4988, could run their own programs in the GAM format. Behind the small monochrome display lay another gaming environment with its own software and limitations. The surviving games show how a device bought for studying could also become a source of pocket entertainment, far removed from the familiar world of dedicated game consoles.

**Historical references / verification leads:**
- https://github.com/AloysHF/BBKEmu
- https://github.com/AloysHF/BBKEmu/tree/master/docs
- https://github.com/EriArk/JavaEmulator/issues/145


## 4. Wenquxing / WQX — `wqx`

**Editorial scope:** Planned; choose a verified representative model such as CC800 or NC1020. Brand/manufacturer attributions in secondary sources conflict; do not assign BESTA or a precise year without manufacturer/model evidence. Verify LavaX overlap.

### RU — Электронный словарь как карманный компьютер

В китайской школьной культуре электронные словари Wenquxing (文曲星) занимали особое место. Помимо словарей и других учебных инструментов некоторые модели получили встроенные игры и средства программирования, в том числе GVBASIC. Пользователь мог не только играть, но и пробовать создавать собственные программы. Монохромные экраны этих аппаратов стали местом для головоломок и текстовых приключений. Их игровое наследие выросло из совсем другой потребности — иметь под рукой помощника для учёбы.

### EN — A dictionary becomes a pocket computer

Wenquxing electronic dictionaries occupied a distinctive place in Chinese school culture. Alongside language dictionaries and other study tools, some models offered built-in games and programming facilities such as GVBASIC. Owners could experiment with making their own programs as well as playing them. The monochrome screens became home to puzzles and text adventures. This was a pocket gaming tradition that grew out of a very different everyday need: having a small learning companion close at hand.

**Historical references / verification leads:**
- https://gametofu.com/platform/157/
- https://docs.libretro.com/library/wqxemu/
- https://github.com/AloysHF/WQXEmu
- https://github.com/EriArk/JavaEmulator/issues/145


## 5. TI-Nspire — `ti-nspire`

**Editorial scope:** Planned; distinguish original monochrome, CX and CX II as device profiles; verify game compatibility rather than assuming shared execution across models.

### RU — Калькулятор как игровая платформа

В 2007 году Texas Instruments представила TI-Nspire — семейство калькуляторов, рассчитанное на работу с графиками, таблицами и математическими моделями. Однако возможности этих устройств заинтересовали и любителей программирования. Вокруг TI-Nspire выросла собственная сцена разработки игр на Lua, а проект Ndless открыл путь к исполнению нативных программ. Со временем в коллекции появились головоломки, аркады и даже трёхмерные игры для цветных моделей. Так инструмент для школьной математики стал ещё одной необычной площадкой для творчества.

### EN — A calculator as a gaming platform

In 2007, Texas Instruments introduced TI-Nspire, a calculator family designed for exploring graphs, tables and mathematical models. Its capabilities also attracted programming enthusiasts. A community of Lua game developers grew around the devices, while the Ndless project opened a route to native software. Over time, the library came to include puzzles, arcade games and even three-dimensional titles for colour models. A tool designed for classroom mathematics had become another unexpected setting for creative game development.

**Historical references / verification leads:**
- https://guide.ticalc.org/archives/news/
- https://www.ticalc.org/pub/nspire/asm/games/
- https://ticalc.ticalc.org/pub/nspire/lua/games/
- https://github.com/EriArk/JavaEmulator/issues/146


## 6. Sharp Zaurus — `sharp-zaurus`

**Editorial scope:** Planned; Linux SL-series. SL-5500 is historical context, not the SL-C3000 release date; choose exact representative model after integration.

### RU — Карманный Linux от Sharp

В 2002 году Sharp выпустила Zaurus SL-5500, предложив владельцам карманных компьютеров сочетание Linux, Qt и Java. Вместо полностью закрытой программной среды разработчики получили возможность переносить знакомые приложения на небольшое устройство с цветным экраном. Позднее семейство пополнилось моделями с откидной клавиатурой и более просторными дисплеями. Наряду с органайзерами и рабочими программами появились игровые порты и проекты энтузиастов. Zaurus стал одним из интересных примеров того, как настольная культура Linux перебралась в карман.

### EN — Sharp's pocket Linux

In 2002, Sharp released the Zaurus SL-5500, offering handheld computer users a combination of Linux, Qt and Java. Instead of a completely closed software environment, developers had a route to bring familiar applications to a small colour-screen device. Later members of the family adopted clamshell designs and larger displays. Alongside organisers and productivity software came game ports and hobbyist projects. Zaurus became an interesting example of how the culture of desktop Linux found its way into a pocket.

**Historical references / verification leads:**
- https://linuxdevices.org/device-profile-sharps-zaurus-sl-5500-linux-pda/
- https://www.linuxjournal.com/article/5642
- https://gnurou.org/code/sharpzaurus/
- https://github.com/EriArk/JavaEmulator/issues/147


## 7. LeapFrog Didj — `didj`

**Editorial scope:** Planned; distinct from Leapster family. Representative Didj Custom Gaming System.

### RU — Учёба внутри приключения

В 2008 году LeapFrog представила Didj — портативку для детей, которые уже переросли часть ранних обучающих игр. Компания сделала ставку на красочную графику, знакомые приключенческие сюжеты и возможность подстраивать задания под школьную программу. В библиотеке появились игры по Star Wars и другим популярным произведениям. Вместо отдельного занятия перед игрой Didj предлагала сделать учебные задания частью приключения. Это был своеобразный опыт соединения традиционной карманной приставки с персонализированным обучением.

### EN — Learning inside an adventure

In 2008, LeapFrog introduced Didj, a handheld aimed at children who had moved beyond some of the company's early educational games. It combined colourful graphics, familiar adventure settings and the ability to customise learning content around schoolwork. The library included Star Wars and other licensed titles. Rather than treating study as a separate activity before play, Didj tried to make learning part of the adventure itself. It was an experiment in bringing conventional handheld gaming and personalised education together.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000114036109006674/form_10k.htm
- https://www.sec.gov/Archives/edgar/data/1138951/000119312508106360/d10q.htm
- https://github.com/EriArk/JavaEmulator/issues/148


## 8. Leapster Explorer — `leapster-explorer`

**Editorial scope:** Planned; group compatible LeapsterGS variants where appropriate, and investigate overlap with LeapPad tablets separately.

### RU — От картриджей к цифровой библиотеке

В 2010 году LeapFrog выпустила Leapster Explorer. Новая портативка сохранила обучающие игры на картриджах, но дополнила их цифровыми книгами, приложениями и сетевыми возможностями. Сенсорный экран и подключаемая камера расширяли круг занятий: ребёнок мог не только решать задачи, но и экспериментировать с фотографиями и рисованием. Explorer оказался на стыке двух эпох, когда привычные детские игровые системы начали перенимать возможности современных мобильных компьютеров, не отказываясь от собственной обучающей библиотеки.

### EN — From cartridges to a digital library

In 2010, LeapFrog released Leapster Explorer. The new handheld retained educational cartridge games while adding downloadable books, applications and online experiences. Its touchscreen and optional camera broadened the range of activities, letting children experiment with photographs and creative tasks as well as solving problems. Explorer stood at a crossroads between two eras, when familiar children's game systems began adopting the possibilities of modern mobile computers without abandoning their distinctive libraries of educational software.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000119312511042340/d10k.htm
- https://www.prnewswire.com/news-releases/leapfrog-leads-the-way-in-mobile-learning-with-new-leapster-explorertm-platform-95769344.html
- https://github.com/EriArk/JavaEmulator/issues/148


## 9. LeapFrog RockIt Twist — `rockit-twist`

**Editorial scope:** Planned; distinct system; representative RockIt Twist (2019).

### RU — Игры со всех сторон

В 2019 году, когда большинство детских мобильных игр уже строилось вокруг сенсорного экрана, LeapFrog выпустила RockIt Twist. Вокруг дисплея разместились разноцветные кнопки, переключатели и вращающиеся регуляторы, которые сами становились частью игровых задач. Встроенные игры сочетали логику, творчество и заботу о виртуальных питомцах, а дополнительные наборы расширяли коллекцию. RockIt Twist напомнила, что карманная игра может строиться не только вокруг изображения на экране, но и вокруг самого устройства в руках.

### EN — Games on every side

In 2019, when most children's mobile games were built around touchscreens, LeapFrog released RockIt Twist. Colourful buttons, switches and rotating controls surrounded its display and became part of the challenges themselves. The included games combined logic, creativity and care for virtual pets, while downloadable packs extended the collection. RockIt Twist was a reminder that a handheld game's identity can come not only from what appears on its screen, but also from the physical device in the player's hands.

**Historical references / verification leads:**
- https://store.leapfrog.com/en-us/store/p/rockit-twist-handheld-gaming-system/_/A-prod80-606000
- https://t7.leapfrog.com/images/0/08-27-19-LeapFrog-RockIt-Twist-Press-Release.pdf
- https://github.com/EriArk/JavaEmulator/issues/148


## 10. TTPCom WGE — `ttpcom-wge`

**Editorial scope:** Research-only; newly identified historical ecosystem. Supersedes WGE's unidentified status in Appendix C only. Native payload/SDK still missing, no shelf. No package extension or representative date until verified.

### RU — Мобильные игры без Java

В начале 2000-х мобильная Java была далеко не единственным способом создавать игры для телефонов. Британская TTPCom разработала WGE — собственную технологию для игр с нативным ARM-кодом, графикой и звуком. В каталоге 9DOTS соседствовали аркады разных разработчиков, а некоторые игры, включая Fillip и Classic Rally, встречались на телефонах Toshiba и Panasonic. Сегодня сохранившиеся страницы каталога напоминают о времени, когда даже у внешне похожих телефонов могли быть совершенно разные игровые библиотеки.

### EN — Mobile games beyond Java

In the early 2000s, mobile Java was far from the only way to create games for phones. Britain's TTPCom developed WGE, a technology for native ARM games with graphics and sound. Its 9DOTS catalogue brought together arcade titles from different developers, and games such as Fillip and Classic Rally appeared on handsets from Toshiba and Panasonic. The surviving catalogue pages recall an era when even outwardly similar mobile phones could belong to quite different gaming ecosystems.

**Historical references / verification leads:**
- https://web.archive.org/web/20031216043909/http://www.9dots.net/about/wge.html
- https://web.archive.org/web/20031214211724/http://www.9dots.net/games/index.php
- https://www.notice-facile.com/en/manual/121243/toshiba%2Bts222i-_f
- https://manualzz.com/doc/51398320/panasonic-cell-phone-eb-g51m-user-manual
- https://github.com/EriArk/JavaEmulator/blob/main/docs/checks/2026-11-30-wge.md


## 11. LeapPad interactive books — `leappad-books`

**Editorial scope:** Scope review only; original interactive book family, not the later screen-based tablets. Distinct games must justify inclusion; do not add merely for audio books.

### RU — Когда бумажная книга становилась игрой

В 1999 году LeapFrog выпустила LeapPad, в котором привычная бумажная книга стала частью электронного устройства. Ребёнок касался слов и иллюстраций специальным стилусом, а книга отвечала голосом, музыкой или предложением выполнить задание. Смена книги и картриджа открывала новые истории и обучающие игры. Такой подход оказался альтернативой привычному игровому экрану: программное содержание существовало вместе с настоящими страницами, которые можно было перелистывать, и превращало чтение в интерактивное занятие.

### EN — When paper books became interactive games

In 1999, LeapFrog launched LeapPad, turning the familiar paper book into part of an electronic device. Children touched words and illustrations with a special stylus, and the book responded with speech, music or an activity to complete. Changing the book and its cartridge opened new stories and educational games. It offered an alternative to the conventional game screen: software lived alongside real pages that could be turned, making reading itself an interactive experience.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000095014902000750/f79100s-1.txt
- https://www.sec.gov/Archives/edgar/data/1138951/000095016803001041/d10k.htm
- https://github.com/EriArk/JavaEmulator/issues/148


## 12. LeapPad Explorer / screen-based tablets — `leappad-tablet`

**Editorial scope:** Scope review only; 2011 LeapPad tablet family, potentially shared with Explorer games; Academy is a later profile only if distinct catalogue confirmed. No duplicate shelf for brand alone.

### RU — Планшет для маленьких игроков

В 2011 году LeapFrog перенесла идею LeapPad на цветной экран, создав детский планшет. В отличие от старых устройств с бумажными книгами, здесь на одном дисплее соседствовали рисование, интерактивные истории, фотографии и игры. Часть библиотеки картриджей была общей с Leapster Explorer, а цифровые приложения расширяли выбор. Это был переход от отдельных электронных игрушек к карманному мультимедийному компьютеру для детей, сохранявшему связь с прежней образовательной игровой культурой LeapFrog.

### EN — A tablet for young players

In 2011, LeapFrog brought the LeapPad idea to a colour screen with a tablet made for children. Unlike the earlier devices built around paper books, this one brought drawing, interactive stories, photographs and games together on a single display. Part of its cartridge library was shared with Leapster Explorer, while digital applications expanded the selection. It marked a shift from individual electronic toys towards a pocket multimedia computer for children, retaining a link with LeapFrog's earlier educational gaming tradition.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000114420412011997/v300693_10k.htm
- https://www.sec.gov/Archives/edgar/data/1138951/000114420413014251/v334187_10k.htm
- https://github.com/EriArk/JavaEmulator/issues/148


## 13. LeapFrog iQuest — `iquest`

**Editorial scope:** Scope review only; educational review games must meet scope and catalogue threshold; representative model/year to verify.

### RU — Карманные викторины

В начале 2000-х LeapFrog предложила школьникам iQuest — карманное устройство, рассчитанное на самостоятельную подготовку к занятиям. В сменных картриджах находились вопросы, краткие учебные материалы и задания по школьным предметам, а в самом аппарате был электронный словарь. В отличие от традиционной приставки, здесь роль игрового мира часто выполняла сама программа обучения. iQuest показывает, насколько разнообразными были эксперименты с игровыми формами учёбы ещё до появления современных образовательных приложений для смартфонов.

### EN — Pocket quizzes

In the early 2000s, LeapFrog offered students iQuest, a handheld designed for independent study. Replaceable cartridges provided questions, review materials and activities based on school subjects, while the device also contained an electronic dictionary. Unlike a conventional game console, the subject being studied often supplied the setting for play. iQuest illustrates the variety of experiments in game-like learning that existed before modern educational smartphone applications, when a separate pocket device could be built around a particular kind of study.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000095016803001041/d10k.htm
- https://www.sec.gov/Archives/edgar/data/1138951/000119312505062337/d10k.htm
- https://github.com/EriArk/JavaEmulator/issues/148


## 14. LeapFrog Turbo Twist / Turbo Extreme — `turbo-twist`

**Editorial scope:** Scope review only; Turbo Extreme introduced in 2004; group related devices only after catalogue/runtime comparison. Do not claim ordinary conventional games.

### RU — Учебные игры на скорость

В серии Turbo Twist компания LeapFrog превратила школьные вопросы в занятия, где важны реакция и взаимодействие с самим устройством. Вместо обычной крестовины дети вращали и нажимали элементы управления, отвечая на вопросы по математике, правописанию и другим предметам. Модель Turbo Extreme, появившаяся в 2004 году, работала с картриджами для разных школьных уровней. Это один из примеров того, как электронные игрушки исследовали необычные способы управления задолго до повсеместного распространения сенсорных экранов.

### EN — Learning games with a twist

With its Turbo Twist series, LeapFrog turned school questions into activities involving reaction and physical interaction with a handheld device. Rather than relying on a conventional directional pad, children turned and pressed controls while answering questions about mathematics, spelling and other subjects. Turbo Extreme, introduced in 2004, supported cartridges aimed at different school levels. The family illustrates how electronic toys explored unusual ways of interacting with software long before touchscreens became commonplace.

**Historical references / verification leads:**
- https://www.sec.gov/Archives/edgar/data/1138951/000095016803001041/d10k.htm
- https://www.sec.gov/Archives/edgar/data/1138951/000119312505062337/d10k.htm
- https://github.com/EriArk/JavaEmulator/issues/148
