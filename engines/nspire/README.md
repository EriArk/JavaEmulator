# TI-Nspire calculator documents

The optional Android ARM64 module runs the Firebird interpreter in a child process. Firebird owns the LCD, keypad, touchpad and USB document service. AbyssME presents 320 × 240 RGB565 frames, stores the calculator per title and routes its standard game menu, input profiles, frame counter and playtime through the shared handheld frontend.

## Import and play

1. Open TI-Nspire in the library. Under **Install system files**, select the matching boot ROM and Firebird NAND image for the calculator. For a blank CX II CAS NAND, also select the TI **.tcc2** update. A NAND with an installed OS and completed initial setup makes a convenient base for other games.
2. Add an ordinary TI-Nspire **.tns** game document, or a ZIP containing it. Original and wrapped copies share one library entry. Select the game to boot its own calculator.
3. For a blank NAND, wait for the guest to request an OS download. Open the game menu, choose **More → Install OS on calculator** and complete the calculator's setup. The runtime sends the game over the emulated USB connection once the document service starts. **More → Send game to My Documents** also starts the transfer. If the calculator has gone to sleep, press **Home** to wake it.
4. At **Document Received**, choose **Open**. To reopen the document later, press **Home → 2 (Browse)**, select **Game** in My Documents and press **Enter**. Use the directional pad for the calculator touchpad and **More → Calculator keyboard** to type letters. Subsequent launches resume the saved calculator session. Each title keeps its own writable flash and document changes.

The verified model is the CX II CAS. Original first-generation native binaries and companion libraries require separate compatibility checks. The stock calculator has no game speaker. No TI system software or games are included in the APK.

## Build

Use a dedicated checkout of [Firebird f75e590](https://github.com/nspire-emus/firebird/tree/f75e590fd43365654ea2bbe6683f15b54e57abfb) including its pinned gif-h submodule. From the project root, run the following in the Android build-server environment with the NDK LLVM bin directory in `tool`. Use a clean checkout when changing host ABIs.

```sh
python3 engines/nspire/frontend/prepare.py "$firebird"
make -C "$firebird/headless" -j2 CC="$tool/aarch64-linux-android29-clang" \
    CXX="$tool/aarch64-linux-android29-clang++" TRANSLATION_ENABLED=FALSE \
    LFLAGS="-static-libstdc++ -Wl,-z,max-page-size=16384"
install -Dm755 "$firebird/headless/firebird-headless" build/nspire/jniLibs/arm64-v8a/libabyssnspire.so
```

Enable `-PnspireProbe=true` for the private combined debug build. The frontend's LCD callback runs on Firebird display events. Android counts delivered complete frames and stops the counter when the session pauses. Firebird saves the writable flash and atomically replaces the resume snapshot on orderly exit. The [CX probe](probe/README.md) also has tools for preparing a first-generation non-CAS flash.
