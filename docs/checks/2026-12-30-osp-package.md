# Checking the Samsung bada OSP Java bridge, 30 December 2026

Local development for #75 and #161. The [two-contact change](2026-12-30-osp-routing.md)
added a contact ID and replaced `touch(III)V` with `finger(IIII)V`.
Checking only the exports in `libabyssbada_osp.so` could leave the
standalone debug APK with a stale Java class. The short JNI names do
not identify parameter types.

[The checker](../../tools/portable_cores.py) now selects the OSP player
when that library is staged. It requires one definition each of
`BadaLibrary`, `BadaActivity`, `OspActivity`, `OspArchive`, `OspCore`
and `OspPlayer`, even across multiple DEX files. The
[DEX reader](../../tools/portable_dex.py) follows `class_data_item`,
the direct and virtual method lists, method IDs and prototype/type
tables per the [Android DEX format](https://source.android.com/docs/core/runtime/dex-format).
The six declared native methods must be static, direct, belong to
`OspCore` and match its parameter and return types. A reference from a
different class cannot supply a missing method.

## Results

- Before this change, the package test accepted 13 bad combinations,
  including a missing host definition, a reference without a declaration
  and old or incorrect input signatures. The same 13 now fail. Four
  additional cases check an extra argument, return type, virtual list
  and duplicate name. Five malformed metadata cases fail cleanly.
- The valid multidex fixture and affected provider, selection and
  artwork checks passed. The mixed private package keeps its separate
  policy. These tests use fixture archives.
- On Linux I also converted the real Java bridge from `b3cbcca4` and
  the current one from `a64c7e3b` with the same D8, one class per run.
  Both inventories contain exactly `bada/OspCore`. Enabling the
  declaration check accepts the current class and rejects the old one.
  DEX SHA-256 values start with `8b5f4fc6e407` and `2ed98069e6a9`
  respectively. No full app link or new ELF was needed.

For the focused fixture checks from the repository root run

```sh
PYTHONPATH=tools python3 -B -m unittest \
  test_portable_cores.PortablePackaging.test_osp_package_requires_the_current_finger_declaration \
  test_portable_cores.PortablePackaging.test_osp_rejects_invalid_class_data_and_prototype_offsets
```

The local comparison and transcripts are under
`build/continuation-1229/osp-package/` (`d8.sh`, `d8.log`, `before.log`,
`after.log` and `declarations.log`). The comparison reused the
source-checked current class from the routing test and compiled the
earlier source separately. D8 ran with `--thread-count 1 --min-api 29`.

Scope is the existing unminified standalone debug workflow, standard
little-endian DEX versions already supported. This does not validate
general bytecode, prove the native function bodies, authorize distribution,
or establish that the next ARM64 APK starts on Android. Rebuild both halves
together and check the actual archive before any device trial.
