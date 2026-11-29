/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.graphics.Bitmap;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import ru.playsoftware.j2meloader.applist.GameArtwork;

/** The 64 x 64 label drawn by the firmware on its two-cartridge selection screen. */
final class GameComLabel {
    private static final int[] LCD = {0xffdfff8f, 0xff6f8f4f, 0xff0f4f2f, 0xff000000};
    private static final byte[] SIGNATURE = "TigerDMGC".getBytes(StandardCharsets.US_ASCII);
    static void extract(File file, File directory) throws IOException {
        try (RandomAccessFile rom = new RandomAccessFile(file,"r")) {
            byte[] header = new byte[17];
            for (int base : new int[]{0, 0x40000}) {
                if (base + header.length > rom.length()) return;
                rom.seek(base); rom.readFully(header);
                if (!Arrays.equals(SIGNATURE, Arrays.copyOfRange(header,5,14))) continue;
                long address = (header[14] & 255) * 16384L;
                if (rom.length() == 0x1c0000) address -= 0x40000; // unpadded cartridge dump
                if (address < 0) return;
                rom.seek(address % rom.length()); // smaller cartridges mirror their banks
                byte[] bank = new byte[16384];
                rom.readFully(bank);
                int[] pixels = new int[64 * 64];
                for (int y = 0; y < 64; y++) {
                    int packedX = (header[16] & 255) + y;
                    for (int x = 0; x < 64; x++) {
                        int packedY = (header[15] & 255) + x;
                        int value = bank[(packedY * 64 + packedX / 4) & 0x3fff];
                        pixels[y * 64 + x] = LCD[(value >> (6 - 2 * (packedX & 3))) & 3];
                    }
                }
                Bitmap bitmap = Bitmap.createBitmap(pixels,64,64,Bitmap.Config.ARGB_8888);
                try { GameArtwork.writeBitmap(new File(directory,"cover.png"),bitmap); }
                finally { bitmap.recycle(); }
                return;
            }
        }
    }
}
