package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What is left of a model of boxes between two planes, closed where it was cut: the model is drawn into this, and only that slab of it
 * comes out, wherever {@code to} has taken it. (Every six faces that come in are one box.)
 */
final class Slabs implements VertexConsumer, dev.rick.jjk.client.model.Moves {
    /** The side of it that {@code n} points to is beyond it. */
    record Plane(Vector3f n, float d) {
        float side(float[] p) {
            return n.x * p[0] + n.y * p[1] + n.z * p[2] - d;
        }
    }

    private final VertexConsumer out;
    private final Plane under, over;
    private final Matrix4f to;
    private final int inside;
    // x y z u v nx ny nz
    private final List<float[]> face = new ArrayList<>(4);
    private final List<List<float[]>> rims = List.of(new ArrayList<>(), new ArrayList<>());
    private float[] at;
    private int faces, color = -1, light, overlay;

    /** Between {@code under} and {@code over} (null: no end to it on that side); {@code inside}: the color of what the cut shows. */
    Slabs(VertexConsumer out, Plane under, Plane over, Matrix4f to, int inside) {
        this.out = out;
        this.under = under;
        this.over = over;
        this.to = to;
        this.inside = inside;
    }

    private static List<float[]> clip(List<float[]> poly, Plane by, float sign, List<float[]> rim) {
        if (by == null || poly.isEmpty()) return poly;
        List<float[]> kept = new ArrayList<>(poly.size() + 2);
        for (int i = 0; i < poly.size(); i++) {
            float[] p = poly.get(i), q = poly.get((i + 1) % poly.size());
            float a = by.side(p) * sign, b = by.side(q) * sign;
            if (a >= 0) kept.add(p);
            if (a >= 0 == b >= 0) continue;
            float k = a / (a - b);
            float[] m = new float[8];
            for (int j = 0; j < 8; j++) m[j] = p[j] + (q[j] - p[j]) * k;
            kept.add(m);
            rim.add(m);
        }
        return kept;
    }

    private void whole() {
        List<float[]> left = clip(clip(new ArrayList<>(face), under, 1, rims.get(0)), over, -1, rims.get(1));
        face.clear();
        fan(left, color);
        if (++faces % 6 == 0) {
            cap(rims.get(0), under, over, -1);
            cap(rims.get(1), over, under, 1);
        }
    }

    /** The cut face of one box, as the points round it. */
    private void cap(List<float[]> rim, Plane at, Plane other, float way) {
        if (at != null && rim.size() >= 3) {
            Vector3f mid = new Vector3f(), x = new Vector3f(), n = at.n;
            for (float[] p : rim) mid.add(p[0], p[1], p[2]);
            mid.div(rim.size());
            for (float[] p : rim) if (x.set(p[0], p[1], p[2]).sub(mid).lengthSquared() > 1e-7f) break;
            x.normalize();
            Vector3f y = new Vector3f(n).cross(x).normalize(), ax = x, d = new Vector3f();
            List<float[]> round = new ArrayList<>(rim);
            round.sort(java.util.Comparator.comparingDouble(p -> {
                d.set(p[0], p[1], p[2]).sub(mid);
                return Math.atan2(d.dot(y), d.dot(ax));
            }));
            List<float[]> flat = new ArrayList<>(round.size());
            for (float[] p : round) flat.add(new float[] {p[0], p[1], p[2], rim.getFirst()[3], rim.getFirst()[4], n.x * way, n.y * way, n.z * way});
            flat = clip(flat, other, way, new ArrayList<>());
            fan(flat, inside);
            java.util.Collections.reverse(flat);
            fan(flat, inside);
        }
        rim.clear();
    }

    private void fan(List<float[]> poly, int color) {
        for (int i = 1; i + 1 < poly.size(); i += 2) {
            put(poly.getFirst(), color);
            put(poly.get(i), color);
            put(poly.get(i + 1), color);
            put(poly.get(Math.min(i + 2, poly.size() - 1)), color);
        }
    }

    private void put(float[] p, int color) {
        Vector3f w = to.transformPosition(new Vector3f(p[0], p[1], p[2])), n = to.transformDirection(new Vector3f(p[5], p[6], p[7]));
        out.addVertex(w.x, w.y, w.z, color, p[3], p[4], overlay, light, n.x, n.y, n.z);
    }

    // ---------------------------------------------------------------- what comes in

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        at = new float[] {x, y, z, 0, 0, 0, 1, 0};
        face.add(at);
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
    public VertexConsumer setUv(float u, float v) {
        at[3] = u;
        at[4] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        overlay = u & 0xFFFF | v << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        light = u & 0xFFFF | v << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }

    /** (The last thing a corner is given.) */
    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        at[5] = x;
        at[6] = y;
        at[7] = z;
        if (face.size() == 4) whole();
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }
}
