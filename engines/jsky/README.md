# J-SKY

The optional Android debug build flag `-PjskyProbe=true` adds the J-SKY shelf to the Java host. Open a J-PHONE JAR or keep its JAD and JAR together. The importer uses carrier attributes and class references. Existing Java packages can be indexed without reconversion. Save data, controller mappings, touch layout, display settings and FPS use the Java host. No firmware is needed.

The Android adapter implements a Sharp sprite surface with 8×8 patterns and palette banks, JBlend PNG presentation, J-PHONE directional codes and SMAF music playback. The SMAF renderer is built from [libinfinisound revision d5614c6](https://github.com/infiniforge/libinfinisound/tree/d5614c6b477c184b421f1c2a85dd0401e7c440c3/audio-processing/src/main/cpp/third_party/smaf), based on [Andreas Wendorf’s engine](https://github.com/akustikrausch/yamaha-smaf-player/tree/627f7ad8583ce34c5fec0269ef9778167af080d6). The Android adapter streams 22,050 Hz stereo PCM to a temporary file and gives Android a file descriptor for playback. Preset instrument sounds are approximations. Timed SMAF cue callbacks and MA-7 streaming are unverified. [Packaged notices and sticker credit](bridge/src/main/assets/licenses/).

## Retroid check, November 28, 2026

- The author's [Sample2Db sprite game](https://www.itmedia.co.jp/mobile/0204/12/n_jjava_3.html) reached gameplay from its original package. At a common 440-pixel screenshot width, one right hat event on the Retroid controller moved the steering indicator from x=220 to 229. A left touch brought it back to 220. The game has no soundtrack or save feature.
- The separate [TestMediaPlayer example](https://www.itmedia.co.jp/mobile/0205/10/n_jjava.html) drew its PNG controls and played the original Funky_DEMO.mmf score. A nine-second digital output capture measured −20.2 dBFS mean and −3.0 dBFS peak.
- The two installed entries can be launched from the J-SKY tab. Screenshots (local device capture). Raw audio and the original JARs remain outside the repository and APK.

The checked API surface covers early J-PHONE software. Vodafone V-Appli, SoftBank S! Appli, retail compatibility, general save behavior for this carrier and manual physical-button operation have not been verified in this run.
