# Signed offline reading files

These are generated downloads for installed clients. This directory is outside
the Android asset tree. Edit the platform histories, manuscripts, translations
and source ledgers in the [editorial workflow](../../editorial/README.md).
Rebuild with `python3 -B tools/archive/museum_edition.py --complete --readings archive/packages/readings`.
The canonical bytes must match the packaged material index. A change in the
shared edition also changes the embedded edition identifier.

When preparing a catalogue, commit the public JSON payloads first. Pin each
raw URL to that immutable commit, retrieve and verify its length and SHA-256,
then sign the new catalogue through the [archive procedure](../README.md).
Publication is a separate maintainer operation. Previously signed downloads
remain available under their own commit. No artwork or game installers are
included here.
