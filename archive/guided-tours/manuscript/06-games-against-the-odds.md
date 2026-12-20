# VI. Игры вопреки всему / Games against the odds

Editorial manuscript • 2026-12-11 • EN/RU canonical copy. See ../README.md for source, media and gameplay rules.

## 31 — Учитель не должен узнать / Don’t let the teacher find out
**Route:** casio-fx9860g → casio-fx9860g → casio-prizm → nspire → psion3 → makecode

### 1. casio-fx9860g — Исчезающая точка / Make a dot disappear
Попробуем нарисовать на Casio fx-9860GII простейший мультфильм. Команда PxlOn 7,12 зажигает точку в седьмой строке, в двенадцатом столбце. Поставьте те же числа после PxlOff, и точка погаснет. А теперь дайте команду PxlOn 7,13. Точка сдвинулась на один шаг вправо.
On a Casio fx-9860GII, try a little exercise in animation. PxlOn 7,12 lights up a dot in row 7, column 12. Put the same numbers after PxlOff and it vanishes. Now bring it back with PxlOn 7,13. You’ve just moved a dot one step to the right.
**Evidence:** tour-31:1

### 2. casio-fx9860g — Семнадцать за крота / Seventeen for a mole
Для калькулятора можно было собрать на компьютере приложение из кода на языке Си. А свою игру про кротов Ясу написал на Casio Basic. Девяти норкам на экране соответствуют клавиши от 1 до 9. Чем дольше ловишь крота, тем дороже обходится поимка. По умолчанию на каждого дают 20. Потратили всего 3? Ваша прибыль — 17.
You could compile an add-in from C on a computer. Yasu wrote his mole game in Casio Basic. Nine holes on the screen match keys 1 to 9. The longer a mole waits for a whack, the more it costs to catch. At the default rate of 20 per mole, a quick hit costing 3 earns you 17.
**Play:** an authorized local fx-9860G game; distinguish BASIC programs and native add-ins.
**Evidence:** casio-fx9860g:12 casio-fx9860g:6

### 3. casio-prizm — Красный луч / A red beam
Как одним лазером попасть сразу в несколько мишеней? В игре Laser Logic есть зеркала, чтобы повернуть луч, и делители, чтобы пустить его в двух направлениях. В каждой из 60 головоломок задано, сколько мишеней надо поразить. Сначала игра была чёрно-белой. В марте 2025 года автор под именем Calamari подарил владельцам цветной модели fx-CG50 красный лазер.
How can a single laser hit several targets at once? In Laser Logic you have mirrors to change the beam’s direction and splitters to send it two ways. Each of the 60 puzzles specifies how many targets to hit. The monochrome game came first. In March 2025 Calamari gave players on the colour fx-CG50 a red laser.
**Evidence:** casio-prizm:14 casio-prizm:16

### 4. nspire — Где покормить змейку / Where to feed a snake
В документе TI-Nspire может лежать программа на языке Lua. Винсент Штранц, автор игры Classical Snake, решал такую задачу. Куда положить еду? Выберем наугад один из 30 столбцов и одну из 17 строк. Получается 510 возможных мест. Если в этой клетке уже лежит кусочек змейки, придётся бросить жребий ещё раз.
A TI-Nspire document can hold a program in Lua. For his game Classical Snake, Vincent Stranz had to find a place to put the food. Pick one of 30 columns and one of 17 rows at random. That makes 510 possible spots. If a bit of the snake is sitting there, draw again.
**Play:** a legally obtained TI-Nspire Lua game such as a matching colour falling-block title; compare its interface with Casio.
**Evidence:** nspire:9 tour-31:2

### 5. psion3 — Сколько стоит кот? / How much is a cat worth?
В ноябре 1991 года в бюллетене пользователей Psion напечатали программу Майка О’Ригана для подсчёта очков в «Скрэббле». Её можно было набрать на самом Series 3 на языке OPL. Английское слово CAT, «кот», даёт пять очков. Удваивается цена буквы C? Наберите CCAT, получится восемь. А если удваивается всё слово, наберите CAT2. Получите десять.
In November 1991 a Psion users’ newsletter printed Mike O’Regan’s Scrabble scorer. You could type it into the Series 3 in OPL. Try the English word CAT. Five points. Double letter score on the C? Enter CCAT for eight. If the whole word scores double instead, CAT2 gives you ten.
**Evidence:** psion3:1 psion3:4

