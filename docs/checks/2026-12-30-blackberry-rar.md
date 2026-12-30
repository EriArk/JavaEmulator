# Classic BlackBerry RAR selection, 30 December 2026

Local Android build configuration. The BlackBerry library uses
[BadaPackage](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/BadaPackage.java)
to detect and unpack COD files in RAR. The previous [BlackBerry
bridge](../../engines/blackberry/bridge/build.gradle) skipped its decoder
whenever `:bada-probe` was present. The [bada source sets](../../engines/bada/bridge/build.gradle)
only contribute `build/bada/jni` for Marmalade and `both`. For `osp` alone
neither bridge supplied `libabyssbadarar.so`. This concerns a combined
debug selection. It does not change the published platform count.

The BlackBerry fallback selects one ARM64 library, excludes other private
bada files and only registers a generated JNI directory when the helper
is present. Without a BREW module it takes the libarchive and unarr
notices from one staged source. Marmalade and combined players retain
their own JNI and license sources. An isolated OSP-only APK without
BlackBerry must still exclude the RAR helper. No changes to
[portable exclusions](../../tools/portable_cores.py) or production flags.

The [RAR helper recipe](../../engines/bada/build-native.sh) uses
[rar.c](../../engines/brew/native/rar.c) and
[rar_index.c](../../engines/bada/rar_index.c). The [BREW recipe](../../engines/brew/build-native.sh)
stages the three notices. The 26 December reviewed input pair contains
the following files, read locally for comparison.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| libabyssbadarar.so | 2322656 | `b6457607f56fef775e0337ab2ab8024754cc4306068f3edca5bb4fea4a04d991` |
| libarchive-COPYING | 3089 | `30e556b3959e3985d66efefec5eaac51d4995053caa1d3cffe6eb916f146f229` |
| unarr-AUTHORS | 882 | `7011a01050005cb5122d8eccfb654e11b7fa480f044ab603ffc8a1a94cc8edba` |
| unarr-COPYING | 7816 | `ea7d049c7705dc13afc202dd18e1827f3484f8212fd3fa7b82fc4a0c363432c9` |

The [Groovy test](../../tools/portable-distribution/blackberry.groovy)
evaluated the actual selector fragments with stand-ins for Gradle,
temporary marker files and OpenJDK 17. All 14 cases passed. The probe
covers absent, default, Marmalade, OSP and both players, BREW present or
absent, both credit sources, empty notices, no optional decoder and a
required missing decoder.

```sh
d=build/continuation-1229
source "$d/environment"
"$d/job" java -cp build/board-review/java-test/groovy.jar groovy.ui.GroovyMain \
    tools/portable-distribution/blackberry.groovy
```

Local Groovy 3.0.17, log `build/continuation-1229/logs/bb-bridge`.
No Gradle or native compilation, archive decoding, binary source
correspondence, legal approval, APK merge, installation, Android run or
live release check. The existing handheld libraries and saves were untouched.
