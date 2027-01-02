# Shared and per-game touch switches, 2 January 2027

Local change for [#194](https://github.com/EriArk/JavaEmulator/issues/194).
The original deck test kept a second finger on screen. Lifting the last
finger also passes through a gesture handler, which cancelled every
pressed key at the end of one tap and again at the start of the next.

[IphoneTouchToggleTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/IphoneTouchToggleTest.java)
round-trips a GP32 layout, assigns it as the default and opens an iPhone
OS profile. Right survives the mapping. The GP32 Select extra does not.
One case keeps Right and taps Touch. The other overrides the switch with
Touch for that game and taps Right. The shared copy remains unchanged.

On the host JVM before the change the first tap produced press and
release for both codes. With the change both cases kept just the press,
survived another button tap and released on the second switch tap.
Cancellation, a missing up followed by a new press, a full reset, a
layout change and disabling the deck cleared held input. The tests ran
against the input methods with Android event, drawing and scheduling
substitutes. Legacy keypad painting was outside the harness.

A third host case exercised the Symbian view's touch methods with a
simulated surface and real SymbianTouch and SymbianInput. A controller
zone stayed active across a screen tap and its cancellation. A pad and
a switch holding Right produced one guest press and released it only
when both let go. A cancelled touch released the next switch hold.

The three cases passed in the local harness. No device, Android runtime,
physical controller, game or published APK was checked for this change.
