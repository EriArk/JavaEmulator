# IV. Игровая инженерия / Game engineering

Editorial manuscript • 2026-12-11 • EN/RU canonical copy. See ../README.md for source, media and gameplay rules.

## 19 — Меньше пикселей — больше фантазии / Fewer pixels, more imagination
**Route:** microvision → gameking → pewpew → thumby → arduboy → playdate

### 1. microvision — Который из них я? / Which square am I?
Дайте глазам секунду привыкнуть к экрану Microvision. В игре Cosmic Hunter мигающий чёрный квадрат — это вы. Тот, что быстро носится по полю, — ваша добыча. А двадцать два неподвижных квадрата — преграды. Поймали зверя? Взгляните на преграды ещё раз. Одна из них пустилась наутёк.
Give the Microvision display a moment. In Cosmic Hunter the black square that blinks is you. The one rushing about is your prey. The twenty-two that stay put are obstacles. Catch the creature and watch the obstacles again. One of them has just made a run for it.
**Evidence:** microvision:13

### 2. gameking — Взлётная полоса из точек / Landing on a strip of dots
На экране GameKing 48 точек в ширину и 32 в высоту. Во встроенной игре с названием «2003» присмотритесь к самым маленьким самолётам. Их легко сбить. По крупным реактивным придётся стрелять подольше. А вот палубе авианосца вы обрадуетесь. Там можно заправиться.
The GameKing has 48 dots across and 32 down. In its built-in game called 2003, look for the smallest aircraft. Those go down easily. The big jets take much longer to bring down. And when the deck of an aircraft carrier comes into view, it’s a welcome sight. That’s where you refuel.
**Evidence:** gameking:6 gameking:1

### 3. pewpew — Три огонька / Three lights to follow
Теперь у нас восемь рядов по восемь огоньков. В игре Snake Радомира Доперальского на PewPew Lite голова змейки светится одним цветом, яблоко — другим. Съешьте яблоко и следите за клеткой, которую только что покинули. Она загорится третьим цветом. У змейки вырос первый кусочек хвоста.
Now we have just eight rows of eight lights. On a PewPew Lite, the head of the snake in Radomir Dopieralski’s Snake is one colour, the apple another. Eat the apple and keep an eye on the square you’re leaving. It takes on a third colour. Your snake has grown its first bit of tail.
**Play:** pypewpew/game-snake, if a matching authorized copy is available.
**Evidence:** pewpew:2 pewpew:12

### 4. thumby — Как червячку найти обед? / How does a worm find lunch?
На первой Thumby цвета исчезли. В Tiny Annelid Мейсон Уотмо нарисовал червячка цепочкой пустых квадратиков. Еда — закрашенный квадрат. Следите за ним. На полсекунды он сжимается до четырёх точек в центре. Ещё на полсекунды заполняет клетку целиком.
On the first Thumby we’ve lost the colours. Mason Watmough drew the worm in Tiny Annelid as a string of hollow squares. Its food is a solid one. Keep watching. For half a second it shrinks to four little dots in the centre. For the next half second it fills the whole square.
**Evidence:** thumby:7

### 5. arduboy — Шесть рисунков кошки / Six drawings of a cat
В 2019 году программист под ником Fieel учил белую кошку ходить по экрану Arduboy. Кошка на рисунках ShepardSkin занимала по высоте половину экрана. В этом прототипе легко разглядеть её походку. Каждые двенадцать кадров кошка меняет позу и сдвигается на точку влево. После шестого рисунка в ход опять идёт первый.
In 2019 a programmer called Fieel was trying to get a white cat to walk across an Arduboy. The cat, drawn by ShepardSkin, took up half the height of the screen. The prototype gives us a slow look at its walk. Every twelve frames the cat changes pose and moves one dot to the left. After the sixth drawing we’re back at the first.
**Play:** a locally available Arduboy game; compare silhouette readability with Thumby.
**Evidence:** tour-19:1 tour-19:2 arduboy:8

