# GVM / GNEX

The ARM64 build runs compiled Korean phone games inside AbyssME using Reunion and a user-installed Kingston K-PEX 100 v2.12 interpreter. The game library, artwork capture, play counter, touch controls and controller profiles use the shared handheld UI.

1. Run `python3 engines/gnex/prepare.py` with esbuild 0.25.12 on PATH (or set `ESBUILD` to that executable). The release supplement also contains the prepared assets. The script stages pinned JS, WebAssembly, notices and display profiles and checks the upstream Git blob hashes.
2. Use the public ARM64 build or include `-PgnexProbe=true` in a combined debug build. Use an up-to-date Android System WebView with WebAssembly BigInt integration.
3. In the platform grid, select **GVM / GNEX** and **Install system files** to import the K-PEX 100 v2.12 firmware. Its SHA-256 is `743d0b9a377dc6a3f0a80b7816cee575ad2f8249643876367c4bfaac54ddd19a`. The optional Swerve module for v36 is installed separately. A v36 3D game still needs a device test.
4. Use **Add games** to select compiled SGS files or a ZIP containing several SGS games. A Mobile C project with a GNX extension needs its compiled SGS output. Game data is saved under the library's `gnex/data` directory and included in the library backup.

To build the small save diagnostic, run `python3 engines/gnex/tests/make_nv_probe.py /tmp/nv-check.sgs`. On startup it reads and writes one word of user NV storage. A key event sets the word to 42. The persisted value can be checked after closing and reopening the app.

The emulator runs in a dedicated Reunion module worker. The presentation code receives pixel buffers and media files over the message channel. Audio decoding stays in the presentation context. Game files, Kingston firmware and the optional Swerve module are imported by the player.

[Reunion source at the staged revision](https://github.com/ALEXGREENCH/KPEX100-Reunion/tree/fa0e366ddbd57c60e2875f4967e7195febabffcd) · [Retroid verification](../../docs/checks/2026-11-29-gnex.md)
