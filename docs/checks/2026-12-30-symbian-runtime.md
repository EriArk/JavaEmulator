# Symbian runtime files after RC 12

30 December 2026. Reviewing the [joint package checks](../../tools/remote-build/joint.py)
against the signed ARM64 downloads exposed an incomplete Symbian runtime.
The earlier RC 12 checks covered native library paths, licences and
the separate platform input archives. They missed files copied by the
Symbian Android library. This affects the published file, regardless of
the number of entries in the platform list.

| Asset group | [RC 11](../releases/v1.0.0-rc.11/SHA256SUMS) | [RC 12](../releases/v1.0.0-rc.12/SHA256SUMS) |
| --- | ---: | ---: |
| Guest patch DLLs | 19 | 2 |
| Patch maps and target.inf | 15 | 0 |
| Compatibility profiles | 6 | 0 |
| GLES vertex and fragment shaders | 8 | 0 |

The two project SCDV replacements survived. The separate GeneralUser GS
sound bank sits outside these counts. Previously the Gradle task read an
Android assets directory populated as a side effect of native linking.
The directory could be absent when reusing native build output. The
precise build step that skipped the copy was not traced.

Commit `42510c53` selects [48 source files](../../engines/symbian/runtime-assets.sha256)
directly. The pinned EKA2L1 tree supplies 46, including the commdb target.inf
whose bytes match RC 11. The project supplies both SCDV drivers. Each file
matched RC 11 byte for byte. No APK was used as a source of runtime files.
The [distribution notes](../../engines/symbian/DISTRIBUTION.md) cover origins
and the excluded upstream sound banks.

On the Linux builder an isolated Gradle 8.7 project used the exact Debug
and Release curation tasks with the restored upstream tree mounted read-only.
Both produced identical trees matching all 48 SHA-256 values without a
native link. The new ZIP check accepted RC 11 and rejected RC 12 with 46
missing paths. Eleven joint staging tests passed.

Run `python3 -B engines/symbian/runtime_assets.py path/to.apk` on the
next signed ARM64 package. The production and joint build checks also invoke
the verifier. Check an existing virtual phone, a game and a saved position
on a device before claiming recovery. No gameplay regression or recovery
was established by the archive comparison alone.
