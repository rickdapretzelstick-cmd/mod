package dev.rick.jjk.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.clash.BeamClashClient;
import dev.rick.jjk.client.render.ClientBeam;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LoveBeams;
import dev.rick.jjk.client.render.RyuBeams;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/**
 * True Love Beam and Every Last Drop out of cubes ({@link Voxels}): one torrent, in either's colours. A square river of
 * cubes that really travel, a white core under a shell that keeps tearing open over it, bands of cubes winding round it,
 * and a mass of them churning where it strikes. Where two of them meet, both streams break on each other: each colour
 * peels back toward its own source, and whoever is winning grinds forward over the other. Only the look: the shape is the
 * beam's own, the one that hits.
 */
public final class VoxelBeams {
    static final Voxels.Look LOVE = new Voxels.Look(0xFFF6FF, 0xFFC4FF, 0xFF86F6, 0xF23CE4, 0xB81CC4, 0x6A0A80);
    static final Voxels.Look DROP = new Voxels.Look(0xF4FCFF, 0xB4E4FF, 0x64BCFF, 0x2480F8, 0x1450D0, 0x0A2684);
    /** Cursed energy with nothing done to it: nearly white, and then nearly black. */
    private static final Voxels.Look RAW = new Voxels.Look(0xF8FFFF, 0xC2E6FA, 0x6AA6E0, 0x274C9C, 0x10163E, 0x04040C);
    private static final Voxels.Look SHELL = new Voxels.Look(0xFFFAF0, 0xFFE0A0, 0xFFB040, 0xFF7A18, 0xC84A08, 0x6A2004);
    /** Blocks a tick the cubes travel. */
    private static final float SPEED = 1.35f;
    private static final Random R = new Random();

    private VoxelBeams() {}

    private static Voxels.Look look(String kind) {
        return "eld".equals(kind) ? DROP : "rifle".equals(kind) ? SHELL : LOVE;
    }

