# Original Thumby and Donut Clicker, 30 December 2026

**The Donut Clicker 2.5 counter showed 1 on the first frame after a cold restart.**
Local Linux x86-64 check for #113 and #161 on the working tree at
`6fa50a720c01`, using Node 24.24.0. Both processes used the same
[production runtime](../../engines/thumby/bridge/src/main/assets/thumby/runtime.js)
and generated assets. The [earlier migration test](2026-12-26-board-runtimes.md)
started with RC 11. The [Java reimport check](2026-12-30-thumby-saves.md)
used a sector marker.

## Inputs and isolation

The [optional probe](../../engines/thumby/probe_donut_current.py) verified
the local catalogue signature with OpenSSL and matched its payload to
[baseline v26](../../archive/packages/baseline.json#L139). It checked
the [credit](../../archive/games/donut-clicker/LICENSE) for Taco_pwr
(BeepyDev), CC BY-SA 4.0, and the signed game and
[guest records](../../archive/packages/baseline.json#L3342).
The [board verifier](../../engines/boards/kit.py#L73) accepted the
50 selected Thumby assets and notices. See the
[input review](2026-12-30-thumby-inputs.md) for source provenance.

| Local input | SHA-256 |
| --- | --- |
| Donut Clicker 2.5, 8,174 bytes | `d3e57fac64e4f7af450d1d2a3940089c1a50643e4162b4557511d605a8027fc4` |
| RP2040 Thumby boot image, 16,384 bytes | `895ffd29a3b659d1b6cc9be907df7a2402239f092870b34f07e9ea45af43ba89` |
| MicroPython UF2, 648,192 bytes | `357d9dcfd7534d978e3e0702e0ff7be70d149b3c50f855f8dff76eea04bfbbec` |
| LittleFS Wasm | `c31dce668af3aac503b79eeec44955734c852d3dbee972767b4233577c5af427` |
| Current runtime.js | `267e988102fc058129fc3547fa962c7fafe6ff096dd033c2bfaf1cc8743a6a45` |

## Counter and generated sectors

On an empty disk the [game](../../archive/games/donut-clicker/DonutClicker.py#L100)
drew 0. The [harness](../../engines/thumby/test-donut.mjs#L65) decoded the
5 × 7 digits at (28, 0) from the 72 × 40 canvas. It injected one A press
and release on GPIO 27. The display changed to 1. The first process
reported 97 frames and 20 writes of 4,096 bytes to sectors 0, 117, 119
and 121. Sector 121 contained a JSON object with both `donuts` and
`donutsBackup` equal to 1 after the game's
[two save calls](../../archive/games/donut-clicker/DonutClicker.py#L17).

After that process exited, a fresh Node process rebuilt the initial
LittleFS image and [applied the four sectors](../../engines/thumby/bridge/src/main/assets/thumby/runtime.js#L57).
It received no key input. The first frame showed 1 and none of the six
frames showed 0. No CPU state or live browser session crossed the restart.

| Phase | First 0 | First 1 | First write containing `"donuts": 1` | Frames | Sector writes |
| --- | ---: | ---: | ---: | ---: | ---: |
| Create | 5,376 | 5,764 | 14,528 | 97 | 20 |
| Restore | None | 5,328 | None | 6 | 1 |

Times are simulated milliseconds from each boot. The restore wrote
sector 119. Filling bytes 768 through 4,095 with `0xff` in memory
reproduced its pre-boot SHA-256
`9845a09fa7770a9139b3279d2bc051ccecbdd26ba656edb07ff578820a926925`.
Sectors 0, 117 and 121
retained their hashes. Sector 121 still held both values and matched
SHA-256 `f970dfc2c8869cff21389cf01d9f0befd82eb7160c736624e39a75e31cab4f21`.
The check establishes the visible count. It does not establish a
read-only boot or identify why sector 119 changed.

## Reproduction and limits

Run from the checkout root with the approved local `build/thumby/assets`
and `build/rp2040-boot/assets/rp2040/thumby.rom` already present.
These commands use the workstation's private thermal wrappers.

```bash
d=build/continuation-1229
source "$d/environment"
umask 077
mkdir -p "$d/donut-gameplay"
run=$(mktemp -d "$d/donut-gameplay/donut-XXXXXXXX")
probe=engines/thumby/probe_donut_current.py
python3 -B "$d/gentle.py" python3 -B "$probe" inputs "$run" &&
"$d/job" python3 -B "$probe" create "$run" &&
"$d/job" python3 -B "$probe" restore "$run"
```

The initial combined command reached the wrapper limit (exit 75) after
the create process finished. The separate restore command verified
the same 55 staged files and completed on those generated sectors
(9.29 s user CPU, 0.10 s system CPU). The split create command was
checked up to the Node launch against those files and arguments.
The game was run through creation once. The private logs are
`roundtrip.log` and `restore.log` under `build/continuation-1229/donut-gameplay`.
Each job has a separate 21-second active allowance, starts below 68 °C
and pauses at 77 °C under the shared lock. Use a fresh directory for
each pair of boots.

The [Node harness](../../engines/thumby/test-donut.mjs#L32) simulates browser
timers, canvas, audio, asset requests and the sector bridge. It returns
empty local storage. The test ran offline without accessing other games,
user overrides, player saves or app state. No runtime change, build, APK,
Android WebView, device, release or complete-game check. Touch, physical controls,
audio output, Show FPS, reimport, upgrades and backup recovery remain
outside this run.