### 6. makecode — Задание учителя / The teacher set this one
На уроке программирования в Microsoft MakeCode Arcade проведите персонажа по всем четырём углам экрана и запишите координаты. Пора разбиться на пары. Один из вас прячет героя за краем экрана. Второй нажимает A, чтобы узнать его координаты. Вернуть беглеца можно с помощью всего двух направлений. Выберите одно по вертикали и одно по горизонтали.
In Microsoft’s MakeCode Arcade lesson, take a character to all four corners of the screen and note the coordinates. Now work in pairs. One of you moves the character just out of sight. The other presses A to read its position and must bring it back using just two directions, one vertical and one horizontal.
**Evidence:** tour-31:3

## 32 — Приключения внутри словаря / Adventures inside a dictionary
**Route:** bbk → wqx → wqx → bbk → lavax (unresolved) → wqx

### 1. bbk — Предмет, который уже лежит в рюкзаке / Something already in the schoolbag
Электронный словарь помогает находить слова, хранить учебные материалы и работать с небольшим экраном. У него есть процессор и клавиши. Для автора программ это вполне пригодная основа маленькой игровой машины.
An electronic dictionary helps find words, store learning material and work with a small display. It has a processor and keys. For a software author, it is a workable foundation for a tiny game machine.

### 2. wqx — Знакомые механики в неожиданном корпусе / Familiar mechanics in an unexpected case
На Wenquxing могли появляться головоломки и ролевые приключения. Для их создателей скромный экран был не поводом отказаться от жанра, а условием проектирования. Мир можно строить из текста, клеток и небольших изображений.
Wenquxing could host puzzles and role-playing adventures. For their creators a modest display was not a reason to abandon a genre, but a design condition. Worlds can be built from text, grids and small images.

### 3. wqx — Золотые герои / Golden heroes
Golden Heroes — пример ролевой игры из этой культуры. Интерфейс, диалог и пошаговые действия образуют приключение там, где сторонний наблюдатель мог ожидать только перевод слов. Попробуйте воспринимать устройство как игровую систему.
Golden Heroes is an example of a role-playing game from this culture. Interface, dialogue and turn-based actions form an adventure where an outsider might expect only word translation. Try seeing the device as a game system.
**Play:** matching local Golden Heroes; inspect the dialogue and navigation.

### 4. bbk — Не один универсальный словарь / Not one universal dictionary
Разные модели и семейства электронных словарей использовали разные среды исполнения. Игры для BBK и Wenquxing нельзя считать взаимозаменяемыми. Подходящий формат и поколение аппарата важны не меньше, чем название на экране.
Different electronic dictionary models and families used different execution environments. BBK and Wenquxing games cannot be assumed interchangeable. The format and hardware generation matter as much as the title on the display.
**Play:** a verified local BBK game; compare controls with Wenquxing.

### 5. bbk, wqx — Архив иногда начинается с вопроса / An archive sometimes begins with a question
О некоторых средах, в том числе связанных с названием LavaX, сохранилась неполная документация. Не стоит придумывать происхождение технологии по одному найденному файлу. Честное «пока неизвестно» помогает будущему исследователю больше красивой легенды.
Documentation for some environments, including ones associated with the name LavaX, is incomplete. A single recovered file is not enough to invent a technology's origin. An honest “not yet known” helps future researchers more than a beautiful legend.
**Exhibit note:** do not link an unresolved LavaX ID until the actual archive record and representative hardware are verified; the BBK and WQX links are valid contextual exhibits.

### 6. wqx — Игры принадлежат не только консолям / Games do not belong only to consoles
Владелец словаря мог создать или открыть игру без покупки ещё одного устройства. Для музея это особенно ценно: карманная игровая культура развивается там, где у людей есть доступ к программируемым предметам. Не только там, где их ждёт рынок консолей.
A dictionary owner could create or discover a game without buying another device. That is especially valuable to a museum: pocket game culture develops wherever people have access to programmable objects, not only where the console market expects it.

## 33 — Играя, учись / Learning through play
**Route:** leapster → vsmile → didj → explorer → makecode → pewpew

