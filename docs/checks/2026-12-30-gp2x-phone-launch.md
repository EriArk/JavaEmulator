# Motorola MAGX save transfer on launch, 30 December 2026

Local Linux follow-up to [phone save transfer](2026-12-30-phone-saves.md)
for #117 and #161. No system images, existing cards or commercial packages
were involved.

## Problem

The [MAGX program comparison](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPhoneProgram.java)
accepted some non-regular members when deciding whether a legacy save
could be assigned to an installed program. The cached before cases in
`build/continuation-gp2x-phone-launch/before` had a 45-byte save and a
32-byte receipt in all three directories. A FIFO could be reported as a
file and a symbolic link with a trailing slash as a directory.

The comparison now checks the tar type first. Ordinary files, old-style
regular entries and directories are eligible for the existing checks.
Other types stop the transfer and the message asks the player to keep
the original card. No changes to the compressed data limits, package
formats, game engine, identity rules or libraries were needed.

## What ran

The [Java probe](../../tools/gp2x-probe/phone/PhoneLaunchProbe.java) wraps
three generated gzip tar installers in ZIP. It uses the actual MAGX
importer, launch routing, card reader, save transfer and program staging.
A [stand-in](../../tools/gp2x-probe/phone/MotoCore.java) checks the temporary
MOT1 input, save and receipt where the native engine would start.
It runs on the test classpath only. The second JVM reopens the same cards.

| Installer entry | First launch | Reopen |
| --- | --- | --- |
| Ordinary old-style file | Ready at JNI boundary | Same save and receipt |
| FIFO | Transfer refused | Transfer refused |
| Directory-shaped symbolic link | Transfer refused | Transfer refused |

All six cases kept the synthetic 917,504-byte cards intact and cleared
the temporary program cache. Neither refusal left a save or receipt.
The real native engine was never called. No Android, device, firmware,
gameplay, release or new physical storage result.

## Reproduction

From the repository root set `MOTO_JARS` to the directory containing
the [three pinned Java dependencies](../../tools/nokia-linux-probe/importer.sha256).
The [runner](../../tools/gp2x-probe/phone/check.sh) verifies them and
creates a new working directory. The inspected [Commons Compress 1.26.2 POM](https://repo.maven.apache.org/maven2/org/apache/commons/commons-compress/1.26.2/commons-compress-1.26.2.pom)
declares the same Commons IO 2.16.1 used by the probe. The final Gradle
resolution still needs a builder.

```bash
bash tools/gp2x-probe/phone/check.sh
```

The local JDK 17 log is `build/continuation-1229/logs/phone-launch`.
That run used the shared thermal lock and the pinned jars under
`build/continuation-nokia/inputs`.