### 6. playdate — Целый лист носов / A sheet full of noses
В игре Mars After Midnight для Playdate вы встречаете посетителей центра помощи марсианам. Откуда столько разных лиц? В 2021 году Лукас Поуп показал свои первые опыты. Он рисовал носы, глаза и рты на бумаге в бледно-голубую клетку. После сканирования программа убирала разлиновку, выстраивала черты лица рядами и даже умела растянуть рот в улыбке.
In Mars After Midnight for Playdate, you check the visitors at a Martian support centre. Where did all those faces come from? In 2021 Lucas Pope showed his first experiments. He drew noses, eyes and mouths on paper with a pale blue grid. His program wiped the grid away after scanning, assembled the features in rows and could even bend a mouth into a smile.
**Evidence:** tour-19:3 tour-19:4

## 20 — Магия нескольких килобайт / The magic of a few kilobytes
**Route:** microvision → java-me → psion3 → brick → arduboy → pewpew

### 1. microvision — Два ответа на один вопрос / Two sizes for one game
Сколько места занимала игра Connect Four для Microvision? Тут даже номер картриджа не поможет. В 1979 году под номером 4971 у Milton Bradley вышли две версии. У каждой внутри свой процессор. В каталоге MAME программа для Intel 8021 занимает 1024 байта. Для Texas Instruments TMS1100 — вдвое больше.
How big was Connect Four on the Microvision? Even the number on the cartridge won’t settle it. In 1979 Milton Bradley used 4971 for two versions. Each carried its own processor. In the MAME catalogue the program for the Intel 8021 takes up 1,024 bytes. The one for the Texas Instruments TMS1100 takes twice as much.
**Evidence:** microvision:9 microvision:10

### 2. java-me — Значок тяжелее восьмидесяти головоломок / An icon bigger than eighty puzzles
Откроем файл JAR с игрой Джона Вуделла Sudoku J2ME версии 0.1. Размер загрузки — 40 166 байт. Как думаете, что занимает больше места, сами головоломки или значок? Распакуем и посчитаем. Четыре текстовых файла с восемьюдесятью судоку вместе занимают 6560 байт. А картинка со стороной всего в сорок точек — 10 973.
Let’s open the JAR file for John Woodell’s Sudoku J2ME 0.1. The download is 40,166 bytes. Which takes up more space inside, the puzzles or the icon? Take them out and measure. The four text files with eighty puzzles together weigh in at 6,560 bytes. The little picture, forty dots on a side, takes 10,973.
**Play:** inspect the actual file size of a locally imported Java ME game; play long enough to see reused tiles or sprites.
**Evidence:** tour-20:1 tour-20:2 java-me:9

### 3. psion3 — Как сохранить двенадцать городов / Saving twelve cities
В игре Barbarians Дамиана Уокера нужно оборонять двенадцать городов и платить жалованье солдатам. Сколько места для этого отвести на Psion Series 3? Около 32 КБ под файлы игры и ещё столько же оперативной памяти на время партии. Чтобы вернуться к своей империи завтра, хватит сохранения размером примерно в полкилобайта.
In Damian Walker’s Barbarians you have twelve cities to defend and armies to pay. Where does all that fit on a Psion Series 3? About 32 KB for the game files, another 32 KB of working memory while you play. And the file that will let you come back to your empire tomorrow? About half a kilobyte.
**Evidence:** psion3:8 psion3:9

### 4. brick — Откуда такой большой файл? / The biggest file of the three
Загадка из каталога MAME для этой модели Brick Game. Программа занимает 4096 байт, музыка — ещё 640. На что же понадобилось 160 500 байт? Присмотритесь к контурам клеток. В большом файле хранится рисунок, который понадобился для воспроизведения экрана на компьютере. У самой игрушки экран уже был.
Here’s a puzzle from the MAME catalogue for this Brick Game. The program occupies 4,096 bytes and the music another 640. What could possibly need 160,500 bytes? Look at the outlines of the little cells. That big file is the drawing used to reproduce the display on a computer. The toy already had a screen.
**Evidence:** brick:3 brick:4 brick:9

### 5. arduboy — Почём один поворот / The price of a turn
Мэтту Гриру нужно было уместить приключенческую игру Ardynia для Arduboy в 28 672 байта. Чтобы показать вращение бумеранга, требовалось четыре рисунка. Грир оставил один. Остальные процессор получал, отражая картинку по горизонтали, по вертикали или по обеим осям сразу. На рисунках сэкономили 48 байт. Зато при каждом броске процессору прибавлялось работы.
Matt Greer had 28,672 bytes to fit his adventure Ardynia on an Arduboy. A spinning boomerang took four drawings. Greer kept just one and let the processor flip it horizontally, vertically or both. That saved 48 bytes of pictures. The processor had a little more work to do every time the boomerang flew.
**Play:** an authorized Arduboy title; inspect its actual package size separately from device ROM/RAM capacities.
**Evidence:** tour-20:3

