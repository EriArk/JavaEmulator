# Board modules in Android WebView, 30 December 2026

The [earlier RC 11 inspection](2026-12-26-board-runtimes.md) and
[WebKitGTK run](2026-12-30-boards-browser.md) left Android execution open.
This run used the [isolated instrumentation](../../tools/board-probe/android/README.md)
on a fresh Waydroid Android 13 x86_64 installation, API 33, system WebView
153.0.8010.36, 640 × 640 pixels at 200 dpi. No user library was attached.

The private test-only package was `io.github.eriark.abyssme.boardprobe`.
At `30f3e831` it contained 38 compiled classes and 53 assets.
The [source list](../../tools/board-probe/android/production.args) has 14
production files. The test provides its own Activity surface, storage root,
input constants and unrelated handheld menu types. There is no network
permission. Both board modules came from the verified joint input stage.
The [asset selection](../../tools/board-probe/android/prepare.py) excludes
guest firmware, boot ROMs and retail games. It includes our generated UF2
and ESP diagnostic inputs. All asset bytes matched after linking.

## Android results

| Check | Observed result |
| --- | --- |
| Missing modules | The RC 11 guard replayed against an empty asset namespace raised `java.io.IOException: Native board runtime is unavailable in this build` on both boards. The current code identified the affected board for missing JavaScript, missing WebAssembly and both absent. The ESPboy system prompt stayed off when the module was missing. |
| Thumby Color | The real Activity opened the generated UF2. A 4,096-byte legacy sector migrated and reopened as sector 4095. The expected pixel and the green then red button pixels appeared for a held A and a short tap. Both worker blob URLs were revoked in the disposal check. |
| ESPboy | The player requested the 64 KiB ESP8266 silicon ROM only once the module was present. It did not accept the generated ELF as that ROM. A separate diagnostic Activity drove the production worker. An invalid image left legacy sector 7 intact. All 16,384 RGBA pixels of the test pattern matched. |
| Original Thumby | Without a boot image, the expected error appeared. The real storage bridge accepted sector 351 and rejected 352 and a short write. A new Activity and WebView read back all 4,096 bytes. |

All four suites passed, `failures=0` and `INSTRUMENTATION_CODE: -1`.
The test package was absent before installation and after removal. Relaunch
here means a new Activity and WebView in the same process. The pixels were
read from the guest canvas and button events came from the Java sink.
The screenshot does not identify the reporter's build. This replay does not
verify their installation, the joint ARM64 app, device controls, Show FPS,
audible output, game progress, OS process recovery or update behavior.
It supplies no new redistribution rights or public release approval.

## Local reproduction

Use the [preparation and runner instructions](../../tools/board-probe/android/README.md)
with the checked inputs, then the two manual commands below from the same
Data checkout. These local scripts require a fresh, authorized Waydroid
sandbox and its private ADB process. The first command uses AAPT2 and D8
with API 34, zipalign and an ephemeral test key. The second verifies the
artifact digest and source list before install. Remove only that test
package from the sandbox when finished.

```sh
d=build/continuation-1229
python3 -B tools/remote-build/test-build.py -- bash "$PWD/$d/replay/android-leaf.sh" board
python3 -B tools/remote-build/test-build.py -- bash "$PWD/$d/replay/waydroid-leaf.sh" board
```

The private APK in `build/test-runs/20261230-070933-tqt27u0_/artifacts`
had SHA-256 `18fbee9083d007c3693449b31b15cbbdf6aa6f8e22cf01f7e531c810d99396ed`.
The run at `20261230-071048-etpnsz01` stopped at the local temperature
check before installation. The successful run is in
`build/test-runs/20261230-071101-a7xnrqrb/evidence`. See `all.log`,
`webview.txt`, `java-inputs.sha256`, `assets.sha256`, `classes.sha256`,
`uninstalled` and `after`. No APK or guest files are checked into Git.
