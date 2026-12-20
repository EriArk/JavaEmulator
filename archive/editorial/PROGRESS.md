# Museum research log · [192](https://github.com/EriArk/JavaEmulator/issues/192) and [195](https://github.com/EriArk/JavaEmulator/issues/195)

## 2026-12-20 · 07:33–07:38 UTC · Inventory and recovery

The starting Android checkout is [e727721b](https://github.com/EriArk/JavaEmulator/tree/e727721b1c63f140cb0f2b0d6513946010e73197). Local recovery copies include the tracked editorial tree, deployed museum generator, generated pages and the public signed envelope. No user images or private runtime files enter this log.

* The six history groups contain 90 distinct IDs in nine halls. The 720 short texts have no separate full-length reading layer. Label, country, date and spec vocabulary lives in `platform-history/localization.json`. The earlier historical review and three editorial passes remain dated research leads.
* Six EN/RU manuscripts and `guided-tours/catalog.json` describe six themes, 36 tours and 216 stops. Six translation books complete eight editions, or 1,728 localized stops. Play prompts and notes are separate from narration. The existing route-wide source aggregation loses the connection between a stop and its evidence. The media candidate list references 86 exhibits. Checked photographs have a separate credit manifest. Existing illustrations and image permissions stay separate from historical references.
* The live game archive package feed matched the repository's signed bytes. Its decoded payload equalled `packages/baseline.json` version 24. There are 45 individual game editions on 22 shelves, two public application update records, three system resources and a separate downloadable Playdate note. The optional installed-title metadata lookup is a different service. A catalogue listing does not prove an original retail release or grant a right to redistribute it.
* Production imports [650e37f](https://github.com/EriArk/JavaEmulator/tree/650e37f8dc7d541494715e5b15790748ef33feed) in a static showcase generator. The website repository's main branch at 999126fe lacks that directory. All exhibit IDs match. Whole-record differences include 21 sets of translations, 16 reference lists, two device names, two years, two specification sets, one country and one maker. All 216 stop texts match the app sources. The website adds the campaign, product page, sharing metadata, setup instructions and localized navigation. It uses eight narrative editions, with labelled English stories for the Hebrew and Arabic interfaces. Preserve that distinction.
* [Opening inventory](inventory.tsv) identifies records by stable ID and shows which fields differed at intake. Incoming language coverage is not evidence of review. [Editorial rules](README.md) define the evidence standard. No new content has been built or published at this checkpoint.

## 2026-12-20 · 07:49 UTC · DoJa and the N503i

The [review register](review.tsv) tracks individual edits against the [intake](inventory.tsv). Source means edited text awaiting a build and a site import. [DoJa evidence](evidence/doja.json) links 19 publications to the label, facts and individual paragraphs by one-based section and paragraph number. Japanese interviews, tests and operator notices distinguish the compressed size limit from phone storage, late-night play from a market survey, and directory closure from the end of i-mode. The first two long readings are 440 and 203 Russian words. The English label is 85 words. All eight language texts were written against those passages. No native-speaker certification. The existing platform-history validator passed.

## 2026-12-20 · 08:00 UTC · J-SKY and ezplus

Readings for the Sharp J-SH51 and Casio A3012CA distinguish the first Java services from the later pictured handsets. The JSCL exercise is checked against the linked April 2002 Java file. Contemporary tests document separate key assignments and SD storage exceptions. The au card distinguishes a free preview from the charge to exchange moves. The evidence records link each paragraph to a source in all eight editions. Source stage only.

## 2026-12-20 · 08:15 UTC · Star and the P/ECE contest

The F-01A manual and the i-appli team interview describe different software. The P/ECE account separates a prototype review from the retail list and checks the prizewinner’s controls against the Japanese instructions inside the original March 2002 competition archive. Eight editions pass structure checks. No binary from the competition was run or added.

## 2026-12-20 · 08:24 UTC · Sharp Zaurus and tour 07, The Japan we missed

The SL-C3000 sources distinguish trials on the supplied disc from programs in internal storage. A separate developer diary describes an earlier model. Six stops in the [Japan route](routes/tour-07.json) now point to the specific exhibit references they use, including a cross-reference for the Sega transition. Both first Russian passages follow the supplied text. The catalogue, bilingual manuscript and six translation books agree on the revised sequence. The exhibit IDs and two editorial play prompts are unchanged. Android and website rendering still pending.

## 2026-12-20 · 08:36 UTC · Shared edition compiler and Android reading

Gradle and the individual downloads now use one offline compiler. Four compiler tests covered reproducibility, asset and update values, independent bibliographies at 07-01 and 07-02, and malformed paragraphs and references. The new native and WebView readers expose a continuous account, passage sources, credits and a copyable correction reference. This checkpoint is source only. Separate APK and website checks follow.

## 2026-12-20 · 08:44 UTC · First private APK and a capture regression

At 66ff6d3f the remote combined build and instrumentation compiled. In the packaged APK, all 100 Museum assets matched the compiler byte for byte and the signed game data matched catalogue 24. Five tests passed on the API 30 emulator, including an incomplete paragraph, a dangling reference and the previous valid offline revision. A separate capture test reported success but the first frame still showed the window background. Reversing the stop order moved the problem to the new first capture. Replaced its fixed wait with a compositor callback and pixel test. Added the optional touch and controller journey, hall and game headings to the fingerprint, visible game sources and an APK/web parity checker. Those changes await a second run. No production change.

## 2026-12-20 · 09:05 UTC · Reading the Japan route and its sources

At 3653eccc the private build matched 101 Museum assets, catalogue 24 and the staged eight-language edition. On an API 30 emulator the touch and controller journey from 07-01 to 07-02, the NEC text and its sources, back to 07-02 and on to 07-03 and the game prompt passed in all eight Android languages. The captures ranged from a 320 dp phone to square, 4:3 and 16:9 windows. The new subject lines for sources and Arabic and Hebrew readings for the website came after this test. They are not deployed.

## 2026-12-20 · 09:08 UTC · A second fingerprint for the two additional web languages

Arabic and Hebrew use the same chapter boundaries and references as the Android edition. The import verifies both the shared revision and a second digest including the web texts and terms. Five compiler tests passed, including a comparison of the original Android export before and after preparing the website. Live pages have not changed.

## 2026-12-20 · 09:09 UTC · Nokia at Gorbushka, Cybiko mazes and two Korean software families

The 6230 instructions describe where a downloaded game can disappear. A Reuters price check covers three shops in Finland. Nokia’s estimate for Western Europe covers a quarter. Samsung’s SCH-W770 manual documents NATE and a pet game without proving its runtime. Sinjisoft’s July 2003 technical paper and June announcement move GNEX to 2003. Cybiko’s handbook explains how two nearby players change the maze. Ten language editions, with scope notes for the sales estimates. The earlier Japan route passed in ten local browser layouts including Arabic and Hebrew. These four new articles are still in source.

## 2026-12-20 · 09:18 UTC · The first Arduboy, Mophun, GP32 and Gamate

For Arduboy the campaign page counts 7,221 backers. Compare the manufacturer’s Christmas tooling notes with the October target and a Japanese owner’s first upload. The T610 evidence separates the Taiwan announcement, Swedish service menu and individual tests. Two Korean GP32 offers differ on price and format. The Gamate chapter checks both sides of the Yeno foldout against the UK office tournament report. The case label gives the measured screen size and documents why the pixel counts disagree. All four have ten editions. The Nokia entry in the log now distinguishes the Reuters price sample from the quarterly shipment and ranking evidence.

## 2026-12-20 · 09:28 UTC · A shared N-Gage, a mirrored ball and a word list

The 6600 trial count comes from Nokia. Its Polish review identifies the two games and gives the price for Lemonade Tycoon. A separate N-Gage manual explains Horse Play and Bluetooth. For GameKing, the first retail listing predates a later catalogue date. GP2X follows a Korean vocabulary program and the two editions of Vektar. Gamebuino Classic’s Pong example shows why both players defend the left edge. Its two late sales estimates remain separate. Ten editions per entry. These five are in source only.

## 2026-12-20 · 09:37 UTC · A kit, a loan, a clearance sale and two places to look for a game

The French META account checks a shipping invitation against a buyer’s choices and separates the rear lamps in Firebuino from the on-screen signal. For Caanoo the Korean loan conditions and launch sit beside the PC transfer procedure. The Wiz article traces the relocated controls and two incarnations of Boomshine2x. For Gizmondo, compare the company papers with what one buyer found at HMV. The Palm III chapter distinguishes software on the disc from later releases of Space Trader. Ten languages per exhibit in source. The published service is unchanged.

## 2026-12-20 · 09:39 UTC · Progress at 24 exhibits

Across the first 24 exhibits the ledger has 298 reference rows. This counts appearances, including two editions of the same release when the language matters. One route has all six new stops. The ten languages include the two additional web editions. The earlier device-size checks used a smaller collection.

## 2026-12-20 · 09:44 UTC · A sailing game, an organiser, a puzzle cartridge and a Finnish kit

For bada the Wave’s sailing game leads to its two Polish authors. A Microsoft stage transcript and the developer’s own news trace the games in the Pocket PC offer. The German Game Master account separates surviving Spanish instructions and a patent drawing from uncertain retail details. A Finnish magazine and a Toronto owner describe the tabs on a Pokitto. The Squiddy authors compare the seventh level with its PICO-8 original, including an experiment with the turn per frame. Ten languages each, awaiting build and publication.

## 2026-12-20 · 09:51 UTC · A cartridge window, two phone launches and a misplaced keychain

The Epoch account checks the window in the case and the purpose of its white insert. The first iPhone has separate stories for web games and motion controls. The Tizen text follows Samsung’s Z announcement and the Z1 that went on sale in India. TinyCircuits reported shipping early Thumby orders in December 2021. Two Thumby game files matched the catalogue hashes and the Tiny Annelid code explains the pacing. The four articles have ten editions. Public downloads have not been replaced.

## 2026-12-20 · 10:01 UTC · Dialling the dentist and changing sides at Connect Four

The Portfolio’s manual, 2TIC, two Chinese patent applications and a surviving CBE backup help distinguish what could be done on the hardware from what was proposed. For Microvision, check the 1979 score against the rule sheet. For Thumby Color, follow the vibration through the loss sequence in Bust a Thumb. Four more exhibits and reference labels in eight shared and two web languages. Verified source structure, no new binary or deployment.

## 2026-12-20 · 10:08 UTC · A timer, a hinge and a label promising 96 games

Trace MicroRace’s petrol consumption in source, distinguish two SnowFish trial periods, and follow the ordinary AA cells that gave the Series 3 its tilting keyboard. For Brick Game, distinguish the Mark II pictured here from two documented purchases in Spain. The ten texts for each exhibit and the reference map pass the structural checks. This remains source work.

## 2026-12-20 · 10:15 UTC · A second chance in Space Destroyer

The January 2019 change to Space Destroyer explains its three lives and the ship’s new freedom of movement. Memory and Space Destroyer match both the checksums and the cited Microsoft source blocks. Other records distinguish evidence for MRP on the E329, Sharp’s MessagePad hardware, and the experience of a single Tamagotchi owner. Ten editions each, source checks only.

## 2026-12-20 · 10:18 UTC · Staged web export from 58ac52f0

Edition 4203e155d5463e68 matched all 90 exhibit records on import, with 44 revised records, 214 chapters, 536 reference entries and six revised stops. The two extra website editions each contain the revised exhibits and first finished route. In Chromium, the NEC journey passed in ten languages at widths from 320 to 1360 px. Private evidence first44-import.log and per-language captures in first44. This is the local staging site. Remaining material still includes the older copy.

## 2026-12-20 · 10:24 UTC · A silent clock, a ninety-second trial and a one-dollar bet

Read the JR-55 alarm instructions in the context of the game. Compare one Nokia 215 Dual SIM trial with the earlier MRE demonstration. Two reviewers described their wager on the Zodiac. Distinguish the Lite FeatherWing from the later conference board and its unrelated LCD certificate. Both archived PewPew programs matched the signed hashes and the cited Python sources. Each article has ten editions. No new distribution.

## 2026-12-20 · 10:34 UTC · From a phone tariff to a train demonstration

Separate the French SFR review from the pictured Orange handset, early KTF service from the HTC Smart, and the Norwegian delivery report from the 9000 announcement. Trace a level of Vlak through the Czech developer’s code and identify Tiger’s blue Batman unit by its model number. All five exhibits include ten readings and per-passage evidence. Checked source assembly and attribution. No new device or publication claim.

## 2026-12-20 · 10:42 UTC · Which key moves the piece?

Read Finnish N900 keyboard coverage alongside the Blocks controls, distinguish the N9 demonstration from general MeeGo support, identify Tiger set 71-201 and trace PicoSystem’s shorter labels to the actual game source. Added commit dates for the Picopad code snapshots, distinct from software release dates. Verified source assembly with ten readings per record.

## 2026-12-20 · 10:47 UTC · Two different BlackBerry keyboards and a miniature cabinet

Give the Bold and Z10 separate accounts, from a BrickBreaker paddle to the launch demonstration and a timed game test. Follow Tiny Arcade assembly from the first backers to a later kit, and verify which inputs move the two animals in Jumprope. The twelve maker handhelds now have ten complete editorial editions in source. No new public build.

## 2026-12-20 · 10:49 UTC · Sources for the guide’s own stories

At 304e1c93, 60 of 90 exhibits had 288 sections and 730 reference entries. All 12 maker devices now have compact readings, longer accounts and source topics in ten languages. Checked lengths in the maker group (47–65 words for Russian labels, 296–469 for the chapters). Added a separate route source option, tied to explicit citations only. Six tests passed including missing attribution, unused extra evidence, stage-specific topic labels and isolation of the following stop. A pinned import for 304e1c93 matched all 90 records including unrevised texts. Shared digest 2b8aa6c36bdc3ab9ef60798d58f44ecd1405da23e216df8953249519bc0b4d73. Arabic and Hebrew coverage is currently 60 exhibits and one tour each. Source and staging only.

## 2026-12-20 · 10:56 UTC · Danger, Tiger, Panic and Jolla

A beat sent by email, two siblings waiting for a turn at Wheel of Fortune, the pace of a crank and a call planned in the Helsinki queue. These four records pair contemporary coverage with hardware and developer accounts. The Playdate article separates the 2022 season from later offers. Validated in ten languages at source, pending publication.

## 2026-12-20 · 11:06 UTC · From a piece of graph paper to a two-kilometre race

Two walks, twelve stops and all ten languages. Design for an 84 × 48 screen, solve a game of sticks, compare three frog crossings and trace the two versions of Radical Racing. Five pinned references for the tiny games add version-specific evidence without changing the exhibit links. The manuscripts and saved route IDs remain in sync. Source checks passed, deployment is pending.

## 2026-12-20 · 11:07 UTC · School bags, a pen and the first Lumia

Two Chinese dictionaries, V.Smile Cyber Pocket, Firefox OS and Windows Phone 7 are reviewed in all ten reading languages. A Taiwanese report and a mainland owner place the NC1020 in 2001, ahead of a spring 2002 advertisement. The BBK game frame is a reconstruction. The Windows Phone demonstration predates the Lumia 800. Verified source records only.

## 2026-12-20 · 11:17 UTC · Two generations on the same shelf

The fx-9860GII shown here now carries its 2009 date, with the first fx-9860G in 2005 and an early game from 2007 treated separately. Records for Leapster, Nokia 8110 4G and Zeebo include accounts of play and purchase in the relevant markets. The published identifiers and image licences are preserved. Ten-language source check, no deployment yet.

## 2026-12-20 · 11:20 UTC · Where a dot goes and what a byte buys

Two walks, twelve stops. Milton Bradley’s instructions, an unfinished virtual cat and Pope’s prototype point to the details that give movement away. For the next walk the numbered Sudoku J2ME 0.1 package was verified by hash and its 80 distinct puzzle lines counted before comparing the icon. The memory figures for Connect Four, Barbarians, Brick Game and Ardynia are scoped to their editions. Ten languages checked in source.

## 2026-12-20 · 11:27 UTC · Browser games, mobile animation and school hardware

The new exhibits trace a documented edge in Canabalt, the difference between Nokia 6300 and 6300i, a Prizm demo tested both on a simulator and on an fx-CG20, and what a Didj buyer had to download. Checked the text and references across eight app and two additional web languages. Local website pass at 4836293e matched the source export, including the initial five reviewed tours. No change to the live site or installed catalogues.

## 2026-12-20 · 11:35 UTC · Two players and a page of tiny print

Kept two routes distinct. Armanto’s recollection, a Java input rule, the Siemens camera experiment and tabletop hockey explain how games felt in the hand. A scanned order form, Japanese puzzle service and Korean billing release show how games reached a phone. Verified both complete itineraries and all ten language sets. This is a source checkpoint.

## 2026-12-20 · 11:37 UTC · Names on a calculator, tracks on a music player

Followed the Word Ace designer’s recollection and compared the first Palm Pre’s launch and manual. Added the route into LeapWorld, two separate releases named 2048.tns and Audiosurf Tilt for Zune HD. All four reviewed with their language and source records. Checked the source export, publication and a new signed catalogue still pending.

## 2026-12-20 · 11:48 UTC · From a game patch to a misprinted price list

Revised four articles and their ten editions. Checked instructions for continuing a saved game on a Chinese electronic dictionary, the different Siemens S65 review units and the SD card supplied with a Motorola ROKR E6. Reopened Goldnation’s US order form and called out the nonexistent day in the printed deadline. Evidence and export checks cover the source edition only.

## 2026-12-20 · 11:50 UTC · Twelve stops for music and three-dimensional games

The Zune demo and a Windows Phone shop release carry different names in the author’s posts. Phase and Tap Tap Revenge differed in whether the player could use a personal playlist. The Ridge Racer accounts separate two Japanese phones. The N-Gage manual distinguishes a tap from a held key. Checked both routes in all ten languages against these records and preserved their play prompts. Source only.

## 2026-12-20 · 12:01 UTC · School games, telephone menus and the timing of a note

Traced a route through Korean network portals, a school shop and an offer with a dictionary. The sound walk follows two Japanese player accounts, the talking baseball manual and an Arduboy test program in which the label and the sound command disagree. Reviewed the indexed Tiger manual pages and noted that a later direct download was denied. Ten editions checked in the source tree. A staged export through 2c0ca5a1 passed the browser journey in all ten locales.

## 2026-12-20 · 12:09 UTC · Three walks through displays, controls and separate releases

Followed poses on a printed diagram, compared two Finnish phone tests a decade apart, and traced Pac-Man across European and Japanese services. Checked the one-month BREW offer in all ten languages. Retroguru’s GP2X and Caanoo archives match the two supplied files. Compared the level data directly and preserved both package hashes. This checks the contents of the downloads, not gameplay. Source edition only.

## 2026-12-20 · 12:10 UTC · All ninety exhibits now have reading editions

Checked the A320 display test, the local link on the A330, two names on Magic Tower, the ROKR Z6 key assignments and an owner’s way of telling the Letcool controllers apart. Ten localized editions for every exhibit now have a compact label, a longer account, reading links and an evidence record with limits. This is the source milestone. Tours, catalogue entries, publication and final device checks are tracked separately.

## 2026-12-20 · 12:12 UTC · Ninety exhibits in the website staging build

The import at 82dbb428 matched all 90 source exhibits and the 14 revised routes in ten languages. The eight-language digest starts with 31eeb0a30a98, the web digest with 53990ab93a49. Checked the NEC journey in ten browser configurations, widths 320 to 1360. The median Russian short label has 58 words. Reading the label and all its sections takes about 476 words at the median. Production, the game catalogue revision and the final APK remain separate steps.

## 2026-12-20 · 12:17 UTC · Balls, phones, prices and five-minute interruptions

Followed brick-breaking controls from Microvision to Playdate, compared two ways of holding a phone, checked American game pricing against an FCC filing and paired the five-minute waits in Donkey Kong II and Tamagotchi. Corrected the Goldnation citation after magnifying the first line. The list prints 9025 next to UPC 751688092053 while the box says 9205. All ten price paragraphs now identify the package by its contents. Half of the routes are revised in source. All 45 current game downloads matched their catalogue hashes. This check identifies the editions, not their playability.

## 2026-12-20 · 12:25 UTC · From a dentist’s number to the price of a cartridge

Follow the Portfolio’s dialler and the 9000 Communicator’s shared contacts, compare trial periods and ways to order software, work out a 1993 US mail order with shipping, and trace the different things that moved across phone operating systems. A photograph identifies the four games on CB035. The Brazilian pack-in and the offer to phone manufacturers in Shanghai went to different customers. Four routes in the eight Android and two further browser languages, including new stop-level evidence. Source checkpoint, no live promotion.

## 2026-12-20 · 12:32 UTC · Game provenance and a Classic reading path

The first seven game files have edition-specific evidence. The two Sudoku photographs are byte-identical to John Woodell’s files. The Sudoku, Retro Snake and Lost Keep cover pixels match the respective JAR icons. Added separate labels for the author’s photos, the game icons, the enlarged doughnut and captures. Classic can read a signed description and reach the same sources and corrections from its licence sheet. Fixed mixed-script Hebrew device terminology. Copy is in local review until the complete signed payload is prepared. No package, website or feed promotion at this checkpoint.

## 2026-12-20 · 12:33 UTC · Three players at a table, Game Boy challengers and the two Xumps

The Chinese itinerary compares a card game listing, a preserved bidding screen and a proposal for a computer opponent. The cartridge route separates national bundles, screen sizes and the meaning of B in two falling-block games. The Linux route distinguishes XUMP3D, the Wiz contest build, the GP2X and Caanoo versions and the OpenDingux edition using the team’s own credits and readme files. Aligned a Brazilian Portuguese console reference. Ten locale source files per route, checked before integration, no binary publication.

## 2026-12-20 · 12:38 UTC · Game notes through DockPush

Twenty game editions now have source and image records. Re-read the C, JavaScript and Lua projects at their published revisions. On the first LampGrid board the two moves can be undone by pressing those two cells again. A mark in SunDial narrows from 14 degrees per side to six. The Czech package descriptions for PicoRacer and Pico Wing identify two Maker Class games. Their code names the Kenney art packs and their separate CC0 terms. Both MakeCode main.ts files match the upstream example blocks after trimming surrounding whitespace, including the game in memory.md with the unrelated Sorting Algorithms heading. Text is being prepared off the signed branch of the catalogue. No release, download or compatibility change.

## 2026-12-20 · 12:40 UTC · Press a key, send a file or challenge a rider

Three tours follow actual actions through the phone and console interface. Match the 6600 and both N-Gage machines with contemporary reviews, use Tiger’s phone book and the single Resident Evil 2 save, and tell local Bluetooth races apart from uploaded runs on N-Gage Arena. Recorded testimony about unfinished software is kept separate from release evidence. Checked 18 stops in the ten language files. Game copy through OrbitStop remains on disk pending signing.

## 2026-12-20 · 12:46 UTC · Eleven pocket games from SwitchRail to HarbourHop

Verified the distribution digest for each edition and matched the package to its published code and two frame records. Read the movement rules to distinguish a brief upward dash from invulnerability and a turn spent waiting from a pause. Game copy through HarbourHop is staged locally in ten languages. This commit records the evidence without changing downloads.

## 2026-12-20 · 12:47 UTC · A key, a virtual pet and a lost download

The route through six control schemes follows the number 2 from a Java keypad to Tony Hawk on N-Gage. Two owners’ diaries let visitors follow a virtual pet through a day and find out why the phone edition could skip the night. A third tour distinguishes a deliberate trial limit from missing levels and a Flash port from emulation. Eighteen stops with aligned source assignments in ten languages. Corrected an earlier log heading to name SwitchRail as the first game of that group.

## 2026-12-20 · 12:49 UTC · A second reading in ten languages

Compared five accounts across languages. A web preview of the T300 ran on the publisher’s page, the two Graffiti letters in Space Trader opened trading screens, and the iPhone release of Sky Force belonged to Infinite Dreams. The name, button, currency and date checks are recorded by exhibit in language-review.tsv. The second pass is an AI-assisted cross-check without a claim of native-speaker approval.

## 2026-12-20 · 12:55 UTC · The 45 distributed games

The 45 real packages on 22 shelves match their respective catalogue SHA-256 digests. All 90 frame records and 63 source assignments are accounted for. The last set distinguishes the actual numeric bindings, win conditions and screen rules of eight phone games and verifies the gesture and merge handlers in the Tizen 2048 package against TizenTeam’s source. All 450 localized descriptions are staged off the signed catalogue. A field comparison found no change to edition identifiers, package URLs, sizes, credits, licences, genres, media, firmware or app update offers.

## 2026-12-20 · 12:57 UTC · Two versions of a kingdom and two uses for a calculator

Follow the mystery in Dawnstar, compare the N900i and P900i adventures, visit a town on a Chinese dictionary and meet bosses named for CipSoft staff. Calculator stops invite a reader to run a three-line graphic experiment or work out how a BASIC game prices a mole. School handhelds lead from two possible answers on the printed page to a MakeCode scoring bug. Source links and translated narration for eighteen stops checked and integrated.

## 2026-12-20 · 13:00 UTC · Reading the mark on a glass

The Root Bear note now distinguishes the fill mark from the rim, explains settling foam and separates the real crank from the default emulator controls. Its three visitor references, additional cross-checks and ten localized texts travel with the exhibit. A revised bundled note can supersede the original unsourced download while retaining the independent update ID. Seven compiler tests passed, including separation of note and chapter citations. The Playdate example does not add a game to the catalogue.

## 2026-12-20 · 13:03 UTC · Seven more cross-language readings

The Bubblets score table has more than one entry with the same name. The rewritten passage specifies a table row, rather than a lifetime number of games. Checked the optically inspected boards and five assembly stations in Psion News, the dedicated keyboard controller mentioned by Atari and the virtual Graffiti 2 panel in Tony Smith’s Zodiac review. Reviewed the input sequence on iPhone, Newton and the Nokia Communicator. Checked seven compiler tests and the stable English labels.

## 2026-12-20 · 13:07 UTC · From the schoolbag to the last button on the tour

All 36 tours now have six edited stops each in eight Android and two additional website languages. Chinese dictionary owners, the Fu Mo Ji tool release and a comparison of Lava memory limits inform route 32. Route 36 follows the changing jobs of a button, from Indy 500 to the two games visitors can try at the end. The edition and referral tests ran locally. Deployment and independent language checks are pending.

## 2026-12-20 · 13:12 UTC · A key release, a screen size and a game called 2003

Read fourteen more exhibits across the ten editions. The BBK panel now labels the 159 × 96 figure as an emulated frame. The Fu Mo Ji interview distinguishes finishing the program, the final test and the subsequent forum post. Other corrections identify the Finnish N900 key pairs, the game called 2003, the exact GP2X labels and the controls required to start a Cybiko match. Recorded editorial and regression rules and the API 30 Playdate check.

## 2026-12-20 · 13:17 UTC · Opening the installed edition without a second download

The compiler now compares the exact individual export bytes with the APK reading index. Signed catalogue matches use the packaged text. If a replacement is pending, the reader keeps the last good copy. The Playdate note and the full bibliography have separate link rows. Eight compiler tests and two coverage tests passed. New emulator cases for the upgrade and the two links await the next private build.

## 2026-12-20 · 13:23 UTC · What did a download count?

Revisited fifteen histories in ten languages. Sky-mobi counted requests to download or access a feature. The two fiscal 2011 rows disagree by 0.8 million. Both support the article’s rounded lower bound. Other checks separate the two-minute demos on a Wave, the original and updated Pong speeds and the US and European launch from the second Japanese Tamagotchi. Added the 5c264492 emulator results.

## 2026-12-20 · 13:26 UTC · One player’s score and another’s doubts

Thirteen more articles checked in ten languages. Attribute the disputed BrickBreaker score to the player who claimed it. Separate WAP access from the SMS charge for extra levels. Restore the dock in the R-Zone manual and the difference between an unlock code and a character on Game.com. In the A330 instructions, count the downward presses separately from A.

## 2026-12-20 · 13:31 UTC · What did the player choose?

Checked twelve more histories in ten languages. Separate the three difficulty settings in Catcher Fields from guesses and Star network sessions from the extra HTTP session. The Flash Lite entry credits Index with developing Q-JAM. The report does not identify the person who demonstrated it.

## 2026-12-20 · 13:37 UTC · Ninety exhibits through the translation check

Applied the final 24 comparison reports. Checked 10 and 50 KB for the N503i, the two cameras’ settings for EZplus, early Z6 timing, 271 orders versus 400 units for Thumby Color and 200 versus 240 lines on PicoPad. The ledger records what each comparison covered. Corrected the Q-JAM summary in this journal.

## 2026-12-20 · 13:40 UTC · A route back to the same stop

Checked the 36 routes and 45 editions against their evidence in [the comparison log](route-game-review.tsv). Corrected the July wording for KTF, obstacle count in MoonVault and relative crank movement in TideLock. Exported 127 reading files (4,370,217 bytes) for the catalogue before pinning their download URLs. The new game copy is still staged for signing. No public APK release.

## 2026-12-20 · 13:41 UTC · Catalogue 25 staged for delivery

At 6227c261 all 127 HTTPS downloads matched the new APK index. The signature validates against the embedded public key. The 45 translated game records preserve all package and licensing fields. Eight compiler, two coverage and two endpoint tests passed. The previous signed feed is still live.

## 2026-12-20 · 13:43 UTC · Public setup notes in ten languages

The site can now import directions for all 59 public ARM64 players from the same inventory as the catalogue. For Psion, the Series 3 story is separate from EPOC32 installation. For the first MessagePad the player needs a later ROM. The other 31 entries retain historical and format information. Eight compiler tests passed and the app digest stayed unchanged.

## 2026-12-20 · 14:07 UTC · Published website and signed catalogue 25

The [acceptance report](../../docs/checks/2026-12-20-museum.md) records the ten published languages, 102 matching Android assets, all 127 verified reading downloads and public RC 10 opening the new Nokia label. The full reader is in a private APK. The public site at main-sites 96789e1 and the shared import at 0b1cd01c agree. The media index now points to the reviewed evidence for the 86 exhibits used in tours. All nine edition tests passed. The register marks private-apk for the full Android edition and web-live for the deployed website.

## 2026-12-20 · RC 11 distribution

The [release record](../../docs/checks/2026-12-20-rc11.md) covers both public APKs, the separate tester build, public catalogue 26 and the in-app upgrades. All 352 register entries now mark the released Android edition. The museum content is unchanged from catalogue 25. The website update only changed download information.