### 6. pewpew — Карта подождёт / The map can wait
18 октября 2017 года Радомир Доперальский перенёс игру с компьютера на настоящую PewPew. Герой, крошечная точка, бегал по карте, а та прокручивалась следом. У приставки закончилась память. Программист переделал устройство игровых объектов. Заранее отвёл в каждом строго определённое число ячеек для данных. На следующий день игра заработала. Затею подгружать карту по частям можно было пока отложить.
On 18 October 2017, Radomir Dopieralski tried moving a game from his computer to a real PewPew. His hero was a dot on a scrolling map. The handheld ran out of memory. He changed how the program organised its objects, giving each a fixed set of places to store its data. The next day he had the game running. His plan to load the map a little at a time could wait.
**Evidence:** pewpew:8 pewpew:9 pewpew:10

## 21 — Третье измерение в кармане / A third dimension in your pocket
**Route:** mophun → java-me → brew → n-gage → symbian → iphone-os

### 1. mophun — Два ралли / Two rallies
В сентябре 2002 года читатели шведского журнала Mobil могли сыграть в Rally от Synergenix прямо на сайте Mophun. Вокруг игры красовался нарисованный Sony Ericsson T300. Обратите внимание на названия. В мае следующего года студия представила движок Mophun 3D, а к декабрю на нём вышла Rally Pro Contest. Двенадцать трасс и четыре пейзажа. Приглядимся к обочине.
In September 2002 a Swedish reader could try Synergenix’s Rally on the web, framed by a picture of a Sony Ericsson T300. Watch the names. The studio announced its new Mophun 3D engine the next May. By December it had a game called Rally Pro Contest, with twelve tracks in four different settings. Let’s have a look at what goes into a roadside view.
**Evidence:** mophun:6 mophun:8 tour-21:1

### 2. java-me — Дерево всегда к нам лицом / A tree that always faces you
Поставим у дороги плоский рисунок дерева. Повернём его к зрителю и будем увеличивать по мере приближения машины. На телефонах с дополнительной библиотекой Java для трёхмерной графики, JSR 184, так мог работать объект Sprite3D. А можно было тем же способом подписать имя гонщика над машиной и оставить буквы одного размера на любом расстоянии.
Imagine a tree beside the road. Give it a perfectly flat picture and keep that picture facing the screen. As you drive closer, let the picture grow. On a Java phone with the optional JSR 184 graphics package, a programmer could use a Sprite3D for this. For the driver’s name above a car, the very same tool could keep the lettering a constant size.
**Play:** a verified local JSR-184 Java ME title; compare with a 2D Java game.
**Evidence:** tour-21:2 tour-21:3 tour-21:9

### 3. brew — Занос на ощупь / A skid you could feel
В японской версии Ridge Racer для J-SH53 разработчикам пришлось выбирать между музыкой и визгом шин. Оставили музыку, а о заносе предупреждала вибрация. В августе 2005 года вышла версия для BREW, поначалу только на W31SA. В ней можно было доверить газ автоматике и сосредоточиться на следующем повороте.
For the Japanese J-SH53 edition of Ridge Racer, the developers had to choose between music and the squeal of tyres. They kept the music and let the phone vibrate. In August 2005 the BREW edition arrived, initially for the W31SA alone. Here you could let the car accelerate on its own and concentrate on the next bend.
**Evidence:** tour-21:4 tour-21:5

### 4. n-gage — Обзор на девятке / Nine for a better view
Подведём Лару Крофт к обрыву в Tomb Raider для N-Gage. При стандартной раскладке ведите Лару вперёд, удерживая семёрку. Она дойдёт до самого края и не сорвётся. Остановитесь. Короткое нажатие на девятку поставит камеру у неё за спиной. Так удобнее наметить прыжок. Если удерживать девятку, крестовиной можно осмотреться.
Stand Lara Croft near a drop in Tomb Raider for N-Gage. With the original controls, holding 7 lets you walk her right up to the edge without falling. Stop. A tap on 9 puts the camera behind her, handy for lining up a jump. Hold 9 and use the direction pad to look around.
**Play:** a local original N-Gage 3D title, such as Tomb Raider if the exact edition is available.
**Evidence:** tour-21:6

