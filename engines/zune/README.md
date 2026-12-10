# Zune HD homebrew

The private Android development module runs the original XNA Game Studio 3.1 assemblies in an embedded WebAssembly worker. It loads a standalone `.ccgame` cabinet or a ZIP with one cabinet, identifies the installed title by the cabinet's SHA-256 and uses the shared library, playtime, game menu, artwork capture and backup. No system image is required. Marketplace ZCP and native OpenZDK programs have different runtimes.

The worker uses the .NET 8 interpreter and the MIT-licensed [Dorado XNA shim and software renderer](https://github.com/project-dorado/dorado-emu/tree/8b1fee63b15e7e22c302bf0db0335b36c0efd4c8). The local patch reads legacy XCab resources as data records, forwards XNA sound effects and tilt, and identifies a landscape game's quarter-turn when it draws its complete rotated render target to the device screen. Games with pre-rotated sprites can use the shared screen rotation setting. Zune touch coordinates are in the original 272 × 480 display space. Controller touch zones use the same inverse display transform as direct touch.

Each game runs in its own worker with an in-memory filesystem. A session-local HTTP listener serves the installed capsule and bundled runtime on the loopback interface under a random path. XNA storage containers are copied to the game's library data directory when changed. These saves are included in an AbyssME backup. A game which draws to memory alone has no save file.

## Build

Use the maintainer build server with .NET SDK 8.0.428, its matching `wasm-tools` workload, Git and rsync. Run `bash engines/zune/build.sh /path/to/zune-build` from the source checkout. It produces the WebAssembly runtime under `build/zune/assets`. Enable `-PzuneProbe=true` on the combined debug build. The Android wrapper uses the system WebView, Web Audio and the shared handheld display. User game files stay outside the checkout.

[Android checks and supported scope](../../docs/checks/2026-12-04-zune.md)


## Compatibility checks

Run `node --test engines/zune/tests/blit.test.mjs` for the pixel compositor. Compile `host/ZuneTouches.java` and `tests/ZuneTouchesTest.java` together with javac and run `io.github.eriark.abyssme.zune.ZuneTouchesTest` for the touch sequence checks. Run `dotnet run --project engines/zune/tests/managed -p:DoradoSource=/absolute/path/to/patched/dorado` for the XNA compatibility checks. [December 10 device results](../../docs/checks/2026-12-10-zune.md)
