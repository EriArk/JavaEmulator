# PewPew / Lite

Shelf 45 runs Python games that use the PewPew display and button API. Open a
single script or a ZIP containing one game, its imports and assets. A CircuitPython
`code.py` entry point can share an archive with helper modules. The library
uses the existing Python package identity, game artwork, launch count and
backup paths. Guest file writes are stored under `pewpew/data/<game-id>`.

The default Lite matrix has 64 bicolor LEDs. Colors 1, 2 and 3 light the green,
red and combined channels. Choose **Display → Performance & advanced → LED
matrix** in a running game for the red intensity levels of the standalone
PewPew 10. Both models have a directional pad and O and X buttons. The shared
HUD counts matrix presentations. The original hardware has no built-in speaker.

The optional debug host uses the [shared MicroPython WebAssembly build](../thumby/color/README.md).
Prepare its runtime, then assemble with `-PthumbyColorProbe=true -PpewpewProbe=true`.
No user firmware is required. The board adapter implements the Python game API.
Native firmware images, low-level Feather peripherals and CircuitPython extensions
have separate compatibility requirements.

The Pix implementation, font and button constants come from Radomir
Dopieralski's [Lite library](https://github.com/pypewpew/pew-pewpewlite-4.x/tree/01bbe45d8fbee90458a43e40f135e714a527caee).
The adaptation and the original board illustration carry CC BY-SA 4.0 notices
in the assets. Games used for device checks are installed separately.
