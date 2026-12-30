# Package provider and Android class checks, 30 December 2026

## The selection boundary

The [library](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExternalLibrary.java)
resolves package providers by name. An enabled flag, a sticker and even
a DEX reference can exist when the class definition is missing. The
[joint verifier](../../tools/remote-build/joint.py) now reads the switch
for the verified IDs and requires the [DEX reader](../../tools/portable_dex.py)
to find **one definition per provider** across all debug DEX files.

| Selection | Shelves | IDs using this importer | Distinct providers |
| --- | ---: | ---: | ---: |
| Public projection | 59 | 51 | 50 |
| Joint projection | 89 | 81 | 80 |

Dingoo and Gemei share a provider. Java ME, Mophun, Symbian, N-Gage,
J-SKY, DoJa, Star and EZplus use other routes. The extra 30 providers
exclude Siemens. These figures describe selection, not playability.

Five targeted Python tests passed. They covered switch constants, a shared
implementation, missing and duplicate mappings, a type reference without
a definition, multiple DEX files, repeated definitions and the existing
WP7 and optional phone checks. See [configuration tests](../../tools/remote-build/test_joint.py)
and [package tests](../../tools/test_portable_cores.py).

## Local evidence

* The existing [RC 11 APK](../releases/v1.0.0-rc.11/SHA256SUMS) defined
  each of the 50 public providers once. It also defined seven inactive
  GamePark and Linux phone providers. It failed the joint requirement.
  ESPboy and both Thumby activity classes were present despite the
  [missing board engine payloads](2026-12-30-joint-stage.md).
* At `8919ab03`, selected 133 Java sources from the extra hosts and bridges
  plus their shared GamePark, ExEn, ESPboy and Thumby code. Compiled with
  the handheld classes, the shared FPS widget, catalog, controls and
  related code using JDK 17, Java 8 source and target, `-proc:none` and
  Android 34 on the boot path. The only extra bootstrap class was
  `LambdaMetafactory` for javac. The final invocation produced 394
  class files. Earlier attempts with incomplete classpaths stopped on
  missing dependencies and older host signatures.
* D8 (Build Tools 34, debug, minimum API 29, one thread) took 374 program
  classes. The other 20 were classpath-only, including projected app and
  bridge build constants, an AppCompat resource declaration and selected
  signatures for settings, storage, setup and other application classes.
  The classpath also included the prior touch harness, AndroidX Core 1.9.0,
  AppCompat 1.6.1, Preference 1.2.0, Room annotations, Gson 2.9.0,
  Commons Compress 1.26.2 and Commons IO 2.16.1.
* The resulting 872,708-byte `classes.dex` had SHA-256
  `8b3a37c23275f4555181d4c15588df197ba3710f98ac239bdeccd7240ea145c6`.
  It defined all 30 extra providers once and the five selected existing
  providers for Sailfish, ExEn, Thumby, Color and ESPboy. The 27 additional
  [manifest components](2026-12-30-manifest-order.md), three board players
  and WP7 factory each had a single matching definition. The check found
  no Siemens classes from the tracked set or forbidden WP7 entry points.

The two DEX observations concern separate inputs. No combined application
was produced. They do not establish that all 80 providers coexist in one
APK, that the classes load on Android, or that the full Gradle classpath,
resource and native builds succeed. No device, ROM or game was involved.

## Local reproduction

The ignored `build/continuation-1229/hosts-V1Qb` directory holds the
selection, source revision, classpath, probe-only inputs and logs.
`compile-k7cA` contains the last javac output and `dex-7YnR` contains D8
inputs and output. After the [manifest probe](2026-12-30-manifest-order.md),
run these commands one at a time from the checkout with the local inputs
in place. Skip compilation and D8 to inspect the saved outputs.

```sh
d=build/continuation-1229/replay
bash "$d/compile-joint-hosts.sh"
bash "$d/dex-joint-hosts.sh"
bash "$d/check-providers.sh"
bash "$d/check-host-inputs.sh"
```

## One Android DEX with both sets of players

