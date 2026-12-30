# Windows Phone physical controls, 30 December 2026

Local Linux host work for #190 and #194. Both WP7 players attach
[Wp7Controls](../../engines/winphone/host/Wp7Controls.java). Native arrows
stores a null override table. The old callback dereferenced it for A.
The callback and controller now share the resolved defaults and overrides.
Only Fire sends a center tap. Zones take priority. An editor save refreshes
the table and resume reloads the game and shared settings. A repeated
key-up releases the contact.

## Verification

`git diff --check -- engines/winphone/host/Wp7Controls.java` passed. The
baseline failed four cases. Fresh A raised a null pointer exception,
a partial shared mapping lost the default key, resume kept an old binding
and a repeated key-up left a contact held. Replacing only the WP7 host in
the same classpath passed all seven cases. The original and corrected
outputs are in the local `build/continuation-controls-1230/host.log`.

The [seven cases](../../tools/wp7-probe/controls/ControlsProbe.java) cover
an empty game with null overrides, a shared partial map, a local unbind
and remap, editor save and reopen, shared changes across pause with the
FPS switch enabled, overlapping buttons and repeated key-up, and a zone
held alongside a center tap.

## Reproduction

Run from the repository root on this workstation. The prepared baseline
is `build/continuation-controls-1230/before`. For a fresh comparison use a
new ignored output directory for `w` and run the preparation block once.

```bash
d=build/continuation-1229
source "$d/environment"
w=build/continuation-controls-1230
probe=tools/wp7-probe/controls
host=engines/winphone/host/Wp7Controls.java
lab=build/continuation-touch/run.eF84tp
main=ru.playsoftware.j2meloader.config.ControlsProbe

# Preparation for a fresh directory only
mkdir -p "$w/before"
git show 26a9a808ec:"$host" > "$w/before/Wp7Controls.java"
python3 -B "$d/gentle.py" python3 -B "$probe/prepare.py" "$w/before" "$lab" "$w/before/Wp7Controls.java"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -cp "$(cat "$w/before/classpath")" -d "$w/before/classes" @"$w/before/sources"

# Reuse the compiled fixtures and replace only the host
cp0=$(cat "$w/before/classpath")
# This baseline command is expected to exit 1 with four failed assertions.
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.io.tmpdir="$PWD/$w/before" -cp "$cp0" "$main" || test "$?" = 1
mkdir -p "$w/after"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -cp "$cp0" -d "$w/after" "$host"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -Djava.io.tmpdir="$PWD/$w/after" -cp "$w/after:$cp0" "$main"
```

[Preparation](../../tools/wp7-probe/controls/prepare.py) extracts the app's
KeyMapper resolver and presets. It compiles the full host, PlatformControls,
ControllerInput, ControllerZones, GuestTouchEvents, ProfileModel and
SharedProfiles against the existing profile lab's ProfilesManager methods,
Gson and JVM stand-ins. Generated files and events only. Android lifecycle,
window, editor, HUD and surface are simulated. No game, Android build,
real rendering, process switch, controller, device or release verification.
