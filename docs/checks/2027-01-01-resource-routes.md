# System resources by RC 13 launch route, 1 January 2027

Local source check for [#185](https://github.com/EriArk/JavaEmulator/issues/185).
The [audit](../../tools/resource-audit/audit.py) previously put both ARM64
editions on every available base route. The totals matched the
[catalogue](../catalogue/published.json), but the selected players and
their file requirements could differ.

## Selection evidence

The [matrix](2027-01-01-arm64-matrix.md) gives 59 base IDs and 31 shared
IDs. Both RC 13 editions use 58 base routes plus all 31 shared routes,
including OSP on 67. [ExEn](../../engines/exen/host/ExenCore.java) replaces
Handyplay on 73 and still needs the V2 simulator. Only the tester adds
portable PMB887x on 61. ARMv7 retains its two RC 11 routes.

Compared [settings](../../settings.gradle), the [app](../../app/build.gradle),
the [candidate fields](../../engines/handheld/preview.gradle) and the
[engine switches](../../tools/remote-build/container-build.sh) with
`3118bf03` from the [signed RC 13 record](2026-12-31-rc13-candidates.md).
Those four files matched. This audit follows the current source and checks
the reviewed expressions without executing Gradle.

| Edition | IDs | No extra system input | Required | Conditional | Optional | Override | Companion | Fullflash alone |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| RC 13 public ARM64 | 89 | 57 | 23 | 4 | 2 | 2 | 1 | 0 |
| RC 13 ARM64 tester | 90 | 57 | 24 | 4 | 2 | 2 | 1 | 0 |
| RC 11 ARMv7 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |

* [Zodiac](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacLaunch.java)
  omits the ROM argument on the portable path. Both ARM64 rows move one
  ID from conditional to no additional system input. Backup checks still
  cover the old firmware directory.
* [Siemens](../../engines/pmb887x/host/io/github/eriark/abyssme/pmb887x/PmbSession.java)
  requires matching BROM, PROM and DROM at launch. A bare fullflash can
  be imported before its companions. The tester gains one required input
  route and loses the fullflash-only classification.
* The [ledger](../../tools/resource-audit/routes.tsv) retains 32 earlier
  engine choices and four private formats under `debug`. The webOS PDK,
  Game & Watch Ball, Psion SIBO and native Sailfish gates stay off in both
  RC 13 editions. The JSON preserves the original catalogue descriptions
  for reference. Read the route's `editions`, `player` and `entry` together.

## Local checks and limits

All 23 tests passed without skips. The [route tests](../../tools/resource-audit/test_audit.py)
cover missing and duplicate decisions and rejected eight in-memory changes
to the build selectors. The [board checks](../../tools/resource-audit/test_board_assets.py)
passed in the same run.

Recounted the 126 JSON routes independently and checked the exact ID lists,
one selection per shelf and edition, and all displayed counts. The four
conditional IDs are 9, 14, 32 and 80. The audit found 17 shared setup
entries across 90 shelves. Six planned systems remain separate.
Both CLI modes reported the same fingerprint for 228 source inputs,
`62923bce2a85563c057c63d91e13180ea542cb2c982bf73a19737b757c902b12`.

Reproduction from the checkout root:

```sh
python3 -B -m unittest discover -s tools/resource-audit -p 'test_*.py'
python3 -B tools/resource-audit/audit.py --show 18 22 40 47 49 61 65 67 73
python3 -B tools/resource-audit/audit.py --json
```

No APK, live release, signature, firmware, game or redistribution rights
were checked here. On Retroid, verify the selected prompts, Siemens
companion recovery, Zodiac launch without a ROM and ExEn setup with
authorized inputs. Check existing games and saves after an update.
