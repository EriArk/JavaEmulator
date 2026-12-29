# Windows Phone 7 XNA on Android ARM64

The private combined build imports managed XNA XAPs from the Windows Phone 7 shelf. The library reads the title and icon from the manifest, stores the original XAP and records play history. The game opens in an Activity in the same Android installation. Silverlight XAPs and native Windows Phone 8 APPX files need different runtimes.

The adapter builds against [MediaExplorer WPR at f3dd506](https://github.com/mediaexplorer74/WPR/tree/f3dd506d2c1242768b0ebe260be8f4a2997206cf). On import it normalizes Windows content paths, provides FNA metadata to Mono.Cecil and publishes the patched tree after all game assemblies are ready. The game process has its own loader for the packaged SDL2 and FFmpeg libraries. Its .NET home sits inside the game's library directory so that isolated storage follows the game through backup. The controller zone editor takes a snapshot of the guest surface. The shared FPS overlay samples FNA buffer presentations.

## Portable debug selection

Use `-Pwp7Probe=true -Pwp7Core=portable` for the independent Java player.
The [bridge](bridge/build.gradle) selects its own manifest, loader, player
and [notice](bridge/src/portable/assets/licenses/wp7-portable.txt).
No staging step or nested APK is required. The existing importer and card
IDs are shared. Each card keeps its portable settings in
`portable-settings.bin` alongside `game.xap`. WPR keeps its own storage.

The [interpreter](portable/) supports a small subset of ordinary IL-only
XNA games. Generated host checks cover a touch puzzle with 2D textures,
short sound effects and saved progress. No third-party game or Android run
has been verified for this selection. See the [scope and reproduction
steps](../../docs/checks/2026-12-29-wp7-portable.md).

## Private build

With `-Pwp7Probe=true`, the default is still `-Pwp7Core=wpr`.

On the build host, use the .NET 8.0.428 SDK with the Android workload (34.0.43), JDK 17 and Android API 34 with Build Tools 34.0.0. Install the workload with `dotnet workload install android --skip-manifest-update` when preparing the SDK. In the managed build container, run:

```sh
bash engines/winphone/runner/build.sh /scratch/wp7-build /scratch/output/engine.apk
```

Stage the aligned output at `build/wp7/assets/wp7/engine.apk` in the combined checkout and add `-Pwp7Probe=true` to its existing private Gradle invocation. The embedded APK is a runtime payload. Android installs only the combined application. No phone firmware or Microsoft SDK image is required. [Device evidence](../../docs/checks/2026-11-30-winphone.md)

## Source and distribution

The original adapter is GPL-3.0-only. The patch modifies WPR ([MIT notice](runner/WPR-LICENSE.txt)) and its FNA fork ([Microsoft Public License](runner/FNA-LICENSE.txt)). The referenced source revision also includes prebuilt Android native libraries and third-party bindings. Public binary distribution requires a component-by-component source and notice review. Games, build products and signing material are separate from this adapter.

## Native Windows Phone 8 host check

The [native overlay](native/wpr-wp8.patch) targets the ARM WinRT runner in [Hcode91/WPR-droid](https://github.com/Hcode91/WPR-droid/tree/4846306b7d056069f80064dd55fbfd5fae587ff9). The Linux probe uses .NET 8 and Unicorn. Its build is independent of the WP7 Android payload. The upstream MIT notice is in [runner/WPR-LICENSE.txt](runner/WPR-LICENSE.txt).

From the repository root, run the following with a game package and two new output directories. The unpacker also accepts native XAPs and APPXs. For a bundle it selects the ARM application by manifest and preserves each resource package separately.

```sh
engines/winphone/native/build-probe.sh /scratch/wp8-runner
entry=$(python3 engines/winphone/native/unpack.py game.appxbundle /scratch/wp8-game) || exit 1
WPR_SCREENSHOT=/scratch/frame.png:100 WPR_WATCHDOG=120 dotnet \
  /scratch/wp8-runner/Tools/Wp8/Wp8Probe/bin/Release/net8.0/WPR.Wp8Probe.dll \
  "$entry" 15000000000
```

For recorded touch input set `WPR_TAPS='120,1160,60;240,1080,710'`. Each entry gives the presentation number and the touch coordinates in the captured frame. The game's presentation count, screenshot and audio submissions appear under execution. The probe also exercises synthetic callbacks after the guest run. See the [original package checks](../../docs/checks/2026-12-04-winphone8.md).
