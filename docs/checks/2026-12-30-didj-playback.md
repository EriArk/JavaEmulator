# Didj audio after StopAudio, 2026-12-30

Local portable Didj source on `main` for #148 and #161. The starting checkout
was `aa98d655d543`. No change to the private runner, Android player, importer,
accepted formats, component pins or release selection.

## Defect and change

`StopAudio(id, 1)` and the video track helper `audio_stop_id` set
`Voice::stopped`. The guest already saw `IsAudioPlaying(id) == 0`, but the
mixer still added that voice to PCM until `audio_pump` removed it. The
[host](../../engines/didj/native/host.cpp) can send audio before that cleanup.
Restarting a movie track in this interval mixed the old and new sounds.

The [portable patch](../../engines/didj/portable/sky.patch) skips stopped
voices at mix time. The existing cleanup and notification rules stay in
place. Both patches applied with zero fuzz. Comparing the patched didjemu
tree against the previous host cache showed only this one changed line.

## Linux x86-64 result

The [probe](../../tools/didj-probe/playback.cpp) called Brio audio methods
through the SkyEmu ARM service slots and read real `A` packets from
`host_keepalive`. It used the production guest string reader, virtual
filesystem, WAV decoder and mixer. The clock was set back 100 ms before
each poll to select the host limit of 4,096 stereo frames deterministically.

| Packet before cleanup | Expected sample | Before | After |
| --- | ---: | ---: | ---: |
| Stop with notification suppressed | 0 | 1024 | 0 |
| Stop movie track and immediately start its replacement | 4096 | 2048 | 4096 |
| Stop replacement track | 0 | 1024 | 0 |

All 8,192 signed samples in each affected packet differed before the fix.
The baseline exited 1 with **3 of 10 packets failing**. The corrected run
exited 0 with **10 of 10 matching**, 40,960 stereo frames in total.
Other checks covered initial playback, silence while paused, resumption at
the next source block, silence after cleanup and the replacement's next
block. Suppressed stop queued no completion. Ordinary stop queued exactly
one completion with the expected audio ID and payload across two pumps.

## Inputs and reproduction

No Didj homebrew with verified test permission was found in the checked
local caches. The sole media input was a generated 44.1 kHz mono PCM WAV.
The [December 29 Linux cache](2026-12-29-linux-portable.md) supplied the
six existing host objects and the baseline prepared sources. The raw
didjemu inputs at `cbc47ea9d3e99a0610e1849ef0bd9f85bbf30565` and selected
prepared dependency headers were checked against the
[manifest](../../engines/didj/portable/sources.sha256). The host Vorbis
library satisfied link references. The probe decoded only PCM.

Run in Bash from the checkout root with the original cache intact. Each
CPU step uses the maintainer's short shared lock wrapper at nice 18.
It starts below 73.5 °C and pauses at 77 °C. No full build is needed.

```bash
set -e
cache=build/continuation-linux
src="$cache/verified-d/sources"
host="$cache/host-didj"
mkdir -p build/continuation-didj-playback
out=$(mktemp -d build/continuation-didj-playback/run.XXXXXXXX)
didj_step() {
    d=build/continuation-1229
    source "$d/environment"
    python3 -B "$d/gentle.py" env TMPDIR="$PWD/$out" "$@"
}
didj_step bash -euc '
out=$1
base=build/continuation-linux
eng="$PWD/engines/didj"
(
    cd "$base/src"
    grep "  didjemu/" "$eng/portable/sources.sha256" | sha256sum -c --quiet
)
(
    cd "$base/verified-d/sources"
    grep -E "  (sky/|gl4es/include/|ogg/include/|vorbis/include/|gl4es/LICENSE|ogg/COPYING|vorbis/COPYING)" "$eng/portable/sources.sha256" | sha256sum -c --quiet
)
mkdir "$out/after"
cp -r "$base/src/didjemu" "$out/after/"
for change in native/android.patch portable/sky.patch
do
    patch -s --batch --forward --fuzz=0 -p1 -d "$out/after/didjemu" < "$eng/$change"
done
diff -qr --exclude=hle_audio.cpp "$base/verified-d/sources/didjemu" "$out/after/didjemu"
diff -u "$base/verified-d/sources/didjemu/src/hle_audio.cpp" "$out/after/didjemu/src/hle_audio.cpp" || test $? -eq 1
' _ "$out"

didj_step python3 -B - "$out/card" <<'PY'
from pathlib import Path
import struct, sys, wave
card = Path(sys.argv[1])
card.mkdir()
with wave.open(str(card / 'track.wav'), 'wb') as track:
    track.setparams((1, 2, 44100, 0, 'NONE', ''))
    for level in (4096, -2048, 1024, -512):
        track.writeframesraw(struct.pack('<h', level) * 4096)
PY

flags=(-std=c++17 -O0 -DABYSSME_DIDJ_PORTABLE -DEGL_NO_X11
       -ffunction-sections -fdata-sections -include algorithm -include cstring
       -include cstdlib -I"$src/didjemu/src" -Iengines/arm/sky
       -I"$src/ogg/include" -I"$src/vorbis/include" -I"$src/gl4es/include")
didj_step c++ "${flags[@]}" -c "$src/didjemu/src/hle_util.cpp" -o "$out/util.o"
didj_step c++ "${flags[@]}" -Wall -Wextra -c tools/didj-probe/playback.cpp -o "$out/playback.o"
didj_step c++ "${flags[@]}" -c "$src/didjemu/src/hle_audio.cpp" -o "$out/audio-before.o"
didj_step c++ "${flags[@]}" -c "$out/after/didjemu/src/hle_audio.cpp" -o "$out/audio-after.o"
for side in before after
do
    didj_step c++ -Wl,--gc-sections "$out/playback.o" "$out/util.o" "$out/audio-$side.o" \
    "$host"/{cpu,emu,linux,loader,sky,threads}.o -l:libvorbisfile.so.3 -o "$out/$side-test"
done
status=0
didj_step "$out/before-test" "$out/card" || status=$?
test "$status" = 1
didj_step "$out/after-test" "$out/card"
```

## Limits

The host output went to a temporary stream. An idle input pipe replaced
controller traffic. A probe callback captured the Brio delivery request
before the firmware thread. The movie cases called the same audio helpers
as the video module without decoding video. Forced packet sizes do not
measure real-time latency, FPS or speaker output. The change cannot recall
PCM already sent to the player. No actual game, firmware, graphics, private
runner, Android build, device, release or live issue check.