### 5. symbian — Плоский мир с высоты / A flat world seen from above
Помните наше плоское дерево в объёмном мире? Взглянем сверху на поле боя в Sky Force, которую польская студия Infinite Dreams выпустила для Symbian в 2004 году. Здесь многое устроено наоборот. Под самолётом проплывает плоский рисунок. На нём расставлены объёмные предметы, на поверхности которых натянуты картинки. Некоторые из этих предметов можно взорвать.
Look down on the battlefield in the 2004 Symbian game Sky Force. Much of what you’re flying over is a flat drawing. The Polish team at Infinite Dreams put three-dimensional objects on top, covering their surfaces with pictures. Some of those objects you could blow up. Now think back to our flat tree standing in a world with depth.
**Evidence:** symbian:7 symbian:8

### 6. iphone-os — Под горку / Rolling downhill
Чтобы скатить с горки шар с обезьянкой в Super Monkey Ball от Sega, надо было наклонить iPhone. И так на 110 трассах. Итан Айнхорн из Sega вспоминал, что для многих игроков управление оказалось слишком чувствительным. Обсуждали в команде и экранный джойстик. К выходу игры в 2008 году его сделать не успели.
To get a monkey in a ball down a slope in Sega’s Super Monkey Ball, you tilted the iPhone. On the original 2008 release there were 110 courses to negotiate this way. Sega’s Ethan Einhorn recalled that many players found the steering too sensitive. The team had considered a joystick on the screen. There wasn’t time to put it in.
**Evidence:** tour-21:7 tour-21:8

## 22 — Искусство неудобного управления / The art of awkward controls
**Route:** java-me → psion3 → newton → palm-os → n-gage → playdate

### 1. java-me — Куда ведёт двойка? / Which way is 2?
Найдите пятёрку на телефонной клавиатуре. Цифры 2, 4, 6 и 8 вокруг неё образуют крест. В документации Java для телефонов с MIDP 2.0 есть пример, как его использовать. Нажимаете двойку, а игра получает команду «вверх». На другом телефоне ту же команду могла послать стрелка. Запомните двойку.
Find the 5 on a phone keypad. The 2, 4, 6 and 8 around it make a little cross. Java’s MIDP 2.0 manual suggests a way to use it. Press 2 and the game gets the message “up”. On another phone an arrow key might send the same message. Keep an eye on that 2.
**Play:** a local keypad game; compare directional keys with a physical controller mapping.
**Evidence:** tour-22:1 java-me:7

### 2. psion3 — Кого впустит Esc / Esc lets them in
В стратегии Дамиана Уокера Barbarians у вас под руками клавиатура Psion Series 3, а под защитой двенадцать городов. Найдите город стрелками и нажмите Enter, чтобы узнать численность гарнизона. Пробел нужен для перемещения войск. А перед нажатием Esc подумайте. Вы закончите ход и дадите варварам возможность наступать.
In Damian Walker’s Barbarians you have a Psion Series 3 keyboard and twelve cities to defend. Use the arrows to find a city and press Enter to check the garrison. The space bar is for moving troops. Think twice before pressing Esc. That ends your turn and lets the barbarians advance.
**Evidence:** psion3:8 psion3:9

### 3. newton — Ржавчина в ванной / Rust in the bathroom
На Apple Newton улики можно искать пером. Пьер Дандюмон запустил на eMate 300 немецкую версию игры о Коломбо. На его снимке экрана Эрнст лежит в ванне. Коснитесь радиоприёмника на полке, и он появится крупным планом. А если коснуться душевой лейки, всплывёт заметка о ржавчине. Похоже, Эрнст редко пользовался душем.
On an Apple Newton, try looking for clues with a pen. In the German Columbo game that Pierre Dandumont tried on an eMate 300, Ernst is in the bath. Tap the radio on the shelf for a closer look. Tap the showerhead and a note mentions rust. Apparently Ernst seldom used the shower.
**Evidence:** newton:7

