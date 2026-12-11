# IV. Игровая инженерия / Game engineering

Editorial manuscript • 2026-12-11 • EN/RU canonical copy. See ../README.md for source, media and gameplay rules.

## 19 — Меньше пикселей — больше фантазии / Fewer pixels, more imagination
**Route:** microvision → gameking → pewpew → thumby → arduboy → playdate

### 1. microvision — 256 точек для целого мира / 256 dots for an entire world
На экране Microvision всего 16 × 16 точек. В такой сетке нельзя нарисовать подробный пейзаж, зато можно показать мяч, препятствие и направление. Игроку требуется не фотография события, а понятный знак.
Microvision's display has just 16 × 16 dots. Such a grid cannot show a detailed landscape, but it can show a ball, an obstacle and direction. A player needs a readable sign, not a photograph of an event.

### 2. gameking — Фигура важнее деталей / Shapes matter more than details
GameKing показывает, как крупный контрастный силуэт заменяет множество деталей. Если игрок должен мгновенно отличить героя от врага, лишний пиксель иногда только мешает. Это урок визуальной ясности, полезный и на больших экранах.
GameKing shows how a large, contrasting silhouette can replace abundant detail. If the player must instantly tell hero from enemy, an extra pixel can sometimes get in the way. This lesson in visual clarity also applies to large displays.

### 3. pewpew — Восемь на восемь / Eight by eight
В PewPew игровое поле умещается в матрицу 8 × 8. Здесь одна светящаяся точка уже занимает заметную часть мира. Змейка или лабиринт читаются как система правил, а не как сложная иллюстрация.
On PewPew a game field fits inside an 8 × 8 matrix. One illuminated dot occupies a significant part of the world. A snake or maze reads as a system of rules rather than an elaborate illustration.
**Play:** pypewpew/game-snake, if a matching authorized copy is available.

### 4. thumby — Карман в кармане / A pocket inside a pocket
Оригинальная Thumby имеет монохромный экран 72 × 40 и миниатюрные кнопки. У автора мало места даже для надписей. Поэтому понятные движения и короткие циклы игры становятся особенно важны.
The original Thumby has a 72 × 40 monochrome display and miniature buttons. An author has little space even for labels. Readable motion and short game loops become particularly important.

### 5. arduboy — Художник с одним цветом / An artist with one colour
Arduboy даёт больше пространства, но сохраняет монохромную эстетику. Анимация, отрицательное пространство и расположение объектов помогают передать настроение. Ограниченная палитра превращается в осознанный стиль.
Arduboy gives authors more room while retaining a monochrome aesthetic. Animation, negative space and object placement can convey atmosphere. A restricted palette becomes a deliberate style.
**Play:** a locally available Arduboy game; compare silhouette readability with Thumby.

### 6. playdate — Не обязательно добавлять цвет / Colour is not obligatory
Playdate использует чёткий монохромный экран уже в эпоху мощных цветных устройств. Здесь ограничение выбрано, а не навязано прошлым. Игровая графика — это способ передать информацию и эмоции, а не только число цветов.
Playdate uses a crisp monochrome display in an age of powerful colour devices. Here the constraint is chosen rather than imposed by the past. Game graphics communicate information and emotion, not merely a number of colours.

## 20 — Магия нескольких килобайт / The magic of a few kilobytes
**Route:** microvision → java-me → psion3 → brick → arduboy → pewpew

### 1. microvision — Программа внутри картриджа / A program inside the cartridge
В Microvision каждый игровой модуль содержал вычислительную часть и программу. Ограниченный объём памяти определял количество правил и состояний. Автору приходилось думать о том, что можно повторно использовать.
In Microvision each game module contained its computing element and program. Limited memory shaped the number of rules and states. The author had to think about what could be reused.

### 2. java-me — Загрузка тоже стоила ресурсов / Downloading also cost resources
Небольшой JAR был важен не только из-за памяти телефона. В эпоху медленных соединений размер влиял на время загрузки и иногда на её стоимость. Один хорошо упакованный набор изображений мог служить десяткам сцен.
A small JAR mattered for more than the phone's memory. In an era of slow connections, size affected download time and sometimes cost. One well-packed set of graphics could serve dozens of scenes.
**Play:** inspect the actual file size of a locally imported Java ME game; play long enough to see reused tiles or sprites.

### 3. psion3 — Правила вместо огромных ресурсов / Rules instead of enormous assets
На Psion игры могли строиться вокруг текста, чисел и небольших изображений. Описать комнату словами или собрать лабиринт из простых элементов дешевле, чем хранить уникальную картинку каждого места.
On Psion games could be built around text, numbers and small graphics. Describing a room in words or constructing a maze from simple elements costs less storage than keeping a unique picture of every place.

### 4. brick — Один движок, множество вариантов / One engine, many variations
Brick Game наглядно показывает, как один экран и несколько правил дают множество режимов. Изменить скорость, набор фигур или условия проигрыша иногда достаточно, чтобы игра ощущалась иначе. Это экономия не только памяти, но и сложности.
Brick Game illustrates how one display and a few rules can produce many modes. Changing speed, shapes or losing conditions can make a game feel different. This saves complexity as well as memory.

### 5. arduboy — Считать каждый байт / Counting every byte
На небольших микроконтроллерах Arduboy приходится учитывать объём программы и рабочей памяти. Графику можно хранить компактно, а повторяющиеся действия описывать общими функциями. Изобретательность становится частью инженерии.
On Arduboy's small microcontrollers, program size and working memory matter. Graphics can be stored compactly and recurring actions described by shared functions. Ingenuity becomes part of the engineering.
**Play:** an authorized Arduboy title; inspect its actual package size separately from device ROM/RAM capacities.

### 6. pewpew — Сколько игры нужно человеку? / How much game does a person need?
В PewPew крошечная сцена может генерироваться из нескольких координат и правил. Задайте себе вопрос: что создаёт удовольствие — объём файла или то, как действия меняют мир? История маленьких игр помогает разделить эти вещи.
On PewPew a tiny scene can be generated from a few coordinates and rules. Ask yourself what creates enjoyment: file size, or the way actions change a world? The history of small games helps separate those things.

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
