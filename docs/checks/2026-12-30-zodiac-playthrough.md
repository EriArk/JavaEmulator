# OpenQuest inventory and guest saves on Zodiac, 30 December 2026

Linux x86-64, shelf 49, #85 and #161. This extends the
[open cabinet check](2026-12-30-zodiac-compat.md#save-and-recovery)
on the independent portable player. OpenQuest recovered two newly
collected items from its own slot in a fresh launch and handled a
card and scanner interaction. This changes the Linux probe only.
All game data, slots, executables and captures remain local.

## Inputs

I used the [recorded ScummVM 0.11.1 PalmOS Zodiac release and Michael
Sheail's OpenQuest ScummC 0.1.0](2026-12-29-zodiac-portable.md#scummvm-graphics-and-openquest).
I checked the archive README and the game scripts locally. The README
grants GPL-2.0-or-later for the game binaries and sources. The game
uses the identifier `tentacle`, which the player reports as an unknown
version. Only the three OpenQuest files supply game data.

The following SHA-256 values matched the earlier records.

| Input | SHA-256 |
| --- | --- |
| ScummVM Zodiac ZIP | `87225663ba3c4dc715c338f3e40ac0dbd451e991b99b661fe52df6c02d74ce78` |
| OpenQuest tar.gz | `7085417706af4463a10b07238e80d56a64b90d1300a4ecd68bd35554261695c3` |
| Local prepared game ZIP | `aa6986fb182d1c27a05553033ccdb4d94ef16a5e80897d41b458ac2170009136` |
| Original `openquest.s01` | `ac2721fb10726eb5c19dff9c37a4a569b0c130f7c01f98112981e6b362798f3f` |

The PRC and three data files matched the prepared ZIP before each
segment. No Java import was repeated. The ZIP, save and test card
used for the previous checks were read only.

## What changed on screen

The [probe](../../tools/zodiac-probe/openquest.py) sends pen and key events
over the runner pipe. Frame numbers count new 480 × 320 images within a
phase. The checks use the game's rendered pixels. The scene logic is in
the local archive's `src/officeroom.scc` lines 284–337 and the inventory
layout in `src/verbs.scc` lines 186–193.

* **save-drawer** loaded slot 1. Taps at (268,225) and (220,138) gave the
  Open Cabinet command at frame 7 and opened the drawer at 36. Fn and
  Save showed the existing Save 1 and an empty second row. Selecting
  (151,108) and confirming at (343,236) wrote `openquest.s02`.
* **collect** loaded slot 2. Frame 2 already showed the open drawer.
  Taps at (182,225) and (220,138) selected Pick Up and targeted the
  cabinet. The game displayed its search dialogue and added two items
  one at a time. Fn and Save showed the two earlier names. The third
  row was selected at (151,122). Confirming wrote `openquest.s03`.
* **scanner** loaded slot 3. The first office image at frame 2 contained
  all three items. Tapping the card at (315,247) gave Use Card On.
  Tapping the original scanner at (315,230) gave Use Card On Scanner
  at frame 13. The character explained that the key was incompatible
  with that model. This is the game's scripted response in
  `src/inventoryitems.scc` lines 134–157. It was still visible at frame 21.

| Inventory at (296,222), 88 × 34 | Frame in collect | RGBA CRC32 |
| --- | ---: | --- |
| Scanner alone | 5 | `f0e12564` |
| Scanner and sidearm | 44 | `0ad02a67` |
| Scanner, sidearm and card | 133 | `c2725a09` |

The comparison after cold load matched all 11,968 RGBA bytes of the
inventory at frame 133, SHA-256
`d713ceae513e211864b241fdf1f6479f9886f482ac0d1764cc19bce4462f4004`.
All three phases preserved the earlier slots byte for byte. The RAM
directory was empty at the end.

The previous menu check waited for the entire rectangle behind Resume
to match. The card dialogue remained visible under the translucent
menu, changing the region CRC from `3d1547f3` to `a2459cf7`. That attempt
ran out of time before selecting a slot. The revised check compares
the positions of every green text pixel in each of three regions.
All 85 Resume pixels matched over both backgrounds. The Save game title
and enabled Save button had 122 and 53 green pixels respectively. Input
resumed from the card pickup. The dialogue stayed visible.

## How the host run was split

The portable sources and shared ARM adapter matched `45da1b08bdfa` on
local main. The unmodified Linux runner reached the office in two frames and
112 audio packets. The shared four-second controller stopped it with
status 75 before input. The continuation used a private test build of
the same sources with extra Linux instrumentation. Both builds used
GCC 13.3.0 and the [cached optimized ARM adapter](2026-12-30-gp32-gameplay.md#offline-reproduction)
with the signed halfword fix. The adapter matched its local build log,
SHA-256 `e7896a4aa35b1dc8ea0e3f52c35df4698f021e2fbb0586db746c4ad34127f882`.
The SkyEmu header and MIT text matched the
[pinned pair](2026-12-29-zodiac-portable.md#inputs-and-redistribution-boundary).
The two executables had SHA-256
`e802fd8e5e52950d0d693ea576e82b9072c69645062b81e14125ce41748ccfef`
and `b9603945ae1fdd03142ab7cca6d6e78c2a1710f638b4ad985c2b5d07031b2d14`,
respectively.

Within each phase the observer stopped at a top-level ARM instruction
batch boundary outside guest slot writes. It saved the CPU, guest memory,
display, device state and positions of known open card files, then exited.
The next short job verified the data CRC, restored and rechecked the ARM
register and pipeline state, and resumed the guest clock. The driver
consumed its earlier pipe transcript to resume its own script without
resending inputs to the guest. The private cut request does not reach
OpenQuest. The controller's thermal suspensions still affect the clock
within each segment.

Each new phase started the PRC from its entry point with only
`save_slot=N` added to the test INI. No host state crossed this boundary.
The guest handled the saves and loads. The segment files are local
test instrumentation, with no app checkpoint support implied.

The cut after selecting slot 3 left one pending pen command. The saved
input state was pen up at (151,122), queue length zero. The observer
delivered the pending (343,236) press to the resumed guest. Its release
arrived six audio packets later. Both new files reached the card before
the next cut, followed by the pause and empty flush acknowledgement.

| Guest file | Gzip bytes | Expanded bytes | SHA-256 on the test card |
| --- | ---: | ---: | --- |
| `openquest.s02` | 10,455 | 88,588 | `e9f0ba6d9620203defad53ab84a24767a8099352f0fc1512dc093f345917fc96` |
| `openquest.s03` | 11,995 | 89,938 | `4a3b290a7eecd9e988c4578b3c0aebe243bdba594fedb03ca73c65e1879599a1` |

Both decompressed files had an SCVM version 73 header and the
corresponding name, Save 2 or Save 3. Save sizes and digests can vary
with timing.

## Evidence and reproduction

Private files are under `build/continuation-1229/zodiac-playthrough/`.
Each audio packet has 441 stereo pairs at 44.1 kHz. Totals exclude the
two stopped attempts and count each guest packet once.

| Phase | Frames | Audio packets (nonzero) | Final log | Selected images under `quest/` |
| --- | ---: | ---: | --- | --- |
| save-drawer | 50 | 447 (150) | `store4.log` | `store/2/{drawer,selected}.png` |
| collect | 151 | 824 (0) | `take7.log` | `take/1/restored.png`, `take/2/sidearm.png`, `take/4/card.png`, `take/5/selected.png` |
| scanner | 21 | 159 (0) | `card1.log` | `card/1/{with-card,using,card013,answer}.png` |

`inputs`, `host.log` and `segment.log` record the pins and builds.
`boundary.py` and `boundary.c` generated the test-only `segment.c`.
`pieces.py` drove the live phases with `store.py`, `take.py` and `card.py`.
Each numbered directory holds a pipe trace and runner log. The runs
used Python 3.12.3 and `gentle.py` on CPU 6, nice 18, using the shared
lock and the start threshold below 73.5 °C. No long CPU job was used.

The final repository probe passed all three phases against those
recorded packets. `review.py` checks every outgoing command and initial
INI, and supplies the actual saved files at the recorded pause points.
It also rejected all six one-pixel changes to menu labels, both disabled
Save buttons and occupied slots 2 and 3 under both lower and upper case
names. `legacy.py` matched three previous slot 1 menu captures and the
earlier failed overlay frame. See `compare.log`, `colors.log` and `check.log`.
To repeat the comparison locally without running the guest again, use
this command from the repository root.

```bash
d=build/continuation-1229
source "$d/environment"
export work="$PWD/$d/zodiac-playthrough" PYTHONPATH="$PWD/tools/zodiac-probe"
export TMPDIR="$work" stage="$work/stage"
python3 -B "$d/gentle.py" taskset -c 6 python3 -B -S "$work/review.py" store take card
```

For a new live run on a host with enough uninterrupted time, use the
[previous setup through prepare and save](2026-12-30-zodiac-compat.md#repeat-on-the-shared-host)
in a new lab, or seed it with a copy of the verified first slot. Leave
slots 2 and 3 empty. The invocation for each successive phase is
`python3 -B tools/zodiac-probe/openquest.py STAGE LAB ACTION --wall-seconds 480`
with the same stage and lab and actions `save-drawer`, `collect`, then
`scanner`. The longer wall timeout does not change the shared CPU limit.
That uninterrupted sequence was not run here.

The engine, package selection and release state were unchanged by this
work. No new game, firmware, SDK, download, network or private engine use.
No Android, APK, physical input, audible playback, Show FPS, performance,
upgrade, backup, full-game or Retroid result. Live releases and earlier
device evidence were not rechecked.
