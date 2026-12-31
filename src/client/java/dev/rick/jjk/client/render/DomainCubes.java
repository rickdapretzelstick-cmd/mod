package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.core.domain.structure.DomainFormation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Domains opening, meeting and coming down, in cubes the size of blocks. They follow the real blocks' own schedule
 * ({@link DomainFormation}), so what is drawn is always what is being laid.
 * <ul>
 *   <li>Opening: cubes well up at the caster's feet and roll outward over the ground, then climb into a dome row by row
 *   behind a bright leading edge. The last one drops in at the top.</li>
 *   <li>Clash: the wall between the two, each side's cubes grinding into the other's.</li>
 *   <li>Collapse: the dome lets go from the top and falls in.</li>
 * </ul>
 */
public final class DomainCubes {
    /** A domain's colours: its leading edge, just behind that, and what it cools to. */
    private record Look(int hot, int edge, int[] body, boolean clicks, boolean stars, boolean quiet) {}

    private static final Look VOID = new Look(0xFFFFFF, 0x9CC8FF, new int[] {0x05060E, 0x0B1030, 0x1B2A6B, 0xE8F0FF}, false, true, false);
    private static final Look SHRINE = new Look(0xFF5A46, 0xC00F1C, new int[] {0x080204, 0x16040A, 0x3A040C, 0x6E0812}, false, false, false);
    private static final Look GAMBLE = new Look(0xFFF3B0, 0xFFC62E, new int[] {0x1FD06A, 0x0C9A48, 0xFFD24A, 0xF4FFF6}, true, false, false);
    private static final Look LOVE = new Look(0xFFFFFF, 0xFF9AD6, new int[] {0xFF5DB8, 0xE8E4F0, 0xB03A86, 0x2A1430}, false, false, false);
    private static final Look MOON = new Look(0xF4FAFF, 0xA9C8EE, new int[] {0x0A1020, 0x14203A, 0x1C2C4C}, false, false, true);

    private static final Map<Integer, Long> TICKED = new HashMap<>();

    private DomainCubes() {}

    private static Look of(String domain) {
        if (dev.rick.jjk.yuji.MalevolentShrine.ID.equals(domain)) return SHRINE;
        if (dev.rick.jjk.hakari.IdleDeathGamble.ID.equals(domain)) return GAMBLE;
        if (dev.rick.jjk.yuta.AuthenticMutualLove.ID.equals(domain)) return LOVE;
        if (dev.rick.jjk.miwa.StillMoon.ID.equals(domain)) return MOON;
        return VOID;
    }

    /** Its leading edge's colour, for what else goes off as it opens. */
    public static float[] light(ClientState.Domain d) {
        int e = of(d.definition).edge;
        return new float[] {(e >> 16 & 255) / 255f, (e >> 8 & 255) / 255f, (e & 255) / 255f};
    }

    /** How a cube that far (in blocks) behind the leading edge is coloured. */
    private static int colour(Look look, float behind, int id) {
        if (behind < 0.9f) return look.hot;
        if (behind < 2.2f) return Cubes.shade(look.edge, Cubes.hash(id, 11));
        return Cubes.shade(look.body[(int) (Cubes.hash(id, 12) * look.body.length * 0.999f)], Cubes.hash(id, 13));
    }

    /** The pose at the domain's centre. {@code p}: how far along it is, 0..1. */
    static void opening(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientState.Domain d, float p, float time) {
        Look look = of(d.definition);
        float R = d.radius + d.thickness;
        // On the world's own grid: the cubes stand where the blocks do.
        float gx = (float) (Math.floor(d.center.x) + 0.5 - d.center.x), gz = (float) (Math.floor(d.center.z) + 0.5 - d.center.z);
        if (look.stars && p < DomainFormation.CEILING_END) stars(c, ps, R, p, time);
        if (p < DomainFormation.GROUND_END + 0.06f) ground(c, ps, look, R, p / DomainFormation.GROUND_END, gx, gz, time);
        if (p >= DomainFormation.GROUND_END && p < DomainFormation.SEALED && !look.quiet) wall(c, ps, look, cam.distanceTo(d.center) < R - d.thickness * 0.5f, R, d.thickness, p, time);
    }

