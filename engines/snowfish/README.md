# SnowFish / STEP

The optional Android ARM64 module runs SnowFish SFA and TFA applications in the shared handheld activity. Import an APP directly or a per-game ZIP. A single-file ZIP and its raw APP share a library entry. A bundle with companion resources retains the entire archive and its directory structure. The core requires no external firmware.

The guest receives numeric, directional, confirmation, soft-key and menu input through the core's keyboard interface. The shared controller mapper and phone touch layouts feed the same keys. The More menu saves and loads a per-game state. The shared FPS counter receives the 240 × 320 guest video frames. Game audio is sent to Android AAudio. The guest's trial and activation screens remain available. Offline purchase provisioning and the simulated HTTP responder are disabled.

## Building the private module

Use a clean [SnowFishEmu checkout at 5c6a3c8](https://github.com/AloysHF/SnowFishEmu/tree/5c6a3c8948d5687fd217300320e125909866059d), Rust with the Android ARM64 target and Android NDK r28c. The helper applies the interworking patch in a temporary export. It pins the Rust dependencies with the included lockfile.

```sh
export ANDROID_NDK_HOME=/opt/android-sdk/ndk/28.2.13676358
engines/snowfish/build-native.sh /path/to/SnowFishEmu
./gradlew -PsnowfishProbe=true :app:assembleFdroidDebug
```

The patch recognizes a compiler-generated ARM service call through the ip register. The existing emulator executes the service and resumes at the guest's next instruction. The module includes the core and font-wrapper notices. Public binary distribution still needs the full dependency, font-data and artwork review. [Retroid gameplay and test results](../../docs/checks/2026-11-30-snowfish.md#installed-android-library)
