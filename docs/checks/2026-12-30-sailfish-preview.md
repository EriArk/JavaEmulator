# Sailfish RPM routing in the combined preview, 30 December 2026

Local source on `main`, shelf 65. The [preview](../../engines/handheld/preview.gradle)
enables both GamePark flags. The old check used `GP2X_PROBE` alone, so
it accepted terminal RPMs for a portable player that rejects Sailfish.
The [public bridge](../../engines/sailfish/bridge/src/main/AndroidManifest.xml)
supplies the web activity in both the public selection and the preview.

[SailfishLibrary](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/SailfishLibrary.java)
requires `GP2X_PROBE && !GP2X_PORTABLE` for terminal and Qt Quick games.
Only this combination checks for the optional Qt image. Elsewhere, import
rejects terminal games and the RPM reader reports the missing Qt runtime.
Restored cards stay visible. Ordinary and trial launches use the same card
target. [SailfishWebActivity](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/SailfishWebActivity.java)
checks the stored runtime before opening the ZIP. An old intent targeting
the native player also encounters a guard before session startup.

## Reproduction on Linux

Run from the repository root with OpenJDK 17 and the three local Maven
Central jars listed in the [checksum file](../../tools/nokia-linux-probe/importer.sha256).
The [earlier host check](2026-12-29-moto-portable.md) records their origin.
The script verifies SHA-256, compiles only the focused Java sources with
`--release 11` and removes its temporary files under `build/` on exit.

```bash
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" bash tools/sailfish-probe/check.sh build/continuation-moto/jars
```

The [probe](../../tools/sailfish-probe/RoutingProbe.java) generates uncompressed
CPIO payloads with desktop entries, sample QML, local HTML and a 52-byte
ELF header where needed. It uses no game or guest binaries. Each JVM
uses the checkout's RPM reader, launcher argument parser, GamePark library
and both Sailfish classes. The [harness](../../tools/sailfish-probe/check.sh)
substitutes the build flags, Android context and assets, storage and
activity base classes, source hashing and the native activity class.

## Coverage and limits

The scoped host diff passed `git diff --check`. All three jar digests
matched. The single thermally gated run finished with status 0 on
OpenJDK 17.0.21.1 with one JVM processor and a 160 MiB heap limit.
The compiler reported existing deprecated API use in `SailfishRpm`.

| GP2X_PROBE | GP2X_PORTABLE | Host result |
| --- | --- | --- |
| true | false | Private passed. Both terminal launchers reached native selection. Qt Quick required the simulated image. |
| true | true | Preview passed. Native imports and restored native launches were rejected. |
| false | false | Public passed the same web-only checks. |
| false | true | The remaining flag combination passed the same web-only checks. |

All four runs imported the web RPM and read the expected HTML from the
saved web archive. Each reopened the private run's cards for Fingerterm,
`Terminal=true` and Qt Quick. Web-only runs skipped guest asset lookup,
rejected direct native metadata access and preserved each RPM digest.
The original mismatch was traced in source without a separate pre-fix run.

The probe stages properties and files itself. It does not exercise the
Android picker, managed import transaction, backup service, intent dispatch,
WebView rendering, compressed payloads or native execution. No Gradle, APK,
SDK, device, game compatibility or release verification.
