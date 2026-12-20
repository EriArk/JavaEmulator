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

### 1. mophun — Глубина без огромного компьютера / Depth without a large computer
Мобильные игры изображали перспективу задолго до мощных смартфонов. Дорога, уменьшающиеся объекты и заранее подготовленные изображения могли создавать ощущение глубины. Не каждое трёхмерное впечатление означает полноценную геометрию.
Mobile games depicted perspective long before powerful smartphones. Roads, shrinking objects and prepared graphics could create a sense of depth. Not every three-dimensional impression implies full 3D geometry.

### 2. java-me — Геометрия на маленьком экране / Geometry on a small display
В Java ME появились дополнительные интерфейсы для трёхмерной графики, включая JSR-184. Но поддержка зависела от модели телефона. Одной версии игры иногда требовались упрощённые модели или иной способ отображения.
Java ME gained optional interfaces for 3D graphics, including JSR-184. Support depended on the handset model. A version of a game might need simpler models or a different rendering approach.
**Play:** a verified local JSR-184 Java ME title; compare with a 2D Java game.

### 3. brew — Ближе к возможностям аппарата / Closer to the device's capabilities
BREW позволяла создавать приложения с нативным кодом для совместимых телефонов. Это открывало другой путь к использованию графических ресурсов. Однако набор доступных возможностей оставался связан с конкретным железом и программным окружением.
BREW allowed native-code applications for compatible phones. This provided a different route to graphics capabilities. Available features still depended on the particular hardware and software environment.

### 4. n-gage — Консольные ожидания / Console expectations
N-Gage приблизила некоторые привычные консольные жанры к мобильному телефону. Трёхмерные сцены должны были оставаться читаемыми на небольшом портретном экране. Объём мира и удобство управления приходилось согласовывать.
N-Gage brought some familiar console genres to a mobile phone. Three-dimensional scenes had to remain readable on a small portrait display. World scale and control convenience needed to be reconciled.
**Play:** a local original N-Gage 3D title, such as Tomb Raider if the exact edition is available.

### 5. symbian — Один рынок, много конфигураций / One market, many configurations
На Symbian существовали аппараты разных поколений, с разными графическими возможностями. Поэтому надпись «3D» не описывает производительность и совместимость. Важно знать, какую именно модель имел в виду автор игры.
Symbian devices came in different generations with different graphics capabilities. A “3D” label therefore does not describe performance or compatibility. It matters which model a game author was targeting.

### 6. iphone-os — Управлять объёмом касанием / Controlling depth through touch
На раннем iPhone аппаратная графика сочеталась с сенсорным экраном и датчиками. Разработчики заново решали, как двигаться в трёхмерном мире без традиционного геймпада. Вычислительная мощность была лишь половиной задачи.
Early iPhone combined accelerated graphics with a touchscreen and sensors. Developers reconsidered how to move through a three-dimensional world without a traditional gamepad. Computing power was only half the challenge.
**Additional source:** https://jcp.org/en/jsr/detail?id=184

## 22 — Искусство неудобного управления / The art of awkward controls
**Route:** java-me → psion3 → newton → palm-os → n-gage → playdate

### 1. java-me — Клавиши 2, 4, 6, 8 / Keys 2, 4, 6, 8
Цифровая клавиатура становилась импровизированным игровым контроллером. Некоторые авторы использовали четыре направления вокруг пятёрки, другие — отдельный джойстик. Чёткий выбор действий был важнее сложных комбинаций.
A numeric keypad became an improvised game controller. Some authors used four directions around the five key; others relied on a separate joystick. Clearly chosen actions mattered more than elaborate combinations.
**Play:** a local keypad game; compare directional keys with a physical controller mapping.

### 2. psion3 — Целая клавиатура в ладонях / A full keyboard in your hands
Складной Psion давал доступ к множеству клавиш, но они не были расположены как кнопки геймпада. Для текстовых приключений это преимущество, для быстрого действия — не всегда. Форма устройства подсказывает жанр.
A folding Psion provided many keys, but they were not laid out like gamepad buttons. This benefits text adventures, not always fast action. A device's shape suggests suitable genres.

