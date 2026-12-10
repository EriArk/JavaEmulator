# Providers are created by name in ExternalLibrary.packageProvider().
-keep class * implements ru.playsoftware.j2meloader.catalog.ExternalLibrary$PackageProvider { public <init>(); }
# Upstream SDKs and native engines look up Java callbacks by name.
-keep class org.libsdl.app.** { *; }
-keep class com.parkjeongseop.wipi.** { *; }
-keep class io.github.eriark.abyssme.iphone.** { *; }
-keep class com.nokia.mid.ui.** { *; }
# Guest bytecode refers to the original handset SDK names and signatures.
-keep class com.jblend.** { *; }
-keep class com.j_phone.** { *; }
-keep class com.nttdocomo.** { *; }
-keep class com.docomostar.** { *; }
-keep class com.kddi.** { *; }
# Chaquopy calls these activity methods by name from android_cod.py and midp_host.py.
-keepclassmembers class io.github.eriark.abyssme.blackberry.BlackBerryActivity {
    public boolean waitForGame(int);
    public int[] takeEvents();
    public void useAccelerometer(boolean);
    public int[] accelerationSample();
    public void present(byte[]);
    public void icon(byte[]);
    public javax.microedition.media.Player createAudio(byte[],java.lang.String);
    public void disposeAudio(javax.microedition.media.Player);
}
