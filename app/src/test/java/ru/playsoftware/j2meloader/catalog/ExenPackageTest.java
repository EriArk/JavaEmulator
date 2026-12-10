// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ExenPackageTest {
    @Test public void recognisesOnlyCompleteResourceDirectories() throws Exception {
        ByteBuffer game = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN);
        game.putInt(0x4558454e);
        game.put(20, (byte)'A');
        game.position(52);
        game.putInt(1).putInt(65).putInt(72).put((byte)0);
        byte[] bytes = game.array();
        assertEquals("A", ExenPackage.name(new ByteArrayInputStream(bytes), bytes.length));
        assertEquals("A", ExenPackage.name(new ByteArrayInputStream(bytes), -1));
        assertNull(ExenPackage.name(new ByteArrayInputStream(Arrays.copyOf(bytes, 64)), -1));
        game.putInt(60, 64);
        assertNull(ExenPackage.name(new ByteArrayInputStream(bytes), bytes.length));
    }
}
