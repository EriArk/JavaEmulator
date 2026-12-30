# Joint ARM64 test sources, 30 December 2026

The Linux host compiled 18 selected Android test classes and retained
all 145 runtime-visible JUnit methods in one DEX. This checks the source
and D8 inputs for #161, #190 and #194. No tests ran on Android here.
The [builder](../../tools/remote-build/container-build.sh) still needs
the full `:app:compileFdroidDebugAndroidTestJavaWithJavac` task, app
assembly and final APK checks.

## Selection

Use `cffc2af0cf729be059627573061cf9721a28b9d8` as the public source
ancestor and `408abb93be1f8477520fc0b0bc0d9b0c1bf2e595` as the tested
revision. This selects every added or modified Java instrumentation source
in the app plus the complete [preview test directories](../../engines/handheld/preview.gradle).
The six engine classes include the unchanged GP32 importer test.

```sh
git diff --name-only --diff-filter=AM "$base" "$revision" -- app/src/androidTest/java
git ls-tree -r --name-only "$revision" -- engines/{gp32,gameking,mre,bada}/tests | grep '\.java$'
```

| Source group | Test classes | JUnit methods |
| --- | ---: | ---: |
| Profiles, templates, overrides and layouts | 8 | 49 |
| Handheld import, archive and restore | 1 | 58 |
| Board assets, setup and Zodiac remapping | 3 | 10 |
| GP32 import and portable player | 2 | 7 |
| GameKing family including LCD | 2 | 12 |
| Portable MRE and native bada OSP | 2 | 9 |

## Procedure and limits

The local directory is `build/continuation-1229/hosts-V1Qb/instrumentation-I9sF`.
The ignored scripts under `build/continuation-1229/replay` take the
pinned Git sources, the [host classpath](2026-12-30-joint-providers.md)
and the local Android 34 platform. Run `compile-changed-ui-tests.sh`,
`compile-changed-backup-test.sh`, `changed-tests-dex.sh` and
`joint-engine-tests.sh` in order from the checkout root. The last script
adds the nine engine class files to the existing test DEX. The host
projection includes real profile readers, touch mapping, archive,
importer, handheld backup, file identity and descriptor sources.
Only the selected tests and their nested classes enter D8 as programs.

In addition to the previous host stand-ins, the support classpath uses
signatures for the settings activity, localized capture helper, help
topics, configuration paths, external copy helper, dexer, repository,
optional game engine, genre store and DoJa and J-SKY package markers.
This leaves their execution and the full dependency graph untested.
The probe does not stand in for the remaining public instrumentation
sources, a runnable test APK or the 89-shelf app.

The JDK 17 compiler used `-source 8 -target 8 -proc:none`, the lambda
bootstrap JAR and `android.jar`. D8 ran with `--debug --min-api 29` and
one thread. The JUnit 4.13.2 and Hamcrest Core 1.3 JARs came from the
local cache. AndroidX Test classes came from these Google Maven AARs.
The retrieval compared the published SHA-1 sidecars and saved SHA-256
digests in `pins`.

| Artifact | AAR SHA-256 |
| --- | --- |
| runner 1.5.2 | `36cd6bc876daa1f183ccd11f9898e094c71f06960fde85a373422959613a44d6` |
| ext.junit 1.1.5 | `4307c0e60f5d701db9c59bcd9115af705113c36a9132fa3dbad58db1294e9bfd` |
| monitor 1.6.1 | `2985ce8556989baf7c84342e7f687713c037a39a922e614d1a3ddf1ca3777079` |
| core 1.5.0 | `2c06715c0d0843cee2143ab8bb322bb3f34d5247630402fc8c1b6a0eafa15b9f` |

The first DEX contained 117 annotated methods. The combined
`engines-d8-O4er/out/classes.dex` contains 139 classes including
compiler-generated classes, 202,740 bytes, SHA-256
`22f985ed557f95fb9515211697649f79a73af6a03ebf4f4158b259aa6d56e849`.
The verifier read each class's method annotation directory, selected
runtime-visible `Lorg/junit/Test;` annotations and compared owner and
method names including multiplicity with source declarations. The sorted
`class#method` list has SHA-256
`610742e88a398523f437ef2971c0d437457a1c4ecbcdca5c65e5086b6b8002cb`.
Neither the large backup fixtures nor a personal library were opened.

## Expanded selection after folder, touch and GP32 work

At `0d040d46` the same selection rule gave **27 suites and 213 methods**.
All 27 source hashes still matched the working files at `11eb735d`.
The 21 app suites account for 185 tests and the six preview suites for
28. The earlier 18-suite result above remains tied to its own revision.

- Fifteen unchanged suites (129 methods) reused the previous compiled
  input. Twelve changed suites produced 84 methods in four short javac
  groups covering layout, folders, catalog and visibility. Java 8 target,
  platform 34, JDK 17, cached AndroidX test libraries pinned above.
  One reporting step failed after the folder compiler finished. The
  complete log and all six generated folder classes were checked.
- Verified 50 input class hashes against the JAR and compared all
  current test sources against the saved digest manifest. The filtered
  classpath included 342 cached support classes plus earlier host
  projections. Compiled support and generated resource IDs in these
  isolated checks can differ from the complete app. No support classes
  were included in the test JAR.
- One debug D8 conversion, minimum API 29, one worker, yielded one
  287,556-byte DEX containing those 50 definitions and 128 generated
  synthetic classes. Compared runtime-visible `org.junit.Test` annotations
  by owner and method against the full list from the class files.
  All 213 appeared exactly once with the expected per-suite counts.
  The comparison uses declared owners, including
  `ru.woesss.j2me.installer.FolderInstallerTest`, with no fixed package prefix.

| Input or output | SHA-256 |
| --- | --- |
| joint-tests.jar | `18245ea27aa0898efa1bef3750004f86ec3db1e9ff86d2790a753ea70dae9c2e` |
| joint-methods | `ae4a1d57c174a1e6e46fa9a10d53a18d2857c95a53c4106085a4a47d853d8392` |
| d8.jar | `d43c8a94c9b1f1da1a7cc49c32b81e8cee1708b37ee8b530a81a0688222b42c0` |
| classes.dex | `5acd47c1eac8204e8c5010cea2774e15efd70f727a290312d8970b9bbaa3220a` |

Private replay files under `build/continuation-1229/` are
`test-delta/status.md`, `test-delta/{sources,classes,support}.tsv`,
`test-dex/run.sh`, `test-dex/methods.py` and `test-dex/check-Dhv7Ae/`.
This verifies test inputs and DEX annotations only. It does not
execute instrumentation or confirm the full APK. Mophun stays separate.
