# Classic BlackBerry COD tools

The local inspection tool reads raw COD modules, sibling bundles with a ZIP envelope and ZIPs containing loose CODs. It uses the module table inside each file to resolve game siblings and list remaining external dependencies. The JSON output includes the RIM bytecode format version, class count, imported classes and entry points. The entry point can be in a system module.

Run `python3 engines/blackberry/inspect_cod.py game.cod`, or pass several loose COD files together. Use `--pack new.zip` to create a ZIP of the original modules. Repeated identical modules are deduplicated and conflicting definitions produce an error. Check the external dependencies before using a reconstructed package.

For an archive missing its central directory, `--recover` can recover complete stored or deflated COD entries with local lengths and matching CRCs. Recovery stops when it reaches a partial record or an entry whose length depends on a data descriptor. The command reports the interruption on stderr.

The binary layout was checked against bb-tools. The identifier token table is adapted from that project's bb-cod crate under the included MIT license. No game or system module is included. The inspector runs on the development host. The same interpreter powers the optional Android ARM64 shelf. [Upstream source revision](https://github.com/waltermin/bb-tools/tree/b2b1194996cf5c7b4569040fafbdc3713814e5c3/crates/bb-cod) · [Device and package checks](../../docs/checks/2026-11-29-blackberry.md)

## Running a MIDlet

Use Python 3.11 or later with Pillow and SQLite 3.35 or later. The interpreter follows compiled RIM method calls across sibling modules and resolves the MIDlet from its packaged manifest. Supply the screen dimensions for the target edition. To capture the language menu from Arkanoid DX after one Down press:

```sh
python3 engines/blackberry/run_cod.py game.cod --width 352 --height 416 \
  --key 120 -2 --presentation 125 --frame menu.png
```

Omit `--key` to capture the untouched menu. The default capture starts at the first nonblack presentation. Use `--data records.sqlite` to retain per-suite RMS records between runs. The tool stops at an unsupported instruction or platform method and reports the guest call site.

## Android library

Enable the private shelf with `-PblackberryProbe=true` in the ARM64 debug build. Gradle stages the interpreter, CPython 3.12, Pillow and the device sticker. The installed app runs games offline. In **BlackBerry OS**, add a COD, a ZIP-wrapped COD or a ZIP of sibling modules for one game. Loose siblings can be imported into the same card. The importer uses the suite name and version; repeated imports preserve game records and settings. A MIDlet needs its game modules and no system ROM. Ordinary MIDP JARs use the Java ME library.

The shared game menu offers display and controller profiles, touch zones, Show FPS and a BlackBerry keyboard. The game supplies the framebuffer, icon and media. Java MMAPI plays sampled audio and MIDI. RMS data lives under `blackberry/data/<suite-id>` and travels with the card in a library backup. This host implements the guest APIs exercised by compatible MIDlets. Native RIM UI services and full handset compatibility are still incomplete. [Tested games and limits](../../docs/checks/2026-11-29-blackberry.md)

The importer also accepts sibling bundles whose directory offsets still point into a larger parent ZIP when all local module names, sizes and CRCs agree with the directory. A COD with its own declared main method can now enter the original application code. Games that create a native RIM UiApplication still require an implementation of that UI framework.

The ARM64 runtime can render JSR-239 fixed-function OpenGL ES games through EGL. It retains the game’s original texture coordinates and expands ATI/ATC textures when the device lacks the matching driver extension. For the OS7 RAR distribution, the importer uses the archive decoder staged under `build/bada/jni`; an equivalent ZIP containing all original COD siblings also works. [Need for Speed SHIFT checks](../../docs/checks/2026-12-04-shift-palm.md)

## RAR import in the Android bridge

Classic BlackBerry and the Marmalade player share the ARM64 archive helper.
The OSP-only player contributes a different native library. When Marmalade is
absent the BlackBerry bridge selects only `arm64-v8a/libabyssbadarar.so`
from `build/bada/jni`. The public platform target requires this file. A local
COD-only probe can run without RAR if the helper is absent.

With the helper staged, include BREW or stage `libarchive-COPYING`,
`unarr-AUTHORS` and `unarr-COPYING` together under
`build/brew/assets/licenses/brew` or `build/bada/assets/licenses/bada`.
See [source selection and host checks](../../docs/checks/2026-12-30-blackberry-rar.md).
