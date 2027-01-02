package dev.rick.jjk.client.model;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** A model drawn into this is taken apart into its faces, each to be put somewhere else, or nowhere. */
public abstract class Faces implements VertexConsumer, Moves {
    private final VertexConsumer out;
    private final boolean eye = BbModel.fromEye();
    /** Of the face at hand: each corner's place, where it is on the skin, and which way it looks. */
    protected final float[][] v = new float[4][8];
    protected int color = -1, light;
    private int n, overlay;

    protected Faces(VertexConsumer out) {
        this.out = out;
    }

    /** As it comes, but only what looks at the eye: for what something else has moved about. */
    public static VertexConsumer seen(VertexConsumer out) {
        return new Faces(out) {
            @Override
            protected void face() {
                if (looks(v)) for (float[] p : v) put(p, p[0], p[1], p[2]);
            }
        };
    }

    /** All four corners of one are in {@link #v}. */
    protected abstract void face();

    /** Whether a face with those corners is turned to the eye: the others are half of it, and nobody sees them. */
    protected final boolean looks(float[][] c) {
        return !eye || Moves.away(c[0][0], c[0][1], c[0][2], c[1][0], c[1][1], c[1][2], c[2][0], c[2][1], c[2][2], c[3][0], c[3][1], c[3][2]) > 0;
    }

    /** That corner of it, there. */
    protected final void put(float[] p, float x, float y, float z) {
        out.addVertex(x, y, z, color, p[3], p[4], overlay, light, p[5], p[6], p[7]);
    }

    /** The same, in another colour. */
    protected final void put(float[] p, float x, float y, float z, int color, float u, float w, int light) {
        out.addVertex(x, y, z, color, u, w, overlay, light, p[5], p[6], p[7]);
    }

    /** (All of a corner at once, as {@link BbModel} has it.) */
    @Override
    public void addVertex(float x, float y, float z, int color, float u, float w, int overlay, int light, float nx, float ny, float nz) {
        float[] p = v[n];
        p[0] = x;
        p[1] = y;
        p[2] = z;
        p[3] = u;
        p[4] = w;
        this.color = color;
        this.overlay = overlay;
        this.light = light;
        setNormal(nx, ny, nz);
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