The following local work extends the earlier, separate probes. The Java
inputs were taken from `8919ab03`, the same revision as the manifest check.
Additional host code compiled in two steps with the same boot classpath.

1. Compiled 141 more player sources, nine SDL Java files from the verified
   iPhone stage and six Java ME media declarations. AndroidX DocumentFile
   1.0.1, Chaquopy Java 16.1.0, NanoHTTPD 2.3.1, OrangeSignal 2.2.1,
   dd-plist 1.28 and lzo-core 1.0.6 were available on the classpath.
   The projected `Manager.createPlayer` declaration stayed off the program
   path. D8 added 250 program classes to the first DEX. All 80 providers
   appeared once. The only absent platform component was SymbianActivity.
2. Added 41 Symbian app and core sources and five shared sources, including
   MapperDialog. AndroidX RecyclerView 1.3.2 was available. The first javac
   selection lacked the mapper and the current GameRecovery signature.
   After correcting those inputs, D8 added 137 program classes. Six further
   declarations stayed on the classpath only, covering build constants,
   MainActivity, AppLanguage and its NativeScreen interface, SocialMenuPages
   and GameRecovery. SymbianImportDialog and its generated binding were
   outside this probe.

| Selected output | Bytes | SHA-256 |
| --- | ---: | --- |
| Including public hosts | 1,345,464 | `7739659b5135881710b7a8f0a1fa66cf18b6fea86babcff66d428521744fc857` |
| Including Symbian | 1,712,256 | `5d34c95e5f508a0fe498a3c9f7a74a0e1d8b45a09c54f7f87a2b65a5e0db08e1` |

The last DEX had 1,140 distinct definitions under `io.github.eriark.abyssme`
and zero duplicates there. The 80 provider classes and 78 directly
registered platform classes all appeared once. The WP7 factory and the
other required portable classes passed. No excluded WP7 or Siemens marker
was found. Adding a fictitious ESPboy activity to the requirements made
the same DEX fail.

## Compiled manifest to DEX

The [Android inspection](../../tools/remote-build/joint_apk.py) checks
the private Thumby, Thumby Color and ESPboy processes as well as WP7.
Layout exchange requires a private sharing provider with the build's
authority and permission grants. The receiving activity needs a public
filter for VIEW and SEND with the layout MIME type and default category.
The [container](../../tools/remote-build/container-build.sh) passes
the platform activity, service, receiver and provider list from that
APK's binary manifest to the DEX check. The Linux client checks the list
in the build receipt. The 78 names from the [linked manifest probe](2026-12-30-manifest-order.md)
matched those from the merged XML exactly. Nine targeted Python tests
passed, including a split filter, a disabled board player, incorrect
processes, unrelated nested metadata, receipt generation and validation.
The two test counts in the mocked Gradle reports are fixture values.

A subsequent isolated compile at `1242dde3` used the six changed app and
engine Java files since `8919ab03`, including the new board store, touch
export and WP7 sprites. Javac produced 12 classes and D8 converted those
alone to 36,320 bytes, SHA-256
`ef3033293bcb68ac2c261fa514916685bb7430393f05e2ba1675d519c81ac1d2`.
This separate output overlaps seven earlier program classes. It must
never be appended to the previous DEX.

All DEX containers here only hold selected code. Classpath projections
remain in use. The binary manifest came from a separate resource check.
No Gradle APK, JNI load, application launch or device result follows.

The local scripts below use the existing ignored `hosts-V1Qb/public-xRIA`
inputs and its `retrieved.txt` dependency record. Run just
`check-component-dex.sh` to inspect the saved registration and DEX results.

```sh
d=build/continuation-1229/replay
bash "$d/compile-included-hosts.sh"
bash "$d/convert-included-hosts.sh"
bash "$d/check-combined-providers.sh"
bash "$d/compile-eka-hosts.sh"
bash "$d/convert-eka-hosts.sh"
bash "$d/check-eka-combined.sh"
bash "$d/check-component-dex.sh"
bash "$d/compile-host-updates.sh"
bash "$d/convert-host-updates.sh"
```
