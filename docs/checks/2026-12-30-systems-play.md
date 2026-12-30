# Hiptop link maps before Play, 30 December 2026

Local Linux work on `main` for [#185](https://github.com/EriArk/JavaEmulator/issues/185),
shelf 68. This follows the [file presence check](2026-12-30-resource-preflight.md).
The [player](../../engines/hiptop/bridge/src/main/assets/hiptop/player.js#L40)
uses bytes 32 through 47 of a handset bundle as a lowercase hex ID.
It needs both a `maps/<ID>.json` entry in the installed `runtime.zip` and
its name in the `files` array of `hiptop.json`. A pack for another handset
can pass installation and still leave this game without a map.

## Observations

- Before the change the [JVM probe](../../tools/resource-probe/ResourceProbe.java)
  failed with `Different handset map started 1 activity, plays 1`. The
  generated pack contained a map differing in the last hex digit.
- The [player probe](../../tools/resource-probe/hiptop-player.mjs) ran the
  repository's unmodified JavaScript. A different map, an unlisted map and
  a listed but absent map each produced an error before worker initialization.
  The matching handset and the simulator with only the other map each sent
  one initialization message.
- After the [library change](../../engines/hiptop/host/HiptopLibrary.java#L83)
  both generated imports passed. The three map failures and a truncated
  ZIP stopped Play and trial launch. The normal launch request left the
  activity count, play count and last play time unchanged. The check used
  the installed header again after removing the card's format metadata.
  Restoring the matching ZIP cleared the requirement. A simulator JAR
  needed no matching map. Settings, library switching, rejection of an
  incomplete replacement, a ready Play and trial, and removal of the pack
  were also exercised.

## Reproduce

Run each command separately from the checkout root. The local wrapper
uses nice 18 and the shared CPU lock, starts below 73,500 millidegrees
and pauses at 77,000. OpenJDK 17.0.21.1 targeted Java 11 with one CPU,
Serial GC and a 160 MiB heap limit. Node was v24.24.0.

```bash
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" python3 -B tools/resource-probe/check.py --hiptop
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" node --single-threaded --max-old-space-size=64 tools/resource-probe/hiptop-player.mjs
```

The first command used the same new tests before and after editing only
the Hiptop library. The original library at `132c1fe1f55e` has Git blob
`7d858dfaca7050789a9033ff0874408a41f7efe3`. The Java source SHA-256 values
in compile order, excluding generated stubs, were
`61d62109395140898b3c5a5b6b025cc2c80bcde429f5ae7662341f23d13f7d17`
before and
`a3cd8956211165eb26dedfd3ae9fea0674724ca191b62a7f15d7ffbbb21d4b19`
after. The final commands exited 0.

## Limits

Play checks ZIP entries and reads up to 48 game bytes. It parses manifests
up to 64 KiB. For larger ones it still checks for the handset entry but
leaves the manifest to import and startup. Those paths retain the worker
hash check. Play cannot establish map contents, detect all changes after
the check or repair an unreadable game.

The JVM used real card storage, import and dispatch code with file URIs,
Android doubles and a JSON double limited to the generated manifest shape.
The setup double stops at the offer. The ZIP entries are placeholders
written directly under a temporary ignored build directory. They cannot
pass the worker digest check. Node used in-memory fetch, DOM, storage and
worker doubles. No downloads, user data, SDK, real map, game or guest
execution. No other shelf, Android UI, build, device, save, backup or
release verification.