### 1. leapster — Два верных ответа / Two correct answers
На какое бревно прыгнуть кролику? Откроем на пятой странице инструкцию к Leapster 2005 года. На рисунке четвёртый уровень игры Rabbit River Math. Над рекой написано «3 × 5 =». Сколько получится? На брёвнах внизу ответ встречается дважды. Одна пятнашка слева от кролика, другая справа. Остаётся выбрать направление кнопками со стрелками.
Which log should the rabbit jump to? Look at the picture on page five of LeapFrog’s 2005 Leapster guide. It’s the fourth level of Rabbit River Math. Three times five appears above the river. On the logs below, the answer appears twice. There’s a 15 to the left and another to the right. Use the arrow buttons to steer.
**Play:** a locally available matching Leapster educational game; note how it presents feedback.
**Evidence:** leapster:10

### 2. vsmile — Паровозы набирают скорость / Counting engines at speed
На V.Smile Cyber Pocket от VTech паровозик Томас и его друзья предлагают поработать на станции. В игре Count the Engines нужно нажимать ENTER каждый раз, когда мимо проходит паровоз. Потом можно посмотреть повтор и проверить, не сбились ли вы со счёта. А что изменится, если повысить сложность? Паровозы поедут быстрее.
On VTech’s V.Smile Cyber Pocket, Thomas and his friends have a job for you at the station. In the game Count the Engines, press ENTER each time an engine goes by. Watch the replay to check your count. What changes when you choose the harder level? The engines go faster.
**Evidence:** vsmile:7

### 3. didj — Дроби и астероиды / Fractions and asteroids
В игре Star Wars: The Clone Wars для приставки Didj двенадцать уровней. Тут можно помахать световым мечом и даже провести истребитель сквозь поле астероидов. Время от времени, чтобы пройти дальше, приходится останавливаться и решать задачки, например на дроби или по геометрии. Обозревателю Гарольду Голдбергу задачи понравились. А вот сохранять игру ему хотелось бы почаще.
On the Didj, Star Wars: The Clone Wars put maths problems between bouts of action. Across twelve levels you could swing a lightsaber and even pilot a starfighter through an asteroid field. To move on you sometimes had to stop for fractions or geometry. Reviewer Harold Goldberg liked the puzzles. He wished the game let him save more often.
**Evidence:** didj:1 tour-33:1

### 4. explorer — Парус в подзорной трубе / A sail in the spyglass
Взгляните в подзорную трубу на картинке из каталога LeapFrog. Это игра Jake and the Never Land Pirates для Leapster Explorer. Полосатый парус уже на месте. Над ним пунктиром обведены две фигуры. Справа на выбор синий прямоугольник, оранжевый треугольник и трапеция. Чтобы подготовить корабль к гонке, найдите деталь с четырьмя сторонами. Верхняя должна быть короче нижней.
Look through the spyglass in LeapFrog’s picture for Jake and the Never Land Pirates, a game for the Leapster Explorer. The striped sail is in place. Above it are two dotted outlines. On the right you have a blue rectangle, an orange triangle and a trapezoid. To get the ship ready for the race, find a piece with four sides, the top shorter than the bottom.
**Play:** a matching local Explorer title; compare the feedback with Leapster or Didj.
**Evidence:** tour-33:2

### 5. makecode — Сколько очков за одну пиццу? / Too many points for one pizza
Теперь задача для автора игры. На уроке Chase the Pizza в MakeCode Arcade от Microsoft вы собираете игру из блоков. Как только ваш герой касается пиццы, вы получаете очко. На одиннадцатом шаге обнаруживается, что счёт растёт, пока персонаж стоит на пицце. Что бы вы изменили? В следующем блоке авторы урока переносят пиццу в случайное место.
Now you decide when to award a point. In Microsoft’s Chase the Pizza lesson for MakeCode Arcade, you build a game with blocks. Your character touches the pizza and you score one point. At step eleven the score keeps rising as long as your character stays on the pizza. What would you change? The next block sends the pizza to a random spot.
**Evidence:** tour-33:3

### 6. pewpew — Почему вместо семёрки шестёрка? / Why does seven become six?
Пронумеруем восемь столбцов на экране PewPew от нуля до семи. В немецком уроке программирования мячик сначала занимает одну точку. Увеличим его до квадратика два на два. Теперь в программе вместо семёрки нужна шестёрка. Когда левый край мяча попадает в столбец номер шесть, правый уже в столбце номер семь. Пора отскакивать.
Number the eight columns of the PewPew display from zero to seven. In the German programming lesson, a bouncing ball starts as one dot. Enlarge it to a square two dots across and the program changes a seven to a six. Here’s why. When the left side reaches column six, the right side is already in column seven. Time to bounce.
**Evidence:** pewpew:1 pewpew:2 pewpew:14

