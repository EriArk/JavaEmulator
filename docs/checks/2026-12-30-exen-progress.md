# Earlier ExEn progress on portable cards, 30 December 2026

Local Linux checks for [#60](https://github.com/EriArk/JavaEmulator/issues/60)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). The optional
player shares an installed game ID with Handyplay. Its own EEPROM and save
state are still under `exen/data/<id>/portable/`.

## First launch and recovery

[Session](../../engines/exen/portable/session.cpp) opens its existing EEP1
file first. Invalid portable progress still fails instead of falling back to a
different file. With no such file, a regular, plain, 2,048-byte `eeprom.dat`
on this card may seed the new image. The VM checks the table boundaries
and requires an existing record large enough for the current application
ID. A matching ID is the handset's notion of compatibility. It cannot
identify two game revisions that reuse that ID.

The original remains in place. A truncated file, symlink, unfamiliar
encoding or another title's record stays separate. The normal optional
system seed or blank image then applies. No attempt is made to read older
slot contents. Use Handyplay with the original files to load such a slot.

## Storage check

Compiled the current session and [storage probe](../../tools/exen-probe/test-storage.cpp)
with the matching portable interpreter objects, including the
[offline services](2026-12-30-exen-compat.md), on Linux with C++20, warnings
as errors and zlib. The local user-supplied V2 simulator was read as data.
No game files or saves are included. The storage step in
[check.sh](../../tools/exen-probe/check.sh) invokes the probe with a fresh
directory and the local simulator path.

The generated matching card opened at 42, advanced to 53 and reopened at 53.
The original plain image and slot were unchanged. An interrupted first write
allowed a retry. A changed application ID, a symlink, short files, a damaged
portable save and a different game edition exercised rejection or isolation.
The LCD and previous storage assertions also passed. The matching plain
image was derived from the probe's own data. This does not demonstrate
conversion of an actual Handyplay slot or all historical saves.

No Android APK, physical input, UI rendering, device update or release test.

## Earlier save guidance in the portable player

After startup the host distinguishes copied progress from a separate
older history. When only the earlier state slot exists, it explains which
player can read it. The older slot stays intact. The portable player uses
its own slot. This is an English launch notice in the experimental host.

I linked the updated [JNI bridge](../../engines/exen/portable/jni/bridge.cpp)
on Linux against the same interpreter objects. The library exported all
11 expected JNI methods. Java 11 bytecode built with the regular player
selected still references `abyssexen` and `slot.exnstate`. The portable
binding passed [JniProbe progress](../../tools/exen-probe/JniProbe.java)
with `-Xcheck:jni`, the owner's Crazy Cobra file and local V2 simulator
data. The five generated directories contained no history, an earlier slot,
a matching plain EEPROM, both earlier files or a truncated EEPROM. I
checked guidance, a separate checkpoint, cold reopen and preservation of
the originals. No real earlier slot was converted. Android toast display
and the separate Handyplay library were not exercised.
