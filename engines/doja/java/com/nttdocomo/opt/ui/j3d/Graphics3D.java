// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.opt.ui.j3d;

public interface Graphics3D {
    void setClipRect3D(int x, int y, int width, int height);
    void setScreenView(int width, int height);
    void setScreenCenter(int x, int y);
    void enableSemiTransparent(boolean enable);
    void setPrimitiveTextureArray(Texture texture);
    void setPrimitiveTexture(int index);
    void renderPrimitives(PrimitiveArray primitives, int attributes);
    void flush();
}
