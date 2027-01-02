package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Light that was painted on smooth, made of cells: a broad sheet of it (sun in at a window, a lamp's beam) becomes squares, each of one
 * brightness and that in steps, and a thin streak (a spark, a drop) becomes a small bar with sides to it. Takes quads, as {@link Glow#ADDITIVE}
 * does; a sheet wound both ways is drawn once.
 */
public final class Pixels implements VertexConsumer {
    private static final float THIN = 0.13f, STEP = 1 / 7f;
    private static final int MOST = 26;
    private final VertexConsumer out;
    private final float cell, top;
    private final Vector3f[] at = new Vector3f[4], last = new Vector3f[4];
    private final int[] colour = new int[4];
    private int n, sheets;
    private boolean any;

    private Pixels(VertexConsumer out, float cell, float top) {
        this.out = out;
        this.cell = cell;
        this.top = top;
        for (int i = 0; i < 4; i++) {
            at[i] = new Vector3f();
            last[i] = new Vector3f();
        }
    }

    /** {@code cell} is how wide a square is, {@code top} the strongest the light gets there (the steps are parts of that). */
    public static VertexConsumer of(VertexConsumer out, float cell, float top) {
        return dev.rick.jjk.client.fx.Voxels.on() ? new Pixels(out, cell, top) : out;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        at[n].set(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb) {
        colour[n] = argb;
        if (++n == 4) {
            n = 0;
            quad();
        }
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return setColor(Mth.clamp(a, 0, 255) << 24 | Mth.clamp(r, 0, 255) << 16 | Mth.clamp(g, 0, 255) << 8 | Mth.clamp(b, 0, 255));
    }

    private void quad() {
        // (Its other side: there already.)
        boolean same = any && at[0].distanceSquared(last[3]) < 1e-8f && at[1].distanceSquared(last[2]) < 1e-8f && at[2].distanceSquared(last[1]) < 1e-8f;
        for (int i = 0; i < 4; i++) last[i].set(at[i]);
        any = !same;
        if (same) return;
        float u = Math.max(at[0].distance(at[1]), at[3].distance(at[2])), v = Math.max(at[1].distance(at[2]), at[0].distance(at[3]));
        sheets++;
        if (Math.min(u, v) < THIN && cell > THIN) {
            bar(u, v);
            return;
        }
        int nu = Mth.clamp(Math.round(u / cell), 1, MOST), nv = Mth.clamp(Math.round(v / cell), 1, MOST);
        for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
            float s = (i + 0.5f) / nu, t = (j + 0.5f) / nv, a = mix(24, s, t) / 255f / top;
            // In steps, and ragged where one gives way to the next.
            a = Mth.floor(a / STEP + 0.25f + 0.5f * Cubes.hash(i * 31 + sheets * 7, j)) * STEP * top;
            if (a <= 0) continue;
            int c = Math.min(255, Math.round(a * 255)) << 24 | Math.round(mix(16, s, t)) << 16 | Math.round(mix(8, s, t)) << 8 | Math.round(mix(0, s, t));
            float s0 = i / (float) nu, s1 = (i + 1f) / nu, t0 = j / (float) nv, t1 = (j + 1f) / nv;
            Vector3f p = point(s0, t0), q = point(s1, t0), r = point(s1, t1), w = point(s0, t1);
            face(p, q, r, w, c);
            face(w, r, q, p, c);
        }
    }

    private void bar(float u, float v) {
        Vector3f a, b, side;
        if (u > v) {
            a = new Vector3f(at[0]).add(at[3]).mul(0.5f);
            b = new Vector3f(at[1]).add(at[2]).mul(0.5f);
            side = new Vector3f(at[3]).sub(at[0]);
        } else {
            a = new Vector3f(at[0]).add(at[1]).mul(0.5f);
            b = new Vector3f(at[3]).add(at[2]).mul(0.5f);
            side = new Vector3f(at[1]).sub(at[0]);
        }
        Vector3f along = new Vector3f(b).sub(a), up = new Vector3f(along).cross(side);
        if (up.lengthSquared() < 1e-12f) return;
        up.normalize(side.length() * 0.5f);
        side.mul(0.5f);
        int c = Math.min(255, Math.round(mix(24, 0.5f, 0.5f))) << 24 | Math.round(mix(16, 0.5f, 0.5f)) << 16 | Math.round(mix(8, 0.5f, 0.5f)) << 8 | Math.round(mix(0, 0.5f, 0.5f));
        Vector3f[] s = {new Vector3f(side).add(up), new Vector3f(up).sub(side), new Vector3f(side).add(up).negate(), new Vector3f(side).sub(up)};
        for (int i = 0; i < 4; i++) face(new Vector3f(a).add(s[i]), new Vector3f(a).add(s[(i + 1) % 4]), new Vector3f(b).add(s[(i + 1) % 4]), new Vector3f(b).add(s[i]), c);
        face(new Vector3f(b).add(s[0]), new Vector3f(b).add(s[1]), new Vector3f(b).add(s[2]), new Vector3f(b).add(s[3]), c);
        face(new Vector3f(a).add(s[3]), new Vector3f(a).add(s[2]), new Vector3f(a).add(s[1]), new Vector3f(a).add(s[0]), c);
    }

    private void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb) {
        out.addVertex(a.x, a.y, a.z).setColor(rgb);
        out.addVertex(b.x, b.y, b.z).setColor(rgb);
        out.addVertex(c.x, c.y, c.z).setColor(rgb);
        out.addVertex(d.x, d.y, d.z).setColor(rgb);
    }

    private Vector3f point(float s, float t) {
        return new Vector3f(at[0]).lerp(at[1], s).lerp(new Vector3f(at[3]).lerp(at[2], s), t);
    }

    private float mix(int shift, float s, float t) {
        float a = Mth.lerp(s, colour[0] >>> shift & 255, colour[1] >>> shift & 255), b = Mth.lerp(s, colour[3] >>> shift & 255, colour[2] >>> shift & 255);
        return Mth.lerp(t, a, b);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }
}
