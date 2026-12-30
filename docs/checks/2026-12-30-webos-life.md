# Palm webOS launch after partial cache loss, 30 December 2026

Local Linux work for #115 and #161. The original [IPK reader](../../engines/webos/host/io/github/eriark/abyssme/webos/Ipk.java)
at Git blob `073e881b` accepted an existing cache directory without checking
its contents. After a successful import and first read, the probe removed
only the cached `pages/play.html`. A second JVM opened the same card and
failed with `FileNotFoundException` in `WebOsGameActivity.openResource`
even though the installed `game.ipk` was intact.

The reader now checks the cached manifest and applies the same entry checks
as it does on import. It unpacks and validates the replacement before moving
the incomplete directory aside. The installed package, its identity and the
separate per-game data directory keep their existing paths.

## Observed results

The patched run passed in two JVMs on Linux with OpenJDK 17.0.21.1.

- The first JVM imported the loose IPK, read the expected HTML and deleted
  only the cached entry. The next JVM recovered the entry from the installed
  IPK and read the same HTML.
- After removal of `appinfo.json`, inspecting the ZIP restored the manifest
  under the same IPK SHA-256. A further launch repaired a malformed manifest.
- A marker inside the healthy cache survived a normal launch. With the
  entry deleted and the IPK temporarily moved aside, launch failed and the
  marker remained. Restoring the IPK let the next launch succeed.
- The installed IPK matched the original bytes, the generated `storage.json`
  still held its original level marker, and no staging directory remained.

## Reproduction

Run from the checkout root with the maintainer's low-priority wrapper.

```sh
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" python3 -B tools/webos-probe/check.py
```

The [driver](../../tools/webos-probe/check.py) uses JDK 17, Python 3 and
local Apache Commons Compress 1.26.2, IO 2.16.1 and Lang 3.14.0. It checks
the three SHA-256 values against the same digests used by the
[Zaurus probe](../../tools/zaurus-probe/check.py). The default JAR directory
is `build/continuation-moto/jars`. A different directory can be passed as
the first argument. No downloads are required. The driver generates the
gzip tar IPK, its ZIP wrapper, a minimal HTML page and a compact manifest
under a temporary directory in `build/`.

The [probe](../../tools/webos-probe/CacheProbe.java) calls the tracked
`WebOsLibrary.inspect`, `installed`, `WebOsGameActivity.openGame` and
`openResource` methods. Host substitutes provide the Android and shared
base classes, SHA-256 via the JDK and only the JSON and URI operations
needed for the generated ASCII fixture. The probe places the IPK at the
managed path itself.

## Limits

This checks the manifest and launch entry. It cannot detect missing secondary
scripts, artwork or an altered but still readable HTML file. Concurrent
replacement and actual Android cache eviction were not exercised. The
storage marker checks file preservation only. No guest JavaScript, WebView,
PDK executable, real game, backup restore, APK, device or release was tested.
