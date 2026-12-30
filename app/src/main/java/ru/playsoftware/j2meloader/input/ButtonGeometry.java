// SPDX-License-Identifier: Apache-2.0
package ru.playsoftware.j2meloader.input;

import androidx.annotation.Keep;
import com.google.gson.TypeAdapter;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

/** Relative offset and independent dimensions from the layout's normal key bounds. */
@Keep
public final class ButtonGeometry {
    public float x, y, width = 1, height = 1;
    public boolean hidden;
    public String caption;
    /** Percentage of the deck opacity. Old layouts inherit the full value. */
    public int opacity = 100;
    /** Width / height of the portrait deck where this key was moved into a clear gap. */
    @JsonAdapter(value = GapAspectAdapter.class, nullSafe = false)
    Float gapAspect;

    // SharedProfiles writes explicit nulls. Adding one to an old snapshot would
    // make an unchanged button look like a game override during capture.
    @Keep
    public static final class GapAspectAdapter extends TypeAdapter<Float> {
        @Override public Float read(JsonReader in) throws IOException {
            if (in.peek() == JsonToken.NULL) { in.nextNull(); return null; }
            return (float) in.nextDouble();
        }
        @Override public void write(JsonWriter out, Float value) throws IOException {
            boolean previous = out.getSerializeNulls();
            out.setSerializeNulls(false);
            try { out.value(value); } finally { out.setSerializeNulls(previous); }
        }
    }

    public boolean valid() {
        return Math.abs(x) <= 1 && Math.abs(y) <= 1 && width >= .25f && width <= 3
                && height >= .25f && height <= 3
                && (gapAspect == null || gapAspect > 0 && gapAspect <= 1);
    }
}