### 4. palm-os — Кто выстрелил в полицейских? / Who fired on the police?
Владельцы Palm жаловались Питеру Спронку на управление в Space Trader. Иной раз они так быстро стучали пером по экрану, что по ошибке нападали на полицейский корабль. Спронк советовал включить автоповтор. Пока обстановка не меняется, корабль раз в секунду повторяет попытку атаковать или улизнуть. Теперь главное — найти маленькую кнопку Int. Она остановит повтор.
Pieter Spronck heard from Palm players who tapped so fast in Space Trader that they attacked a police ship by mistake. He suggested turning on automatic repetition. Once a second, as long as nothing changes, the ship tries again to attack or flee. Now the button to find is the little one marked Int. It stops the repetition.
**Play:** a local stylus-oriented Palm game.
**Evidence:** palm-os:9 palm-os:10

### 5. n-gage — Снова двойка / Back to the 2
В Tony Hawk’s Pro Skater на первой N-Gage двойка включает скольжение на подвесках или на самой доске. Чтобы удержать равновесие на перилах, нажимайте на крестовине влево или вправо. А для поворота в воздухе потянитесь к единице или тройке. Если пальцы путаются, в настройках можно назначить трюкам удобные вам клавиши.
In Tony Hawk’s Pro Skater on the original N-Gage, 2 puts your skateboard into a grind or a slide. Left and right on the direction pad keep you balanced on the rail. For a turn in the air, reach for 1 or 3. Fingers keep getting tangled? You could assign your own keys to the tricks.
**Evidence:** n-gage:1

### 6. playdate — С перил на волну / From the rail to the wave
Сменим скейт на доску для сёрфинга. В Whitewater Wipeout на Playdate её поворачивает рукоятка. Разработчик Джайлз Годдард подсказал, как набрать скорость. Спуститесь по волне, поднимитесь обратно и попробуйте сделать пол-оборота или целый оборот. Снова вниз и снова трюк. Вскоре за один прыжок можно успеть обернуться три, а то и четыре раза.
Trade the skateboard for a surfboard. In Whitewater Wipeout on Playdate the crank turns the board. The developer Giles Goddard has a tip for picking up speed. Ride down the wave, head back up and try a half turn or a full spin. Come down and do it again. Soon there may be time for three or four spins in the air.
**Play:** a local crank-oriented Playdate game if input support is available.
**Evidence:** tour-22:2 tour-22:3

## 23 — Как звучали игры / How games sounded
**Route:** gamewatch → tigerlcd → java-me → mophun → symbian → arduboy

### 1. gamewatch — Жонглёр набирает темп / A juggler picks up speed
Начнём с двух мячей. Удержите оба в воздухе. Упустите хоть один, и игра окончена. В апреле 2010 года игрок из Японии распаковал переиздание Ball от Nintendo и рассказал, что заставляло его нервничать. Чем быстрее летели мячи, тем чаще пищала игра. В этом издании можно было нажать TIME и попробовать жонглировать в тишине.
Let’s start with a pair of balls. Keep both in the air. Drop one and the game is over. In April 2010 a Japanese player unpacked a reissue of Nintendo’s Ball and wrote about the strain of keeping up as the balls flew faster. Even the beeps got closer together. On this edition you could try the same trick in silence by pressing TIME.
**Play:** a supported local Game & Watch simulator or game; listen for event cues if audio is implemented.
**Evidence:** gamewatch:5 tour-23:1 tour-23:2

### 2. tigerlcd — Дайте судье договорить / Wait for the umpire
А теперь на трибунах шумят болельщики. В говорящей версии Tiger’s Baseball All Stars диктор зачитывает состав команды, слышен стук биты, судья объявляет аут. Попробуйте заменить подающего полевым игроком. В ответ раздастся короткий писк. Даже у кнопки выключения есть особое указание в инструкции. Прежде чем нажать OFF, дайте судье и диктору договорить.
Here comes a whole crowd. In the talking edition of Tiger’s Baseball All Stars, an announcer reads out the line-up, the bat cracks and the umpire calls you out. Try to replace the pitcher with a fielder and all you’ll get is a beep. Even the instructions for switching off have something to say about sound. Wait for the umpire and the announcer to finish speaking.
**Evidence:** tour-23:3

