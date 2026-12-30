# Thumby Color and ESPboy in a Linux browser, 30 December 2026

Three independent runs in the AbyssDeck WebKitGTK browser used the local
[joint stage](2026-12-30-joint-stage.md). The five-file payloads passed
`runtime.validate_payload` before serving any data.

| Board | Payload SHA-256 |
| --- | --- |
| Thumby Color | `26ac3b86385c0a150bd58eb855c3862965226d1b7950f1433382c978d3b99d3f` |
| ESPboy | `db2b057f2c945073c932b586afa17931d1646cf5fa581095708731f2221f3e44` |

The [local server](../../tools/board-probe/page.py) uses a random loopback
origin, ten fixed responses, no file browsing and no HTTP caching. It adds
the [test host](../../tools/board-probe/probe.js) and the project's session
script to `board.html`. The page uses the app's content policy, `screen.js`,
a blob Worker running `worker.js`, staged `core.js` and `core.wasm`, and a
real canvas. The host emulates Android prompt replies and sector storage.
It uses generated inputs only. The test overlay exists only in this page.

## Checks

- `pico` ran an [original Thumb program](../../tools/board-probe/input.s)
  at XIP base. The one-block UF2 SHA-256 was
  `40ed0c3fba4c3e5ee91a893159c9ac87976100edb30fac9049f7d1ec1f006f3b`.
  A synthetic legacy `sector.4095` migrated once, including the first two
  bytes `12 34`, and left local storage. A new navigation and worker read
  it from the simulated sector endpoint backed by session storage without
  writing it again. On both runs the guest drew RGBA `16,69,165,255` for
  that flash value, `0,255,0,255` on A press and `255,0,0,255` on release.
  The driver called `boardKey(16, ...)` and the guest polled GPIO21.
  Each `pagehide` completed disposal through worker URL revocation.
- `esp` supplied 32 invalid bytes and an empty 64 KiB system image.
  The worker rejected the image, disposed and left the synthetic old
  sector 7 intact. No boot was expected.
- `esp-display` subsequently used the [original ESP diagnostic](2026-12-30-esp-display.md).
  The four bands matched all 16,384 canvas pixels and the worker closed.
  The inert test ELF supplies no firmware routines.

Each page displayed PASS. Local screenshots and request logs are under
`build/continuation-1229/browser/` using the mode names. All three test
tabs and servers were closed. The host never used an installed app's data.

## Repeat one mode

With Node 24 for `esp-display` or GNU Arm binutils for `pico` on PATH,
run from the checkout root, substituting the desired mode.

```sh
stage="$(cat build/continuation-1229/stage-joint-path)/build"
python3 -B tools/board-probe/page.py "$stage" pico
```

Open the printed URL in a fresh test tab. Wait for PASS or FAIL, close the
tab and stop the server. Use a new server for each mode.

This is local browser evidence only. It does not test APK contents, the
Android file picker, prompt implementation, physical input, audio, WebView
lifecycle or gameplay. ESPboy still requires the supported user-supplied
system file in Android. No real game, BIOS, Retroid, release or closure of
#113 or #161 is implied.
