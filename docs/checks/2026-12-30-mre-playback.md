# MediaTek MRE track changes within an audio block, 30 December 2026

Local Linux host check for #58 and #161 on the independent portable runtime.
The [earlier playback check](2026-12-30-mre-compatibility.md) used tracks
that ended exactly on a 1,470-frame block boundary.

## Reproduction and result

The local [ABookPlayer 1.3](https://github.com/STACORP/abookplayer-vxp/releases/tag/v1.3)
VXP and [abook.cpp](https://github.com/STACORP/abookplayer-vxp/releases/download/v1.3/abook.cpp)
matched the cached author release SHA-256 values `1155513b…3c77c80` and
`5d29a1b7…1729a5b`. Lines 1807–1817 of the MIT project source show
the digital EOF handler selecting the next track, repeating the current
one or stopping. The unmodified guest made those choices. The host kept
the existing EOF event and service addresses.

The [probe](../../tools/mre-probe/test.py) generated two 44.1 kHz stereo
PCM WAVs with distinct left and right values at each position. A had 1,781
frames and B had 1,977. After injected OK, the previous library returned
311 frames of A and **1,159 silent frames** (26.3 ms) in block two.
The [mixer](../../engines/mre/portable/sound.c) now asks the
[machine](../../engines/mre/portable/machine.c) to run the guest handler
as soon as a voice ends and fills the rest of the block from any new
playing voice.

| ABookPlayer action | Verified stereo frames |
| --- | --- |
| List | All of A, followed immediately by the first 1,159 frames of B |
| Tap One and pause | Two silent blocks with a checkpoint between them. A second process also stayed silent on load. |
| Tap resume | 818 remaining frames of B followed by 652 from its restart |
| Tap None | 1,325 remaining frames, 145 silent frames, then a silent block |

Both blocks after resume matched byte for byte before and after cold
load, combined PCM CRC32 `3e1851f1`. The [native test](../../tools/mre-probe/test-services.c)
also checked a one-frame voice restarted by a test callback. A block
allows at most four EOF callbacks. At that limit the tail stays silent
and the newly started voice continues next tick. Two consecutive blocks
preserved the sequence and the silent tails.

## Compatibility and limits

The [previous library](2026-12-30-mre-gameplay.md) wrote the existing
one-second ABookPlayer test slot and the Calculator 1.2.0 MP3 slot.
Loading each with the changed library reproduced both probe reports.
ABookPlayer matched 11 blocks with PCM CRC32 `acd1da94` and video below
the clock `b241b41a`. Calculator matched 60 blocks with PCM CRC32
`c0061484`, 82,181 sample changes and the same final state digest.

Loading and immediately serializing two earlier slots in fresh directories
preserved every byte. The v1 ABookPlayer slot with active WAV playback
had 11,374,096 bytes. The cached v2 Peanut 2.3.0 slot with an open log
had 11,374,356 bytes. The latter check used the probe's generated input
diagnostic. It did not replay Peanut gameplay or compare drive contents.

One voice, at most 4 MiB encoded and 16 seconds decoded. Guest timing
and video still advance at 30 Hz. No streaming, MIDI, output routing,
MP3 padding removal or timing measurement. No downloads or bundled
fixtures. No Android build, audible output, hardware, physical controls,
FPS, upgrade, full game, distribution or live release check.

## Commands

Use the workstation caches from the linked checks. The local logs and
generated files are under ignored `build/continuation-mre-audio`.
Only the two changed C units were rebuilt. The cached SkyEmu and minimp3
inputs and licenses matched their [ARM](../../engines/arm/sky/prepare.py)
and [MRE](../../engines/mre/portable/prepare.py) pins. The baseline
command should fail at frame 311 in the second block.

```bash
d=build/continuation-1229
source "$d/environment"
mkdir -p build/continuation-mre-audio
w=$(mktemp -d "$PWD/build/continuation-mre-audio/check-XXXXXXXX")
mkdir "$w"/{tmp,baseline,session}
p="$PWD/engines/mre/portable"
old="$PWD/build/continuation-mre"
previous="$PWD/build/continuation-mre-gameplay"
src="$PWD/build/mre-portable/sources"
fixture="$PWD/build/mre-review/fixtures/ABookPlayer-v1-3.vxp"
probe=tools/mre-probe/test.py
export TMPDIR="$w/tmp" MRE_LIB="$w/libmre.so"
flags=(-std=gnu11 -O1 -fPIC -Wall -Wextra -Werror)
python3 -B "$d/gentle.py" sha256sum "$fixture" "$old/upstream/abook.cpp" \
    "$src/minimp3/"{minimp3.h,LICENSE} "$src/sky/"{src/arm7.h,LICENSE} "$previous/libmre.so"
python3 -B "$d/gentle.py" env MRE_LIB="$previous/libmre.so" python3 -B "$probe" \
    --abook-loop "$fixture" "$w/baseline"
python3 -B "$d/gentle.py" cc "${flags[@]}" -isystem "$src/minimp3" -c "$p/sound.c" -o "$w/sound.o"
python3 -B "$d/gentle.py" cc "${flags[@]}" -c "$p/machine.c" -o "$w/machine.o"
python3 -B "$d/gentle.py" cc -shared -Wl,-z,defs \
    "$old"/{arm,font,loader,standard,graphics,resources}.o "$previous/storage.o" \
    "$w"/{machine,sound}.o -lm -lz -o "$MRE_LIB"
python3 -B "$d/gentle.py" python3 -B "$probe" --abook-loop "$fixture" "$w/session"
python3 -B "$d/gentle.py" python3 -B "$probe" --abook-loop "$fixture" "$w/session"
python3 -B "$d/gentle.py" bash tools/mre-probe/services.sh
calc="$PWD/build/review-mre-agent/fixtures/Calculator.vxp"
mkdir -p "$w"/{aligned,mp3}
python3 -B "$d/gentle.py" env MRE_LIB="$previous/libmre.so" python3 -B "$probe" --run "$fixture" "$w/aligned" >"$w/wav-old.log"
python3 -B "$d/gentle.py" python3 -B "$probe" --run "$fixture" "$w/aligned" >"$w/wav-new.log"
cmp "$w"/wav-{old,new}.log
python3 -B "$d/gentle.py" env MRE_LIB="$previous/libmre.so" python3 -B "$probe" --run "$calc" "$w/mp3" >"$w/mp3-old.log"
python3 -B "$d/gentle.py" python3 -B "$probe" --run "$calc" "$w/mp3" >"$w/mp3-new.log"
cmp "$w"/mp3-{old,new}.log
python3 -B "$d/gentle.py" python3 -B - "$w" "$previous" "$fixture" <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, 'tools/mre-probe')
import test as t
w, previous, player = map(Path, sys.argv[1:])
peanut = player.with_name('peanut.vxp')
for game, slot, version in [(player, w / 'aligned/slot', 1),
                            (peanut, previous / 'session/slot.mrestate', 2)]:
    assert t.sha256(game.read_bytes()).hexdigest() == t.PROGRAMS[game.name]
    data = slot.read_bytes()
    assert t.struct.unpack_from('<I', data, 4)[0] == version
    with t.TemporaryDirectory() as root:
        if version == 2:
            drive = Path(root) / 'fs/e/peanutvxp'
            drive.mkdir(parents=True)
            (drive / 'input.gb').write_bytes(t.peanut_input(battery=True))
        assert t.lib.mre_open(bytes(game), root.encode()), t.lib.mre_error()
        assert t.load(data) and t.save() == data
        t.lib.mre_close()
        assert not t.lib.mre_error()
    print(game.name, version, len(data), t.sha256(data).hexdigest())
PY
```
