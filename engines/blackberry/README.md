# Classic BlackBerry COD tools

The local inspection tool reads raw COD modules, sibling bundles with a ZIP envelope and ZIPs containing loose CODs. It uses the module table inside each file to resolve game siblings and list remaining external dependencies. The JSON output includes the RIM bytecode format version, class count, imported classes and entry points. The entry point can be in a system module.

Run `python3 engines/blackberry/inspect_cod.py game.cod`, or pass several loose COD files together. Use `--pack new.zip` to create a ZIP of the original modules. Repeated identical modules are deduplicated and conflicting definitions produce an error. Check the external dependencies before using a reconstructed package.

For an archive missing its central directory, `--recover` can recover complete stored or deflated COD entries with local lengths and matching CRCs. Recovery stops when it reaches a partial record or an entry whose length depends on a data descriptor. The command reports the interruption on stderr.

The binary layout was checked against bb-tools. The identifier token table is adapted from that project's bb-cod crate under the included MIT license. No game or system module is included. The inspector runs on the development host. The standalone interpreter has also run on Android ARM64. [Upstream source revision](https://github.com/waltermin/bb-tools/tree/b2b1194996cf5c7b4569040fafbdc3713814e5c3/crates/bb-cod) · [Device and package checks](../../docs/checks/2026-11-29-blackberry.md)

## Running a MIDlet

Use Python 3.11 or later with Pillow and SQLite 3.35 or later. The interpreter follows compiled RIM method calls across sibling modules and resolves the MIDlet from its packaged manifest. Supply the screen dimensions for the target edition. To capture the language menu from Arkanoid DX after one Down press:

```sh
python3 engines/blackberry/run_cod.py game.cod --width 352 --height 416 \
  --key 120 -2 --presentation 125 --frame menu.png
```

Omit `--key` to capture the untouched menu. The default capture starts at the first nonblack presentation. Use `--data records.sqlite` to retain per-suite RMS records between runs. The tool stops at an unsupported instruction or platform method and reports the guest call site. It currently exercises startup, painting and menu input for this edition. Games run inside a development process with a framebuffer. The Android app does not yet expose a COD library.
