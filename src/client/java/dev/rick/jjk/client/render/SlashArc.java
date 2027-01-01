package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * What a sword cut leaves in the air: a crescent along the path of the point. It races from one end of the cut to the other
 * with its tail coming after it, thickest just behind its head and drawn to a needle at both ends. Outward it ends in one
 * hard white line; inward it breaks up into the streaks the steel dragged, deepening from white through its colour, and these tear
 * apart as it dies. It is painted, not only added as light, so it holds against a bright sky.
 */
public final class SlashArc {
    private static final int ALONG = 56, LANES = 18;

    private SlashArc() {}

    /** A cut {@code age} ticks old, over in {@code life}. {@code tip} and {@code base} (pose-local) are the paths of the blade's two ends. */
    public static void cut(OrderedSubmitNodeCollector dark, OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] tip, Vector3f[] base, float age, float life, float[] col, float depth, long seed) {
        float head = Mth.clamp(0.4f + 0.6f * age / 1.1f, 0, 1);
        float k = Mth.clamp((age - 0.9f) / (life - 0.9f), 0, 1);
        // The tail starts slowly, then runs after the head; what is left thins and tears.
        float tail = 0.88f * k * k * (3 - 2 * k);
        draw(dark, c, ps, tip, base, head, tail, k, col, depth * (1 - 0.6f * k), 1 - Mth.clamp((k - 0.75f) / 0.25f, 0, 1), seed);
    }

    /**
     * The crescent between {@code tail} and {@code head} (0..1 along the path), {@code depth} of the blade deep at its
     * thickest, {@code wear} 0 whole .. 1 all but torn away.
     */
    public static void draw(OrderedSubmitNodeCollector dark, OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] tip, Vector3f[] base, float head, float tail, float wear, float[] col, float depth, float alpha, long seed) {
        if (alpha <= 0.01f || head - tail < 0.02f || tip.length < 3) return;
        Vector3f[][] path = even(tip, base);
        if (Cubes.on()) {
            cubes(c, ps, path, head, tail, wear, col, depth, alpha, seed);
            return;
        }
        Vector3f[] edge = new Vector3f[ALONG];
        Vector3f[][] at = new Vector3f[ALONG][LANES + 1];
        float[][] a = new float[ALONG][LANES + 1];
        float[] th = new float[ALONG], line = new float[ALONG], glow = new float[ALONG], ga = new float[ALONG], ia = new float[ALONG], shade = new float[ALONG];
        float span = 0;
        for (int i = 0; i < path[0].length; i++) span += path[0][i].distance(path[1][i]) / path[0].length;
        for (int i = 0; i < ALONG; i++) {
            float s = i / (ALONG - 1f), v = Mth.lerp(s, tail, head);
            Vector3f e = sample(path[0], v), b = sample(path[1], v);
            // Thickest two thirds of the way to the head.
            th[i] = (float) Math.pow(Math.max(0, Mth.sin(Mth.PI * (float) Math.pow(s, 1.6))), 0.85);
            edge[i] = e;
            for (int j = 0; j <= LANES; j++) {
                float q = j / (float) LANES;
                at[i][j] = new Vector3f(e).lerp(b, depth * th[i] * q);
                // Each lane its own long, broken streak; the nearer the edge the longer it holds.
                float n = 0.65f * noise(seed + j * 131L, v * 5) + 0.35f * noise(seed + j * 57L + 7, v * 17);
                float cutoff = 0.12f + 0.95f * q + 0.75f * wear * (0.35f + q);
                float body = Mth.clamp((n + 0.62f - cutoff) * 4.5f, 0, 1);
                a[i][j] = alpha * (j == LANES ? 0 : body * (1 - 0.6f * q)) * Math.min(1, th[i] * 5);
            }
            line[i] = span * 0.028f * th[i] * (1 - 0.45f * wear);
            glow[i] = span * 0.1f * th[i];
            ga[i] = 0.42f * alpha * (1 - 0.6f * wear);
            ia[i] = alpha;
            shade[i] = 0.4f * alpha * (1 - wear);
        }
        // (Steel deepens to blue, pink to magenta, gold to bronze.)
        float[] deep = col[0] > col[1] ? new float[] {col[0] * 0.62f, col[1] * 0.28f, col[2] * 0.52f} : new float[] {col[0] * 0.32f, col[1] * 0.42f, col[2] * 0.62f};
        // A dark edge round it, so the white stands out whatever is behind it.
        Glow.inkBand(dark, ps, edge, scaled(line, 3.2f), 0.35f, 0.03f, 0.05f, 0.12f, shade);
        Glow.painted(dark, ps, buf -> {
            for (int i = 0; i + 1 < ALONG; i++) for (int j = 0; j < LANES; j++) {
                if (a[i][j] + a[i + 1][j] + a[i][j + 1] + a[i + 1][j + 1] <= 0.01f) continue;
                vertex(buf, at[i][j], j, a[i][j], col, deep);
                vertex(buf, at[i + 1][j], j, a[i + 1][j], col, deep);
                vertex(buf, at[i + 1][j + 1], j + 1, a[i + 1][j + 1], col, deep);
                vertex(buf, at[i][j + 1], j + 1, a[i][j + 1], col, deep);
            }
        });
        Glow.inkBand(c, ps, edge, line, 0.7f, 1f, 1f, 1f, ia);
        Glow.ribbon(c, ps, edge, glow, ga, col[0], col[1], col[2]);
    }

    /**
     * The same crescent built of cubes, in rows along the path: a white row at the edge, the cut's colour behind it and its
     * deep shade inside, full behind the head and broken toward the tail. Worn, the inner rows go first, and what comes
     * loose drifts off the way the blade went.
     */
    private static void cubes(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[][] path, float head, float tail, float wear, float[] col, float depth, float alpha, long seed) {
        float length = 0, span = 0;
        for (int i = 0; i < path[0].length; i++) {
            if (i > 0) length += path[0][i].distance(path[0][i - 1]);
            span += path[0][i].distance(path[1][i]) / path[0].length;
        }
        if (length < 1e-3f) return;
        float cell = Math.max(length / 72, Mth.clamp(span * 0.055f, 0.03f, 0.16f));
        int along = Math.max(6, (int) (length / cell)), white = 0xFFFFFF, mid = Cubes.rgb(col[0], col[1], col[2]),
                deep = col[0] > col[1] ? Cubes.rgb(col[0] * 0.62f, col[1] * 0.28f, col[2] * 0.52f) : Cubes.rgb(col[0] * 0.32f, col[1] * 0.42f, col[2] * 0.62f);
        int rows = Mth.clamp((int) (span * depth / cell), 2, 7);
        float way = span * depth;
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < along; i++) {
                float v = (i + 0.5f) / along;
                if (v < tail || v > head) continue;
                float s = (v - tail) / Math.max(1e-3f, head - tail), th = (float) Math.pow(Math.max(0, Mth.sin(Mth.PI * (float) Math.pow(s, 1.6))), 0.85);
                if (th < 0.05f) continue;
                Vector3f e = sample(path[0], v), b = sample(path[1], v), on = sample(path[0], Math.min(1, v + 0.02f)).sub(e);
                if (on.lengthSquared() > 1e-10f) on.normalize();
                Vector3f in = new Vector3f(b).sub(e);
                if (in.lengthSquared() > 1e-10f) in.normalize();
                for (int j = 0; j < rows; j++) {
                    float q = j / (float) rows, far = j * cell * 0.95f;
                    if (far > way * th) break;
                    float n = hash(seed + j * 131L, i);
                    if (j > 0 && n < 0.9f * q + 0.9f * wear * (0.4f + q) + 0.35f * (1 - s)) continue;
                    float loose = wear * wear * cell * (1 + 5 * hash(seed + j * 17L, i + 5)), h = cell * 0.5f * (j == 0 ? 0.62f + 0.38f * th : 0.96f - 0.35f * q) * Math.min(1, th * 2.5f) * (1 - 0.65f * wear) * Mth.sqrt(Math.min(1, alpha));
                    pen.cube(e.x + in.x * far + on.x * loose, e.y + in.y * far + on.y * loose, e.z + in.z * far + on.z * loose, h,
                            j == 0 ? white : Cubes.shade(j == 1 ? dev.rick.jjk.client.fx.Voxels.mix(white, mid, 0.55f) : q < 0.55f ? mid : deep, n));
                }
            }
        });
    }

    /** A blade of light between its edge and its back, in cubes: white along the edge, its colour behind, thinning out. */
    static void slab(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] edge, Vector3f[] in, float[] th, float line, float[] col, float alpha) {
        if (alpha < 0.03f) return;
        float length = 0, wide = 0;
        for (int i = 0; i < edge.length; i++) {
            if (i > 0) length += edge[i].distance(edge[i - 1]);
            wide = Math.max(wide, edge[i].distance(in[i]));
        }
        float cell = Math.max(length / 90, Mth.clamp(Math.max(line * 1.6f, wide * 0.2f), 0.03f, 0.2f)), k = Mth.sqrt(Math.min(1, alpha));
        int along = Math.max(4, (int) (length / cell)), mid = Cubes.rgb(col[0], col[1], col[2]);
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < along; i++) {
                float v = (i + 0.5f) / along, x = v * (th.length - 1), t = Mth.lerp(x - (int) x, th[(int) x], th[Math.min(th.length - 1, (int) x + 1)]);
                if (t < 0.06f) continue;
                Vector3f e = sample(edge, v), b = sample(in, v);
                int rows = Math.max(1, Math.min(6, Math.round(e.distance(b) / cell) + 1));
                for (int j = 0; j < rows; j++) {
                    float q = j / (float) rows, n = Cubes.hash(i, j + 7);
                    if (j > 0 && n < q * 0.8f + 0.5f * (1 - alpha)) continue;
                    pen.cube(Mth.lerp(q, e.x, b.x), Mth.lerp(q, e.y, b.y), Mth.lerp(q, e.z, b.z), cell * 0.5f * k * (1 - 0.4f * q) * Math.min(1, 0.3f + t), j == 0 ? 0xFFFFFF : Cubes.shade(mid, n));
                }
            }
        });
    }

    /** White at the edge, through its colour, to a deep shade of it at the inside. */
    private static void vertex(Glow.Painter buf, Vector3f p, int lane, float a, float[] col, float[] deep) {
        float q = lane / (float) LANES, w = Mth.clamp(1 - q / 0.45f, 0, 1), d = Mth.clamp((q - 0.45f) / 0.55f, 0, 1);
        buf.vertex(p, mix(col[0], deep[0], d, w), mix(col[1], deep[1], d, w), mix(col[2], deep[2], d, w), a);
    }

    private static float mix(float col, float deep, float d, float white) {
        return Mth.lerp(white, Mth.lerp(d, col, deep), 1f);
    }

    /** Both paths laid out evenly along the point's, and smoothed: one clean curve, with no corners from the keys of the clip. */
    private static Vector3f[][] even(Vector3f[] tip, Vector3f[] base) {
        int n = tip.length, m = 40;
        float[] far = new float[n];
        for (int i = 1; i < n; i++) far[i] = far[i - 1] + tip[i].distance(tip[i - 1]) + 1e-5f;
        Vector3f[][] out = new Vector3f[2][m];
        for (int k = 0, i = 0; k < m; k++) {
            float d = far[n - 1] * k / (m - 1);
            while (i < n - 2 && far[i + 1] < d) i++;
            float u = Mth.clamp((d - far[i]) / (far[i + 1] - far[i]), 0, 1);
            out[0][k] = new Vector3f(tip[i]).lerp(tip[i + 1], u);
            out[1][k] = new Vector3f(base[i]).lerp(base[i + 1], u);
        }
        for (Vector3f[] p : out) for (int pass = 0; pass < 14; pass++) {
            Vector3f before = new Vector3f(p[0]);
            for (int k = 1; k < m - 1; k++) {
                Vector3f was = new Vector3f(p[k]);
                p[k].mul(0.5f).add(before.mul(0.25f)).add(new Vector3f(p[k + 1]).mul(0.25f));
                before = was;
            }
        }
        return out;
    }

    private static Vector3f sample(Vector3f[] p, float v) {
        float x = Mth.clamp(v, 0, 1) * (p.length - 1);
        int i = Math.min(p.length - 2, (int) x);
        return new Vector3f(p[i]).lerp(p[i + 1], x - i);
    }

    private static float noise(long seed, float x) {
        int i = Mth.floor(x);
        float u = x - i;
        return Mth.lerp(u * u * (3 - 2 * u), hash(seed, i), hash(seed, i + 1));
    }

    private static float hash(long seed, int i) {
        long h = (seed * 31 + i) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return ((h >>> 40) & 0xFFFF) / 65536f;
    }

    private static float[] scaled(float[] v, float k) {
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] * k;
        return out;
    }
}
