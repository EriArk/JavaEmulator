# RP2040 emulator guest boot ROM

The separate 16 KiB guest ROM boots validated game flash and provides the RP2040 SDK ROM lookup, flash, multicore and software floating-point services. USB mass-storage boot is unavailable. Thumby’s MicroPython firmware supplies its own USB serial stack. Imported boot ROMs take precedence on each platform.

The boot, memory, bit and flash routines come from the [RP2040 bootrom](https://github.com/raspberrypi/pico-bootrom-rp2040/tree/ef22cd8ede5bc007f81d7f2416b48db90f313434) and its pinned BSD-3-Clause SDK headers. The two device-licensed math assembly files are excluded. The separately downloaded [Qfplib-M0-full 20240105](https://www.quinapalus.com/qfplib-m0-full.html) supplies software implementations under GPL-2.0-only. The guest is distributed under GPL-2.0-only. Its complete corresponding source and notices accompany the binary in the APK under assets/rp2040/guest-source.zip.

To stage the guest for an Android build, use GNU Arm Embedded GCC with newlib headers, GNU binutils, Bash and Python 3. Download the author's qfplib-m0-full-20240105.tar.gz (SHA-256 3f8201d0f8d40392be4290ddc1a4d4ff5394db8c2003654c2254e8519d0ab4d2) and unpack it. Check out the bootrom revision linked above and initialize its pico_sdk submodule. Run from the repository root:

    python3 engines/rp2040-boot/stage.py /path/to/bootrom /path/to/qfplib-m0-full-20240105 build/rp2040-boot/assets

To rebuild directly from the source archive, extract it and run `bash build.sh . out`. The result is out/rp2040.rom. For Thumby, run `bash build.sh . out-thumby thumby` to select the JS board’s flash-write and sector-erase services. Only the original Thumby and PicoSystem hosts use this guest.