    /** Turned so that {@code z} runs along {@code n} and {@code y} is up. */
    private static Quaternionf along(Vector3f n, Vector3f side, Vector3f up) {
        return new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(side).negate(), up, n));
    }

    /**
     * The torrent, round the pose's origin (its source).
     *
     * @param at     half its width so far along it
     * @param offset how far off its line it is there (turned on a blade), or null
     * @param wave   where the surge running down it is
     * @param press  -1 losing a clash, 1 winning it
     * @param eye    the camera, from its source
     */
    public static void torrent(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f side, Vector3f up, float len, double half, DoubleUnaryOperator at,
                               @Nullable java.util.function.DoubleFunction<Vector3f> offset, float t, boolean love, float wave, float press, double dist, Vector3f eye,
                               boolean source, float strike) {
        torrent(c, ps, n, side, up, len, half, at, offset, t, love ? LOVE : DROP, wave, press, dist, eye, source, strike);
    }

    /** Whose: the Finger Bearer's own; and what the three disasters have (client/disaster). */
    public enum Kind {
        BARE(RAW), FIRE(new Voxels.Look(0xFFFFF0, 0xFFE27A, 0xFFA02A, 0xF0560E, 0xA81E06, 0x3A0A06)), BLOOM(new Voxels.Look(0xFFFFF4, 0xFFF0B0, 0xFFD0E0, 0x9CDC68, 0x4E9A3A, 0x3C2616)),
        WATER(new Voxels.Look(0xF6FFFF, 0xC4F0FF, 0x7ACDF6, 0x3A92E0, 0x1C5CB0, 0x0E2E6A));

        private final Voxels.Look look;

        Kind(Voxels.Look look) {
            this.look = look;
        }
    }

    /** What the Finger Bearer lets go of, round its palm: {@code open} 0 to 1 is how wide it is by now. */
    public static void raw(SubmitNodeCollector c, PoseStack ps, Vector3f n, float len, double half, float open, float t, Vector3f eye, boolean hits) {
        raw(c, ps, n, len, half, open, t, eye, hits, Kind.BARE);
    }

    public static void raw(SubmitNodeCollector c, PoseStack ps, Vector3f n, float len, double half, float open, float t, Vector3f eye, boolean hits, Kind look) {
        Vector3f side = new Vector3f(n).cross(0, 1, 0).normalize(), up = new Vector3f(side).cross(n).normalize();
        torrent(c, ps, n, side, up, len, half, s -> half * open * Mth.clamp(0.16 + s / 3.4, 0.16, 1) * (1 + 0.07 * Math.sin(s * 1.9 - t * 2.6)), null, t, look.look, t * SPEED * 2, 0, 10, eye, false, hits ? len : -1);
    }

    /** What is in its hand before that: {@code r} blocks across the half of it. */
    public static void held(SubmitNodeCollector c, PoseStack ps, float r, float t, Vector3f eye) {
        held(c, ps, r, t, eye, Kind.BARE);
    }

    public static void held(SubmitNodeCollector c, PoseStack ps, float r, float t, Vector3f eye, Kind look) {
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> Voxels.seen(new Vec3(eye.x, eye.y, eye.z), () -> Voxels.ball(pose, buf, r, 7, t * 2.2f, 5, look.look, 0.3f, 0.8f, 0.35f)));
    }

    private static void torrent(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f side, Vector3f up, float len, double half, DoubleUnaryOperator at,
                                @Nullable java.util.function.DoubleFunction<Vector3f> offset, float t, Voxels.Look look, float wave, float press, double dist, Vector3f eye,
                                boolean source, float strike) {
        float cell = (float) Math.max(0.2, half / 5) * (dist > 90 ? 2 : 1);
        Quaternionf turn = along(n, side, up);
        Vector3f lens = new Quaternionf(turn).conjugate().transform(new Vector3f(eye));
        ps.pushPose();
        ps.rotate(turn);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> Voxels.seen(new Vec3(lens.x, lens.y, lens.z), () -> {
            river(pose, buf, len, at, offset, turn, cell, t, look, wave, press);
            if (dist < 90) wound(pose, buf, len, at, offset, turn, cell, t, look, press);
            if (source) mouth(pose, buf, (float) half, cell, t, look);
            if (strike > 0) strike(pose, buf, strike, (float) at.applyAsDouble(Math.max(0, strike - 2)), cell, t, look, wave > strike - 6 && wave < len + 1);
        }));
        ps.popPose();
    }

    private static Vector3f off(@Nullable java.util.function.DoubleFunction<Vector3f> offset, Quaternionf turn, float s) {
        Vector3f o = offset == null ? null : offset.apply(s);
        return o == null ? null : new Quaternionf(turn).conjugate().transform(new Vector3f(o));
    }

    private static void river(PoseStack.Pose pose, VertexConsumer buf, float len, DoubleUnaryOperator at, @Nullable java.util.function.DoubleFunction<Vector3f> offset, Quaternionf turn,
                              float cell, float t, Voxels.Look look, float wave, float press) {
        float flow = t * SPEED * (1 + 0.25f * press) / cell;
        int gone = Mth.floor(flow), slices = Math.min(400, Mth.ceil(len / cell) + 1);
        float part = flow - gone;
        float widest = 0;
        for (float s = 0; s < len; s += 0.5f) widest = Math.max(widest, (float) at.applyAsDouble(s));
        int m = Math.min(16, Mth.ceil(widest / cell) + 4), w = 2 * m + 1;
        int[] cells = new int[(slices + 2) * w * w];
        float open = 0.55f - 0.5f * press;
        for (int i = 0; i < slices; i++) {
            float s = (i + part) * cell;
            int id = i - gone;
            if (s > len) break;
            float rad = (float) at.applyAsDouble(s) / cell;
            // Squeezed too thin for cubes side by side: one, as thick as it is.
            if (rad < 1.4f) continue;
            float surge = Math.max(0, 1 - Math.abs(s - wave) / 2.6f);
            // Lumps travelling down it, and the loser of a clash shaken to bits.
            rad += 0.5f + 0.55f * Mth.sin(id * 0.23f) * Mth.sin(id * 0.071f + 1) + 1.3f * surge + (press < 0 ? press * 1.2f * Voxels.noise(id / 3, (int) (t / 2), 5) : 0.6f * press);
            int k = Math.min(m - 1, (int) rad);
            for (int x = -k; x <= k; x++) {
                for (int y = -k; y <= k; y++) {
                    float d = rad - Math.max(Math.abs(x), Math.abs(y));
                    if (d < 0) continue;
                    int col;
                    if (d >= 2) col = (x * 7 + y * 13 + id * 5 & 7) == 0 ? look.core2() : look.core();
                    else {
                        float is = open + Mth.sin(id * 0.19f + x * 0.9f) * 0.95f + Mth.sin(id * 0.083f - y * 1.05f + x * 0.4f) * 0.85f + Mth.sin(id * 0.31f + y * 0.7f) * 0.5f;
                        // The outermost is ragged, and its corners are knocked off.
                        if (d < 1) is -= 0.5f + (Math.abs(x) == Math.abs(y) ? 0.6f : 0);
                        if (is <= 0) {
                            if (d < 1) continue;
                            col = is > -0.5f ? look.core2() : look.core();
                        } else col = is < 0.35f ? look.edge() : is < 1.0f ? look.mid() : (x * 3 + y * 5 + id * 11 & 7) == 0 ? look.deep() : is < 1.9f ? look.thick() : look.deep();
                    }
                    if (surge > 0) col = Voxels.mix(col, 0xFFFFFF, surge * 0.8f);
                    cells[((i + 1) * w + x + m) * w + y + m] = 0xFF000000 | col;
                }
            }
        }
        int[] by = {1, -1, w, -w, w * w, -w * w};
        for (int i = 0; i < slices; i++) {
            float s = (i + part) * cell;
            if (s > len) break;
            Vector3f o = off(offset, turn, s);
            float ox = o == null ? 0 : o.x, oy = o == null ? 0 : o.y, oz = o == null ? 0 : o.z;
            float thin = (float) at.applyAsDouble(s);
            if (thin / cell < 1.4f) {
                Voxels.cube(pose, buf, ox, oy, s + oz, Math.max(0.05f, thin * 0.9f), (i - gone & 3) == 0 ? look.edge() : look.core(), 63);
                if (thin > 0.12f) for (int k = 0; k < 4; k++) {
                    float a = (i - gone) * 0.7f + k * Mth.HALF_PI;
                    Voxels.cube(pose, buf, ox + Mth.cos(a) * thin * 1.25f, oy + Mth.sin(a) * thin * 1.25f, s + oz, thin * 0.35f, k % 2 == 0 ? look.mid() : look.edge(), 63);
                }
                continue;
            }
            for (int x = -m + 1; x < m; x++) {
                for (int y = -m + 1; y < m; y++) {
                    int at0 = ((i + 1) * w + x + m) * w + y + m, faces = 0;
                    if (cells[at0] == 0) continue;
                    // (Its sides in the order a cube has them: up, down, right, left, ahead, behind.)
                    for (int k = 0; k < 6; k++) if (cells[at0 + by[k]] == 0) faces |= 1 << k;
                    if (faces != 0) Voxels.cube(pose, buf, x * cell + ox, y * cell + oy, s + oz, cell / 2, cells[at0], faces);
                }
            }
        }
    }

    /** Two bands of cubes winding round it, and loose ones racing past along its sides. */
    private static void wound(PoseStack.Pose pose, VertexConsumer buf, float len, DoubleUnaryOperator at, @Nullable java.util.function.DoubleFunction<Vector3f> offset, Quaternionf turn,
                              float cell, float t, Voxels.Look look, float press) {
        float step = cell * 0.9f, start = (t * SPEED * 1.2f) % step;
        int first = -Mth.floor(t * SPEED * 1.2f / step);
        for (int i = 0; start + i * step < len; i++) {
            float s = start + i * step, r = (float) at.applyAsDouble(s);
            if (r < cell * 1.4f || offset != null && offset.apply(s) != null) continue;
            int id = first + i;
            for (int k = 0; k < 2; k++) {
                float a = s * 0.55f - t * 0.42f + k * Mth.PI, cs = Mth.cos(a), sn = Mth.sin(a);
                // On a squared path, like the beam itself.
                float far = r * (1.32f + 0.08f * Mth.sin(id * 0.5f)) / Math.max(0.78f, Math.max(Math.abs(cs), Math.abs(sn)));
                float h = cell * (0.28f + 0.22f * Voxels.noise(id, k, 3));
                Voxels.cube(pose, buf, cs * far, sn * far, s, h, (id + k & 3) == 0 ? look.core() : (id & 1) == 0 ? look.edge() : look.mid(), 63);
            }
        }
        for (int i = 0; i < 70; i++) {
            float s = (Voxels.noise(i, 1, 9) * len + t * SPEED * (1.4f + Voxels.noise(i, 2, 9))) % len, r = (float) at.applyAsDouble(s);
            if (r < cell * 1.4f || offset != null && offset.apply(s) != null) continue;
            float a = Voxels.noise(i, 3, 9) * Mth.TWO_PI, far = r * (1.25f + 0.7f * Voxels.noise(i, 4, 9));
            Voxels.cube(pose, buf, Mth.cos(a) * far, Mth.sin(a) * far, s, cell * (0.15f + 0.3f * Voxels.noise(i, 5, 9)), i % 3 == 0 ? look.core() : i % 3 == 1 ? look.edge() : look.mid(), 63);
        }
    }

    /** A square frame of cubes standing round the mouth it comes out of, turning. */
    private static void mouth(PoseStack.Pose pose, VertexConsumer buf, float half, float cell, float t, Voxels.Look look) {
        for (int ring = 0; ring < 2; ring++) {
            float d = half * (ring == 0 ? 0.62f : 0.95f), a = t * (ring == 0 ? 0.09f : -0.06f), cs = Mth.cos(a), sn = Mth.sin(a);
            int n = Math.max(4, Mth.ceil(2 * d / (cell * 0.8f)));
            for (int i = 0; i < n * 4; i++) {
                if (ring == 1 && i % n > n * 0.6f) continue;
                float q = -d + 2 * d * (i % n) / n;
                float x = i / n == 0 ? q : i / n == 1 ? d : i / n == 2 ? -q : -d, y = i / n == 0 ? -d : i / n == 1 ? q : i / n == 2 ? d : -q;
                Voxels.cube(pose, buf, x * cs - y * sn, x * sn + y * cs, 0.3f + ring * 0.5f, cell * (0.3f + 0.1f * Mth.sin(i * 0.8f - t * 0.7f)), i % 4 == 0 ? look.core() : ring == 0 ? look.edge() : look.mid(), 63);
            }
        }
    }

    /** Where it strikes: a mass of them, never still, and square rings thrown back off it. */
    private static void strike(PoseStack.Pose pose, VertexConsumer buf, float s, float r, float cell, float t, Voxels.Look look, boolean hit) {
        if (r < 0.3f) return;
        float big = r * (hit ? 1.75f : 1.5f);
        int n = Math.max(5, Math.min(13, Math.round(big / cell)));
        Voxels.shifted(0, 0, s, () -> Voxels.ball(pose, buf, big, n, t * 1.6f, 11, look, 0.25f, 0.7f, 0.3f));
        for (int ring = 0; ring < 3; ring++) {
            float k = (t * 0.09f + ring / 3f) % 1, d = r * (1.4f + 1.7f * k);
            int m = 14;
            for (int i = 0; i < m * 4; i++) {
                float q = -d + 2 * d * (i % m) / m;
                float x = i / m == 0 ? q : i / m == 1 ? d : i / m == 2 ? -q : -d, y = i / m == 0 ? -d : i / m == 1 ? q : i / m == 2 ? d : -q;
                Voxels.cube(pose, buf, x, y, s - r * (0.3f + 1.1f * k * k), cell * 0.55f * (1 - k), k < 0.25f ? look.core() : (i & 1) == 0 ? look.edge() : look.mid(), 63);
            }
        }
    }

    // ---------------------------------------------------------------- two of them meeting

    /**
     * Where two beams meet, round the pose's origin.
     *
     * @param lead how far A has shoved it toward B (-1 to 1)
     * @param push the last shove, dying away
     */
    public static void clash(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f side, Vector3f up, String kindA, String kindB, float size, float lead, float push,
                             float t, Vector3f eye) {
        Voxels.Look a = look(kindA), b = look(kindB);
        Quaternionf turn = along(n, side, up);
        Vector3f lens = new Quaternionf(turn).conjugate().transform(new Vector3f(eye));
        ps.pushPose();
        ps.rotate(turn);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> Voxels.seen(new Vec3(lens.x, lens.y, lens.z), () -> {
            seam(pose, buf, size, a, b, lead, push, t);
            peel(pose, buf, size, a, -1, lead, t);
            peel(pose, buf, size, b, 1, lead, t);
        }));
        ps.popPose();
    }

    /** The mass itself: each one's colour on its own side, white-hot along the line where they grind, and that line never still. */
    private static void seam(PoseStack.Pose pose, VertexConsumer buf, float size, Voxels.Look a, Voxels.Look b, float lead, float push, float t) {
        int n = 11, m = n + 1, w = 2 * m + 1;
        float cell = size / n;
        int[] cells = new int[w * w * w];
        for (int x = -n; x <= n; x++) {
            for (int y = -n; y <= n; y++) {
                float out = Mth.sqrt(x * x + y * y), ang = out < 0.5f ? 0 : (float) Mth.atan2(y, x);
                // Flat across the line, its rim ragged; the winner's middle bored into the loser.
                float rim = n * (0.84f + 0.1f * Mth.sin(ang * 3 + t * 0.37f) + 0.07f * Mth.sin(ang * 7 - t * 0.61f));
                float bore = Math.max(0, 1 - out / (n * 0.6f)) * (lead * 5 + push * 3);
                float line = bore + 1.4f * Mth.sin(x * 0.55f + t * 0.5f) * Mth.sin(y * 0.6f - t * 0.43f) + 0.8f * Mth.sin(out * 0.9f - t * 0.9f);
                for (int z = -n; z <= n; z++) {
                    float flat = (z - lead * 1.5f) * 1.45f, d = Mth.sqrt(out * out + flat * flat);
                    if (d > rim) continue;
                    float from = Math.abs(z - line);
                    Voxels.Look l = z < line ? a : b;
                    int col;
                    if (from < 0.9f) col = 0xFFFFFF;
                    else if (from < 1.8f) col = l.core2();
                    else {
                        float is = 0.4f + Mth.sin(x * 0.7f + t * 0.21f) + Mth.sin(y * 0.8f - z * 0.5f - t * 0.27f) * 0.8f + Mth.sin(z * 0.9f + x * 0.3f + t * 0.33f) * 0.7f;
                        if (d > rim - 1 && is < 0.1f) continue;
                        col = is < -0.4f ? l.core() : is < 0.1f ? l.core2() : is < 0.6f ? l.edge() : is < 1.4f ? l.mid() : l.thick();
                    }
                    cells[((x + m) * w + y + m) * w + z + m] = 0xFF000000 | col;
                }
            }
        }
        int[] by = {w, -w, w * w, -w * w, 1, -1};
        for (int x = -n; x <= n; x++) {
            for (int y = -n; y <= n; y++) {
                for (int z = -n; z <= n; z++) {
                    int i = ((x + m) * w + y + m) * w + z + m, faces = 0;
                    if (cells[i] == 0) continue;
                    for (int k = 0; k < 6; k++) if (cells[i + by[k]] == 0) faces |= 1 << k;
                    if (faces != 0) Voxels.cube(pose, buf, x * cell, y * cell, z * cell, cell / 2, cells[i], faces);
                }
            }
        }
    }

    /** One stream breaking: it opens like a flower, back toward its own source ({@code way}), or on over the other's when it is winning. */
    private static void peel(PoseStack.Pose pose, VertexConsumer buf, float size, Voxels.Look look, int way, float lead, float t) {
        float winning = -way * lead, back = way * (1 - 1.7f * Math.max(0, winning)), far = 1 + 0.35f * winning;
        int petals = 20, deep = 16;
        for (int i = 0; i < petals; i++) {
            float a = Mth.TWO_PI * (i + (way > 0 ? 0.5f : 0)) / petals + way * t * 0.025f, reach = far * (0.8f + 0.4f * Voxels.noise(i, way, 21));
            for (int j = 0; j < deep; j++) {
                float q = ((j + (t * 0.55f) % 1) / deep), d = size * (0.75f + 1.35f * q * reach), z = size * back * (0.16f + 1.15f * q * q);
                float wide = size * 0.085f * (1.25f - q);
                for (int k = -1; k <= 1; k++) {
                    float b = a + k * 0.1f * (1 - 0.4f * q);
                    int id = j - Mth.floor(t * 0.55f);
                    float h = wide * (k == 0 ? 1 : 0.7f) * (0.7f + 0.6f * Voxels.noise(id, i * 3 + k, 22));
                    Voxels.cube(pose, buf, Mth.cos(b) * d, Mth.sin(b) * d, z, h, q < 0.18f ? 0xFFFFFF : q < 0.35f ? look.core2() : (id + k & 1) == 0 ? look.edge() : q > 0.8f ? look.thick() : look.mid(), 63);
                }
            }
        }
    }

    // ---------------------------------------------------------------- loose cubes

    /** Every tick: what comes off them. */
    static void tick(ClientLevel level) {
        long now = level.getGameTime();
        LoveBeams.each((key, b) -> shed(level, key, b, LoveBeams.state(key, now, 0), LOVE));
        RyuBeams.each((key, b) -> shed(level, key, b, RyuBeams.state(key, now, 0), DROP));
        for (BeamClashClient.View v : BeamClashClient.views()) {
            if (v.phase == BeamClashClient.COUNTER || v.phase == BeamClashClient.ENDED || v.broken()) continue;
            Vec3 at = v.point(), axis = v.bOrigin.subtract(v.aOrigin).normalize();
            float lead = v.lead(0);
            for (int side = 0; side < 2; side++) {
                Voxels.Look look = look(side == 0 ? v.aKind : v.bKind);
                float winning = side == 0 ? lead : -lead;
                Vec3 home = axis.scale(side == 0 ? -1 : 1);
                // Smashed off sideways and back; the winner's carries on over the other.
                for (int i = 0; i < 9 + 5 * winning; i++) {
                    Vec3 out = across(axis);
                    Vec3 vel = out.scale(0.35 + 0.6 * R.nextDouble()).add(home.scale((0.12 + 0.4 * R.nextDouble()) * (1 - 1.8 * Math.max(0, winning))));
                    Voxels.add(Voxels.fall(new Voxels.Bit(at.add(out.scale(1.6)), vel, 0.12f + 0.3f * R.nextFloat(), i % 3 == 0 ? 0xFFFFFF : look.edge(), i % 2 == 0 ? look.thick() : look.mid(), 14 + R.nextInt(16), 0), 0.035f));
                }
            }
            torn(level, at, 6, 7, look(R.nextBoolean() ? v.aKind : v.bKind));
        }
    }

    private static Vec3 across(Vec3 axis) {
        Vec3 u = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = axis.cross(u);
        double a = R.nextDouble() * Mth.TWO_PI;
        return u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
    }

    /** The ground under it coming up in pieces. */
    private static void torn(ClientLevel level, Vec3 at, double wide, int n, Voxels.Look look) {
        for (int i = 0; i < n; i++) {
            Voxels.Bit b = Voxels.clod(level, at, wide * R.nextDouble(), R, look.mid(), 26 + R.nextInt(12), 0);
            if (b == null || b.pos.distanceTo(at) > wide + 5) continue;
            b.vel = new Vec3((R.nextDouble() - 0.5) * 0.25, 0.3 + 0.35 * R.nextDouble(), (R.nextDouble() - 0.5) * 0.25);
            Voxels.add(Voxels.fall(b, 0.045f));
        }
    }

    private static void shed(ClientLevel level, int key, ClientBeam b, double @Nullable [] st, Voxels.Look look) {
        if (st == null || st[1] < 0.2 || st[0] < 2) return;
        double front = st[0], wide = b.half * st[1];
        for (int i = 0; i < (b.quick ? 2 : 6); i++) {
            Vec3 out = across(b.dir);
            double s = 2 + R.nextDouble() * (front - 2);
            Voxels.add(new Voxels.Bit(b.origin.add(b.dir.scale(s)).add(out.scale(wide * 1.1)), out.scale(0.05 + 0.12 * R.nextDouble()).add(b.dir.scale(0.5 + 0.5 * R.nextDouble())),
                    0.08f + 0.16f * R.nextFloat(), i % 3 == 0 ? look.core() : look.edge(), look.thick(), 10 + R.nextInt(8), 0));
        }
        // What it runs over is torn up.
        if (!b.quick) torn(level, b.origin.add(b.dir.scale(R.nextDouble() * front)), 3, 2, look);
        double hit = Mth.clamp(b.strike.subtract(b.origin).dot(b.dir), 1, b.length);
        if (hit > front + 0.5 || BeamClashClient.clashing(key) || BeamClashClient.stopped(key)) return;
        Vec3 at = b.origin.add(b.dir.scale(hit));
        for (int i = 0; i < (b.quick ? 4 : 12); i++) {
            Vec3 out = across(b.dir);
            Voxels.add(Voxels.fall(new Voxels.Bit(at.add(out.scale(wide * 0.8)), out.scale(0.2 + 0.5 * R.nextDouble()).add(b.dir.scale(-0.1 - 0.5 * R.nextDouble())).add(0, 0.12, 0),
                    0.1f + 0.28f * R.nextFloat(), i % 3 == 0 ? look.core() : look.edge(), i % 2 == 0 ? look.thick() : look.deep(), 14 + R.nextInt(14), 0), 0.04f));
        }
        if (!b.quick) torn(level, at, wide * 2, 5, look);
    }

    /** What happens in a clash, in cubes, on top of its flashes and sounds. */
    static void clashed(String id, ClientLevel level, Vec3 pos, Vec3 dir, int entity) {
        BeamClashClient.View v = null;
        for (BeamClashClient.View x : BeamClashClient.views()) if (x.aId == entity || x.bId == entity) v = x;
        if (v == null) return;
        Voxels.Look a = look(v.aKind), b = look(v.bKind), own = v.aId == entity ? a : b, other = v.aId == entity ? b : a;
        Vec3 d = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
        switch (id) {
            case "bclash_collide" -> {
                for (int k = 0; k < 4; k++) Voxels.ring(pos, d, 1.5f + k * 0.4f, 1.25 - 0.22 * k, 84, 0.46f, k % 2 == 0 ? 0xFFFFFF : k == 1 ? own.edge() : other.edge(), k < 2 ? own.thick() : other.thick(), 16, k * 2, R);
                burst(pos, 130, 0.9, own, 0.05f);
                burst(pos, 130, 0.9, other, 0.05f);
                torn(level, pos, 11, 110, own);
            }
            case "bclash_great", "bclash_good" -> {
                // The shove: a ring of his cubes slammed on through, and the other's thrown back.
                boolean great = id.endsWith("great");
                for (int k = 0; k < (great ? 3 : 1); k++) Voxels.ring(pos.add(d.scale(0.8 + k)), d, 2.2f, 0.55 + 0.16 * k, 56, 0.34f, 0xFFFFFF, own.mid(), 12, k * 2, R);
                for (int i = 0; i < (great ? 90 : 40); i++) {
                    Vec3 out = across(d);
                    Voxels.add(Voxels.fall(new Voxels.Bit(pos.add(out.scale(1.5)), d.scale(0.4 + 0.9 * R.nextDouble()).add(out.scale(0.2 + 0.5 * R.nextDouble())), 0.14f + 0.3f * R.nextFloat(),
                            i % 3 == 0 ? 0xFFFFFF : own.edge(), i % 4 == 0 ? other.mid() : own.thick(), 14 + R.nextInt(14), 0), 0.035f));
                }
            }
            case "bclash_break" -> {
                // The loser's stream shattered, end to end, and the winner's through it.
                Vec3 from = v.point();
                double far = from.distanceTo(pos);
                for (int i = 0; i < 260; i++) {
                    Vec3 out = across(d);
                    double s = far * R.nextDouble();
                    Voxels.add(Voxels.fall(new Voxels.Bit(from.add(d.scale(s)).add(out.scale(2.2 * R.nextDouble())), out.scale(0.25 + 0.75 * R.nextDouble()).add(d.scale(0.5 * R.nextDouble())),
                            0.16f + 0.4f * R.nextFloat(), i % 4 == 0 ? 0xFFFFFF : other.edge(), other.deep(), 20 + R.nextInt(22), (int) (s / 6)), 0.045f));
                }
                for (int k = 0; k < 4; k++) Voxels.ring(from.add(d.scale(far * k / 4)), d, 2.6f, 0.75 - 0.1 * k, 64, 0.4f, own.core(), own.thick(), 14, k * 2, R);
                burst(pos, 160, 0.8, own, 0.05f);
                torn(level, pos, 6, 50, own);
            }
            case "bclash_tie" -> {
                for (int k = 0; k < 5; k++) Voxels.ring(pos, k % 2 == 0 ? new Vec3(0, 1, 0) : d, 2, 1.7 - 0.22 * k, 100, 0.55f, 0xFFFFFF, k % 2 == 0 ? own.thick() : other.thick(), 20, k, R);
                burst(pos, 240, 1.3, own, 0.05f);
                burst(pos, 240, 1.3, other, 0.05f);
                torn(level, pos, 14, 140, other);
            }
            default -> {}
        }
    }

    private static void burst(Vec3 at, int n, double speed, Voxels.Look look, float gravity) {
        for (int i = 0; i < n; i++) Voxels.add(Voxels.fall(new Voxels.Bit(at, Voxels.way(R).scale(speed * (0.3 + 0.8 * R.nextDouble())), 0.15f + 0.4f * R.nextFloat(),
                i % 4 == 0 ? 0xFFFFFF : look.edge(), i % 2 == 0 ? look.thick() : look.deep(), 18 + R.nextInt(24), 0), gravity));
    }
}
