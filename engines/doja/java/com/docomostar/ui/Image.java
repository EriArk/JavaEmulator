// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public final class Image {
    final com.nttdocomo.ui.Image image;
    public Image(com.nttdocomo.ui.Image image) { this.image = image; }
    public int getWidth() { return image.getWidth(); }
    public int getHeight() { return image.getHeight(); }
}
