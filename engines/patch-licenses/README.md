# Upstream licenses accompanying tracked patches

These are byte copies from the same source revisions used by the native
recipes. Keep these texts with the patches even in source-only exports
without the native inputs. They apply to the corresponding upstream
material. They do not change the license of the surrounding project.

| Grant | Upstream and patch files |
| --- | --- |
| [pico-emulator MIT](pico-emulator.txt) | [b83786f8](https://github.com/danish9661/pico-emulator/tree/b83786f856eafee9158300234145747169643dec), [PicoSystem](../picosystem/portable/pico.patch) and [board runtime](../boards/pico.patch) |
| [didjemu MIT](didjemu.txt) | [cbc47ea9](https://github.com/vs-sr-dev/didjemu/tree/cbc47ea9d3e99a0610e1849ef0bd9f85bbf30565), [Android](../didj/native/android.patch) and [standalone player](../didj/portable/sky.patch) |
| [PocketHLE MIT](PocketHLE.txt) | [PocketHLE 25d13039](https://github.com/j92580498-max/PocketHLE/tree/25d13039d8f0ad3755b441215745a53e382edb1b) and [Reborn d243f1da](https://github.com/guizmox/PocketHLE/tree/d243f1da20c5e4b382b2b2cc84af5d832f9b60ba) share this text. See [Pocket PC](../pocketpc/session-clock.patch) and [Gizmondo](../gizmondo/host.patch). |

The [source archive check](../../tools/portable-distribution/review.py)
compares the three texts in the exported tree with the verified inputs.
Binary packaging still requires the corresponding source and full
component credits described in the [license inventory](../../docs/LICENSING.md).
