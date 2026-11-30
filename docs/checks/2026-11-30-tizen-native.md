# Tizen 2.2 native application launch on Retroid Pocket Classic

The original ScummVM 1.7.0 mobile TPK installed and created a 720 × 1280 OSP window in an isolated ARM guest on the Retroid. The application then faulted during graphics startup. Beneath a Steel Sky did not reach gameplay. This test exercised Tizen's own installer and launcher over USB. It did not update AbyssME or import a game into its library.

## Inputs

| Input | Identification |
| --- | --- |
| [ScummVM 1.7.0 Tizen release](https://downloads.scummvm.org/frs/scummvm/1.7.0/scummvm-1.7.0-tizen.tpk) | SHA-256 `d1a1b40e28061200a95fa46beb7dbffde8b8f8ba13b5d78fd4d0084a3156f947`. Legacy OSP package `D5yaN4Z9ix`, ARMv7 / VFPv3, API 2.2. |
| [Beneath a Steel Sky, freeware floppy version 1.3](https://downloads.scummvm.org/frs/extras/Beneath%20a%20Steel%20Sky/BASS-Floppy-1.3.zip) | SHA-256 `d0bac1bd61747a67e885fa44b78c78887bf2b15d3dfa2790c483fad651078818`. Both `sky.dsk` and `sky.dnr` were supplied to the guest. |
| [Tizen RD-PQ 2.2 image](https://download.tizen.org/archive/releases/2.2/latest/images/RD-PQ/) | Build 20130719.3, archive MD5 `c925be7fdc78a08945f1e4920d978f9c`. The three images and installed packages remained private test inputs. |

Run `python3 engines/tizen/inspect_tpk.py scummvm-1.7.0-tizen.tpk` on a host with GNU readelf. The legacy manifest points to `bin/ScummVM.exe`, a 32-bit ARM ELF using `/lib/ld-linux.so.3` and the OSP application, UI and multimedia libraries. The tool also recognizes the newer namespaced manifest and reports the profile, declared programs, ELF machine, interpreter and libraries. The signature list records archive entries only. The ARM and i386 builds of [Good Eye](https://github.com/hackqiang/good-eye) both identify as wearable. Samsung's [mobile Puzzle sample](https://download.tizen.org/sdk/samples/online/Native/MN_puzzle/) identifies as mobile but contains source and a manifest template without a compiled program.

## Guest setup and observations

1. Use disposable writable copies of the RD-PQ images under QEMU ARM `virt`, Cortex-A15, 512 MiB, with the private Linux phone kernel and BusyBox initramfs. Attach `platform.img`, `data.img` and `ums.img` in that order as virtio disks. Mount them at `/`, `/opt` and `/opt/usr`. Bind `/opt/var` to `/var` and supply proc, sysfs, devtmpfs and writable `/run` and `/tmp`. Keep the stock applications visible under `/opt/usr/apps`. The on-device probe ran offline with audio disabled.
2. Start a 720 × 1280, depth-24 Xvfb display on `:0` (Debian Wheezy armel in this test), the system D-Bus, Tizen security-server and vconf initialization. Start the stock OSP services with `/etc/rc.d/init.d/boot-osp.sh start`. Set up a session bus at `/run/user/5000/dbus/user_bus_socket` and set `DISPLAY`, `XDG_RUNTIME_DIR` and `DBUS_SESSION_BUS_ADDRESS` for the launch services. Start `/usr/bin/amd` and the preload daemon using the command from `launchpad-preload@.service`.
3. Run `/usr/bin/osp-installer -i /tmp/scummvm.tpk`. The current guest date produced certificate chain error 33. Repeating on a disposable guest dated 2014-08-01 UTC gave `Success(0)` for the same signed file. The installer registered `D5yaN4Z9ix.ScummVM` and generated `/opt/apps/D5yaN4Z9ix/bin/ScummVM`.
4. Place the Sky files in the app's data directory. Run `launch_app D5yaN4Z9ix.ScummVM`. To capture startup, trace the preload daemon with `strace -f` before launch and query `xwininfo -root -tree`. The application ran as user `app`, accessed its configuration and created an OSP window. The launcher's success message preceded the application fault.

Selected device observations:

```text
... successfully launched
713 app      /opt/apps/D5yaN4Z9ix/bin/ScummVM
0xe00002 "OSP_ScummVM": ("" "ScummVM")  720x1280+0+0  +0+0

open("/usr/lib/driver/libGLESv1_CM.so", O_RDONLY) = -1 ENOENT
open("/usr/lib/libGLESv1_CM.so", O_RDONLY ...)
--- SIGSEGV (Segmentation fault) @ 0 (0) ---
```

The RD-PQ fallback library cannot draw this game. Inspection of its ARM code showed that `glDrawArrays` returns immediately and `glGetString` always returns null. The trace narrows the fault to graphics startup without identifying the exact faulting instruction. The Tizen backend passes an OSP form to `eglCreateWindowSurface`. A software GLES 1.x renderer also needs a compatible path from that form to the guest display. The first acceptance check for such a renderer is a visible Sky scene responding to input. Audio, controls, FPS and save restoration remain unverified for native TPKs. [ScummVM's Tizen graphics backend](https://github.com/scummvm/scummvm/blob/v1.7.0/backends/platform/tizen/graphics.cpp) · [Platform issue #76](https://github.com/EriArk/JavaEmulator/issues/76)