## 34 — Сделай свою консоль / Make your own console
**Route:** gamebuino → arduboy → pokitto → espboy → makecode → picopad, picosystem, gamebuino-meta

### 1. gamebuino — Листок в клетку / A sheet of graph paper
Сколько места у нас под игру? Отсчитайте на тетрадном листе 84 клетки в ширину и 48 в высоту. Вот и весь экран первой приставки Gamebuino, которую придумал Орельен Родо. Клетку можно закрасить или оставить пустой. Попробуйте нарисовать в углу человечка. Видно, в какую сторону он смотрит?
How much room do we have for a game? Take a sheet of graph paper and mark off 84 squares across and 48 down. That’s the whole screen Aurélien Rodot gave his first Gamebuino. Each square can be dark or light. Try drawing a character in one corner. Can you tell which way it’s facing?
**Evidence:** gamebuino:1 gamebuino:4 gamebuino:5

### 2. arduboy — Повесим ключ повыше / Put the key out of reach
Команда a.r.g. сделала редактор уровней для своей игры Mystic Balloon на Arduboy. Давайте придумаем комнату. Ключ от двери на лестницу повесим под потолком. У мальчика три воздушных шарика. Если в прыжке зажать B, он зависнет в воздухе. Куда поставить вентилятор, чтобы подбросить его к ключу? Осторожнее с шипами. Каждый шарик — одна жизнь.
Let’s design a room for Mystic Balloon. TEAM a.r.g. made a level editor for this Arduboy game. Put the key to the stairs high above the floor. The boy has three balloons and can float if you hold B in midair. Where would you put a fan to give him a lift? Mind the spikes. Each balloon is a life.
**Play:** an authorized Arduboy homebrew title; inspect its actual author and license.
**Evidence:** arduboy:2

### 3. pokitto — Как карта выросла / An accidental zoom
Автор версии Squiddy для Pokitto под ником catsfolly никак не мог выбрать размер карты. Рисовал её на компьютере из прямоугольников и для удобства оставил в программе одно число, от которого зависел размер каждой клетки. Тут и пришла идея. А что, если менять число прямо на глазах у игрока? Карта растянется на весь экран, и можно начинать игру.
On a computer, catsfolly was trying out different sizes for a map in the Pokitto version of Squiddy. Each square was a little rectangle. The programmer left its size easy to change, then had an idea. What if the squares grew while you watched? The map could fill the screen and take you straight into the level.
**Evidence:** pokitto:5 pokitto:6

### 4. espboy — Оставьте компьютеру двенадцать / Give the computer twelve
Перед нами пятнадцать красных палочек из урока программирования для ESPboy. Стрелка влево забирает одну, вниз — две, вправо — три. Взятые палочки сереют. Кто заберёт последнюю, тот и выиграл. Попробуйте начать с трёх. А дальше каждый раз добирайте до четырёх то, что перед вами взял компьютер. Сколько палочек остаётся после каждого вашего хода?
Here are fifteen red sticks from a programming lesson for ESPboy. Left takes one, down takes two, right takes three. Used sticks turn grey. Whoever takes the last stick wins. Try starting with three. From then on, make your move and the computer’s last move add up to four. Count what you leave behind each time.
**Evidence:** espboy:3

### 5. makecode — Куда деть кнопку сброса? / Where does Reset go?
Пора разместить кнопки на нашей приставке. В рекомендациях Microsoft для плат MakeCode Arcade их восемь. Четыре стрелки слева. Кнопка A чуть выше и правее B. Меню под рукой. Этой кнопкой приставку можно разбудить. Осталась кнопка сброса. Ей разработчики предлагают отвести место у разъёма USB.
Time to put the buttons on our console. Microsoft’s plans for boards that run MakeCode Arcade show eight. Four directions on the left. The A button just above and to the right of B. Menu within easy reach so you can wake the console. That leaves Reset. The designers suggest putting it over by the USB socket.
**Play:** an authorized MakeCode Arcade project, such as a verified official tutorial game.
**Evidence:** makecode:12

