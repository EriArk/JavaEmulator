// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.opt.ui.j3d;

public final class PrimitiveArray {
    final int type, format, count;
    final int[] vertices, normals, colors, texture;
    public PrimitiveArray(int type, int format, int count) {
        if (type < 1 || type > 5 || count <= 0 || count > 255) throw new IllegalArgumentException();
        this.type = type;
        this.format = format;
        this.count = count;
        int points = count * (type == 5 ? 1 : type);
        vertices = new int[points * 3];
        int normalMode = format & 768, colorMode = format & 3072, uvMode = format & 12288;
        normals = new int[normalMode == 512 ? count * 3 : normalMode == 768 ? points * 3 : 0];
        colors = new int[colorMode == 1024 ? 1 : colorMode == 2048 ? count : 0];
        int uvCount = type == 5 ? (uvMode == 4096 ? 8 : uvMode != 0 ? 8 * count : 0)
                : (uvMode == 12288 ? 2 * points : 0);
        texture = new int[uvCount];
    }
    public int[] getVertexArray() { return vertices; }
    public int[] getNormalArray() { return normals.length == 0 ? null : normals; }
    public int[] getColorArray() { return colors.length == 0 ? null : colors; }
    public int[] getPointSpriteArray() { return type == 5 && texture.length > 0 ? texture : null; }
    public int[] getTextureCoordArray() { return type != 5 && texture.length > 0 ? texture : null; }

    public void render(com.mascotcapsule.micro3d.v3.Graphics3D renderer, Texture image,
            com.mascotcapsule.micro3d.v3.FigureLayout layout, com.mascotcapsule.micro3d.v3.Effect3D effect, int attr) {
        renderer.renderPrimitives(image, 0, 0, layout, effect, (type << 24) | format | attr,
                count, vertices, normals, texture, colors);
    }
}
