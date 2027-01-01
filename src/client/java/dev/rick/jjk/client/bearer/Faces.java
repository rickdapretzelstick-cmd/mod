package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** A model drawn into this is taken apart into its faces, each to be put somewhere else, or nowhere. */
abstract class Faces implements VertexConsumer {
    private final VertexConsumer out;
    /** Of the face at hand: each corner's place, where it is on the skin, and which way it looks. */
    final float[][] v = new float[4][8];
    private int n, color = -1, light, overlay;

    Faces(VertexConsumer out) {
        this.out = out;
    }

    /** All four corners of one are in {@link #v}. */
    abstract void face();

    /** That corner of it, there. */
    final void put(float[] p, float x, float y, float z) {
        out.addVertex(x, y, z, color, p[3], p[4], overlay, light, p[5], p[6], p[7]);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        v[n][0] = x;
        v[n][1] = y;
        v[n][2] = z;
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return setColor(a << 24 | r << 16 | g << 8 | b);
    }

    @Override
    public VertexConsumer setColor(int color) {
        this.color = color;
        return this;
    }

    @Override
    public VertexConsumer setUv(float a, float b) {
        v[n][3] = a;
        v[n][4] = b;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int a, int b) {
        overlay = a & 0xFFFF | b << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int a, int b) {
        light = a & 0xFFFF | b << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv3(float a, float b) {
        return this;
    }

    /** (The last thing a corner is given.) */
    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        v[n][5] = x;
        v[n][6] = y;
        v[n][7] = z;
        if (++n == 4) {
            n = 0;
            face();
        }
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }
}