### 3. java-me — Последняя монетка / The last coin
Иногда тишину за вас выбирал программист. В 2003 году Мика Тамменкоски показал, как его команда приспосабливала игры на Java к разным телефонам. Посмотрите на пример с монетками. В одном варианте, когда вы подбираете последнюю, звучит особый сигнал и открывается бонусная игра. В следующем бонус остался, а строчку, которая воспроизводила звук, убрали.
Sometimes the programmer chose silence for you. In 2003 Mika Tammenkoski showed how his team adapted Java games for different phones. Look at the example with the coins. In one version the last coin earns you a special sound and opens a bonus game. In the next, the bonus game is still there. The line that plays the sound is gone.
**Evidence:** java-me:8

### 4. mophun — Кто выбрал мелодию? / Who chose the tune?
На Sony Ericsson T610 шли игры и для Java, и для Mophun. В Mophun программист мог узнать, что умеет телефон, и воспроизвести звук. А у владельца T610 была своя маленькая студия. В программе Music DJ можно было собрать из коротких музыкальных фрагментов файл MIDI. Поставьте его на звонок, и при следующем вызове услышите своё сочинение.
Sony Ericsson’s T610 ran both Java and Mophun games. Mophun gave programmers a way to play sounds and ask what the phone could do. You had a little music studio of your own on the T610. Open Music DJ and piece together short passages to make a MIDI file. Set it as your ringtone and you could hear your work on the next call.
**Evidence:** mophun:3 mophun:7

### 5. symbian — На старте слышна Amiga / An Amiga at the races
Обозревателю All About Symbian заглавная мелодия K-Rally напомнила компьютер Amiga. Стоит начать гонку, и в игре польской студии Infinite Dreams 2006 года зазвучит быстрое техно. Пальцу тоже приходится потрудиться. В версии для S60 3rd Edition клавиша 4 отвечает за газ, вверх — за пуск ракеты, вниз — за установку мины.
The opening tune of K-Rally reminded a reviewer at All About Symbian of the Amiga. Start a race in this 2006 game from the Polish studio Infinite Dreams and the music shifts to fast techno. A lot is happening under your thumb as well. On the S60 3rd Edition version, press 4 for the accelerator, up for a rocket and down for a mine.
**Play:** compare audio of a local Java game and a Symbian game. Do not present emulator limitations as original hardware characteristics.
**Evidence:** symbian:7 tour-23:4

### 6. arduboy — Засеките последнюю ноту / Time the last note
В программе для проверки звука ArduboyTones найдите такую последовательность. Высокое до, пауза и ещё одно до октавой ниже. Сколько должна звучать последняя нота? На экране написано 6000. В единицах этой программы это почти шесть секунд. Откройте исходный код и поднимитесь на две строки выше надписи. Динамику досталось 5000, почти на секунду меньше.
Here’s something to try with the test program for ArduboyTones. Look for a high C, a pause and another C an octave lower. How long should the last note last? The screen says 6000, nearly six seconds in the program’s units. Open the source and look two lines above that message. The speaker gets 5000, almost a second less.
**Evidence:** tour-23:5 tour-23:6

## 24 — Одна игра — десять устройств / One game, ten devices
**Route:** java-me → doja → brew → blackberry → n-gage → gp2x, caanoo

### 1. java-me — Две знакомые Motorola / The same two Motorolas
Отправимся вслед за Пакманом. В июле 2003 года Namco опубликовала расценки для нескольких стран. В Испании скачать игру через сервис Java у Telefónica стоило 3,50 евро. В Великобритании у оператора O2 — пять фунтов. Проведите пальцем по обеим таблицам до строки с телефонами. И там и там есть Motorola T720 и T720i. А теперь поищем Пакмана на японском телефоне.
We’re going to follow Pac-Man around the world. Look at the two price lists Namco published in July 2003. A download from Telefónica’s Java service in Spain cost €3.50. On O2 in Britain it was £5. Run a finger down each list to the phones. Both include the Motorola T720 and T720i. Now let’s find Pac-Man on a phone made for Japan.
**Evidence:** tour-24:1

