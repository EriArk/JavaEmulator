# Sailfish OS game packages

Shelf 65 imports RPMs in the private combined ARM64 build. The desktop file supplies the title, icon and launcher. Each game has its own storage, settings, controls and backup entry. Open the original RPM or select it in the Sailfish OS library. The tested games need no Jolla firmware.

**Terminal games.** The guest boots the existing ARMv7 Linux kernel with an ARM hard-float loader and ncurses libraries. It runs the package's terminal command in a Linux virtual console. Fingerterm's desktop launch convention is supported. Android draws the console's character cells and attributes and sends keyboard input back to the guest. The shared FPS counter advances on delivered screen updates. More → Type on handset accepts text, and shared save states capture the whole guest. The writable disk persists the guest home and package changes between sessions.

**Local web games.** Some Sailfish packages use their native launcher solely to display a bundled game page. For a declared initial QML page containing a SilicaWebView with a literal local URL, the importer follows that URL into the original package. AbyssME's packaged web host runs the original assets with a per-game origin, touch, controller mapping, display profiles and local storage. Dynamic QML page bindings, general Qt/Silica applications, GPU games and system services require further backend work. RPM scriptlets are not executed. Android AppSupport is outside this integration.

**Native Qt Quick games.** An optional ARM hard-float overlay runs the original desktop entry in the offline guest. It supplies Debian Qt 5, a software X display, XTest pointer and key input, and a PulseAudio output pipe. A rotated landscape QML scene uses a portrait guest surface and maps taps back into its coordinate system. Games that require Silica, hardware sensors or a GPU may need additional components. [Galaxy Attack HD device checks](../../../docs/checks/2026-12-10-sailfish-qt.md)

## Build the private guest

1. Stage the [Nokia Linux handset runtime](../linuxphones/README.md) for its ARMv7 kernel, modules, BusyBox and QEMU transports.
2. Download the Debian Bookworm packages in [debian.tsv](debian.tsv) from the Debian mirror. Check the recorded SHA-256 hashes and extract each with `dpkg-deb -x` into one sysroot.
3. Compile `terminal.c` on the host for ARM EABI Linux with a static C runtime. The device check used the existing ARMv7 softfp Debian cross sysroot and `-Os -static -s`. The terminal transport is a separate process from the hard-float game.
4. Run `python3 engines/gp2x/sailfish/stage.py <armhf-sysroot> <terminal-executable> build/gp2x/assets/gp2x/sailfish.img`. Use the private combined `gp2xProbe` variant. The disposable CPIO used at boot is decoded inside the Android cache. The terminal package's executable runs inside the offline guest.
5. Review each pinned component's source and notices before binary redistribution. The APK gets the Android decoder from Maven Central. The games are external inputs. [Component notices](../bridge/src/main/assets/licenses/Linux-handsets.txt) · [Device checks](../../../docs/checks/2026-11-30-sailfish.md)

## Stage the optional Qt guest

Extract the Debian packages from [qt-debian.tsv](qt-debian.tsv) into a separate ARM hard-float sysroot after checking the SHA-256 of each download. Build the panel against the matching ARM libc, X11 and Xtst development headers with an ARM hard-float cross compiler, for example:

```sh
arm-linux-gnueabihf-gcc --sysroot="$SYSROOT" -O2 -Wall -Wextra qt-panel.c -o qt-panel -lXtst -lX11
python3 stage-qt.py "$SYSROOT" qt-panel "$GP2X_ASSETS/sailfish-qt.img"
```

Run these commands from this directory. The stager follows ELF dependencies and includes each pinned package's copyright notice under `/qt/licenses`. Package the result alongside `sailfish.img` for the private native variant. Keep the game RPM external.
