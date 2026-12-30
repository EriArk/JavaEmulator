# Joint ARM64 webOS assets, 30 December 2026

Local Linux check for #161 on main at `a803c33b8b83` with the changes
below. The [webOS player](../../engines/webos/host/io/github/eriark/abyssme/webos/WebOsGameActivity.java#L35)
opens `webos/mojo.js` for requests to `/usr/palm/frameworks/mojo/mojo.js`.
The [joint stage](2026-12-30-joint-stage.md) supplied only `webos/enyo/`
under `build/webos/assets/`. I checked that directory in the existing
stage identified by `build/continuation-1229/stage-joint-path`.
The [Mojo adapter](../../engines/webos/bridge/src/main/assets/webos/mojo.js)
and [Palm Pre image credit](../../engines/webos/bridge/src/main/assets/licenses/webos-art.txt)
come directly from the bridge in Git. The [bridge recipe](../../engines/webos/bridge/build.gradle)
also excludes the desktop applet `webOSconnect_1_3.jar`.

Before the change, the [public comparator](../../tools/remote-build/verify_platform.py#L63)
matched the one staged Enyo script in three generated ZIP cases. The
Android inspector with simulated tool output accepted all three, including
one without either bridge file, one with stale Mojo and one with the
excluded applet name. The applet entry used a single fixture byte from
[the mapping test](../../tools/remote-build/test_verify_platform.py).
These cases isolate those two checks. No real package failure was observed.

The [joint inspector](../../tools/remote-build/joint_apk.py) checks both files
in the same debug APK used by the Android tools. It calls `check_webos` directly.
It requires exactly one nonempty byte match per bridge file and rejects
the applet by its exact filename under `assets/webos/`. The standalone
option can check these assets in an unsigned ZIP as well. The joint build
remains debug only. Enyo contents and framework notices still rely on the
existing staged comparison. No public selection, input pin or recipe changed.

## Reproduction and limits

Run from the repository root with the local short job guard.

```sh
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" python3 -B tools/remote-build/test_joint_apk.py -v
python3 -B "$d/gentle.py" python3 -B tools/remote-build/test_joint_driver.py Driver.test_receipt_and_commands -v
```

All ten [inspector tests](../../tools/remote-build/test_joint_apk.py) and the
single receipt test passed. The ZIP fixtures accepted both files alongside
Enyo and an unrelated notice. They rejected missing, empty, same-size
changed and duplicate copies of either file, plus two applet locations.
The receipt test stubs the Android tools and uses simulated Gradle counts.
It checks the actual two tracked asset files inside a generated ZIP in the
same process as the report code. The combined test run passed 11 of 11.

The separate `--check-webos` command also passed on the previously staged
`build/test-runs/20261226-181546-4tdh_2r8/artifacts/AbyssME-1.0.0-rc.11.apk`.
That file contains one exact copy of each bridge asset and no excluded
applet under the webOS prefix. Local logs are in
`build/continuation-1229/logs/joint-webos` and `joint-rc-webos`.

| Tracked input | SHA-256 |
| --- | --- |
| Mojo | `c772d089fde2c0603c374b1b26d8e62dd51ee8b9f4d79a5a0a8b8cb8a996f022` |
| Art notice | `71e23705bc28e1b5bdac601cd0f6191073ce5df7fff273c2bf6c45c2f917113c` |

No APK build, Android tool run, signature verification, complete stage,
server, device, runtime or live release check. The RC 11 comparison covers
only these two bridge files and the named exclusion. It does not establish
a pass on a joint APK.
