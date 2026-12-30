# Combined tester inventory, 30 December 2026

The [tester packager](../../tools/remote-build/package-tester.sh) checks
the private application ID and runs [the inventory check](../../tools/remote-build/verify_tester.py)
before signing. It reads the static booleans from the app's BuildConfig
in the unminified DEX files. The current launcher predicate must produce
the same set of IDs as the [combined gates](../catalogue/tester.properties).
Each reflective installer needs exactly one class definition across the
DEX files. The [Symbian check](2026-12-30-symbian-runtime.md) is separate.

On the Retroid Pocket Classic, the installed tester was RC 7 (350).
Read only the installed base APK. Its package ID and signing certificate
matched the tester packager. Its gates evaluated to 90 IDs including
Siemens / BenQ-Siemens (61), with 81 distinct reflective installers and
all 48 Symbian files. This checks an existing APK against the current
launcher model. It does not exercise gameplay or establish the presence
of every native dependency. No installation or device data was changed.
Private evidence is in run `20261230-235502-hqx_soom`.

Four [selection checks](../../tools/remote-build/test_tester.py) passed,
including the rejected 89-ID selection without Siemens, missing and
duplicate installers and invalid configuration counts. Four existing
DEX tests also passed. No signing key was used. The expected tester
keystore was absent from the configured workstation location and the
two dedicated server build caches checked before debug signing. No
replacement signer is authorized for an in-place tester update.

The [RC 11 distribution report](2026-12-20-rc11.md) records the later
private build 354 with tester feed 21. The current Nextcloud files
were not accessed. The public and private signers are separate.
