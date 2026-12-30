# Independent ExEn compatibility, 30 December 2026

Local Linux host work on main for #161 and #60, following [1561ff68](2026-12-29-exen-runtime.md). This pass changes the optional interpreter and its host probes only. It makes no changes to the default player or package selection.

## Inputs and scope

I matched the three private files in the owner's V2 test directory against the [29 December hashes](2026-12-29-exen-runtime.md#inputs-and-scope) and the local fixture ledger. They are the 405,504-byte simulator, 100,192-byte Crazy Cobra EXN and 2,048-byte plain EEPROM. The player reads the simulator as data. No Windows program was launched. I found no other authorized title in the local test directories, build tree or user download and document folders. The other loose EXNs were generated storage probes. There were no downloads or changes to the original inputs.

The [South Park report](2026-12-10-exen-south-park.md) describes a guest String call on the result of `Sms.getPrice()`. The [Pikubi 2 report](2026-12-05-exen-pikubi.md) describes a short-array menu selection and packed byte resources. Both concern the earlier player. I used those observations to design [a generated gamelet](../../tools/exen-probe/test-compat.cpp) with its own code, resources and game ID. Neither title was available for this run.

The technical references were the local copies of the [V2 API observations](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/re/NATIVES.md) at `182627df`, sections 2.2–2.4 and 3.1, and the existing independent interpreter. No third-party implementation, game, simulator, save or generated binary is included.

## Local services

- The [Sms natives](../../engines/exen/portable/sms.cpp) read five 16.16 prices from the existing plain EEPROM. The V2 string formatter retains at most three whole digits and the last digit of the truncated cents, with an extra zero below ten cents. The currency stops at zero, 0xff or the beginning of the number table. A malformed index cannot select a game record.
- The framework supplies the backing byte array. The player keeps its bit cursor in the object's existing serialized auxiliary word. A block has an eight-bit tag and an eleven-bit payload length. Incoming data uses 136 bytes. The reader stops at bit 1,120 and treats padding outside the allocated bytes as zero. New writes can start through bit 1,069. A field write uses at most eight low bits. It never alters preceding bits on oversized input. Native memory overruns and high-bit spill are deliberately omitted.
- The [event dispatcher](../../engines/exen/portable/vm.cpp) reports an unsuccessful send to the guest after its current callback returns, within the same instruction budget. No external service, number, modem or network is contacted. There is no successful delivery, reply server or purchase emulation. The only recognized handset property is the exact key `FrameWork`, which returns `V2.00`.

## Host results

The standalone [generated cases](../../tools/exen-probe/test-sms.cpp) passed for all five prices, the default zero seed, fixed-width formatting, currency bounds, invalid indices and property names, unaligned blocks, truncated arrays, aliasing and cursor limits. No external data was needed for this executable.

The 893-byte diagnostic calls the V2 constructors, methods and event handlers through a normal EXN session. With the previous `vm.cpp` it stopped at `Unsupported ExEn native 90` during construction, before it could request a price. With the new dispatcher and [local data operations](../../engines/exen/portable/sms.cpp), both processes reached the following checks.

- Tariff slot 1 gave the guest String `0.0 Euro(s)` and its `length()` returned 11. The exact framework key returned `V2.00`. Reading 65 shorts and shifting element 64 right by eight gave 11. A packed 0x81 resource expanded to 16 bytes and the last byte loaded as −128.
- The injected sequence held 6, repeated 6, then held 5. The guest counted two presses, got a deferred failure status of zero and released both keys on pause. A 37 ms checkpoint retained a note and a 16-bit payload. A fresh process read 5 from its own guest context before loading the checkpoint. Each initial and restored LCD submission was delivered once. The next press extended the payload to 24 bits.
- After loading, the next 37 ms of 48 kHz stereo PCM matched all 7,104 reference bytes and reached a positive peak of 8,220. The complete 214,745-byte final VM snapshot matched byte for byte, with payload CRC32 `d4f18395`. The comparisons used separate processes.

The unmodified [Crazy Cobra route](../../tools/exen-probe/gameplay.cpp) at 132 × 176 pressed 5 through the menus, collected eight pickups on level 001 and saved through the game's dialog. The recording and fresh replay below cover the continuation from guest time 10,912 ms to 28,750 ms. They reproduce the [previous result](2026-12-29-exen-runtime.md#what-ran). A separate launch through the guest's own EEPROM reached the level 002 selector, banner and moving snake without a VM restore.

| Process | LCD CRC32 | PCM CRC32 | State CRC32 | Submitted frames | Nonzero samples | Peak |
| --- | --- | --- | --- | ---: | ---: | ---: |
| Level 001 recording | `2a107ba3` | `308b399f` | `f90c94cc` | 142 | 528,232 | 8,224 |
| Fresh replay | `2a107ba3` | `308b399f` | `f90c94cc` | 142 | 528,232 | 8,224 |
| Copy of the 29 December slot | `2a107ba3` | `308b399f` | `f90c94cc` | 142 | 528,232 | 8,224 |
| Level 002 cold start, 10,500 ms | `514f5b87` | `81247cbb` | `7f646cbb` | 84 | 886,908 | 8,224 |