### 3. newton — Указать прямо на предмет / Pointing straight at an object
Стилус позволяет выбрать предмет там, где он находится, без перемещения курсора по всей сцене. Это естественно для головоломок и интерфейсов. Но рисовать на экране и одновременно удерживать устройство — тоже отдельный навык.
A stylus lets players choose an object where it is, without moving a cursor across the entire scene. This suits puzzles and interfaces. Drawing on a screen while holding the device is also a separate skill.

### 4. palm-os — Игра, рассчитанная на точность / A game designed for precision
На Palm небольшие элементы можно выбирать кончиком стилуса. Хороший дизайн учитывает размер области нажатия, меню и длительность сессии. Сравните это с игрой, где единственный выбор — шаг по сетке.
On Palm, small elements can be selected with the stylus tip. Good design considers target size, menus and session length. Compare that with a game in which the only choice is a step across a grid.
**Play:** a local stylus-oriented Palm game.

### 5. n-gage — Вернуть игровые кнопки / Bringing back gaming buttons
N-Gage добавила к телефону специально расположенные физические органы управления. Но это не превратило каждую игру в привычную консольную: портретная картинка и размеры корпуса оставались. Эргономика требует согласования всех частей.
N-Gage added dedicated physical controls to a phone. This did not make every game a familiar console experience: a portrait display and the case dimensions remained. Ergonomics requires all the pieces to work together.

### 6. playdate — Крутить, а не нажимать / Turning rather than pressing
Кривошип Playdate не нужен для обычной зарядки и не заменяет все кнопки. Он служит отдельным аналоговым способом взаимодействия. Автор получает возможность придумать действие, которое просто не существовало на цифровой клавиатуре.
Playdate's crank is not for routine charging and does not replace every button. It is a distinct analogue input. An author can invent an action that simply did not exist on a numeric keypad.
**Play:** a local crank-oriented Playdate game if input support is available.

## 23 — Игры, которые звучали иначе / Games that sounded different
**Route:** gamewatch → tigerlcd → java-me → mophun → symbian → arduboy

### 1. gamewatch — Сигнал как правило / A signal as a rule
В ранней электронной игрушке короткий звук мог сообщать о событии, даже если игрок не успел взглянуть на экран. Один сигнал обозначал ошибку, другой — действие. Звуковая обратная связь не требовала оркестра.
In an early electronic toy, a brief sound could announce an event even if the player had not looked at the screen. One signal meant a mistake, another an action. Audio feedback did not require an orchestra.
**Play:** a supported local Game & Watch simulator or game; listen for event cues if audio is implemented.

### 2. tigerlcd — Узнать героя по нескольким нотам / Recognising a hero in a few notes
Звуки небольших LCD-игр часто были очень простыми. Ритм и повторение помогали обозначить опасность или успех. Игрок связывал короткие сигналы с происходящим, придавая им смысл.
The sounds of small LCD games were often very simple. Rhythm and repetition helped signal danger or success. Players associated brief cues with what was happening, giving them meaning.

### 3. java-me — Мелодия как набор команд / A melody as a set of instructions
На многих телефонах MIDI был удобным способом хранить музыку без больших аудиофайлов. Но звучание зависело от синтезатора конкретной модели. Одна мелодия могла иметь разный тембр на двух аппаратах.
On many phones, MIDI was a convenient way to store music without large recordings. Its sound depended on the synthesiser in a particular model. The same melody could have a different timbre on two handsets.

### 4. mophun — Свой способ воспроизведения / Its own way of playing sound
Специализированные мобильные игровые среды предоставляли собственные интерфейсы звука. Автору приходилось учитывать и доступную память, и число одновременно звучащих событий. Универсальность формата не гарантировала универсального звучания.
Specialised mobile game environments supplied their own audio interfaces. An author had to account for available memory and simultaneous sounds. A common format did not guarantee a common sound.

