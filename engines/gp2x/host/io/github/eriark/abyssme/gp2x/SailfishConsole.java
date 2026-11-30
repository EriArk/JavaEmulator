// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.graphics.*;
import java.io.*;
import java.nio.charset.Charset;

/** Renders character cells produced by the Linux VT, including VGA attributes and cursor. */
final class SailfishConsole {
    static final int WIDTH = 800, HEIGHT = 480;
    private static final int[] PALETTE = {0xff000000,0xff0000aa,0xff00aa00,0xff00aaaa,
            0xffaa0000,0xffaa00aa,0xffaa5500,0xffaaaaaa,0xff555555,0xff5555ff,
            0xff55ff55,0xff55ffff,0xffff5555,0xffff55ff,0xffffff55,0xffffffff};
    private final byte[] cells = new byte[4 + 80*30*2];
    private final Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(bitmap);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] glyph = new String[256];

    SailfishConsole() {
        Charset encoding = Charset.forName("IBM437");
        for (int i=0; i<256; i++) glyph[i] = new String(new byte[]{(byte)i},encoding);
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextSize(15);
    }

    void read(DataInputStream in, int[] pixels) throws IOException {
        in.readFully(cells);
        if (cells[0]!=30 || cells[1]!=80) throw new IOException("Unexpected terminal dimensions");
        canvas.drawColor(PALETTE[0]);
        for (int at=4; at<cells.length; at+=2) {
            int index = (at-4)/2, x=index%80*10, y=index/80*16;
            int attr = cells[at+1] & 255, ch = cells[at] & 255;
            if ((attr & 0x70)!=0) {
                paint.setColor(PALETTE[(attr>>4)&7]);
                canvas.drawRect(x,y,x+10,y+16,paint);
            }
            if (ch!=32) {
                paint.setColor(PALETTE[attr&15]);
                canvas.drawText(glyph[ch],x,y+13,paint);
            }
        }
        paint.setColor(PALETTE[7]);
        int x=(cells[2]&255)*10, y=(cells[3]&255)*16;
        canvas.drawRect(x,y+14,x+10,y+16,paint);
        bitmap.getPixels(pixels,0,WIDTH,0,0,WIDTH,HEIGHT);
    }
}
