# Windows Phone 7 XNA on Android ARM64

The private combined build imports managed XNA XAPs from the Windows Phone 7 shelf. The library reads the title and icon from the manifest, stores the original XAP and records play history. The game opens in an Activity in the same Android installation. Silverlight XAPs and native Windows Phone 8 APPX files need different runtimes.

The adapter builds against [MediaExplorer WPR at f3dd506](https://github.com/mediaexplorer74/WPR/tree/f3dd506d2c1242768b0ebe260be8f4a2997206cf). On import it normalizes Windows content paths, provides FNA metadata to Mono.Cecil and publishes the patched tree after all game assemblies are ready. The game process has its own loader for the packaged SDL2 and FFmpeg libraries. Its .NET home sits inside the game's library directory so that isolated storage follows the game through backup. The controller zone editor takes a snapshot of the guest surface. The shared FPS overlay samples FNA buffer presentations.

## Private build

On the build host, use the .NET 8.0.428 SDK with the Android workload (34.0.43), JDK 17 and Android API 34 with Build Tools 34.0.0. Install the workload with `dotnet workload install android --skip-manifest-update` when preparing the SDK. In the managed build container, run:

```sh
bash engines/winphone/runner/build.sh /scratch/wp7-build /scratch/output/engine.apk
```

Stage the aligned output at `build/wp7/assets/wp7/engine.apk` in the combined checkout and add `-Pwp7Probe=true` to its existing private Gradle invocation. The embedded APK is a runtime payload. Android installs only the combined application. No phone firmware or Microsoft SDK image is required. [Device evidence](../../docs/checks/2026-11-30-winphone.md)

## Source and distribution

The original adapter is GPL-3.0-only. The patch modifies WPR ([MIT notice](runner/WPR-LICENSE.txt)) and its FNA fork ([Microsoft Public License](runner/FNA-LICENSE.txt)). The referenced source revision also includes prebuilt Android native libraries and third-party bindings. Public binary distribution requires a component-by-component source and notice review. Games, build products and signing material are separate from this adapter.
