# Portable MRE Android walkthrough

These test-only sources run the real MRE library, player, controls and JNI
library in a separate, disposable Android application. They do not belong
in production source sets. Use a private test device or container with an
empty application directory. Protect the launcher with the Android DUMP
permission. Keep the player non-exported in its own `:mre` process.
Register `VxpScreen` as an activity lifecycle callback there. Include
the [margin checks](../../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/CounterMargins.java)
on the test classpath. The test shell provides application startup and
private storage. The launcher refuses a non-test application.

Use the three locally authorized editions identified by [the host probe](../test.py).
Open `VxpCard` with string extra `phase=prepare` and stage the VXP files
separately at the reported private external files directory. Confirm all
hashes on both sides. For each clean installation run `phase=install`
once. This enables Show FPS for all three cards and marks LittleDues as a
favourite. Use `phase=<exact filename>` to open a card and `phase=inspect`
to read history, profiles and saved-file digests. Wait until the guest
has exited before inspecting or stopping the isolated application.
Retain one complete threadtime log filtered by application UID per install.

1. On a square screen, install with the phone keypad visible. Open
   `flappybird.vxp`. Save Game Over from More, restart with A and leave
   via the right softkey. Inspect, stop both processes, reopen, press
   virtual 5, pause in flight and load the state. Leave via the dock.
   Open `Calculator.vxp` and enter `7+5=` and `7/5=`, using the pen for
   the operators. Wait for the key highlights to settle. Turn the keypad
   off in Controls and save. Check history, exit, stop the processes
   and reopen Calculator. Inspect once more after exit.
2. With a fresh test directory run `phase=margins` and install with the
   boolean extra `noPad=true`. This hides the virtual keypad for Calculator
   and LittleDues. Open Calculator and inspect the FPS position on a
   square, narrow and wide display. Exit, open `LittleDues.vxp`, pet the
   character, open Items and leave. Inspect and stop the processes.
   Reopen the pet and Items, touch the empty top right cell, return to
   the pet, leave and inspect. Do not use a machine slot for the pet.

Run `python3 -B tools/mre-probe/android/check-cards.py FIRST.log SECOND.log`.
The reader checks the card sequence, positive FPS reports, player process
changes and sampled frames. Visually review the pictures, focus, audio
log and OS process records separately. [Recorded run and limits](../../../docs/checks/2026-12-30-mre-cards.md).
