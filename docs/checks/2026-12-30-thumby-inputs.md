# Original Thumby game and guest inputs, 30 December 2026

Local Linux evidence for #113 and #161. **Donut Clicker 2.5 is available.
No separately supplied user firmware was identified.** The name check
covered the tracked tree, local game and download collections, selected
board work directories and the [joint stage](2026-12-30-joint-stage.md).
It excluded saves, backups, devices and unrelated archives. Renamed files
can escape this check. The pinned editor tree lists its own `bootrom.bin`
and 613,376-byte `emulator-firmware.uf2`. Neither was staged as a user
override. The [earlier Java fixtures](2026-12-30-thumby-saves.md) contain
headers only.

The local RSA/SHA-256 signature verified with the repository public key.
The payload equals [catalogue v26](../../archive/packages/baseline.json#L139).
The 8,174-byte [script](../../archive/games/donut-clicker/DonutClicker.py)
matched SHA-256 `d3e57fac64e4f7af450d1d2a3940089c1a50643e4162b4557511d605a8027fc4`.
The [credit](../../archive/games/donut-clicker/LICENSE) names Taco_pwr
(BeepyDev) and CC BY-SA 4.0. A private loose copy keeps the credit outside
the game directory. [Archive packaging](../../archive/packages/assets.gradle#L14)
selects the license and marks the game for on-demand delivery.

## Source and package checks

- The current, joint and earlier test assets matched both [signed guest
  records](../../archive/packages/baseline.json#L3342). The 16,384-byte
  boot image and 648,192-byte UF2 are source-built alternatives to
  overrides. All 1,266 UF2 records were sequential and ended below the
  LittleFS offset `0xa0000`. In memory, the [board verifier](../../engines/boards/kit.py#L73)
  accepted the 50 selected Thumby files and rejected replacing only the
  UF2 with a same-size intermediate from an earlier build.
- For the [board pair](2026-12-30-board-followup.md) and merged platform
  pair, all 846 selected source files matched local Git blobs at the
  [pinned revisions](../../engines/boards/support.py#L23). The 794 firmware
  files split into 380 MicroPython, 261 Pico SDK, 112 mbedTLS and 41 TinyUSB.
  All three submodule commits matched the parent tree. The other inputs
  were five LittleFS and 47 [editor files](../../engines/thumby/prepare.py#L18).
  Reconstructing the firmware notice from four licenses, six source headers
  and the compiler notice matched all 554,250 bytes.
- The [boot source ZIP](../../engines/rp2040-boot/stage.py) matched the six
  retained Thumby compiler dependency lists and explicit build inputs.
  Its 40 entries comprise eight boot project files, 26 SDK files, four
  local files and Qfplib with its license. The previous Thumby build output
  matched the staged boot image.
- Compared with the previous guest library, the [installer](../../engines/thumby/bridge/src/main/assets/thumby/runtime.js#L35)
  keeps 12 identical files and reserves the two former 216-byte logo slots
  in the same order. The LittleFS loader matched. The changed Wasm matched
  the [26 December rebuild](2026-12-26-board-runtimes.md#offline-distribution-rehearsal).
  File order and sizes alone cannot establish save compatibility.

## Local reproduction and limits

From the checkout root, use the retained private probes and prior local
inputs. Each command runs separately under the short thermal wrapper.

```bash
d=build/continuation-1229
source "$d/environment"
umask 077
for probe in locate catalogue sources boot package guests
do
    python3 -B "$d/gentle.py" python3 -B "$d/donut-status/$probe.py" || break
done
```

No downloads, guest execution, save access, SDK build, APK inspection,
device test or release check. The next gameplay check can use the signed
guest pair in an isolated library with a generated save and verify the
counter after a completed write and cold restart. A user override or
existing player save needs separate provenance and authorization.
