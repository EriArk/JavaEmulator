/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

/** A stable touch-only identity with independent orientation coordinates. */
public final class ExtraTouchButton {
    public static final int LIMIT = 12;
    @com.google.gson.annotations.SerializedName("id")
    public String id = java.util.UUID.randomUUID().toString();
    @com.google.gson.annotations.SerializedName("label")
    public String label;
    // Absent on original buttons, which retain their original layout visibility.
    @com.google.gson.annotations.SerializedName("shape")
    public String shape;
    @com.google.gson.annotations.SerializedName("toggle")
    public boolean toggle;
    public boolean wide() { return "wide".equals(shape); }
    @com.google.gson.annotations.SerializedName("code")
    public int code = 49;
    @com.google.gson.annotations.SerializedName("opacity")
    public int opacity = 100;
    @com.google.gson.annotations.SerializedName("portrait")
    public TouchPlacement portrait = placement(.35f, .5f);
    @com.google.gson.annotations.SerializedName("landscape")
    public TouchPlacement landscape = placement(.35f, .5f);
    private static TouchPlacement placement(float x, float y) {
        TouchPlacement p = new TouchPlacement(); p.x = x; p.y = y; return p;
    }
    public TouchPlacement position(boolean wide) {
        if (wide) { if (landscape == null) landscape = placement(.35f,.5f); return landscape; }
        if (portrait == null) portrait = placement(.35f,.5f); return portrait;
    }
    public String title() {
        return code == ControllerInput.UNBOUND && (label == null || label.trim().isEmpty()) ? "–" : label == null || label.trim().isEmpty() ? TouchMappings.glyph(code)
                : label.trim().substring(0, Math.min(8, label.trim().length()));
    }
    public boolean valid() {
        return (shape == null || shape.equals("round") || shape.equals("square") || wide())
                && id != null && id.matches("[a-zA-Z0-9-]{1,64}") && (code == ControllerInput.UNBOUND || TouchMappings.validCode(code) || PlatformControls.extraCode(code));
    }
}
