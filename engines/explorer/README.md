# Leapster Explorer

The optional ARM64 test shelf runs Flash-based applications for the original Leapster Explorer. It reads the device, title, entry movie and icon from the application's own `meta.inf`. Choose **Add games** for a bzip2/tar LF2 or a ZIP/LFP containing an extracted application. Companion movies and language files keep their relative paths. Installed copies of the same LeapFrog package share one card and saves.

Choose **Add system files** and select the original **Firmware Base** LFP. The importer reads its UBI/UBIFS index and installs shared media from `LF/Base`. A ZIP containing an extracted `LF/Base` tree also works. The decoder targets committed factory images with simple UBIFS keys. The screen, game-specific buttons, controller remapping, graphics profiles, playtime and backup use the shared handheld host. Pet Pad uses the stylus and the device's A/B, shoulder, Home, Hint and Pause key codes.

The player uses AbyssME's pinned Ruffle integration and a small AVM1 bootstrap for Explorer system services. Supported services include the clock, current player, local text files and firmware audio paths. Availability of further LeapFrog APIs varies by title. This is an application runtime. Native ARM cartridges, the system launcher, camera and LeapFrog Connect services are outside the tested path. Game and firmware packages are supplied by the player.

## Build

Prepare the [Flash runtime](../flash/README.md) and enable both `-PflashProbe=true` and `-PexplorerProbe=true` on the combined debug build. To rebuild the included bootstrap with MTASC 1.14, run the following from the repository root (add the compiler's standard-library paths with `-cp` if needed).

```sh
mtasc -version 8 -header 320:240:24 -main \
  -swf engines/explorer/bridge/src/main/assets/explorer/boot.swf \
  engines/explorer/guest/ExplorerBoot.as
```

The firmware reader uses [lzo-core 1.0.6](https://repo.maven.apache.org/maven2/org/anarres/lzo/lzo-core/1.0.6/) under GPL-3.0. The [manufacturer's guide](https://t7.leapfrog.com/images/p/parent-guide-leapster-explorer-hw_39100.pdf) documents device controls and USB setup.
