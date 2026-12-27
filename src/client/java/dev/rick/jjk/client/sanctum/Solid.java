package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Something that can be cut: convex parts of flat faces, and {@link #cut} gives what is on each side of a plane, whole again, with
 * the fresh cut showing. Textured from an atlas of four strips, a block wide and four long each ({@link #WOOD} and so on;
 * tools/gen_sanctum_assets.py: solids()).
 */
final class Solid {
    static final int WOOD = 0, STAVES = 1, ROPE = 2, FRESH = 3;
    private static final float E = 1e-5f;

    private record Face(Vector3f[] at, Vector3f n, float[] uv) {}

    private final List<List<Face>> parts = new ArrayList<>();

    /** A post of {@code sides} sides standing on end, {@code r} thick, from {@code y0} to {@code y1}, about {@code x}, {@code z}. */
    Solid post(int of, int sides, float r, float x, float z, float y0, float y1) {
        Vector3f[] lo = new Vector3f[sides], hi = new Vector3f[sides];
        for (int i = 0; i < sides; i++) {
            double a = 2 * Math.PI * (i + 0.5) / sides;
            lo[i] = new Vector3f(x + r * (float) Math.cos(a), y0, z + r * (float) Math.sin(a));
            hi[i] = new Vector3f(lo[i]).setComponent(1, y1);
        }
        List<Face> f = new ArrayList<>();
        float w = (float) (2 * r * Math.sin(Math.PI / sides));
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float u = (i * w * 0.83f + x * 0.37f + 9) % Math.max(0.01f, 1 - w), v = Math.abs(y0 * 0.7f + x * 1.3f + z) % 1.5f;
            Vector3f n = new Vector3f(lo[i]).add(lo[j]).mul(0.5f).sub(x, y0, z).normalize();
            f.add(new Face(new Vector3f[] {new Vector3f(lo[i]), new Vector3f(hi[i]), new Vector3f(hi[j]), new Vector3f(lo[j])}, n, new float[] {u(of, u), v / 4, u(of, u), (v + y1 - y0) / 4, u(of, u + w), (v + y1 - y0) / 4, u(of, u + w), v / 4}));
        }
        f.add(cap(lo, new Vector3f(0, -1, 0), of == WOOD ? FRESH : of));
        f.add(cap(hi, new Vector3f(0, 1, 0), of == WOOD ? FRESH : of));
        parts.add(f);
        return this;
    }

    /** One laid along x instead, its middle at {@code y}. */
    Solid bar(int of, int sides, float r, float y, float z, float x0, float x1) {
        Solid s = new Solid().post(of, sides, r, 0, 0, x0, x1);
        for (Face f : s.parts.getFirst()) {
            for (Vector3f p : f.at) p.set(p.y, y + p.x, z + p.z);
            f.n.set(f.n.y, f.n.x, f.n.z);
        }
        parts.addAll(s.parts);
        return this;
    }

    private static float u(int of, float u) {
        return (of + Math.min(0.995f, Math.max(0.005f, u))) / 4;
    }

    private static Face cap(Vector3f[] ring, Vector3f n, int of) {
        Vector3f c = new Vector3f();
        for (Vector3f p : ring) c.add(p);
        c.div(ring.length);
        Vector3f a = Math.abs(n.y) > 0.8f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), s = new Vector3f(n).cross(a).normalize(), up = new Vector3f(s).cross(n);
        // (End grain: a round of it, whatever it was cut off.)
        float[] uv = new float[ring.length * 2];
        Vector3f[] at = new Vector3f[ring.length];
        for (int i = 0; i < ring.length; i++) {
            at[i] = new Vector3f(ring[i]);
            Vector3f d = new Vector3f(ring[i]).sub(c);
            uv[2 * i] = u(of, 0.5f + d.dot(s) * 0.98f);
            uv[2 * i + 1] = 0.125f + Math.clamp(d.dot(up), -0.49f, 0.49f) / 4;
        }
        return new Face(at, new Vector3f(n), uv);
    }

    /** What is under the plane through {@code p} square to {@code n}, and what is over it. */
    Solid[] cut(Vector3f p, Vector3f n) {
        n = new Vector3f(n).normalize();
        Solid[] out = {new Solid(), new Solid()};
        for (List<Face> part : parts) for (int side = 0; side < 2; side++) {
            float s = side == 0 ? -1 : 1;
            List<Face> kept = new ArrayList<>();
            List<Vector3f> edge = new ArrayList<>();
            for (Face f : part) {
                List<Vector3f> at = new ArrayList<>();
                List<float[]> uv = new ArrayList<>();
                int m = f.at.length;
                for (int i = 0; i < m; i++) {
                    int j = (i + 1) % m;
                    float a = s * new Vector3f(f.at[i]).sub(p).dot(n), b = s * new Vector3f(f.at[j]).sub(p).dot(n);
                    float[] ua = {f.uv[2 * i], f.uv[2 * i + 1]}, ub = {f.uv[2 * j], f.uv[2 * j + 1]};
                    if (a >= -E) {
                        at.add(new Vector3f(f.at[i]));
                        uv.add(ua);
                    }
                    if (a > E && b < -E || a < -E && b > E) {
                        float k = a / (a - b);
                        Vector3f x = new Vector3f(f.at[i]).lerp(f.at[j], k);
                        at.add(x);
                        uv.add(new float[] {ua[0] + (ub[0] - ua[0]) * k, ua[1] + (ub[1] - ua[1]) * k});
                        edge.add(x);
                    }
                }
                if (at.size() < 3) continue;
                float[] flat = new float[uv.size() * 2];
                for (int i = 0; i < uv.size(); i++) {
                    flat[2 * i] = uv.get(i)[0];
                    flat[2 * i + 1] = uv.get(i)[1];
                }
                kept.add(new Face(at.toArray(Vector3f[]::new), f.n, flat));
            }
            if (kept.isEmpty()) continue;
            if (edge.size() >= 3) {
                Vector3f c = new Vector3f(), out1 = new Vector3f(n).mul(-s);
                for (Vector3f e : edge) c.add(e);
                c.div(edge.size());
                Vector3f a = Math.abs(n.y) > 0.8f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), u = new Vector3f(n).cross(a).normalize(), v = new Vector3f(n).cross(u);
                edge.sort(java.util.Comparator.comparingDouble(e -> Math.atan2(new Vector3f(e).sub(c).dot(v), new Vector3f(e).sub(c).dot(u))));
                kept.add(cap(edge.toArray(Vector3f[]::new), out1, FRESH));
            }
            out[side].parts.add(kept);
        }
        return out;
    }

    /** The middle of it. */
    Vector3f middle() {
        Vector3f c = new Vector3f();
        int n = 0;
        for (List<Face> p : parts) for (Face f : p) for (Vector3f a : f.at) {
            c.add(a);
            n++;
        }
        return n == 0 ? c : c.div(n);
    }

    void put(PoseStack.Pose pose, VertexConsumer b, int light) {
        for (List<Face> p : parts) for (Face f : p) {
            int m = f.at.length;
            // Which way round its corners go, seen from outside.
            Vector3f w = new Vector3f(f.at[1]).sub(f.at[0]).cross(new Vector3f(f.at[2]).sub(f.at[0]));
            boolean turn = w.dot(f.n) < 0;
            for (int i = 1; i + 1 < m; i += 2) {
                int[] q = {0, i, i + 1, i + 2 < m ? i + 2 : i + 1};
                for (int k = 0; k < 4; k++) {
                    int c = q[turn ? 3 - k : k];
                    b.addVertex(pose, f.at[c].x, f.at[c].y, f.at[c].z).setColor(-1).setUv(f.uv[2 * c], f.uv[2 * c + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                            .setNormal(pose, f.n.x, f.n.y, f.n.z);
                }
            }
        }
    }
}