    private static void ground(SubmitNodeCollector c, PoseStack ps, Look look, float R, float g, float gx, float gz, float time) {
        float front = look.clicks ? Mth.floor(R * g / 2) * 2 + Math.min(1, (R * g / 2 % 1) * 3) * 2 : R * g, tail = look.quiet ? 3 : 6.5f;
        int reach = Mth.ceil(Math.min(front, R)) + 2;
        Cubes.draw(c, ps, pen -> {
            for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
                float px = x + gx, pz = z + gz, out = Mth.sqrt(px * px + pz * pz);
                if (out > R + 0.6f) continue;
                int id = x * 734 + z;
                float behind = front - out + Cubes.hash(id, 1) * 1.4f;
                if (behind < 0 || behind > tail) continue;
                float k = behind / tail, size = Math.min(1, behind * 1.6f) * (k > 0.5f ? 1 - (k - 0.5f) * 2 : 1);
                // Thrown up as the edge comes through, and down into its place again.
                float up = look.quiet ? 0.05f : Mth.sin(Mth.PI * Math.min(1, k * 1.7f)) * (0.5f + 1.9f * Cubes.hash(id, 2));
                pen.cube(px, -0.5f + up + (look.quiet ? 0 : 0.1f), pz, (look.quiet ? 0.12f : 0.46f) * size, colour(look, behind, id));
            }
            if (look.quiet) return;
            // Still welling up out of the caster.
            for (int i = 0; i < 46; i++) {
                float t = (time * 0.055f + Cubes.hash(i, 21)) % 1f, an = Cubes.hash(i, 22) * Mth.TWO_PI + t, out = 0.5f + t * Math.max(1.5f, front * 0.8f);
                pen.cube(Mth.cos(an) * out, -0.4f + Mth.sin(Mth.PI * t) * (1 + 1.6f * Cubes.hash(i, 23)), Mth.sin(an) * out, 0.05f + 0.13f * Cubes.hash(i, 24) * (1 - t * 0.5f), t < 0.35f ? look.hot : colour(look, 1 + t * 3, i));
            }
        });
    }

    private static void wall(SubmitNodeCollector c, PoseStack ps, Look look, boolean inside, float R, int thickness, float p, float time) {
        float at = (float) DomainFormation.wallAngle(p) * R;
        float edge = look.clicks ? Mth.floor(at / 2) * 2 + Math.min(1, (at / 2 % 1) * 3) * 2 : at;
        float r = inside ? R - thickness - 0.55f : R + 0.35f, top = Mth.HALF_PI * R;
        // Once it is shut the last of it cools off.
        float over = p < DomainFormation.CEILING_END ? 0 : (p - DomainFormation.CEILING_END) / (DomainFormation.SEALED - DomainFormation.CEILING_END) * 9;
        int first = Math.max(0, Mth.floor(edge + over - 8)), last = Math.min(Mth.ceil(top), Mth.ceil(edge + 3));
        Cubes.draw(c, ps, pen -> {
            for (int row = first; row <= last; row++) {
                float el = (row + 0.5f) / R;
                if (el > Mth.HALF_PI) break;
                int n = Math.max(1, Math.round(Mth.TWO_PI * r * Mth.cos(el)));
                for (int i = 0; i < n; i++) {
                    int id = row * 1009 + i;
                    float behind = edge + over - row + (Cubes.hash(id, 1) - 0.5f) * 1.8f;
                    if (behind > 7 || behind < -2.6f || Cubes.hash(id, 2) < 0.1f) continue;
                    float size, e = el, rad = r;
                    if (behind < 0) {
                        // On its way: up from the row below, and in from outside.
                        if (Cubes.hash(id, 3) < 0.6f) continue;
                        e = el + behind * 0.55f / R;
                        rad = r - (inside ? -1 : 1) * behind * -0.5f * (inside ? 1 : -1);
                        size = 0.3f * (1 + behind / 2.6f);
                    } else size = 0.5f * Math.min(1, 0.55f + behind) * (behind > 3.5f ? 1 - (behind - 3.5f) / 3.5f : 1);
                    float an = Mth.TWO_PI * (i + (row & 1) * 0.5f) / n;
                    pen.cube(Mth.cos(an) * Mth.cos(e) * rad, Mth.sin(e) * rad - 0.5f, Mth.sin(an) * Mth.cos(e) * rad, size, behind < 0 ? look.hot : colour(look, behind, id));
                }
            }
            // The last one, down into the hole at the top.
            float drop = (p - (DomainFormation.CEILING_END - 0.14f)) / 0.14f;
            if (drop > 0 && over < 6) {
                float y = R - 0.5f + (1 - Math.min(1, drop * drop)) * 11, h = 1.7f * Math.min(1, drop * 4) * (over > 2 ? Math.max(0, 1 - (over - 2) / 4) : 1);
                pen.cube(0, y - (inside ? thickness + 0.4f : 0), 0, h, look.hot);
                for (int i = 0; i < 8; i++) pen.cube(Mth.cos(i * 0.785f + time * 0.2f) * h * 1.9f, y + h, Mth.sin(i * 0.785f + time * 0.2f) * h * 1.9f, h * 0.22f, look.edge);
            }
        });
    }

    /** Infinite Void draws the sky in: stars from far out, falling toward the dome. */
    private static void stars(SubmitNodeCollector c, PoseStack ps, float R, float p, float time) {
        float k = Math.min(1, p * 5) * Math.min(1, (DomainFormation.CEILING_END - p) * 6);
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < 150; i++) {
                float t = (time * 0.03f + Cubes.hash(i, 31)) % 1f, y = 0.05f + 0.95f * Cubes.hash(i, 32), q = Mth.sqrt(1 - y * y), an = Cubes.hash(i, 33) * Mth.TWO_PI + t * t * 1.2f;
                float out = R * Mth.lerp(t * t, 2.1f, 0.95f);
                int col = i % 5 == 0 ? 0x0A0D22 : i % 3 == 0 ? 0x86B4FF : 0xFFFFFF;
                for (int j = 0; j < 3; j++) {
                    float o = out + j * 0.8f * t;
                    pen.cube(Mth.cos(an) * q * o, y * o, Mth.sin(an) * q * o, (0.07f + 0.17f * Cubes.hash(i, 34)) * k * (1 - j * 0.3f) * Math.min(1, t * 4), col);
                }
            }
        });
    }

    /** It is shut: the row under the top shakes loose and rains down inside. */
    public static void sealed(ClientState.Domain d) {
        Look look = of(d.definition);
        if (look.quiet) return;
        Random r = new Random();
        for (int i = 0; i < 90; i++) {
            double an = r.nextDouble() * Math.PI * 2, el = 0.7 + r.nextDouble() * 0.85, q = d.radius - 1;
            Vec3 way = new Vec3(Math.cos(an) * Math.cos(el), Math.sin(el), Math.sin(an) * Math.cos(el));
            Voxels.loose(d.center.add(way.scale(q)), way.scale(-0.08), 0.15f + 0.35f * r.nextFloat(), i % 3 == 0 ? look.hot : look.edge, look.body[r.nextInt(look.body.length)], 26 + r.nextInt(22), 0.035f, null, r.nextInt(5));
        }
    }

    /** It comes down: block by block from the top, inward. */
    public static void collapse(ClientState.Domain d) {
        Look look = of(d.definition);
        Random r = new Random();
        float R = d.radius;
        int n = look.quiet ? 260 : 620;
        for (int i = 0; i < n; i++) {
            double y = r.nextDouble(), q = Math.sqrt(1 - y * y), an = i * 2.39996;
            Vec3 way = new Vec3(Math.cos(an) * q, y, Math.sin(an) * q);
            // The cracks run down from the top, some way ahead of the rest in places.
            int delay = (int) ((1 - y) * 13 + 5 * Math.abs(Math.sin(an * 3)));
            Voxels.loose(d.center.add(way.scale(R)), way.scale(-0.05 - 0.13 * r.nextDouble()), 0.45f + 0.65f * r.nextFloat(), i % 6 == 0 ? look.hot : i % 3 == 0 ? look.edge : look.body[r.nextInt(look.body.length)],
                    look.body[0], 30 + r.nextInt(26), 0.045f, null, delay);
        }
    }

    /**
     * The wall where two domains meet, the pose at its middle with +y from the first one's side to the second's: every cube
     * is one side's or the other's, as many of each as that side holds, and they never keep still.
     * @param held the first side's share, 0..1
     */
    static void front(SubmitNodeCollector c, PoseStack ps, float size, String a, String b, float held, float heat, float hit, float time) {
        Look la = of(a), lb = of(b);
        int n = Mth.ceil(size);
        float side = Glow.cameraLocal(ps).y >= 0 ? 1 : -1;
        Cubes.draw(c, ps, pen -> {
            for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
                float out = Mth.sqrt(x * x + z * z);
                if (out > size + Cubes.hash(x, z) - 0.5f) continue;
                int id = x * 511 + z;
                float wave = Mth.sin(x * 0.55f + time * 0.21f) * 0.5f + Mth.cos(z * 0.6f - time * 0.17f) * 0.5f + Mth.sin((x + z) * 0.31f - time * 0.13f) * 0.6f;
                float mine = wave * 0.33f + (held - 0.5f) * 2.4f + (Cubes.hash(id, (int) (time / 4)) - 0.5f) * 0.5f;
                Look l = mine > 0 ? la : lb;
                // Where they touch it is white hot, and it jumps.
                boolean seam = Math.abs(mine) < 0.1f;
                float ripple = hit > 0 ? Math.max(0, 1 - Math.abs(out - (1 - hit) * size * 1.2f) / 2.2f) * 1.8f * hit : 0;
                float push = (0.25f + 0.55f * Math.abs(wave)) * (0.7f + 0.18f * heat) + ripple + (seam ? 0.35f * Cubes.hash(id, (int) time) : 0);
                int col = seam || ripple > 0.8f ? l.hot : Cubes.hash(id, 4) < 0.3f ? l.edge : Cubes.shade(l.body[(int) (Cubes.hash(id, 12) * l.body.length * 0.999f)], Cubes.hash(id, 13));
                pen.cube(x, side * (0.35f + push), z, 0.49f, col);
            }
        });
    }

    /** A perfect hit on its way: a wave of that side's cubes along the ground from its centre (the pose) to the wall, {@code to}. */
    static void surge(SubmitNodeCollector c, PoseStack ps, Vec3 to, String domain, float t, float strength) {
        Look l = of(domain);
        float len = (float) to.horizontalDistance();
        if (len < 1) return;
        float fx = (float) (to.x / len), fz = (float) (to.z / len), at = len * t * t * (3 - 2 * t);
        Cubes.draw(c, ps, pen -> {
            for (int row = 0; row < 7; row++) for (int k = -6; k <= 6; k++) {
                float back = row * 0.75f + Math.abs(k) * 0.28f, along = at - back;
                int id = row * 31 + k;
                if (along < 0.5f || Cubes.hash(id, 3) < 0.12f * row) continue;
                float side = k * (0.55f + 0.35f * t), high = (1.5f - row * 0.19f) * strength * (0.6f + 0.6f * Cubes.hash(id, 1)) * (1 - 0.07f * Math.abs(k));
                for (int j = 0; j < (row < 2 ? 2 : 1); j++) pen.cube(fx * along - fz * side, -0.4f + high * (1 - 0.55f * j), fz * along + fx * side, (0.34f - 0.032f * row) * (j == 0 ? 1 : 0.8f), row == 0 ? l.hot : row < 3 ? Cubes.shade(l.edge, Cubes.hash(id, 2)) : l.body[(k + 6) % l.body.length]);
            }
        });
    }

    /** Chips off that wall, once a tick; {@code hard}: a perfect hit has just landed on it. */
    static void chips(int id, Vec3 front, Vec3 n, float size, String a, String b, float heat, boolean hard, long now) {
        if (TICKED.getOrDefault(id, Long.MIN_VALUE) == now) return;
        if (TICKED.size() > 32) TICKED.clear();
        TICKED.put(id, now);
        Random r = new Random();
        Vec3 u = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize(), v = n.cross(u);
        int count = hard ? 46 : 2 + Math.round(heat);
        for (int i = 0; i < count; i++) {
            double an = r.nextDouble() * Math.PI * 2, out = Math.sqrt(r.nextDouble()) * size;
            Vec3 way = u.scale(Math.cos(an)).add(v.scale(Math.sin(an)));
            int side = r.nextBoolean() ? 1 : -1;
            // What flies back at a side is its own.
            Look l = of(side > 0 ? b : a);
            Voxels.loose(front.add(way.scale(out)).add(n.scale(side)), n.scale(side * (0.1 + 0.35 * r.nextDouble() * (hard ? 1.6 : 1))).add(way.scale(0.12)).add(0, 0.12, 0),
                    0.15f + 0.4f * r.nextFloat(), i % 3 == 0 ? l.hot : l.edge, l.body[r.nextInt(l.body.length)], 18 + r.nextInt(16), 0.04f, null, 0);
        }
    }
}
