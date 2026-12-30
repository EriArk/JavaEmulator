# ESPboy and Thumby Color card recovery, 30 December 2026

Local Linux host work for #185 and #113 on main. The [RC 11 finding](2026-12-26-board-runtimes.md)
and [ESPboy setup checks](2026-12-30-espboy-setup.md) are earlier evidence.
This change does not supply an absent board module or repair an installed APK.

## Reproduction and recovery

The probe installed a generated ZIP, imported the same image directly, then
removed only the installed image from a temporary library. The metadata
remained in place. Both shelves hid the incomplete card on the next read.

| Provider | Source key and digest after ZIP to raw | Reimport with the payload missing |
| --- | --- | --- |
| ESPboy before | BIN key, stale ZIP digest | `Cannot install game`, zero visible cards |
| ESPboy changed | BIN key and BIN digest | ZIP restored the BIN, then a direct BIN import succeeded |
| Thumby Color before | UF2 key and UF2 digest | `Cannot install game`, zero visible cards |
| Thumby Color changed | UF2 key and UF2 digest | ZIP and direct UF2 imports each restored the image |

[EspboyLibrary](../../engines/espboy/host/io/github/eriark/abyssme/espboy/EspboyLibrary.java#L83)
previously moved the staged file before [ManagedGameLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibrary.java#L109)
compared it with the installed image at lines 116–119. The source URI changed
but the old digest remained. [Archive lookup](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveActivity.java#L1427)
uses the shelf and source digest. A separate failure occurred when the image
was missing. Lines 131–133 tried to rename the staging directory over a
nonempty card directory.

ESP8266 imports now use the shared atomic content replacement and digest
update when the same ID has metadata. The [regression probe](../../tools/espboy-probe/BoardReimportProbe.java)
checked the returned digest and a fresh library read after each import,
including a single visible card, stable ID and path, renamed title, favorite,
image bytes and an unchanged 4,096-byte marker in `flash/9`. A raw LGE import
also kept the existing longer cartridge header. The fix requires a reimport.
It does not reconstruct missing metadata or move saves between different IDs.

[Thumby Color](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyColorLibrary.java)
now opts into the same replacement only for an RP2350 board. The
[importer](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyLibrary.java#L57)
checks the UF2 and computes its ID from the unwrapped image. Original
Thumby and Python packages keep their previous handling. The combined
check used nested ZIP entries and removed each installed native image
twice. Both ZIP and direct import repaired the same card, retained its
title and favorite status and left the 4,096-byte flash marker unchanged.

## Source trace, separate from the JVM result

- [Detection](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldFormat.java#L188)
  checks BIN and UF2 headers. [Library selection](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExternalLibrary.java#L100)
  maps 32 to ESPboy and 31 to Color. The public platform selection includes
  both hosts via [settings](../../settings.gradle#L68) and [app sources](../../app/build.gradle#L475).
  The [ESPboy bridge](../../engines/espboy/bridge/build.gradle#L13) and
  [Thumby bridge](../../engines/thumby/bridge/build.gradle#L62) combine fixed
  and staged assets. Color's release activity comes from the
  [shared manifest](../../engines/pewpew/AndroidManifest.xml#L3).
- Native IDs hash the extracted image. A different image selects a separate
  card. Under `<engine>/packages/<id>/`, [ESPboy](../../engines/espboy/host/io/github/eriark/abyssme/espboy/EspboyActivity.java#L21)
  reads `program.bin` by header. ZIP import prefers one LGE over BIN files.
  LGE uses decoded code identity, `/index.html`, `/program.bin` and the
  `espboy/` scripts. [Color](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyColorActivity.java#L33)
  uses `thumby_color` and reads `board=rp2350` to select `firmware.uf2`.
  A ZIP with one UF2 and no Python script enters this route. Python uses
  `game.zip`, `color/`, `/game.json`, `/file/N`, `/saved.json` and
  `color-save-*` prompts for `filesystem.json`.
- [BoardRuntime](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/BoardRuntime.java)
  checks the shared scripts and selected module. Only native ESPboy needs
  `espboy/system/esp8266.rom` with the pinned 64 KiB digest.
  [BoardWebActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/BoardWebActivity.java#L18)
  serves `/board.html`, `/screen.js` and `/worker.js` from `boards/common`,
  `/core.js` and `/core.wasm` from `boards/esp` or `boards/pico`,
  `/game.bin` from the card and `/system.bin` from the ROM or an empty Color stream.
- [PackagedWebActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/PackagedWebActivity.java#L60)
  uses an engine profile and a per-ID HTTPS origin under `.invalid`, blocks
  network access and injects `webgames/session.js` at `/.abyss/session.js`.
  Local storage uses `<engine>/data/<id>/storage.json`. The [board page](../../app/src/main/assets/boards/common/screen.js#L67)
  reads `/sectors.json` and `/sector/N` before migrating missing `sector.N`
  values. The [worker](../../app/src/main/assets/boards/common/worker.js#L107)
  opens the image and restores flash before migration is acknowledged.
  `board-sector` writes `flash/N` or deletes an override on return to the
  original bytes. ESPboy has 1,024 sectors and Color has 4,096. See the
  [earlier migration tests](2026-12-30-board-followup.md).
- [Restart](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java#L237)
  recreates the activity. Pause requests a flush. WebView destruction can
  still interrupt pending messages. Removing a managed package leaves its
  separate data directory. [Backup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryArchive.java#L117)
  includes packages, data, profiles and system files. [Import](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImporter.java#L345)
  keeps existing profiles and [merges missing files](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java#L271)
  before publishing a card. The probe simulated a missing file directly.

## Reproduction

Both host runs used JDK 17 targeting Java 11, assertions, Serial GC,
one processor and a 160 MiB heap cap. The shared nice 18 wrapper starts short
bursts below 73,500 millidegrees and pauses at 77,000. The local driver in
ignored `build/continuation-board-life` compiled the original ESPboy source
(blob `03aa6a33`, class renamed), the changed class and both Color library
classes against the existing setup probe classes. Activities for Color,
media and Android services were stand-ins. The only generated images were
a 32-byte BIN, a one-block UF2, LGE bytes and ZIP wrappers. No ROM was used.

The first local driver and the old ESPboy provider remain under
`build/continuation-board-life/src` with the initial observations in
`result.log`. The new combined run is in `both.log`. From the checkout
root use the [probe](../../tools/espboy-probe/check.py) with a JDK.
The command with no cached classes builds its own stand-ins.

```bash
python3 -B tools/espboy-probe/check.py --reimport
```

This run used the existing setup lab as its classpath. The command
recompiles both library providers and places them before the cached
classes. Android activities and video decoding use stand-ins.

```bash
d=build/continuation-1229
source "$d/environment"
source build/continuation-board-life/paths
python3 -B "$d/gentle.py" python3 -B tools/espboy-probe/check.py \
    --classes "$(dirname "$deps")" --reimport
```

No setup suite, kit or asset verification was repeated. No real game, firmware,
WebView, worker, Android file durability, UI, FPS, backup import, app update,
APK, device or live release check. No publication or distribution.
