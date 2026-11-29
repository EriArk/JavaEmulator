# Siemens / BenQ-Siemens firmware

The private ARM64 variant runs the PMB887x QEMU fork in a child process. A Unix-domain display socket carries LCD rectangles, handset key events and PCM. The Android activity uses the shared handheld picture settings, touch layouts, controller mapping and FPS counter. The platform opens a phone image. Games installed in its firmware are available from the handset's own Games menu.

Import a V_Klay-format Siemens or BenQ-Siemens fullflash as a BIN, or a ZIP with one fullflash and any matching files named `<image>.cfi-otp0`, `<image>.cfi-otp1` and `<image>.cfi-efa`. The importer reads the handset model from the flash. A session copies the original into the phone's private writable game data on first launch. Further launches reuse that copy. Supply matching OTP regions for a phone which needs its original identity. Images already prepared for the upstream virtual phone can use the emulator's reference profile. Firmware recalculation and LG image detection are outside the current host.

## Private build

On the build server, build the image from `engines/pmb887x/native/Dockerfile`. Run `sh /src/engines/pmb887x/native/build.sh` in that image with the source checkout mounted read-only at `/src` and a dedicated writable build cache at `/work`. Use the server's shared build lock, memory checks and resource limits. The script checks the upstream source archives, cross-compiles the executable, resolves its ARM64 library dependencies and stages the board files and notices. Copy the contents of `/work/stage` into the Android checkout's ignored `build/pmb887x/` directory and enable `-Ppmb887xProbe=true` on the existing private ARM64 debug build. No handset game or fullflash is a build input.

The staged QEMU executable includes its upstream boot ROM and DSP tables. Their distribution terms still need review before any public binary release. The adapter source and device results can be reviewed independently. [Source and component review](../../docs/checks/2026-11-29-siemens.md)
