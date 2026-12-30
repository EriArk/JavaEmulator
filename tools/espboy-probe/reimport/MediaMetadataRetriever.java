// SPDX-License-Identifier: GPL-3.0-only
package android.media;
public class MediaMetadataRetriever implements AutoCloseable {
    public static final int OPTION_CLOSEST_SYNC = 2;
    public void setDataSource(String path) { throw new AssertionError("no video"); }
    public android.graphics.Bitmap getScaledFrameAtTime(long time, int option, int w, int h) {
        throw new AssertionError("no video");
    }
    public void close() {}
}
