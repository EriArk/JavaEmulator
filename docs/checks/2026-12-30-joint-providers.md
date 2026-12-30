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
