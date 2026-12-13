// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import android.graphics.Bitmap;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.shell.MicroLoader;
import javax.microedition.shell.MicroActivity;
import javax.microedition.util.ContextHolder;
import ru.playsoftware.j2meloader.databinding.ActivityMicroBinding;
import ru.playsoftware.j2meloader.R;
import org.junit.Test;
import static org.junit.Assert.*;

public class JavaScreenTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    // Canvas owns a soft bar even when fullscreen. Supply its view tree without booting a MIDlet.
    private static final class Host extends MicroActivity {
        Host(Context context) {
            Context themed = new android.view.ContextThemeWrapper(context,R.style.AppTheme_NoActionBar);
            attachBaseContext(themed);
            binding = ActivityMicroBinding.inflate(android.view.LayoutInflater.from(themed));
        }
    }

    private ProfileModel prepare(File root, String name, String extra) throws Exception {
        File app = new File(root, "converted/" + name);
        assertTrue(app.mkdirs());
        String manifest = "Manifest-Version: 1.0\nMIDlet-Name: Fixture\nMIDlet-Version: 1.0\n"
                + "MIDlet-Vendor: Fixture\nMIDlet-1: Fixture,,Fixture\nMicroEdition-Profile: MIDP-2.0\n"
                + "MicroEdition-Configuration: CLDC-1.1\n" + extra;
        Files.write(new File(app, Config.MIDLET_MANIFEST_FILE).toPath(), manifest.getBytes(StandardCharsets.UTF_8));
        File dir = new File(root, "configs/" + name);
        assertTrue(dir.mkdirs());
        ProfileModel game = new ProfileModel(dir);
        CompatibilityProfileTester.run(context, app, game, (i, text) -> {});
        return ProfilesManager.loadConfig(dir);
    }

    // Exercise the loader's actual picture setup without clearing the host cache or starting a guest thread.
    private void frame(File root, String name, int width, int height) throws Exception {
        ProfileModel model = ProfilesManager.loadConfig(new File(root,"configs/" + name));
        Constructor<MicroLoader> ctor = MicroLoader.class.getDeclaredConstructor(Context.class, String.class);
        ctor.setAccessible(true);
        MicroLoader loader = ctor.newInstance(context, new File(root, "converted/" + name).getPath());
        Field params = MicroLoader.class.getDeclaredField("params");
        params.setAccessible(true);
        params.set(loader, model);
        Method apply = MicroLoader.class.getDeclaredMethod("applyPreviewSettings");
        apply.setAccessible(true);
        apply.invoke(loader);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Canvas guest = new Canvas(true) { @Override protected void paint(Graphics g) {} };
            assertEquals(width,guest.getWidth());
            assertEquals(height,guest.getHeight());
            Bitmap buffer = guest.controllerZoneFrame();
            assertNotNull(buffer);
            assertEquals(width,buffer.getWidth());
            assertEquals(height,buffer.getHeight());
            android.util.Log.i("JavaScreenTest", name + " " + buffer.getWidth() + "x" + buffer.getHeight());
            buffer.recycle();
        });
    }

    private static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        assertTrue(file.delete());
    }

    @Test public void preparationAndGuestBufferRespectSizePriority() throws Exception {
        File root = Files.createTempDirectory(context.getCacheDir().toPath(),"guest-size-").toFile();
        int w = Displayable.getVirtualWidth(), h = Displayable.getVirtualHeight();
        MicroActivity previous = ContextHolder.getActivity();
        Host[] host = new Host[1];
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> host[0] = new Host(context));
            ContextHolder.setCurrentActivity(host[0]);
            prepare(root,"Stock","");
            frame(root,"Stock",240,320);
            SharedProfiles.Catalog catalog = SharedProfiles.GRAPHICS.read(root);
            catalog.javaMeWidth = 176;
            catalog.javaMeHeight = 220;
            SharedProfiles.GRAPHICS.write(root,catalog);
            File copy = new File(root, "restored");
            assertTrue(copy.mkdirs());
            SharedProfiles.GRAPHICS.importCatalog(catalog,copy);
            assertEquals(176,SharedProfiles.GRAPHICS.read(copy).javaMeWidth);
            SharedProfiles.GRAPHICS.write(copy, new SharedProfiles.Catalog());
            SharedProfiles.GRAPHICS.importCatalog(catalog,copy);
            assertEquals(0,SharedProfiles.GRAPHICS.read(copy).javaMeWidth);
            ProfileModel fresh = prepare(root,"New","");
            frame(root,"New",176,220);
            prepare(root,"Declared","Screen-Size: 240x320\n");
            frame(root,"Declared",240,320);
            fresh.screenWidth = 320;
            fresh.screenHeight = 240;
            fresh.screenScaleRatio = 60;
            assertTrue(ProfilesManager.saveConfig(fresh));
            catalog.javaMeWidth = 128;
            catalog.javaMeHeight = 160;
            SharedProfiles.GRAPHICS.write(root,catalog);
            frame(root,"New",320,240);
            frame(root,"Stock",240,320);
            ProfileModel nativeGame = new ProfileModel(new File(root,"configs/Console"));
            nativeGame.screenWidth = 160;
            nativeGame.screenHeight = 144;
            SharedProfiles.resolve(nativeGame,false);
            SharedProfiles.GRAPHICS.assign(nativeGame,null,catalog);
            assertEquals(160,nativeGame.screenWidth);
            assertEquals(144,nativeGame.screenHeight);
            assertFalse(SharedProfiles.GRAPHICS.values(fresh).has("ScreenWidth"));
            File other = new File(root,"converted/Other");
            assertTrue(other.mkdirs());
            assertTrue(new File(other,".doja").createNewFile());
            assertFalse(JavaScreen.standard(other));
            assertFalse(JavaScreen.valid(0,320));
            assertFalse(JavaScreen.valid(4096,4096));
        } finally {
            ContextHolder.setCurrentActivity(previous);
            Displayable.setVirtualSize(w,h);
            remove(root);
        }
    }
}
