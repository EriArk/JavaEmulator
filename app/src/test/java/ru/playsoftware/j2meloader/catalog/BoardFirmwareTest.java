// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;

import static org.junit.Assert.*;

public class BoardFirmwareTest {
    private static final int BASE = 0x10000000;
    private static final int M33 = 0xe48bff59, ABSOLUTE = 0xe48bff57;

    @Test public void fullSizeRawGamesAreNotSiliconRoms() {
        assertFalse(BoardFirmware.isEspRom(new byte[65536]));
        assertFalse(BoardFirmware.isEspRom(new byte[65535]));
        assertFalse(BoardFirmware.isEspRom(new byte[65537]));
    }

    private static byte[] page(int family, int number, int count, int address, int sp, int reset) {
        ByteBuffer block = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
        block.putInt(0x0a324655).putInt(0x9e5d5157).putInt(0x2000).putInt(address);
        block.putInt(256).putInt(number).putInt(count).putInt(family);
        block.putInt(sp).putInt(reset).putInt(508, 0x0ab16f30);
        return block.array();
    }

    private static void check(byte[]... pages) throws IOException {
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        for (byte[] page : pages) image.write(page);
        BoardFirmware.checkColor(new ByteArrayInputStream(image.toByteArray()));
    }

    @Test public void colorUsesFlashAddressRegardlessOfBlockOrderOrMetadata() throws IOException {
        byte[] metadata = page(ABSOLUTE, 0, 1, BASE, 0, 0);
        byte[] vectors = page(M33, 1, 2, BASE, 0x20082000, BASE + 257);
        byte[] code = page(M33, 0, 2, BASE + 256, 0, 0);
        assertTrue(BoardFirmware.colorHeader(metadata));
        check(metadata, code, vectors);
        check(vectors, code, metadata);
        check(code, vectors);
    }

    @Test public void colorRequiresVectorsInTheActualFlashImage() {
        byte[] metadata = page(ABSOLUTE, 0, 1, BASE, 0x20082000, BASE + 1);
        byte[] other = page(M33, 0, 1, BASE + 256, 0x20082000, BASE + 1);
        assertThrows(IOException.class, () -> check(metadata, other));
        assertThrows(IOException.class, () -> check(page(M33, 0, 1, BASE, 0, 0)));
    }

    @Test public void colorUsesLastWriteToVectorPageInFileOrder() throws IOException {
        byte[] bad = page(M33, 1, 2, BASE, 0, 0);
        byte[] good = page(M33, 0, 2, BASE, 0x20082000, BASE + 1);
        check(bad, good);
        assertThrows(IOException.class, () -> check(good, bad));
        assertThrows(IOException.class, () -> check(good, good));
        assertThrows(IOException.class, () -> check(good));
    }

    @Test public void colorMatchesBoardStackAndThumbResetBounds() throws IOException {
        check(page(M33, 0, 1, BASE, 0x20000001, BASE + 1));
        check(page(M33, 0, 1, BASE, 0x20082000, 0x10ffffff));
        for (int sp : new int[]{0x20000000, 0x20082001, -1})
            assertThrows(IOException.class, () -> check(page(M33, 0, 1, BASE, sp, BASE + 1)));
        for (int reset : new int[]{BASE - 1, BASE + 2, 0x11000001, -1})
            assertThrows(IOException.class, () -> check(page(M33, 0, 1, BASE, 0x20082000, reset)));
    }
}
