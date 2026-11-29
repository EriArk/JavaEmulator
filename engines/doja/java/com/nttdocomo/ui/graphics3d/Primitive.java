// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

public class Primitive extends DrawableObject3D {
    final int verticesPerFace;
    private final int[] vertices;
    private final int[] texCoords;
    Texture texture;

    public Primitive(int type, int layout, int count) {
        if (type != 3 && type != 4) throw new IllegalArgumentException("Unsupported primitive type " + type);
        verticesPerFace = type;
        int points = Math.multiplyExact(count, verticesPerFace);
        vertices = new int[Math.multiplyExact(points, 3)];
        texCoords = (layout & 12288) == 12288 ? new int[Math.multiplyExact(points, 2)] : null;
    }

    public int[] getVertexArray() { return vertices; }
    public int[] getTextureCoordArray() { return texCoords; }
    public void setTexture(Texture texture) { this.texture = texture; }
}
