# Sharp Zaurus SL-C3000

The optional ARM64 debug module runs the SL-C3000 using [Frond v0.21.0](https://github.com/roge-rm/frond/tree/v0.21.0), commit `9aa862dc8c48d24b7de183b258a1b8086b96e397`. Each Qtopia game has its own NAND changes, disk and resume point. One pair of user-provided system files supplies the factory NAND and original contents of HDD1 for the library. The factory seed must include `.sys/hdlist1.dat` and `.sys/hdimage2.tgz`.

Set `FROND_SOURCE` to the tagged checkout, `FROND_APK` to the official 0.21.0 Android APK, and `ANDROID_NDK_HOME` to the Linux NDK. Run `bash engines/zaurus/build-native.sh` on the build host with patchelf and unzip. The script checks the APK digest, builds the process bridge, isolates its library names and collects upstream notices. Enable the shelf with `-PzaurusProbe=true` on the private combined debug build.

The importer recognises a Qtopia launcher in an IPK, reads its title, icon and executable arguments, and stages the application on the guest disk. Guest packages that rely on additional libraries or a different Zaurus Linux distribution may need those dependencies. See the [device checks](../../docs/checks/2026-12-04-zaurus.md).

## Source candidate

The private profile above remains the default (`zaurusCore=frond`). The separate
`-PzaurusProbe=true -PzaurusCore=portable` profile accepts only the interpreter
stage in `build/zaurus-portable`. It uses the [pinned Frond sources](portable/sources.sha256),
an original vector sticker and the existing player import flow. The source
recipe needs neither an upstream APK nor any system image. Palm execution and
virtual networking are disabled. The [host checks and manual server steps](../../docs/checks/2026-12-29-linux-portable.md)
describe the tested disk and checkpoint components and the remaining device checks.
