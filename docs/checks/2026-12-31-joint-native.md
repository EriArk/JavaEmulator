# ARM64 integration checks, 31 December 2026

The [joint preview](2026-12-30-joint-preview.md) run at `19a7972c`
passed Zaurus and Didj before the Samsung bada build stopped. The locked
Boost container hash header used a legacy C++ API hidden by Android libc++.
The Android OSP build now enables the same compatibility definition as
the Symbian build before configuring Dynarmic. The pinned inputs are unchanged.

Targeted offline Android builds used the pinned builder, NDK 28.2.13676358
and [portable kit](2026-12-30-joint-stage.md#reviewed-input-set) with one
CPU and a 4 GiB memory limit. The OSP library passed its notice check,
six JNI exports, dependency check and 16 KiB minimum load alignment.
Pocket PC passed the WinCE ELF checks with 12 methods.

Gizmondo initially failed the final ELF check with ten extra Pocket PC
presentation exports in a separate Rust module. The
[workspace preparer](../../engines/wince-portable/workspace.py) now
filters every JNI source module and checks the complete signature set.
The [preflight](../../tools/wince-probe/preflight.py) examines the same
modules. The final ELF allowlist remains unchanged.

For the incremental rebuild the verified source tree was restored again.
Only the generated JNI graphics module differed. Reused compiled Cargo
dependencies and relinked the final library. The ELF passed with exactly
ten Gizmondo JNI methods. The pinned font notice, font advances and credits
passed. Three [targeted packaging tests](../../tools/test_portable_cores.py)
passed, including rejection of a duplicate export in a secondary file.

Private records include `20261230-235402-3i0n620s` and the native logs
listed in the maintainer's joint build notes. This is component evidence.
It does not establish an integrated build, public redistribution approval
or a physical game session.