### 6. picopad, picosystem, gamebuino-meta — Передайте другу / Pass it on
Объясните другу, как загрузить игру. На выключенной Picopad нужно зажать BOOTSEL и подключить кабель USB. На PicoSystem — держать X при включении. А теперь попробуйте объяснить без слов, как играть. В памятке для авторов игр на Gamebuino META советуют обойтись картинками. Тогда сыграть сможет и ребёнок, который пока не умеет читать.
Tell a friend how to load a game. On a Picopad, hold BOOTSEL as you plug the USB cable into the switched-off console. On a PicoSystem, hold X as you switch it on. Now try explaining the game without words. The Gamebuino META guidelines suggest using pictures so even a child who can’t read yet can play.
**Play:** PicoPad Pixel Snake if the verified matching edition is available; distinguish CircuitPython, picogame and native firmware.
**Evidence:** picopad:8 picosystem:12 gamebuino-meta:12

## 35 — Самые маленькие игровые миры / The tiniest game worlds
**Route:** tiny-arcade → thumby → thumby → thumby-color → pewpew → arduboy

### 1. tiny-arcade — Две машины без водителей / Two cars, no drivers
Пока не трогайте джойстик. В 2019 году автор Radical Racing: Rivalry Refueled под ником NK0d3R научил крошечный автомат одному трюку больших собратьев. Стоит задержаться на заставке или в главном меню, и начнётся показательный заезд. Видите мигающую надпись в правом нижнем углу? За рулём обеих машин сидит компьютер.
Leave the joystick alone for a moment. In 2019 NK0d3R gave Radical Racing: Rivalry Refueled a trick of the big arcade machines. Wait at the title or the main menu and the game puts on a race. Look down in the right-hand corner for a flashing sign. The computer has taken the wheel of both cars.
**Evidence:** tiny-arcade:12 tour-35:1

### 2. thumby — Где не бывает грузовиков / The lane trucks never take
Теперь сядем за руль сами. В игре TinyTraffic, которую сделал DrRandom0, на экране брелока Thumby шириной 72 точки поместились три полосы. Мы стартуем на средней. Одно нажатие сдвигает машину на 16 точек вбок. Понаблюдайте за грузовиками. Они ходят только по крайним полосам. А вот легковушку можно встретить и посередине.
Now take the wheel on a keyring. In DrRandom0’s TinyTraffic your car starts in the middle of three lanes on a Thumby screen just 72 dots wide. One tap moves it sixteen dots to the side. Watch the trucks for a while. They only use the outer lanes. The smaller cars can still get you in the middle.
**Evidence:** thumby:2 tour-35:2

### 3. thumby — С другой стороны капота / The view from the road
Выходим из машины. Теперь будем пересекать дорогу прыжками. Зак Фалконе нарисовал для Tiny Frog целый мир шириной 224 точки и высотой 216. Чтобы показать его на том же брелоке, автор пустил камеру следом за лягушкой. Нажмите A, чтобы прыгнуть вперёд, навстречу бульдозерам. За дорогой река. Кнопка B поможет отскочить назад.
Step out of the car. We’ll cross the road one hop at a time. Zach Falcone built a world 224 dots wide and 216 high for Tiny Frog. To fit it on the very same Thumby, he gave the frog a camera that follows it. Press A to hop towards the bulldozers and the river beyond. B takes you back a hop.
**Play:** a locally available original Thumby game from a verified author; inspect it at native resolution.
**Evidence:** tour-35:3 thumby:2

### 4. thumby-color — Осталось три ряда / Three rows left
На Thumby Color можно рассмотреть, подо что вы попали. После столкновения автор FroggyRoad под ником techno_user314 нарочно оставляет на экране три ряда. Тот, где была лягушка, и два соседних. Хотите ещё раз попробовать? Выберите в меню прежний номер мира. Одно нажатие вправо сразу перенесёт к номеру 99.
On Thumby Color, try to work out just what hit you. After a collision in FroggyRoad, its author techno_user314 deliberately leaves three rows on screen, the one with the frog and one on either side. Want another go at the same crossing? Pick the same world number in the menu. A tap to the right takes you straight to 99.
**Evidence:** tour-35:4 thumby-color:3

