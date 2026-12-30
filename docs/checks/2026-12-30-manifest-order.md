# WP7 and AndroidX factory selection, 30 December 2026

## Reproduction

At `5120e909` the [WP7 bridge](../../engines/winphone/bridge/src/portable/AndroidManifest.xml)
declared a replacement for AndroidX's factory. Android manifest merger
31.5.1 succeeded when the bridge came first. Placing AndroidX Core before
the bridge reproduced a merge error for `application@appComponentFactory`.
The replacement marker in a lower-priority library could not resolve it.

The [app overlay](../../app/src/fdroidDebug/AndroidManifest.xml) now owns
the replacement marker. [Gradle](../../app/build.gradle) sets
`fdroidComponentFactory` to the host's [EngineFactory](../../engines/winphone/host/EngineFactory.java)
when the WP7 module is present. Other fdroid debug builds use the usual
`androidx.core.app.CoreComponentFactory`. Only the debug overlay reads this
value. The WP7 class extends the AndroidX factory, loading a guest class
loader for the player and delegating other components to its superclass.
No release manifest changed.

## Focused checks

* Used 71 selected project manifests, the 65 namespaces from the Android
  projects, current minimum SDKs and the debug, flavor and combined overlays.
  The 64 library results were prepared with `MergeType.LIBRARY`. The
  application merge included Core 1.9.0 and AppCompat 1.6.1 manifests from
  Google Maven. Those versions agree with the local RC 11 version markers.
  The merger JAR SHA-256 was
  `5afe0e3263a37c158dd4288bcccaa09151fbb4cc2071fd6de706242af518847d`.
* After the change, both dependency orders produced byte-identical XML,
  also identical to the previously successful order. Its SHA-256 was
  `d931a81f1ada17de3d73c58878e67715adfe31456af986d2006b21d7100738d0`.
  The application ID was `io.github.eriark.abyssme.jointcheck.debug` with
  the WP7 factory. A comparison omitting the 15 extra libraries kept the
  AndroidX factory with no WP7 classes in the manifest. All component names
  from this smaller selection survived, with 26 additional activities and
  one additional receiver in the larger merge. Both kept the nine providers,
  including layout exchange, and separate Thumby, Color and ESPboy players.
* As a resource-only check, qualified 20 references to ten named resources
  against the existing RC 11 table. Linked the resulting XML with Android
  34 `aapt2` and checked the binary XML using `aapt dump xmltree` and the
  [package verifier](../../tools/remote-build/joint_apk.py). It found the
  intended factory and all three WP7 components in their expected processes.
* The [Groovy projection](../../tools/portable-distribution/preview.groovy)
  now tests the overlay and both factory choices. Run it from the checkout
  root with JDK 17 and Groovy on the classpath, passing a fresh output
  directory. The first throttled command reached its short CPU limit at
  shutdown. A focused run with a larger allowance exited successfully.
  It rejected all 41 invalid option sets. Public and preview flags each
  matched the saved [59 and 89 projections](2026-12-30-joint-preview.md)
  byte for byte.

Local files in `build/continuation-1229/merger-yLBm` include `inputs.tsv`,
`retrieved.txt`, `AndroidMerge.java`, `CheckOrder.java`, before and after logs,
`groovy-final.log` and `linked-tree.txt`. The merger ran directly in Java,
with manually selected library order and two external manifests. The
smaller comparison reuses the same common library manifests. This does
not establish Gradle's resolved graph, full resource linking, actual
dependency order or the contents of a new APK. No device, game, signing,
publication or public release was involved.
