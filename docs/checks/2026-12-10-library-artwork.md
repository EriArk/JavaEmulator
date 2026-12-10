# Library artwork on Retroid Pocket Classic

The December report involved Mophun and the Letcool Gallery. The numeric ID collision and the Mophun recovery inconsistency were established from source and regression fixtures. The reporter's exact sequence and Mophun titles remain unknown. [Issue #176](https://github.com/EriArk/JavaEmulator/issues/176) · [Earlier importer and recovery checks](2026-12-10-compatibility.md)

The combined ARM64 tester was installed in place on the physical Retroid. APK SHA-256 was `d95d3299d98135e6975cd21768ce5ac94371071154a2d2f9282c96a807d26d09`. Neither shared download was replaced.

| Check | Result |
| --- | --- |
| Android image picker | Opened Boulder Dash’s actions, chose More → Edit card → Artwork → Cover → Choose image, and selected a generated blue and yellow PNG in Android Photos. The focused Gallery card updated in place and the stored PNG matched the source SHA-256. It rendered again after a force-stop and cold launch. Use automatic restored the original title screen. [Retroid capture](../../screenshots/checks/library-artwork/mophun-cover.jpg) |
| Three views | On Letcool GoBang (icon fallback), Letcool xrick (runtime preview), and Mophun Boulder Dash, checked rendered pixels following a picker callback after activity recreation, same-path cover replacement, cancellation and invalid input. The replacement icon appeared in both Grid and List. Resetting one asset preserved the other. |
| Storage identity | Existing ID ranges were seeded for two games each on Newton, Letcool, BB10 and WQX. All eight RecyclerView IDs were distinct. Resolving a pending artwork request failed when the selected volume disappeared or another registered root exposed the same packages and IDs. These mount changes were simulated in isolated directories. |
| Mophun lifecycle | Boulder Dash presented at least 20 frames with custom artwork before the library was reopened. Duplicate import of its original MPN into an isolated library preserved both overrides and reapplied their catalog paths. |
| Backup | The Java, Mophun and managed Letcool archive tests verified restored user artwork bytes. The Mophun backup also retained game data and the icon and cover catalog paths. The Letcool backup retained the generated preview alongside both overrides. |
| Existing library | All 8,019 inventoried files remained present and 11 sampled save hashes matched. The temporary instrumentation package was uninstalled and the test edits on the real cards were reset. |

31 Android checks passed: 28 importer, recovery, identity and artwork tests, plus one rendered picker scenario for each of the three games. The other games on the reporter’s device and physical SD card removal were outside this run.