### 5. pewpew — Две точки — машина / Two dots make a car
В игре Frog для PewPew Радомир Доперальский уместил на восьми рядах огоньков сразу две дороги. Начинаем снизу. Одна бегущая точка — пешеход, две рядом — машина. Появился просвет? Прыгайте! На двух полосках травы посередине можно ещё раз оглядеться. На второй дороге движение вдвое быстрее.
In Frog, Radomir Dopieralski found room for two crossings on the PewPew’s eight rows of lights. Start at the bottom. One moving dot is a pedestrian, two together are a car. A gap opens. Hop! On the two grassy strips in the middle there’s time to look again. The traffic on the other side moves twice as fast.
**Play:** an authorized PewPew game such as game-snake.
**Evidence:** pewpew:2 pewpew:13

### 6. arduboy — Послушайте мотор / Listen to the engine
Вернёмся к гонке, которую мы видели у входа. Её ранняя версия Radical Racing: Rivalry вышла на чёрно-белой Arduboy. Как понять, когда пора переключать передачу? Обороты на слух не определишь. Чтобы сэкономить память, NK0d3R обошёлся без звука. Следите за шкалой перегрева. Когда она заполнится, мотор взорвётся.
Back to the race we saw at the door. Its earlier version, Radical Racing: Rivalry, ran on the monochrome Arduboy. How do you know when to change up? You can’t hear the revs. NK0d3R deliberately saved space by leaving out the sound. Watch the warning gauge. Let it fill and the engine blows.
**Evidence:** tour-35:5 tiny-arcade:12 arduboy:8

## 36 — Правила больше не действуют / The old rules no longer apply
**Route:** rzone → cybiko → n-gage → playdate → playdate → makecode, arduboy

### 1. rzone — Попытка изменить сам экран / An attempt to change the screen itself
R-Zone предложила разместить изображение перед глазом, не превращая устройство в полноценную современную VR-систему. Это напоминание о смелых, порой несовершенных экспериментах. Новизна становится полезной, только если с ней интересно играть.
R-Zone proposed putting an image before the eye without becoming a modern full virtual reality system. It recalls bold and sometimes imperfect experiments. Novelty becomes useful only if it produces interesting play.

### 2. cybiko — Играть рядом с другими владельцами / Playing beside other owners
Cybiko связала портативную игру с общением и обнаружением других устройств. Она задавала необычный вопрос: что, если само присутствие других людей станет частью игрового пространства? Такой вопрос пережил конкретную аппаратную платформу.
Cybiko connected pocket gaming with communication and finding nearby devices. It posed an unusual question: what if other people's presence became part of the game space? That question outlived the particular hardware platform.

### 3. n-gage — Нарушить границу между устройствами / Crossing the boundary between devices
N-Gage пыталась объединить игровую консоль и телефон, а позднее превратить имя консоли в сервис. Это два разных эксперимента с границей платформы. Может быть, важнее не единое железо, а то, как человек получает и запускает игры.
N-Gage tried combining a game console and a telephone, then later turning the console's name into a service. These were two different experiments with the platform's boundary. Perhaps access to games matters more than one uniform piece of hardware.

### 4. playdate — Кривошип как часть дизайна / The crank as part of design
У Playdate появился необычный аналоговый орган управления — кривошип. Его можно вращать с разной скоростью и в разные стороны. Он приглашает придумать механику вокруг движения, а не просто перенести старые действия на новую кнопку.
Playdate introduced an unusual analogue input: a crank. It can be turned at different speeds and in either direction. It invites mechanics built around movement rather than merely putting old actions on a new button.
**Play:** a locally owned crank-focused Playdate title such as Crankin's Time Travel Adventure if available and compatible.

### 5. playdate — Игры как серия открытий / Games as a series of discoveries
Первый сезон Playdate строился вокруг постепенного появления игр. Само ожидание следующего произведения стало частью знакомства с устройством. Распространение софта тоже может быть творческим решением.
Playdate's first season was built around games arriving gradually. Anticipating the next work became part of getting to know the device. Software distribution can itself be a creative decision.

### 6. makecode, arduboy — История продолжается / The story continues
Современные независимые устройства позволяют автору экспериментировать с правилами, железом и способом создания игры. Не нужно повторять форму самой успешной консоли. История карманного гейминга ещё не закончилась: следующий необычный игровой мир может создать кто угодно.
Modern independent devices let authors experiment with rules, hardware and the way games are made. They need not imitate the most successful console's shape. Pocket gaming history is not over: anyone could create the next unusual game world.
**Play:** compare a locally available original MakeCode game with an Arduboy homebrew title; identify one design decision shaped by each device.
**Additional sources:** https://play.date/ ; https://sdk.play.date/inside-playdate/
