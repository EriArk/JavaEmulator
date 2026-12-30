# Tapwave Zodiac controller defaults, 30 December 2026

Local work for [#85](https://github.com/EriArk/JavaEmulator/issues/85),
[#190](https://github.com/EriArk/JavaEmulator/issues/190) and
[#194](https://github.com/EriArk/JavaEmulator/issues/194).

## Before the first launch

The library [controller editor](../../app/src/main/java/ru/playsoftware/j2meloader/input/ControllerMapperView.java)
copies the resolved table when the player changes a single binding.
Previously [ZodiacActivity](../../engines/zodiac/host/io/github/eriark/abyssme/palm/ZodiacActivity.java)
filled the special bindings only at startup and only on a null table.
Editing A before playing could silently change Start into B.

The [shared resolver](../../app/src/main/java/ru/playsoftware/j2meloader/input/PlatformControls.java)
now supplies Start → Select (`9`), Select → Fn (`7`), L2 → L (`*`)
and R2 → R (`#`) for Zodiac. The activity leaves stored profiles alone.
An explicit binding or unbound key wins. Existing full tables can contain
both copied defaults and deliberate choices. The app does not rewrite
them. Choosing Native arrows restores the platform defaults.

## Targeted regression

[ZodiacMappingTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/ZodiacMappingTest.java)
covers creating a custom profile with only A changed, returning to Native
arrows, and resolving a sparse saved profile with an unbound trigger.
On Linux, Java 11 compilation under JDK 17 used the application resolver
and profile model, the original `KeyMapper.getDefaultKeyMap` and
`KeyMapper.resolveMappings` methods, a single Native arrows preset,
test substitutes for Android classes, and JUnit 4.13.2. The two checks
failed before the edit. Start was −7 instead of 57 and R2 was 57
instead of 35. Both tests passed after recompiling only the shared resolver.

No actual Android editor screen, button event, profile file round trip,
firmware, runner, physical gamepad or device was exercised.
