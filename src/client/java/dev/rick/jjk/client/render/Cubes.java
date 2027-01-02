package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.fx.Voxels;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Every shape {@link Glow} knows, built from solid cubes instead of light: what the mod draws while voxels are on. A cube
 * can't be see-through, so what was brightness becomes size and number: a faint glow is a few small motes, a strong one a
 * dense clump. Cubes shrink away from the camera, so none of it ever fills the view.
 *
 * <p>Sizes go in sixteenths (a Minecraft texture's pixel), and lines and rings step from cell to cell of that size.
 */
public final class Cubes {
    /** Most cubes one shape may take. */
    private static final int MOST = 220;
    /** Set while the old look is wanted for one thing drawn (a scene's screen-filling light, which is not an effect). */
    private static boolean off;

    private Cubes() {}

    static boolean on() {
        return !off && Voxels.on();
    }

    /** Draws something the smooth way even with voxels on. */
    public static void smooth(Runnable what) {
        boolean was = off;
        off = true;
        try {
            what.run();
        } finally {
            off = was;
        }
    }

    /** Puts cubes down: middle, half its side, colour. */
    public interface Pen {
        void cube(float x, float y, float z, float half, int rgb);
    }

    public interface Drawing {
        void draw(Pen pen);
    }

    private static final float[] LIT = {1f, 0.55f, 0.82f, 0.82f, 0.7f, 0.7f};

    /** Draws cubes in the pose's space: only the sides the camera can see, and smaller the nearer they come to it. */
    public static void draw(OrderedSubmitNodeCollector c, PoseStack ps, Drawing what) {
        // (While two domains are at each other's throats, nothing comes between them and whoever is watching.)
        draw(c, ps, what, dev.rick.jjk.client.clash.ClashFocus.active() ? dev.rick.jjk.client.clash.ClashFocus.ROOM : 0);
    }

    /** What lies on the ground, which is in nobody's way. */
    static void floor(OrderedSubmitNodeCollector c, PoseStack ps, Drawing what) {
        draw(c, ps, what, 0);
    }

    private static void draw(OrderedSubmitNodeCollector c, PoseStack ps, Drawing what, float room) {
        Matrix4f m = new Matrix4f(ps.last().pose());
        // A pose squashed flat has no inside to see it from.
        Vector3f eye = Math.abs(m.determinant()) < 1e-9f ? null : Glow.cameraLocal(ps);
        float scale = eye == null ? 1 : m.getScale(new Vector3f()).x;
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            VertexConsumer out = Glow.marked(buf);
            what.draw((x, y, z, h, rgb) -> {
                if (h < 0.004f) return;
                int faces = 63;
                if (eye != null) {
                    float dx = eye.x - x, dy = eye.y - y, dz = eye.z - z;
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz) * scale - 0.7f;
                    if (d <= 0) return;
                    h = Math.min(h, d * 0.09f / scale);
                    if (room > 0) h = Math.min(h, (d - room) * 0.12f / scale);
                    if (h < 0.004f) return;
                    faces = (dy > h ? 1 : 0) | (dy < -h ? 2 : 0) | (dx > h ? 4 : 0) | (dx < -h ? 8 : 0) | (dz > h ? 16 : 0) | (dz < -h ? 32 : 0);
                }
                box(pose, out, x - h, y - h, z - h, x + h, y + h, z + h, rgb, faces);
            });
        });
    }

    private static void box(PoseStack.Pose p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int faces) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, bl = rgb & 255;
        // What is bright is lit nearly the same all round.
        float even = Math.max(r, Math.max(g, bl)) / 255f * 0.5f;
        for (int k = 0; k < 6; k++) {
            if ((faces >> k & 1) == 0) continue;
            float l = Mth.lerp(even, LIT[k], 1f);
            int col = 0xFF000000 | (int) (r * l) << 16 | (int) (g * l) << 8 | (int) (bl * l);
            switch (k) {
                case 0 -> face(p, b, col, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
                case 1 -> face(p, b, col, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
                case 2 -> face(p, b, col, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
                case 3 -> face(p, b, col, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
                case 4 -> face(p, b, col, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
                default -> face(p, b, col, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
            }
        }
    }

    private static void face(PoseStack.Pose p, VertexConsumer b, int col, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz) {
        b.addVertex(p, ax, ay, az).setColor(col);
        b.addVertex(p, bx, by, bz).setColor(col);
        b.addVertex(p, cx, cy, cz).setColor(col);
        b.addVertex(p, dx, dy, dz).setColor(col);
    }

    // ---------------------------------------------------------------- helpers

    static int rgb(float r, float g, float b) {
        return (int) (Mth.clamp(r, 0, 1) * 255) << 16 | (int) (Mth.clamp(g, 0, 1) * 255) << 8 | (int) (Mth.clamp(b, 0, 1) * 255);
    }

    /** The colour, a little lighter or darker from cube to cube: flat colour reads as plastic. */
    static int shade(int rgb, float by) {
        float k = 0.8f + 0.4f * by;
        return Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
    }

    public static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    /** A size in whole sixteenths of a block (finer when it is very small). */
    static float cell(float size) {
        if (size < 1 / 16f) return Math.max(1 / 64f, Math.round(size * 64) / 64f);
        return size < 0.25f ? Math.round(size * 16) / 16f : Math.round(size * 8) / 8f;
    }

    /** What added light in that colour amounts to, 0..1: how much of a cube it is worth. */
    private static float worth(float r, float g, float b, float a) {
        return (float) Math.sqrt(Mth.clamp(a * Math.max(r, Math.max(g, b)), 0, 1));
    }

    private static boolean white(float r, float g, float b) {
        return Math.min(r, Math.min(g, b)) > 0.88f;
    }

    private static float time() {
        return (System.nanoTime() / 50_000_000L) % 100_000;
    }

    // ---------------------------------------------------------------- shapes

    /** A soft light: motes hanging round the middle, bigger and closer together toward it. */
    static void halo(OrderedSubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float a) {
        float k = worth(r, g, b, a);
        if (k < 0.05f || radius < 0.02f) return;
        int n = Mth.clamp((int) ((8 + radius * 7) * (0.35f + 0.65f * k)), 6, 70), col = rgb(r, g, b), seed = col * 31 + 7;
        float big = Mth.clamp(radius * 0.13f, 0.02f, 0.3f) * (0.35f + 0.65f * k), turn = time() * 0.02f;
        draw(c, ps, pen -> {
            for (int i = 0; i < n; i++) {
                float out = (float) Math.pow((i + 0.5f) / n, 0.8f), y = 1 - 2 * hash(i, seed), q = Mth.sqrt(1 - y * y), an = i * 2.39996f + turn * (1.2f - out);
                float d = out * radius * 0.85f;
                pen.cube(Mth.cos(an) * q * d, y * d, Mth.sin(an) * q * d, big * 0.5f * (1.15f - out) * (0.7f + 0.6f * hash(i, 3)), shade(col, hash(i, 9)));
            }
        });
    }

    /** A ball: {@code cover} of its surface filled, the rest gaps that show what is inside. */
    static void ball(OrderedSubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float cover) {
        if (radius < 0.02f || cover < 0.03f) return;
        int n = Mth.clamp((int) (3 + radius * 3), 3, 8), col = rgb(r, g, b), beat = (int) (time() / 3);
        float cell = radius / (n - 0.2f);
        draw(c, ps, pen -> {
            for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++) {
                int d = x * x + y * y + z * z;
                if (d > n * n || d < (n - 1.3f) * (n - 1.3f)) continue;
                int id = x * 73 + y * 179 + z * 283;
                if (hash(id, beat) > cover) continue;
                pen.cube(x * cell, y * cell, z * cell, cell * 0.5f, shade(col, hash(id, 1)));
            }
        });
    }

    /** A bubble: loose cubes over its outline as the camera sees it. */
    static void bubble(OrderedSubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float a, Vector3f toCamera) {
        float k = worth(r, g, b, a);
        if (k < 0.05f || radius < 0.05f) return;
        // (From inside there is no outline.)
        if (toCamera.length() < radius) return;
        Vector3f to = new Vector3f(toCamera).normalize();
        int n = Mth.clamp((int) (60 + radius * 26), 60, 520), col = rgb(r, g, b);
        float size = Mth.clamp(radius * 0.055f, 0.03f, 0.45f) * k;
        draw(c, ps, pen -> {
            for (int i = 0; i < n; i++) {
                float y = 1 - 2 * (i + 0.5f) / n, q = Mth.sqrt(1 - y * y), an = i * 2.39996f, x = Mth.cos(an) * q, z = Mth.sin(an) * q;
                float edge = 1 - Math.abs(x * to.x + y * to.y + z * to.z);
                if (edge < 0.45f) continue;
                pen.cube(x * radius, y * radius, z * radius, size * 0.5f * edge * (0.7f + 0.6f * hash(i, 5)), shade(col, hash(i, 2)));
            }
        });
    }

    /** Part of a ring in the XZ plane, stepping from cell to cell. {@code part} 1: all the way round. */
    static void ring(OrderedSubmitNodeCollector c, PoseStack ps, float radius, float width, float from, float part, float r, float g, float b, float a, boolean light) {
        float k = light ? worth(r, g, b, a) : (float) Math.sqrt(Mth.clamp(a, 0, 1));
        if (k < 0.05f || radius < 0.02f || part <= 0.001f) return;
        float round = Mth.TWO_PI * radius * part, cell = cell(Mth.clamp(width * 0.5f, 0.02f, 0.6f));
        // A thin ring a long way round: spaced out, not thousands of them.
        int n = Mth.clamp((int) (round / cell), 4, MOST), col = rgb(r, g, b);
        boolean core = white(r, g, b);
        draw(c, ps, pen -> {
            int lx = Integer.MIN_VALUE, lz = lx;
            for (int i = 0; i < n; i++) {
                float an = from + Mth.TWO_PI * part * i / n;
                float out = radius + (core ? 0 : (hash(i, 4) - 0.5f) * width * 0.7f);
                int x = Math.round(Mth.cos(an) * out / cell), z = Math.round(Mth.sin(an) * out / cell);
                if (x == lx && z == lz) continue;
                lx = x;
                lz = z;
                pen.cube(x * cell, core ? cell * 0.35f : 0, z * cell, cell * 0.5f * k * (core ? 1 : 0.6f + 0.5f * hash(i, 8)), shade(col, hash(i, 6)));
            }
        });
    }

    /** What a line is worth at a point along it. */
    interface Along {
        float at(float t);
    }

    /**
     * A chain of cubes from the origin along +Z. White runs down the middle as a solid core; any other colour is wrapped
     * round it in loose cubes, so a beam drawn as a colour with a white line in it still shows both.
     */
    static void line(OrderedSubmitNodeCollector c, PoseStack ps, float length, float half, float r, float g, float b, Along worth, boolean core) {
        if (length < 0.01f || half < 0.003f) return;
        float h = core ? half * 0.8f : half * 0.45f;
        int n = Mth.clamp((int) (length / Math.max(0.02f, h * (core ? 1.9f : 1.1f))), 1, core ? 110 : MOST), col = rgb(r, g, b), beat = (int) (time() / 2);
        draw(c, ps, pen -> {
            for (int i = 0; i < n; i++) {
                float t = (i + 0.5f) / n, k = Mth.sqrt(Mth.clamp(worth.at(t), 0, 1));
                if (k < 0.06f) continue;
                float an = hash(i, beat) * Mth.TWO_PI, off = core ? 0 : half * 0.6f * k;
                pen.cube(Mth.cos(an) * off, Mth.sin(an) * off, t * length, h * k * (core ? 1 : 0.7f + 0.6f * hash(i, 5)), shade(col, hash(i, 6)));
            }
        });
    }

    /** A line through points, each with its own half-width and worth: it steps from cell to cell. */
    static void path(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float[] widths, float[] alphas, float r, float g, float b, boolean light) {
        if (pts.length < 2) return;
        float bright = light ? Math.max(r, Math.max(g, b)) : 1, most = 0, length = 0;
        for (int i = 0; i < pts.length; i++) {
            most = Math.max(most, widths[i]);
            if (i > 0) length += pts[i].distance(pts[i - 1]);
        }
        if (most < 0.003f || bright < 0.02f) return;
        boolean core = !light || white(r, g, b);
        float step = Math.max(length / MOST, Math.max(0.015f, most * (core ? 1.1f : 0.8f)));
        int col = rgb(r, g, b);
        draw(c, ps, pen -> {
            float left = 0;
            int id = 0;
            for (int i = 0; i + 1 < pts.length; i++) {
                Vector3f p = pts[i], q = pts[i + 1];
                float len = p.distance(q);
                if (len < 1e-5f) continue;
                for (; left < len; left += step, id++) {
                    float t = left / len, w = Mth.lerp(t, widths[i], widths[i + 1]), k = Mth.sqrt(Mth.clamp(Mth.lerp(t, alphas[i], alphas[i + 1]) * bright, 0, 1));
                    if (k < 0.06f || w < 0.002f) continue;
                    float off = core ? 0 : w * 0.7f, h = w * (core ? 0.75f : 0.5f) * k;
                    pen.cube(Mth.lerp(t, p.x, q.x) + (hash(id, 1) - 0.5f) * off, Mth.lerp(t, p.y, q.y) + (hash(id, 2) - 0.5f) * off, Mth.lerp(t, p.z, q.z) + (hash(id, 3) - 0.5f) * off,
                            h * (0.8f + 0.4f * hash(id, 5)), shade(col, hash(id, 6)));
                }
                left -= len;
            }
        });
    }

    /** Lightning in one colour with another at its edges: a run of cubes, one in three the edge's, standing out a little. */
    static void lightning(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float width, float[] core, @org.jetbrains.annotations.Nullable float[] rim, float alpha) {
        float length = 0;
        for (int i = 1; i < pts.length; i++) length += pts[i].distance(pts[i - 1]);
        if (length < 1e-3f || alpha < 0.03f) return;
        float whole = length, cell = Math.max(0.03f, width * 1.5f), step = Math.max(length / 130, cell * 0.9f), k = Mth.sqrt(Math.min(1, alpha));
        int in = rgb(core[0], core[1], core[2]), out = rim == null ? in : rgb(rim[0], rim[1], rim[2]);
        draw(c, ps, pen -> {
            float left = 0, gone = 0;
            int id = 0;
            for (int i = 0; i + 1 < pts.length; i++) {
                Vector3f p = pts[i], q = pts[i + 1];
                float len = p.distance(q);
                for (; left < len; left += step, id++) {
                    float t = left / Math.max(1e-5f, len), h = cell * 0.55f * k * Math.max(0.25f, 1 - 0.75f * (gone + left) / whole);
                    float x = Mth.lerp(t, p.x, q.x), y = Mth.lerp(t, p.y, q.y), z = Mth.lerp(t, p.z, q.z);
                    pen.cube(x, y, z, h, in);
                    if (rim != null && id % 2 == 0)
                        pen.cube(x + (hash(id, 1) - 0.5f) * h * 2.6f, y + (hash(id, 2) - 0.5f) * h * 2.6f, z + (hash(id, 3) - 0.5f) * h * 2.6f, h * 0.7f, shade(out, hash(id, 6)));
                }
                left -= len;
                gone += len;
            }
        });
    }

    /** A dark cloud: a clump of cubes that churns. */
    static void cloud(OrderedSubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float a, long seed, float time) {
        if (a < 0.04f || radius < 0.02f) return;
        int n = Mth.clamp((int) (10 + radius * 9), 10, 46), col = rgb(r, g, b), s = (int) (seed ^ seed >>> 32);
        float k = Mth.sqrt(Math.min(1, a)), big = Math.min(radius * 0.3f, 0.45f) * k;
        draw(c, ps, pen -> {
            for (int i = 0; i < n; i++) {
                float y = 1 - 2 * hash(i, s), q = Mth.sqrt(1 - y * y), an = hash(i, s + 1) * Mth.TWO_PI + time * 0.03f * (hash(i, s + 2) - 0.5f), d = radius * 0.8f * Mth.sqrt(hash(i, s + 3));
                pen.cube(Mth.cos(an) * q * d, y * d, Mth.sin(an) * q * d, big * 0.5f * (1.3f - d / radius) * (0.8f + 0.2f * Mth.sin(time * 0.3f + i)), shade(col, hash(i, 7)));
            }
        });
    }

    /** The surface a blade swept: cubes across it, more toward its edge. */
    static void swept(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] base, Vector3f[] tip, float[] alphas, float r, float g, float b) {
        int col = rgb(r, g, b);
        draw(c, ps, pen -> {
            for (int i = 0; i < base.length; i++) {
                float k = worth(r, g, b, alphas[i]);
                if (k < 0.08f) continue;
                float len = base[i].distance(tip[i]), h = Mth.clamp(len * 0.05f, 0.015f, 0.07f) * k;
                for (int j = 0; j < 7; j++) {
                    float t = 1 - j / 7f;
                    if (hash(i * 7 + j, 3) > t * 1.1f) continue;
                    pen.cube(Mth.lerp(t, base[i].x, tip[i].x), Mth.lerp(t, base[i].y, tip[i].y), Mth.lerp(t, base[i].z, tip[i].z), h * (0.5f + 0.5f * t), shade(col, hash(i, j)));
                }
            }
        });
    }

    /** The walls of a square beam from {@code from} to {@code to} along {@code n}, {@code cover} of them filled. */
    static void prism(OrderedSubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float from, float to, Glow.Radius half, Glow.Shade shade,
                      Glow.Bend bend, float r, float g, float b, float a) {
        float widest = 0;
        for (int i = 0; i <= 8; i++) widest = Math.max(widest, (float) half.at(from + (to - from) * i / 8));
        if (widest < 0.01f || a < 0.03f) return;
        float cell = Math.max(widest * 0.4f, (to - from) / 60);
        int steps = Math.max(1, (int) ((to - from) / cell)), col = rgb(r, g, b), beat = (int) time();
        draw(c, ps, pen -> {
            for (int i = 0; i < steps; i++) {
                float s = from + (i + 0.5f) * (to - from) / steps, h = (float) half.at(s), k = worth(r, g, b, a * shade.at(s));
                if (h < 0.01f || k < 0.06f) continue;
                Vector3f o = bend == null ? null : bend.at(s);
                float x = n.x * s + (o == null ? 0 : o.x), y = n.y * s + (o == null ? 0 : o.y), z = n.z * s + (o == null ? 0 : o.z);
                for (int j = 0; j < 8; j++) {
                    if (hash(i * 8 + j, beat) > k) continue;
                    float p = j < 3 ? j - 1 : j == 3 ? 1 : j < 7 ? 5 - j : -1, q = j < 3 ? -1 : j == 3 ? 0 : j < 7 ? 1 : 0;
                    pen.cube(x + (u.x * p + v.x * q) * h, y + (u.y * p + v.y * q) * h, z + (u.z * p + v.z * q) * h, Math.min(h * 0.45f, cell * 0.6f), shade(col, hash(i, j)));
                }
            }
        });
    }
}