### 5. symbian — От сигналов к звуковой сцене / From cues to a soundscape
Более мощные смартфоны позволяли использовать сложнее устроенный звук и записанные аудиофрагменты. Но громкоговоритель телефона по-прежнему отличался от домашних колонок. Звуковая композиция должна была оставаться разборчивой.
More capable smartphones allowed more elaborate audio and recorded clips. A phone speaker still differed from home loudspeakers. A game's sound design needed to remain intelligible.
**Play:** compare audio of a local Java game and a Symbian game. Do not present emulator limitations as original hardware characteristics.

### 6. arduboy — Ограничение становится стилем / A constraint becomes a style
В Arduboy простое электронное звучание уже является частью эстетики. Авторы используют длительность, высоту и последовательность тонов как выразительные средства. Новая техника не обязана отказываться от старого музыкального языка.
On Arduboy, simple electronic sound is part of the aesthetic. Authors use duration, pitch and sequences of tones as expressive tools. New technology does not have to abandon an older musical language.

## 24 — Одна игра — десять устройств / One game, ten devices
**Route:** java-me → doja → brew → blackberry → n-gage → gp2x, caanoo

### 1. java-me — Общий язык, разные экраны / A common language, different displays
Java ME обещала переносимость, но телефоны отличались размером экрана, памятью и необязательными API. Издатели выпускали разные сборки, порой с изменёнными картинками и уровнями. Название игры не определяет точную версию.
Java ME promised portability, but phones differed in screen size, memory and optional APIs. Publishers made separate builds, sometimes changing graphics and levels. A game's name does not identify its exact version.

### 2. doja — Другой профиль / A different profile
Японская DoJa тоже использовала Java, но её программные интерфейсы отличались от обычного MIDP. Перенос игры означал работу с кодом и особенностями сети. Смена профиля была больше, чем переименование файла.
Japan's DoJa also used Java, but its software interfaces differed from ordinary MIDP. Porting meant working with code and network-specific behaviour. Changing profiles was more than renaming a file.

### 3. brew — Другая среда исполнения / A different runtime
BREW давала ещё один способ создания мобильных игр. Игра с тем же сюжетом или названием могла иметь независимую реализацию для другой среды. Иногда от оригинала оставалась прежде всего идея.
BREW offered another way of creating mobile games. A title with the same story or name could have an independent implementation for another runtime. Sometimes what remained from the original was mainly the idea.

### 4. blackberry — Учитывать реальные кнопки / Accounting for the real buttons
Классический BlackBerry имел характерную клавиатуру и навигацию. Адаптация интерфейса меняла способ управления даже тогда, когда игра визуально оставалась знакомой. Удобный перенос уважает целевое устройство.
Classic BlackBerry had a distinctive keyboard and navigation controls. Interface adaptation changed the way a game played even when its visuals remained familiar. A good port respects its target device.
**Play:** compare Need for Speed SHIFT on classic BlackBerry with an independently verified local mobile edition only if the edition mapping is known; otherwise compare control schemes.

### 5. n-gage — Одно имя не делает платформы одинаковыми / One name does not make platforms identical
Картриджная эпоха N-Gage и поздний сервис N-Gage имели разные модели распространения и системные требования. Сохранение точного издания важно и внутри одного бренда. Это касается сохранений, файлов и игрового содержимого.
The cartridge era of N-Gage and the later N-Gage service had different distribution models and system requirements. Preserving the exact edition matters even within one brand. This applies to saves, files and game content.

### 6. gp2x, caanoo — Один исходный код, несколько путешествий / One source code, several journeys
У открытых портативок можно проследить перенос по исходникам и отдельным сборкам. Xump, например, имеет порты для нескольких устройств. Сравнение позволяет увидеть, где разработчик изменил управление или графику ради новой машины.
On open handhelds, ports can be traced through source and separate builds. Xump, for example, has ports for multiple devices. Comparison reveals where developers adapted controls or graphics for a new machine.
**Play:** compare authorized Xump builds where available; do not infer shared save compatibility.
**Additional source:** https://www.retroguru.com/xump/
