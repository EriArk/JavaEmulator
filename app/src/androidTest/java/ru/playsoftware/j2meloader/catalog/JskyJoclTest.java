package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class JskyJoclTest {
    // The carrier classes are absent by design in Java-only variants.
    @Test public void joclGameEntryPointsAndHandsetState() throws Exception {
        assumeTrue(BuildConfig.JSKY_PROBE);
        Class<?> device = Class.forName("com.j_phone.system.DeviceControl");
        Object phone = device.getMethod("getDefaultDeviceControl").invoke(null);
        assertSame(phone, device.getMethod("getDefaultDeviceControl").invoke(null));
        assertEquals(0, device.getMethod("getDeviceState", int.class).invoke(phone, 3));
        assertEquals(false, device.getMethod("setDeviceActive", int.class, boolean.class)
                .invoke(phone, 5, true));
        try {
            device.getMethod("setDeviceActive", int.class, boolean.class).invoke(phone, 6, true);
            assertEquals(true, device.getMethod("isDeviceActive", int.class).invoke(phone, 6));
        } finally {
            device.getMethod("setDeviceActive", int.class, boolean.class).invoke(phone, 6, false);
        }
        Class<?> canvas = Class.forName("com.j_phone.amuse.ACanvas");
        canvas.getConstructor(int.class, int.class, int.class, int.class);
        canvas.getMethod("flush", int.class, int.class);
        canvas.getMethod("drawSpriteChar", short.class, short.class, short.class);
    }

    private static byte[] chunk(String id, byte[] data) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeBytes(id);
            out.writeInt(data.length);
            out.write(data);
        }
        return buffer.toByteArray();
    }

    @Test public void phraseSequenceRendersPcmAndRejectsTruncatedChunk() throws Exception {
        assumeTrue(BuildConfig.JSKY_PROBE);
        ByteArrayOutputStream phrase = new ByteArrayOutputStream();
        phrase.write(1);
        phrase.write(20);
        phrase.write(chunk("SEQU", new byte[]{0, 0x21, 12}));
        byte[] encoded = chunk("MMMD", chunk("MMMG", phrase.toByteArray()));
        Method render = Class.forName("com.jblend.media.smaf.SmafData")
                .getDeclaredMethod("render", byte[].class, String.class);
        render.setAccessible(true);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File wav = File.createTempFile("jocl-test", ".wav", context.getCacheDir());
        try {
            assertEquals(true, render.invoke(null, encoded, wav.getPath()));
            byte[] pcm = Files.readAllBytes(wav.toPath());
            assertTrue(pcm.length > 44 + 22050 * 4 / 5);
            boolean nonzero = false;
            for (int i = 44; i < pcm.length; i++) nonzero |= pcm[i] != 0;
            assertTrue(nonzero);
            encoded[25] = 127; // Inner SEQU length exceeds its parent.
            assertEquals(false, render.invoke(null, encoded, wav.getPath()));
        } finally {
            assertTrue(wav.delete());
        }
    }

    @Test public void tracksHaveIndependentStateAndReleaseTheirSlots() throws Exception {
        assumeTrue(BuildConfig.JSKY_PROBE);
        Class<?> playerClass = Class.forName("com.j_phone.amuse.PhrasePlayer");
        Class<?> trackClass = Class.forName("com.j_phone.amuse.PhraseTrack");
        Class<?> phrase = Class.forName("com.j_phone.amuse.Phrase");
        Object player = playerClass.getMethod("getPlayer").invoke(null);
        Object track = playerClass.getMethod("getTrack").invoke(player);
        try {
            Object second = playerClass.getMethod("getTrack").invoke(player);
            assertNotSame(track, second);
            trackClass.getMethod("setPhrase", phrase).invoke(track, new Object[]{null});
            trackClass.getMethod("setVolume", int.class).invoke(track, 100);
            trackClass.getMethod("play", int.class).invoke(track, 0);
            playerClass.getMethod("pause").invoke(player);
            playerClass.getMethod("resume").invoke(player);
            assertEquals(false, trackClass.getMethod("isPlaying").invoke(track));
        } finally {
            playerClass.getMethod("kill").invoke(player);
        }
        assertNotSame(track, playerClass.getMethod("getTrack").invoke(player));
        playerClass.getMethod("kill").invoke(player);
    }
}