The previous level 001 slot was 281,991 bytes, SHA-256 `bff84dc00548d132b071061cc1f23b8818319e26a7a3584022a7ee3272d2c9b1`. The prior replay used a disposable copy and left the 29 December directory untouched. The newly written slot and 2,064-byte EEP1 file each matched the corresponding 29 December file byte for byte.

Both session probes used the matching `session.h` and `session.cpp` from `1561ff68`. They were linked before the separate per-card import change. That version distinguishes a plain 2,048-byte system seed, a per-card EEP1 file and the independent VM snapshot. No Handyplay EEPROM or snapshot was imported or tested. EXP1 is an older independent snapshot format. These results do not verify migration, the new import path or the Java notice.

## Reproduction

From the repository root with Bash, a C++20 compiler and zlib headers, use a new private scratch directory. These are the focused host commands for the shared workstation. Its local job wrapper serializes leaves at niceness 18 and starts below 68,000 millidegrees. Supply the verified external fixture directory as `fixture`. The two symlinks are read-only inputs to the player. The scratch directory supplies the matching historical session header and source without changing the working tree. Do not reuse objects across changes to the Session layout.

```bash
set -eu
umask 077
fixture="$PWD/build/exen-review/files"
src=engines/exen/portable
probe=tools/exen-probe
out=$(mktemp -d build/exen-compat.XXXXXXXX)
mkdir "$out"/{obj,system,cobra}
ln -s "$fixture/gensimu.exe" "$out/system/gensimu.exe"
ln -s "$fixture/flash/eeprom.dat" "$out/system/eeprom.dat"
game="$fixture/flash/download1.exn"
cxx=(c++ -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -I"$out" -I"$src" -I"$probe")
d=build/continuation-1229
source "$d/environment"
"$d/job" sha256sum "$fixture/gensimu.exe" "$game" "$fixture/flash/eeprom.dat"
for part in session.h session.cpp; do
    "$d/job" git show "1561ff68:$src/$part" >"$out/$part"
done
for f in "$src"/*.cpp; do
    name=${f##*/}
    if [[ "$name" == session.cpp ]]; then f="$out/session.cpp"; fi
    "$d/job" "${cxx[@]}" -c "$f" -o "$out/obj/${name%.cpp}.o"
done
for name in test-sms test-compat gameplay; do
    "$d/job" "${cxx[@]}" "$probe/$name.cpp" "$out"/obj/*.o -l:libz.so.1 -o "$out/$name"
done
"$d/job" "$out/test-sms"
for mode in record replay; do
    "$d/job" "$out/test-compat" "$mode" "$out/diagnostic" "$out/system"
    "$d/job" "$out/gameplay" "$mode" "$game" "$out/cobra" "$out/system" >"$out/$mode.log"
done
"$d/job" cmp "$out/record.log" "$out/replay.log"
"$d/job" "$out/gameplay" continue "$game" "$out/cobra" "$out/system"
```

For a previous save, use a disposable copy. The replay restores the slot's EEPROM before advancing the guest. On this workstation `prior` is the private directory from the 29 December run. The following comparison assumes the same level 001 route and 132 × 176 LCD.

```bash
prior=build/continuation-exen/verified/data/cpp/portable
mkdir -p "$out/original/portable"
cp "$prior"/{eeprom.bin,slot.exnstate} "$out/original/portable/"
"$d/job" "$out/gameplay" replay "$game" "$out/original" "$out/system" >"$out/prior.log"
"$d/job" cmp "$out/record.log" "$out/prior.log"
for file in eeprom.bin slot.exnstate; do
    "$d/job" cmp "$prior/$file" "$out/cobra/portable/$file"
done
```

The [ordinary host runner](../../tools/exen-probe/check.sh) includes the new tests alongside the earlier suites and passed `bash -n`. The generated [native tests](../../tools/exen-probe/test-sms.cpp) require no simulator. The generated guest needs the external V2 framework and plain seed. To reproduce the failure before the change, substitute the `vm.cpp` from `1561ff68` when linking the diagnostic and run `record` in another new directory.

## Limits

These checks cover host execution and injected session inputs. I stopped the separate `test-runtime` compilation before linking when the session layout changed in parallel. Its command still listed the old session object. I did not run that suite, the full script, JNI or storage tests in this pass. There was no Android build, Gradle, SDK, device, physical controller, touchscreen, speaker, shared Show FPS overlay, app upgrade, live release or distribution check. Nothing here establishes another game's playability or a complete playthrough.
