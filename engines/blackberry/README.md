# Classic BlackBerry COD inspection

The local inspection tool reads raw COD modules, sibling bundles with a ZIP envelope and ZIPs containing loose CODs. It uses the module table inside each file to resolve game siblings and list remaining external dependencies. The JSON output includes the RIM bytecode format version, class count, imported classes and entry points. The entry point can be in a system module.

Run `python3 engines/blackberry/inspect_cod.py game.cod`, or pass several loose COD files together. Use `--pack new.zip` to create a ZIP of the original modules. Repeated identical modules are deduplicated and conflicting definitions produce an error. Check the external dependencies before using a reconstructed package.

For an archive missing its central directory, `--recover` can recover complete stored or deflated COD entries with local lengths and matching CRCs. Recovery stops when it reaches a partial record or an entry whose length depends on a data descriptor. The command reports the interruption on stderr.

The binary layout was checked against bb-tools. The identifier token table is adapted from that project's bb-cod crate under the included MIT license. No game or system module is included. The inspector runs on the development host. Android execution of RIM bytecode remains under development. [Upstream source revision](https://github.com/waltermin/bb-tools/tree/b2b1194996cf5c7b4569040fafbdc3713814e5c3/crates/bb-cod) · [Device and package checks](../../docs/checks/2026-11-29-blackberry.md)
