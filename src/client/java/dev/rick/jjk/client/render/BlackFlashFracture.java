package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * The Black Flash's signature frame: space itself fracturing at the point of contact. Thick, pitch-black, jagged
 * fractures erupt from the exact contact point and branch outward like shattered glass and black lightning, crimson
 * cursed energy burning along their edges and filling the gaps between them, a blinding white and pale-red flash behind
 * the impact, and a swirl of red-black haze round it all.
 *
 * <p>The pattern is generated once per flash as a tree in a plane facing the viewer (it is an anime frame: it always
 * reads face-on), anchored at the contact and pulled slightly toward the camera so the fractures read over the bodies.
 * Timeline (game ticks, smoothed by the frame's partial tick):
 * <ol>
 *   <li>0-1: the white flash, nothing else.</li>
 *   <li>1-3.5: the fractures race out from the contact (each branch follows its parent), the crimson spreads with them.</li>
 *   <li>3.5-hold: they hold at full size, re-jagging every tick so they crackle; the crimson pulses.</li>
 *   <li>then: they collapse, the tips retracting toward the contact as they thin, the crimson and haze fading after.</li>
 * </ol>
 */
public final class BlackFlashFracture {
    private static final float[] RED = {1f, 0.07f, 0.1f};
    private static final float[] DEEP_RED = {0.55f, 0.0f, 0.04f};
    private static final float[] PALE_RED = {1f, 0.72f, 0.7f};
    private static final int MAX = 6;

    /** One fracture: a polyline in the viewer's plane (x right, y up, blocks), its half-widths, and where it starts along the spread. */
    private record Branch(float[] x, float[] y, float[] w, float[] dist, float start, int depth) {
        float end() {
            return start + dist[dist.length - 1];
        }
    }

    private record Fracture(Vec3 at, List<Branch> branches, float reach, float scale, boolean lethal, long start, long seed,
                            Held held) {}

    /** How it stands in the world once cubes have drawn it: facing whoever saw it first, and no bigger than they had room for. */
    private static final class Held {
        Quaternionf facing;
        float size;
    }

    private static final List<Fracture> ACTIVE = new ArrayList<>();

    private BlackFlashFracture() {}

    /**
     * A Black Flash fracture at {@code at} (the contact point). {@code scale} ~1 for a single flash, larger for the strong
     * ones; {@code lethal} makes it bigger, denser and longer held.
     */
    public static void spawn(Vec3 at, Vec3 blow, float scale, boolean lethal, long now) {
        spawn(at, blow, scale, lethal, 1f, now);
    }

    /** {@code dial} below 1: the same fractures, smaller and fewer (everyone's Black Flash but Yuta's). */
    public static void spawn(Vec3 at, Vec3 blow, float scale, boolean lethal, float dial, long now) {
        if (ACTIVE.size() >= MAX) ACTIVE.removeFirst();
        long seed = new Random().nextLong();
        Random rnd = new Random(seed);
        List<Branch> out = new ArrayList<>();
        float s = Mth.clamp(scale, 0.7f, 2.2f) * (lethal ? 1.35f : 1f) * dial;
        int trunks = Math.round((lethal ? 11 : 8) * (0.4f + 0.6f * dial));
        double base = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < trunks; i++) {
            // Spread round the full circle but uneven: never a tidy star.
            double ang = base + i * (Math.PI * 2 / trunks) + (rnd.nextDouble() - 0.5) * 0.55;
            float len = (float) ((2.2 + rnd.nextDouble() * 2.4) * s * (i % 3 == 0 ? 1.25 : 1.0));
            float w0 = (0.16f + rnd.nextFloat() * 0.08f) * s;
            grow(out, rnd, 0, 0, ang, len, w0, 0f, 0, lethal);
        }
        // Hairline cracks joining neighbouring fractures near the centre: the shattered-glass web.
        int webs = Math.round((lethal ? 10 : 6) * dial);
        for (int k = 0; k < webs && out.size() > 1; k++) {
            Branch a = out.get(rnd.nextInt(out.size())), b = out.get(rnd.nextInt(out.size()));
            if (a == b || a.depth > 0 || b.depth > 0) continue;
            int ia = 1 + rnd.nextInt(Math.max(1, a.x.length / 2)), ib = 1 + rnd.nextInt(Math.max(1, b.x.length / 2));
            ia = Math.min(ia, a.x.length - 1);
            ib = Math.min(ib, b.x.length - 1);
            float dx = b.x[ib] - a.x[ia], dy = b.y[ib] - a.y[ia];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 2.2f * s || d < 0.3f) continue;
            int n = 4;
            float[] x = new float[n], y = new float[n], w = new float[n], dist = new float[n];
            for (int j = 0; j < n; j++) {
                float t = j / (float) (n - 1);
                float jag = (j == 0 || j == n - 1) ? 0 : (rnd.nextFloat() - 0.5f) * 0.25f * d;
                x[j] = a.x[ia] + dx * t - dy / d * jag;
                y[j] = a.y[ia] + dy * t + dx / d * jag;
                w[j] = 0.028f * s * (1 - 0.5f * t);
                dist[j] = d * t;
            }
            out.add(new Branch(x, y, w, dist, a.start + a.dist[ia], 3));
        }
        float reach = 0;
        for (Branch b : out) reach = Math.max(reach, b.end());
        ACTIVE.add(new Fracture(at, out, reach, s, lethal, now, seed, new Held()));
    }

    /** A fracture from (x, y) heading {@code ang}: a jagged walk, thick at its root and tapering, throwing off branches. */
    private static void grow(List<Branch> out, Random rnd, float x0, float y0, double ang, float len, float w0, float start, int depth,
                             boolean lethal) {
        int n = Math.max(3, Math.round(len / 0.32f));
        float[] x = new float[n + 1], y = new float[n + 1], w = new float[n + 1], dist = new float[n + 1];
        x[0] = x0;
        y[0] = y0;
        double a = ang;
        float travelled = 0;
        List<int[]> forks = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            // Sharp kinks, not a wobble: mostly straight runs with hard turns, like a crack finding its way.
            double turn = rnd.nextDouble() < 0.4 ? (rnd.nextDouble() - 0.5) * 1.3 : (rnd.nextDouble() - 0.5) * 0.35;
            a = a + turn * 0.6 + (ang - a) * 0.25; // pulled back toward its heading so it keeps going outward
            float step = len / n * (0.7f + rnd.nextFloat() * 0.6f);
            x[i] = x[i - 1] + (float) Math.cos(a) * step;
            y[i] = y[i - 1] + (float) Math.sin(a) * step;
            travelled += step;
            dist[i] = travelled;
            if (depth < 2 && i < n - 1 && rnd.nextFloat() < (depth == 0 ? 0.34f : 0.22f) * (lethal ? 1.3f : 1f)) forks.add(new int[] {i});
        }
        for (int i = 0; i <= n; i++) {
            float t = dist[i] / Math.max(1e-3f, travelled);
            // Tapering, but unevenly: chunks bulge where the fracture kinks, like broken glass.
            float bulge = (i > 0 && i < n && rnd.nextFloat() < 0.25f) ? 1.45f : 0.85f + rnd.nextFloat() * 0.3f;
            w[i] = w0 * (float) Math.pow(1 - t, 0.85) * bulge + 0.008f;
        }
        w[n] = 0.004f;
        out.add(new Branch(x, y, w, dist, start, depth));
        for (int[] f : forks) {
            int i = f[0];
            double side = rnd.nextBoolean() ? 1 : -1;
            double fa = a + side * (0.45 + rnd.nextDouble() * 0.75);
            fa = Math.atan2(y[i] - y[Math.max(0, i - 1)], x[i] - x[Math.max(0, i - 1)]) + side * (0.45 + rnd.nextDouble() * 0.75);
            float rest = travelled - dist[i];
            grow(out, rnd, x[i], y[i], fa, Math.max(0.5f, rest * (0.45f + rnd.nextFloat() * 0.4f)), w[i] * 0.62f, start + dist[i], depth + 1, lethal);
        }
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, long now, float partial) {
        Iterator<Fracture> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Fracture f = it.next();
            float age = now - f.start + partial;
            float grow = 3.5f, hold = f.lethal ? 9f : 5.5f, collapse = f.lethal ? 7f : 5f;
            float total = 1 + grow + hold + collapse;
            if (age < 0) continue;
            if (age > total + 4) {
                it.remove();
                continue;
            }
            draw(c, ps, cam, camRot, f, age, grow, hold, collapse, now);
        }
    }

    private static void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, Fracture f, float age, float grow, float hold,
                             float collapse, long now) {
        float s = f.scale;
        // Phases.
        float spread; // how far along the tree is drawn (path distance), from the root
        float thin = 1f; // width multiplier
        float cut = 0f; // path distance from the root below which nothing is drawn (the tips retract inward: drawn from cut..spread)
        float after = age - 1f;
        if (after < 0) spread = 0;
        else if (after < grow) {
            float t = after / grow;
            spread = f.reach * (1 - (1 - t) * (1 - t) * (1 - t));
        } else spread = f.reach;
        float collapseT = Mth.clamp((after - grow - hold) / collapse, 0f, 1f);
        if (collapseT > 0) {
            // Collapsing: the far ends retract toward the contact and everything thins.
            spread = f.reach * (1 - collapseT * collapseT);
            thin = 1 - collapseT * 0.85f;
        }
        float hot = after < grow + hold ? 1f : 1 - collapseT;

        if (Cubes.on()) {
            cubes(c, ps, cam, camRot, f, age, spread, thin, hot, now);
            return;
        }
        ps.pushPose();
        Vec3 rel = f.at.subtract(cam);
        double d = rel.length();
        // Pulled toward the viewer so the fractures read over the bodies at the contact.
        Vec3 pull = d > 1e-3 ? rel.scale(-Math.min(0.6, d * 0.25) / d) : Vec3.ZERO;
        ps.translate(rel.x + pull.x, rel.y + pull.y, rel.z + pull.z);
        ps.rotate(camRot);
        // Seen from close (first person, the attacker's own view), cap its size on screen: the whole web stays inside about
        // a 60-degree cone so the fighters and the world stay readable round it, while from a distance it is full size.
        double dv = Math.max(0.4, d - Math.min(0.6, d * 0.25));
        float near = (float) Mth.clamp(0.8 * dv / Math.max(0.1, f.reach), 0.15, 1.0);

        // 1. The blinding flash behind the impact: white-hot core, pale red bloom, deep red glow.
        float flashT = age / 4f;
        if (flashT < 1) {
            float k = 1 - flashT;
            Glow.halo(c, ps, new Quaternionf(), (0.9f + 1.4f * (1 - k)) * s * near, 1f, 1f, 1f, Math.min(1f, k * 1.4f));
            Glow.halo(c, ps, new Quaternionf(), (2.2f + 1.5f * (1 - k)) * s * near, PALE_RED[0], PALE_RED[1], PALE_RED[2], k * 0.9f);
        }
        if (hot > 0) {
            // 2. The red-black atmosphere: a deep crimson glow, dark haze and swirling arcs round the contact.
            float pulse = 0.8f + 0.2f * Mth.sin(age * 2.1f);
            Glow.halo(c, ps, new Quaternionf(), f.reach * 0.6f * near, DEEP_RED[0], DEEP_RED[1], DEEP_RED[2], 0.42f * hot * pulse);
            Glow.halo(c, ps, new Quaternionf(), f.reach * 0.35f * near, RED[0], RED[1], RED[2], 0.45f * hot * pulse);
            Glow.inkBlob(c, ps, new Quaternionf(), f.reach * 0.45f * near, 0.06f, 0f, 0.02f, 0.38f * hot, (int) f.seed, age);
            for (int k = 0; k < (f.lethal ? 4 : 3); k++) {
                ps.pushPose();
                ps.rotate(com.mojang.math.Axis.XP.rotationDegrees(90));
                Glow.swirl(c, ps, f.reach * (0.35f + 0.15f * k) * near, (float) (f.seed & 7) + k * 2.1f + age * (0.35f + 0.1f * k) * (k % 2 == 0 ? 1 : -1),
                        2.2f, 0.06f * s, RED[0], RED[1], RED[2], 0.5f * hot, 0);
                ps.popPose();
            }
        }
        if (spread > 0) {
            Random jit = new Random(f.seed ^ (now * 0x9E3779B97F4A7C15L));
            boolean crackle = after > grow * 0.6f;
            for (Branch b : f.branches) {
                if (spread <= b.start) continue;
                int n = b.x.length;
                // Points up to the spread front (interpolating the last), crackling a little once they are out.
                List<Vector3f> pts = new ArrayList<>(n);
                List<Float> ws = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    float at = b.start + b.dist[i];
                    float px = b.x[i], py = b.y[i], pw = b.w[i];
                    if (at > spread) {
                        if (i == 0) break;
                        float prev = b.start + b.dist[i - 1];
                        float t = (spread - prev) / Math.max(1e-4f, at - prev);
                        px = Mth.lerp(t, b.x[i - 1], b.x[i]);
                        py = Mth.lerp(t, b.y[i - 1], b.y[i]);
                        pw = Mth.lerp(t, b.w[i - 1], b.w[i]) * 0.5f;
                        pts.add(new Vector3f(px * near, py * near, 0));
                        ws.add(pw * thin * near);
                        break;
                    }
                    if (crackle && i > 0 && i < n - 1) {
                        px += (jit.nextFloat() - 0.5f) * 0.07f * s;
                        py += (jit.nextFloat() - 0.5f) * 0.07f * s;
                    }
                    pts.add(new Vector3f(px * near, py * near, 0));
                    ws.add(pw * thin * near);
                }
                if (pts.size() < 2) continue;
                Vector3f[] p = pts.toArray(new Vector3f[0]);
                float[] w = new float[p.length], glowW = new float[p.length], rimW = new float[p.length], a = new float[p.length], ga = new float[p.length];
                for (int i = 0; i < p.length; i++) {
                    w[i] = ws.get(i);
                    rimW[i] = w[i] * 1.5f + 0.012f * s * near;
                    glowW[i] = w[i] * 4f + 0.09f * s * near;
                    a[i] = 1f;
                    ga[i] = 0.6f * hot;
                }
                // 3. Crimson energy along and between the fractures, lighting their edges.
                Glow.ribbon(c, ps, p, glowW, ga, RED[0], RED[1], RED[2]);
                // 4. A thin crimson rim, then the pitch-black fracture itself on top.
                Glow.inkBand(c, ps, p, rimW, 0.55f, RED[0] * 0.9f, RED[1], RED[2], a);
                Glow.inkBand(c, ps, p, w, 0.8f, 0.01f, 0.005f, 0.012f, a);
            }
        }
        ps.popPose();
    }

    /**
     * The fracture out of cubes. It stands in the world, turned to whoever saw it break, and each crack leans its own way out of
     * the flat, so it has a front and a back. Black cubes on one grid, a skin of crimson wherever the black ends, and here and
     * there, never twice in the same place, one burning white. It goes cube by cube from the tips in.
     */
    private static void cubes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, Fracture f, float age, float spread, float thin, float hot, long now) {
        Vec3 rel = f.at.subtract(cam);
        double d = rel.length();
        if (f.held.facing == null) {
            f.held.facing = new Quaternionf(camRot);
            f.held.size = (float) Mth.clamp(0.8 * Math.max(0.4, d) / Math.max(0.1, f.reach), 0.2, 1.0);
        }
        float near = f.held.size, s = f.scale, cell = Mth.clamp(0.1f * s * near, 0.03f, 0.16f);
        ps.pushPose();
        ps.translate(rel.x, rel.y, rel.z);
        ps.rotate(f.held.facing);
        // The blow itself: a white-hot lump for an instant, thrown open into crimson.
        float k = 1 - age / 5f;
        if (k > 0) {
            Cubes.draw(c, ps, pen -> {
                float r = (0.35f + 1.5f * (1 - k) * (1 - k)) * s * near;
                for (int i = 0; i < 90; i++) {
                    float y = 1 - 2 * (i + 0.5f) / 90, q = Mth.sqrt(1 - y * y), an = i * 2.39996f, out = r * (0.55f + 0.6f * Cubes.hash(i, 3));
                    pen.cube(Mth.cos(an) * q * out, y * out, Mth.sin(an) * q * out, cell * (1.1f + Cubes.hash(i, 4)) * k, k > 0.55f ? 0xFFFFFF : i % 3 == 0 ? 0xFFB8B2 : 0xFF1A22);
                }
            });
        }
        if (spread > 0) {
            it.unimi.dsi.fastutil.longs.LongOpenHashSet black = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            int id = 0;
            for (Branch b : f.branches) {
                id++;
                if (spread <= b.start) continue;
                float lean = (Cubes.hash(id, (int) f.seed) - 0.5f) * 0.9f;
                for (int i = 0; i + 1 < b.x.length; i++) {
                    float len = b.dist[i + 1] - b.dist[i];
                    int steps = Math.max(1, (int) Math.ceil(len * near / (cell * 0.7f)));
                    for (int j = 0; j < steps; j++) {
                        float t = j / (float) steps, far = b.start + b.dist[i] + len * t;
                        if (far > spread) break;
                        float x = Mth.lerp(t, b.x[i], b.x[i + 1]) * near, y = Mth.lerp(t, b.y[i], b.y[i + 1]) * near, z = far * near * lean * 0.5f, w = Mth.lerp(t, b.w[i], b.w[i + 1]) * near * thin * 0.72f;
                        int r = Math.round(w / cell);
                        int cx = Mth.floor(x / cell), cy = Mth.floor(y / cell), cz = Mth.floor(z / cell);
                        for (int u = -r; u <= r; u++) for (int v = -r; v <= r; v++) if (u * u + v * v <= r * r + 0.5f) black.add(BlockPos.asLong(cx + u, cy + v, cz + (r > 1 && u == 0 && v == 0 ? 1 : 0)));
                    }
                }
            }
            int beat = (int) (now / 2);
            float h = cell * 0.5f * (0.35f + 0.65f * hot);
            Cubes.draw(c, ps, pen -> {
                for (long p : black) {
                    int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p), at = x * 31 + y * 131 + z * 17;
                    boolean lit = hot > 0.3f && Cubes.hash(at, beat) < 0.035f;
                    pen.cube((x + 0.5f) * cell, (y + 0.5f) * cell, (z + 0.5f) * cell, h, lit ? 0xFFE6E2 : Cubes.hash(at, 5) < 0.3f ? 0x1C070B : 0x0A0406);
                    // Its skin: crimson set back behind the black, on the sides where nothing black is.
                    for (int e = 0; e < 4; e++) {
                        int nx = x + (e == 0 ? 1 : e == 1 ? -1 : 0), ny = y + (e == 2 ? 1 : e == 3 ? -1 : 0);
                        if (black.contains(BlockPos.asLong(nx, ny, z)) || Cubes.hash(at + e * 977, 9 + (int) (now / 3)) < 0.22f) continue;
                        float g = h * (0.45f + 0.4f * Cubes.hash(at, 11 + e + beat)) * hot;
                        pen.cube((x + 0.5f + (nx - x) * 0.72f) * cell, (y + 0.5f + (ny - y) * 0.72f) * cell, (z + 0.35f) * cell, g, Cubes.shade(Cubes.hash(at, 21 + e) < 0.25f ? 0xFF5A50 : 0xE00A18, Cubes.hash(at, 31 + e)));
                    }
                }
                // Crimson torn off it, going round the break and out.
                for (int i = 0; i < (f.lethal ? 90 : 54); i++) {
                    float t = (age * (0.05f + 0.05f * Cubes.hash(i, 41)) + Cubes.hash(i, 42)) % 1, an = Cubes.hash(i, 43) * Mth.TWO_PI + age * 0.14f * (i % 2 == 0 ? 1 : -1), out = f.reach * near * (0.15f + 0.6f * t);
                    pen.cube(Mth.cos(an) * out, Mth.sin(an) * out, (Cubes.hash(i, 44) - 0.5f) * out * 0.9f, cell * 0.55f * (1 - t) * hot, i % 4 == 0 ? 0x14060A : Cubes.shade(0xD8081A, Cubes.hash(i, 45)));
                }
            });
        }
        ps.popPose();
    }
}
