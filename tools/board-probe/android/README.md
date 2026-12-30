# Android WebView board probe

Standalone test sources for the isolated Waydroid Android 13 x86_64 sandbox.
The test-only package instruments itself. It has no Internet permission,
exported activity, launcher entry or dependency on an AbyssME installation.
Keep it off Retroid and out of release builds. Only the maintainer builds
and runs the Android package.

## Prepare locally

From the checkout root, use the existing joint stage, Node and GNU Arm
binutils. The commands below use the workstation's short-job wrapper.

```sh
d=build/continuation-1229
source "$d/environment"
p=tools/board-probe/android
out="$d/board-webview-probe"
python3 -B "$d/gentle.py" env PATH="$PWD/build/board-review/host/binutils/usr/bin:$PATH" \
  python3 -B "$p/prepare.py"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 8 \
  -cp build/retroid-check/tools/android.jar -d "$out/classes" \
  @"$p/production.args" "$p"/src/*.java
```

The preparer reads the build directory under the stage named in
`build/continuation-1229/stage-joint-path`. It checks both five-file payloads
with [runtime.py](../../../engines/boards/runtime.py), verifies the original
Thumby module set with [prepare.py](../../../engines/thumby/prepare.py)
and pins its LittleFS loader separately. It copies only the selected scripts,
pages, board modules, notices and generated inputs. No boot ROM, MicroPython
image or game is needed. The [browser fixture functions](../page.py) generate
the one-block UF2 and the [ESP diagnostic pair](../../espboy-probe/diagnostic.mjs).
Their hashes come from the [browser](../../../docs/checks/2026-12-30-boards-browser.md)
and [ESP display](../../../docs/checks/2026-12-30-esp-display.md) records.
The preparer refuses to overwrite a different asset tree.

## Maintainer protocol

Use the existing isolated test-build workflow with API 34, min API 29,
`$p/AndroidManifest.xml`, only `$out/assets` as the asset root and all
compiled classes from `$out/classes` for D8. Keep the manifest package
unchanged. The test-only installation needs the installer option `-t`.
Use only the authorized Waydroid serial. Run inside its Android shell.

```sh
runner=io.github.eriark.abyssme.boardprobe/ru.playsoftware.j2meloader.handheld.BoardProbe
am instrument -w -e suite all "$runner"
```

Replace `all` with one of the names below for a single check. Expect one
`PASS` per selected suite followed by `PASS all` for the full run.
The final bundle includes `failures=0` and result code `-1` on success.
Use `-r` with `am instrument` for raw bundles. A failed assertion gives
`FAIL`, result code `0` and an exception under the `BoardProbe` log tag.
Missing completion is inconclusive. Each run uses fresh random package
identities inside the probe's private files. Removing the test package
clears these files.

| Suite | Expected observations |
| --- | --- |
| `rc11` | Redirect only the missing board module paths to an empty asset namespace. Replay the [RC 11 launch guard](../../../docs/checks/2026-12-26-board-runtimes.md) from `4efdc2fcdca1` with an existing inert file for ESPboy. Expect `java.io.IOException: Native board runtime is unavailable in this build` on both boards. Check current board-specific errors for both files absent and for each file absent alone. Missing ESPboy modules must suppress the ROM request. |
| `color` | Open a generated UF2 through ThumbyColorActivity. Migrate sector 4095 from storage.json, check 4096 bytes and reject a short write. Match the flash pixel (16, 69, 165) and green then red pixels on held A and release. Destroy the Activity and WebView, reopen the same identity and check the sector and a quick tap. Observe blob URL revocation after each synthetic pagehide. |
| `esp` | Check the setup request and actual EspboyActivity launch with missing ROM. Reject the inert ELF as a system file. In the separate diagnostic Activity reject the invalid image without consuming legacy sector 7. Verify every RGBA channel of the 128 × 128 red, green, blue and white bands from the generated E9 and ELF, then observe worker URL revocation. |
| `thumby` | Open a generated ZIP containing only a no-op Python statement through ThumbyGameActivity. Expect the missing boot image error. Check real prompt replies for sector 351, an out-of-range index and a short write. Reopen and compare the manifest and all sector bytes through the WebView endpoints. |

## Boundaries

[production.args](production.args) lists unmodified production sources.
PackagedWebActivity supplies the HTTPS origin, local request interception,
content policy, session injection, Android prompt handling and storage.
The test surface places a WebView directly in the Activity. Stand-ins supply
private paths, key constants and unused handheld menu and settings APIs.
Canvas reads test guest output before Android display composition. Input
comes from the Java key sink. Restart means a new Activity and WebView in
the same process. The missing files are simulated in one package. No
historical APK or reporter installation is opened.

EspDiagnosticActivity serves only fixed diagnostic inputs to the real
worker after checking the module. It cannot establish that a silicon ROM
or real game will boot. Original Thumby stops before guest execution.
These tests cover neither the library UI, virtual display, physical input,
audio, FPS overlay, cold process restart, APK upgrade nor release acceptance.