### 2. doja — Четыре кнопки под экраном / Four buttons below the screen
В январе 2001 года Namco объявила, что первой её игрой для телефонов DoCoMo серии 503i станет Pac-Man. В марте японский обозреватель уже загрузил на свой D503i и Pac-Man, и Star Soldier. У телефона было четыре кнопки, назначение которых менялось в зависимости от программы. В Star Soldier работали только две слева. А в игре Mystery Block оживала третья.
In January 2001 Namco had picked Pac-Man to introduce its games for DoCoMo’s 503i phones. By March a Japanese reviewer had it on his D503i alongside Star Soldier. This phone had four keys whose jobs changed with the application. Star Soldier used just the two on the left. In a game called Mystery Block, a third button came to life.
**Evidence:** tour-24:2 tour-24:3

### 3. brew — Лабиринт на месяц / A maze for a month
Вернёмся в 2003 год. В сети KDDI появилась версия Pac-Man для BREW. В лабиринте по-прежнему можно было есть точки и на короткое время самому становиться охотником за привидениями. В сентябре игру предлагали за 30 иен. Загляните в условия акции. Деньги брали за скачивание, а право гулять по лабиринту истекало через месяц.
Back in 2003 Pac-Man turned up on KDDI’s network as a BREW game. The little dots and the chance to turn on the monsters for a few seconds went with him. In September you could get the game for 30 yen. Check the terms of that offer. You paid per download, but after a month your time in the maze was up.
**Evidence:** tour-24:4

### 4. blackberry — Сколько весит гонка / Check the file size
В марте 2010 года на сайте CrackBerry сравнили три версии Need for Speed Shift. Двухмерная гонка для BlackBerry Bold 9700 занимала около 650 КБ. Трёхмерная для Storm2 — 2,8 МБ. Версия для iPhone — 178 МБ. Вот только звук на iPhone легко было заглушить. Обозреватель жаловался, что стоит чуть сдвинуть руку и закроешь динамик.
In March 2010 CrackBerry put three editions of Need for Speed Shift side by side. The flat graphics of the BlackBerry Bold 9700 version fitted into a game of about 650 KB. The 3D game on the Storm2 took 2.8 MB. On the iPhone, 178 MB. The reviewer had one complaint about the iPhone. It was all too easy to cover the speaker with his hand.
**Play:** compare Need for Speed SHIFT on classic BlackBerry with an independently verified local mobile edition only if the edition mapping is known; otherwise compare control schemes.
**Evidence:** tour-24:5

### 5. n-gage — Два пробных заезда / Two test drives
Какая демоверсия Asphalt для N-Gage вам попалась? В 2004 году можно было скачать демоверсию Urban GT и погонять с другом по Парижу на Lamborghini Gallardo, соединив телефоны по Bluetooth. В 2007 году, в ожидании нового сервиса N-Gage, обозреватель опробовал Asphalt 3 на Nokia N81. После удара о стену машина сама проехала добрую часть трассы. Можно было даже не трогать телефон.
Which Asphalt demo have you found for N-Gage? In 2004 you could download a taste of Urban GT and take a Lamborghini Gallardo through Paris against a friend over Bluetooth. In 2007, waiting for the new N-Gage service, a reviewer tried Asphalt 3 on a Nokia N81. His car scraped a wall and kept going. It covered much of the track without a touch.
**Evidence:** tour-24:6 tour-24:7

### 6. gp2x, caanoo — Насчитайте десять / Find ten machines
Загляните в список загрузок на странице Xump. Успеете насчитать десять разных устройств, пока прокрутите его до конца? Найдите GP2X и Caanoo. У обеих версий номер 1.00. Для запуска на GP2X в папке xump лежит файл Xump.gpe. В архиве для Caanoo придётся открыть ещё одну папку xump внутри первой. Пусковые файлы разные, а вот файлы с уровнями maps.zda совпадают до последнего байта.
At the end of the Xump page, see if you can count ten machines before you reach the bottom. Look for the GP2X and Caanoo downloads. Both say 1.00. In the GP2X package, open the xump folder to find the launcher Xump.gpe. On Caanoo there’s another xump folder inside. The launchers differ, but the level files called maps.zda match down to the last byte.
**Play:** compare authorized Xump builds where available; do not infer shared save compatibility.
**Evidence:** caanoo:9
