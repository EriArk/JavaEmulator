# ESPboy ST7735 display check, 30 December 2026

Local Linux check on `main` at `b734b9359cd2` with the new
[diagnostic](../../tools/espboy-probe/diagnostic.mjs) for
[#113](https://github.com/EriArk/JavaEmulator/issues/113) and
[#161](https://github.com/EriArk/JavaEmulator/issues/161).
The unchanged ESPboy WebAssembly core drew four horizontal bands of 32 rows
each, from red to green to blue to white. All 16,384 RGBA pixels matched.

## Inputs and scope

The [board verifier](../../engines/boards/runtime.py) matched the 127 cached
ESP source files against the pin for BekenEmulator
`29a723f002ef8646ab3a8916be56d1f2ee659fd9`. The five ESP files in the
[joint stage](2026-12-30-joint-stage.md) matched the payload digest
`db2b057f2c945073c932b586afa17931d1646cf5fa581095708731f2221f3e44`.

Both test inputs are original and generated in memory. The
[adapter](../../engines/boards/esp8266.cpp) requires a 64 KiB system input.
The pinned loader in `src/esp/esp_rom.cpp` accepts an Xtensa ELF executable.
The test ELF has one instruction that loops at the reset vector. Execution
starts at the E9 image entry in instruction RAM and uses no ROM services.
The guest drives GPIO16 and HSPI, sets the ST7735 window to columns 2–129
and rows 3–130, then writes RGB565 pixels through the
[panel model](../../engines/boards/panel.c). The host only reads the frame.

## Reproduction

From the checkout root with the reviewed joint stage and Node v24.24.0, run

```sh
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" node --v8-pool-size=1 --wasm-num-compilation-tasks=1 --max-old-space-size=128 \
  tools/espboy-probe/diagnostic.mjs "$(cat "$d/stage-joint-path")/build/espboy/assets/boards/esp"
```

`board_open` refused a missing system input and accepted the generated pair.
The pixel write counter advanced from zero to 16,384 in 33 calls to
`board_step(8192)` and stayed there for one more call. The test caps the
initial wait at 64 calls and compares all 65,536 output bytes.

Importing `espDiagnostic()` from the same module ran no test. Repeated calls
returned identical, independently allocated `Uint8Array` values. Transferring
the two input buffers with Node's `structuredClone` left the reference frame
intact. The frame starts at the top left and uses RGBA8 in row order.

| Export field | Bytes | SHA-256 |
| --- | ---: | --- |
| `game` | 592 | `cc059a6fb2d5740de4d05510eb267a0489f9dada5a288ff5107290ce14aee2f2` |
| `rom` | 65,536 | `3b555ae0d06390bebd56508fbabcfec6f6471e7197ccde67ec9722008506f126` |
| `rgba` | 65,536 | `84ac65052045afa899f1c24b6a0ac5475da52ce2cfc6a9ec6ce265046e2b85b0` |

No game or silicon ROM was read or written. Android's
[system file validation](2026-12-30-espboy-setup.md) remains unchanged.
The test covers one static frame in Node. The reported display problem,
browser presentation, real game startup, input, sound, saves, FPS, Android
packaging, device behavior and release availability remain unverified here.
