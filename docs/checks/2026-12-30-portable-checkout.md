# Checkout stability for portable inputs, 30 December 2026

Local follow-up to the [source review](2026-12-30-distribution-review.md)
for [#161](https://github.com/EriArk/JavaEmulator/issues/161). Several
[portable checks](../../tools/portable_cores.py) compare the bytes of notices,
controller artwork and lists. A checkout with automatic conversion could
change a pinned file before the builder even started.

[Repository attributes](../../.gitattributes) keep LF in the selected
notices, metadata and patches. Examples include both cartridge CRC lists,
the Tiger LCD vector image, SAMD21, ExEn and WP7 credits, the GamePark
family's credits, the WinCE lock and registry lists and the portable patch
contexts. Original third-party grants under `engines/patch-licenses` remain
byte-preserving. The BREW CRLF patch rule is separate.

## Local results

Using `3fa91c46` as a baseline, the local helper set `GIT_INDEX_FILE`
to an isolated index, ran `git read-tree`, and checked out the files in
three empty directories with `git checkout-index`. The first used
`core.autocrlf=false`. The second used `true` with the original attributes.
The third used `true` after staging just the new attributes in that index.
All 41 baseline files used LF. **36 differed before the fix and none
differed after it**. Five files were already covered by narrower rules.

A further file, `engines/didj/native/android.patch`, was checked separately
with the filtered Git command below. It also matched. The input log is
`build/continuation-1229/logs/check-eol`. No checkout files or history were
rewritten. The host was Linux. Windows tools and a native Windows working
copy were not tested.

## Quick check

From the Git root, with the intended attributes checked out, run in Bash

```bash
set -eo pipefail
for file in engines/didj/native/android.patch \
            engines/gameking/bridge/src/main/assets/*-cart-crcs.txt \
            engines/gameking/bridge/src/main/res/drawable/sticker_tigerlcd.xml \
            engines/samd21/*.txt engines/*/portable/NOTICE.txt \
            engines/winphone/bridge/src/portable/assets/licenses/wp7-portable.txt \
            engines/exen/portable/notice.txt
do
    git -c core.autocrlf=true cat-file --filters --path="$file" "HEAD:$file" \
        | cmp - <(git cat-file blob "HEAD:$file")
done
```

This compares checkout conversion with the corresponding Git blob.
A content match says nothing about the scope of a license, a clean build,
the contents of a signed APK or device behavior.
