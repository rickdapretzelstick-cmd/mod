package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.clash.ClashClient;
import dev.rick.jjk.client.fx.Voxels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Two domains at each other's throats, as the two sorcerers holding them feel it. Nothing here is a wall: both places stay
 * in plain sight, and it all happens between the two of them.
 * <ul>
 *   <li>Each one's cursed energy burns up off them, higher the longer they haven't slipped, and shells of it close in on
 *   them with the beat: focus.</li>
 *   <li>It runs out to the middle in a braid of three, and the two meet in a knot that grinds, arcs and never holds still.</li>
 *   <li>Where the places meet the ground is torn open along the seam, and a thread of light climbs the far side of it.</li>
 *   <li>A perfect hit goes down the braid as a swelling and kicks the knot; a miss makes the braid stammer and thin.</li>
 * </ul>
 */
final class DomainDuel {
    private static final Map<Integer, Long> TICKED = new HashMap<>();
    /** How long a perfect hit takes to run down the braid. */
    private static final float RUN = 6;

    private DomainDuel() {}

    /** One of the two: where they are, what their energy looks like, and how well they are holding. */
    private record Side(Vec3 heart, Vec3 feet, float tall, int hot, int edge, int[] body, float force, float focus, float pulse, float power, boolean slipping) {}

    private static Side side(ClashClient.View v, int i, ClientState.Domain d, Vec3 front, long now, float partial) {
        Entity e = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(v.entities[i]);
        Vec3 feet = e != null ? e.getPosition(partial) : d.center.add(0, -0.5, 0);
        float tall = e != null ? e.getBbHeight() : 1.8f, pulse = d.pulseTick == Long.MIN_VALUE ? -1 : now - d.pulseTick + partial;
        DomainCubes.Look look = DomainCubes.of(d.definition);
        // Somebody fighting his own domain is told apart by the colour he has on the meter.
        int edge = i == 1 && v.domains.length > 1 && same(v) ? v.colors[1] & 0xFFFFFF : look.edge();
        return new Side(feet.add(0, tall * 0.62, 0), feet, tall, look.hot(), edge, look.body(), 0.55f + 0.2f * Math.min(3, v.heat[i]), Math.min(1, v.streak[i] / 12f),
                pulse >= 0 && pulse < 16 ? pulse : -1, Mth.clamp(d.pulseStrength, 0.3f, 1.5f), now < d.unstableUntil);
    }

    private static boolean same(ClashClient.View v) {
        ClientState.Domain a = ClientState.DOMAINS.get(v.domains[0]), b = ClientState.DOMAINS.get(v.domains[1]);
        return a != null && b != null && a.definition.equals(b.definition);
    }

    /** {@code n}: from the first one's side to the second's; {@code size}: how wide the seam is. */
    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClashClient.View v, ClientState.Domain a, ClientState.Domain b, Vec3 front, Vec3 n, float size, long now, float partial) {
        float time = now + partial, heat = Math.min(4, v.heat[0] + v.heat[1]);
        Side sa = side(v, 0, a, front, now, partial), sb = side(v, 1, b, front, now, partial);
        float kick = 0;
        for (int i = 0; i < 2; i++) {
            Side s = i == 0 ? sa : sb;
            if (s.pulse >= RUN) kick += (i == 0 ? 1 : -1) * s.power * 1.5f * (float) Math.exp(-(s.pulse - RUN) / 3.2f);
        }
        float hard = Math.abs(kick);
        // Never still: it is pushed about even when neither of them gives.
        float strain = 0.28f * Mth.sin(time * 0.43f) + 0.17f * Mth.sin(time * 1.1f + 1) + kick;
        // It is on the line between them, where that line crosses the seam.
        Vec3 ab = sb.heart.subtract(sa.heart);
        double along = ab.dot(n), k = Math.abs(along) < 0.5 ? 0.5 : Mth.clamp(front.subtract(sa.heart).dot(n) / along, 0.12, 0.88);
        Vec3 knot = sa.heart.add(ab.scale(k)).add(0, 0.9, 0).add(n.scale(strain));
        Vec3 flat = new Vec3(n.x, 0, n.z), u = (flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize()).cross(new Vec3(0, 1, 0));
        double off = knot.subtract(cam).dot(u);
        // The side of the seam away from whoever is looking.
        Vec3 away = off >= 0 ? u : u.reverse();

        ps.pushPose();
        ps.translate(knot.x - cam.x, knot.y - cam.y, knot.z - cam.z);
        float ground = (float) (Math.min(a.center.y, b.center.y) - 0.5 - knot.y);
        Vec3 seam = front.subtract(knot).add(n.scale(0));
        Cubes.draw(c, ps, pen -> {
            knot(pen, sa, sb, n, heat, hard, time);
            braid(pen, sa, sa.heart.subtract(knot), time, 1);
            braid(pen, sb, sb.heart.subtract(knot), time, -1);
            seam(pen, sa, sb, seam, away, n, ground, size, heat, hard, time);
            arcs(pen, sa, sb, ground, away, n, heat, time);
        });
        Cubes.draw(c, ps, pen -> {
            burn(pen, sa, sa.feet.subtract(knot), cam.subtract(sa.feet), v, time);
            burn(pen, sb, sb.feet.subtract(knot), cam.subtract(sb.feet), v, time);
        });
        ps.popPose();
        chips(a.id, knot, away, n, sa, sb, heat, now);
    }

    private static int pick(Side s, int id) {
        float h = Cubes.hash(id, 51);
        return h < 0.25f ? s.hot : h < 0.75f ? Cubes.shade(s.edge, Cubes.hash(id, 52)) : Cubes.shade(s.body[(int) (Cubes.hash(id, 53) * s.body.length * 0.999f)], 0.9f);
    }

    /** Where the two meet: a ball that is half one and half the other, wound up tight, its halves biting into each other. */
    private static void knot(Cubes.Pen pen, Side a, Side b, Vec3 n, float heat, float kick, float time) {
        float r = 0.78f + 0.12f * heat + 0.35f * Math.min(1.5f, kick) + 0.05f * Mth.sin(time * 1.7f);
        int count = 230;
        for (int i = 0; i < count; i++) {
            float y = 1 - 2 * (i + 0.5f) / count, q = Mth.sqrt(1 - y * y), an = i * 2.39996f + time * 0.16f * (y > 0 ? 1 : -1);
            float dx = Mth.cos(an) * q, dz = Mth.sin(an) * q, toB = (float) (dx * n.x + y * n.y + dz * n.z);
            float bite = toB + 0.34f * Mth.sin(y * 7 + time * 0.5f) * Mth.cos(an * 3 - time * 0.37f);
            float rough = 1 + 0.2f * (Cubes.hash(i, (int) (time / 2)) - 0.4f);
            boolean touch = Math.abs(bite) < 0.13f;
            Side s = bite > 0 ? b : a;
            float out = r * rough * (touch ? 1.16f : 1);
            pen.cube(dx * out, y * out, dz * out, r * (touch ? 0.1f : 0.125f), touch ? 0xFFFFFF : pick(s, i));
        }
        // Hoops thrown off it along the seam, one after another.
        for (int j = 0; j < 2; j++) {
            float t = (time * (0.045f + 0.008f * heat) + j * 0.5f) % 1, out = r + 2.6f * t, h = 0.085f * (1 - t) * (1 - t * 0.3f);
            Vec3 up = new Vec3(0, 1, 0), w = n.cross(up).normalize();
            int m = (int) (out * 15);
            for (int i = 0; i < m; i++) {
                if (Cubes.hash(i, 61 + j) < 0.25f) continue;
                float an = Mth.TWO_PI * i / m;
                double x = w.x * Mth.cos(an) * out, z = w.z * Mth.cos(an) * out;
                pen.cube((float) x, Mth.sin(an) * out, (float) z, h, i % 2 == 0 ? a.edge : b.edge);
            }
        }
    }

    /** One's energy on its way from the chest to the knot (the pose's origin): three strands round each other, running. */
    private static void braid(Cubes.Pen pen, Side s, Vec3 from, float time, int turn) {
        double len = from.length();
        if (len < 1.5) return;
        Vec3 d = from.scale(-1 / len), x = d.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : x.normalize();
        Vec3 y = x.cross(d);
        int steps = Math.min(170, (int) (len / 0.15));
        for (int i = 0; i < steps; i++) {
            float t = (i + (time * 1.6f) % 1) / steps, at = (float) (t * len);
            // Gathered at both ends, loose between; and it whips a little.
            float belly = Mth.sin(Mth.PI * t), wide = 0.14f + 0.42f * belly * (1.15f - 0.6f * s.focus);
            float swell = s.pulse >= 0 && s.pulse < RUN ? (float) Math.exp(-Mth.square((t - s.pulse / RUN) * 9)) * s.power : 0;
            if (s.slipping && Cubes.hash((int) (at * 2 - time), 71) < 0.55f) continue;
            float sx = 0.16f * belly * Mth.sin(at * 0.9f - time * 0.5f), sy = 0.22f * belly * Mth.sin(at * 0.6f - time * 0.37f + 2) + 0.5f * belly;
            for (int j = 0; j < 3; j++) {
                float an = turn * (at * 1.5f - time * 0.55f) + j * Mth.TWO_PI / 3, w = wide * (1 + 1.3f * swell);
                float u = Mth.cos(an) * w + sx, v = Mth.sin(an) * w + sy;
                float h = (0.075f + 0.045f * s.force) * (1 + 1.2f * swell) * (0.75f + 0.5f * Cubes.hash(i - (int) (time * 1.6f), j)) * (s.slipping ? 0.6f : 1);
                int col = swell > 0.4f ? s.hot : j == 0 ? s.hot : j == 1 ? s.edge : pick(s, i * 3 + j - (int) (time * 1.6f) * 3);
                pen.cube((float) (from.x + d.x * at + x.x * u + y.x * v), (float) (from.y + d.y * at + x.y * u + y.y * v), (float) (from.z + d.z * at + x.z * u + y.z * v), h, col);
            }
        }
    }

    /** The ground torn open along the seam, and light climbing its far side: a thread, not a wall. */
    private static void seam(Cubes.Pen pen, Side a, Side b, Vec3 at, Vec3 away, Vec3 n, float ground, float size, float heat, float kick, float time) {
        for (int i = (int) (-size * 4); i <= size * 4; i++) {
            float o = i / 4f, jag = 0.34f * Mth.sin(o * 2.1f) + 0.22f * Mth.sin(o * 5.3f + 1) + 0.12f * (Cubes.hash(i, (int) (time / 3)) - 0.5f);
            float end = Math.min(1, (size - Math.abs(o)) / 2);
            if (end <= 0) continue;
            float px = (float) (at.x + away.x * o), pz = (float) (at.z + away.z * o);
            pen.cube((float) (px + n.x * jag), ground + 0.06f, (float) (pz + n.z * jag), 0.1f * end, 0xFFFFFF);
            for (int s = -1; s <= 1; s += 2) {
                Side w = s < 0 ? a : b;
                // The edges of it, heaved up, and flakes coming off them.
                float lift = 0.1f + 0.16f * Cubes.hash(i, 81 + s) + 0.5f * kick * Cubes.hash(i, 83) * (float) Math.exp(-Math.abs(o) / 5);
                double off = jag + s * (0.26 + 0.14 * Cubes.hash(i, 85 + s));
                pen.cube((float) (px + n.x * off), ground + lift * end, (float) (pz + n.z * off), 0.13f * end, w.edge);
                float t = (time * 0.03f + Cubes.hash(i, 87 + s)) % 1;
                if (Cubes.hash(i, 89 + s) < 0.3f + 0.08f * heat) pen.cube((float) (px + n.x * (off + s * t * 0.8)), ground + 0.2f + 2.4f * t, (float) (pz + n.z * (off + s * t * 0.8)), 0.06f * (1 - t) * end, w.hot);
            }
        }
        // Up the far wall, forking now and then.
        int fork = (int) (time / 4);
        float side = 0;
        for (int i = 0; i < size * 5; i++) {
            float y = i / 5f, el = y / size;
            side += (Cubes.hash(i, fork) - 0.5f) * 0.3f;
            float o = size * Mth.sqrt(Math.max(0, 1 - el * el)) * 0.97f;
            pen.cube((float) (at.x + away.x * o + n.x * side), ground + y, (float) (at.z + away.z * o + n.z * side), 0.1f, 0xFFFFFF);
            pen.cube((float) (at.x + away.x * o + n.x * (side - 0.2)), ground + y, (float) (at.z + away.z * o + n.z * (side - 0.2)), 0.09f, a.edge);
            pen.cube((float) (at.x + away.x * o + n.x * (side + 0.2)), ground + y, (float) (at.z + away.z * o + n.z * (side + 0.2)), 0.09f, b.edge);
        }
    }

    /** Lightning out of the knot: into the ground, and off behind it. */
    private static void arcs(Cubes.Pen pen, Side a, Side b, float ground, Vec3 away, Vec3 n, float heat, float time) {
        int arcs = 2 + Math.round(heat);
        for (int j = 0; j < arcs; j++) {
            int go = (int) (time / 3 + j * 0.37f);
            if (Cubes.hash(go, 91 + j) < 0.35f) continue;
            float across = (Cubes.hash(go, 93 + j) - 0.5f) * 7, back = 0.4f + 3.5f * Cubes.hash(go, 95 + j), age = (time / 3 + j * 0.37f) % 1;
            double ex = n.x * across + away.x * back, ez = n.z * across + away.z * back;
            int col = across > 0 ? b.edge : a.edge;
            float x = 0, y = 0, z = 0;
            for (int i = 1; i <= 26; i++) {
                float t = i / 26f, loose = Mth.sin(Mth.PI * t);
                float nx = (float) (ex * t) + (Cubes.hash(i, go * 7 + j) - 0.5f) * 0.55f * loose, ny = ground * t + 1.1f * loose + (Cubes.hash(i, go * 11 + j) - 0.5f) * 0.55f * loose, nz = (float) (ez * t) + (Cubes.hash(i, go * 13 + j) - 0.5f) * 0.55f * loose;
                for (int q = 0; q < 2; q++) pen.cube(Mth.lerp(q / 2f, x, nx), Mth.lerp(q / 2f, y, ny), Mth.lerp(q / 2f, z, nz), 0.055f * (1 - age * 0.6f), i % 3 == 0 ? col : 0xFFFFFF);
                x = nx;
                y = ny;
                z = nz;
            }
        }
    }

    /** One of them, holding it: energy pouring up off them, and shells of it closing in on the beat. */
    private static void burn(Cubes.Pen pen, Side s, Vec3 feet, Vec3 eye, ClashClient.View v, float time) {
        float ex = (float) eye.x, ez = (float) eye.z, el = Math.max(0.01f, Mth.sqrt(ex * ex + ez * ez));
        float high = s.tall * (1.5f + 0.7f * s.force + 0.7f * s.focus) * (s.slipping ? 0.55f : 1);
        for (int i = 0; i < 190; i++) {
            float t = (time * (0.045f + 0.03f * Cubes.hash(i, 101)) + Cubes.hash(i, 102)) % 1, an = Cubes.hash(i, 103) * Mth.TWO_PI + 0.5f * Mth.sin(time * 0.13f + i);
            // In round the legs, out past the shoulders, and to a point over the head: a flame.
            float out = (0.62f + 0.34f * Cubes.hash(i, 104)) * (0.75f + 0.9f * t) * (1 - t * t) + 0.14f;
            float h = (0.065f + 0.075f * Cubes.hash(i, 105)) * (1 - 0.7f * t) * Math.min(1, t * 8) * (0.7f + 0.4f * s.force);
            // None of it between them and whoever is looking: it burns behind them and to either side.
            float front = (Mth.cos(an) * ex + Mth.sin(an) * ez) / el;
            if (front > 0.05f && Math.abs(Mth.cos(an) * ez - Mth.sin(an) * ex) / el * out < 0.52f && t * high < s.tall + 0.15f) continue;
            pen.cube((float) feet.x + Mth.cos(an) * out, (float) feet.y + t * high, (float) feet.z + Mth.sin(an) * out, h, t < 0.2f ? s.hot : pick(s, i));
        }
        // With the beat: wide and ragged for somebody losing the thread of it, small and whole for somebody who has it.
        float beat = (float) (((v.clock() % v.beatTicks) + v.beatTicks) % v.beatTicks / v.beatTicks);
        float in = 1 - (1 - beat) * (1 - beat), r = Mth.lerp(in, 2.3f - 0.5f * s.focus, 0.55f), gap = 0.55f - 0.5f * s.focus;
        int m = (int) (r * 26);
        for (int i = 0; i < m; i++) {
            if (Cubes.hash(i, 111) < gap) continue;
            float an = Mth.TWO_PI * i / m + time * 0.05f;
            pen.cube((float) feet.x + Mth.cos(an) * r, (float) feet.y + s.tall * 0.62f + 0.12f * Mth.sin(an * 2 + time * 0.1f), (float) feet.z + Mth.sin(an) * r, 0.055f * (0.4f + 0.6f * in) * (beat > 0.93f ? 1 - (beat - 0.93f) * 12 : 1), i % 4 == 0 ? s.hot : s.edge);
        }
        // What is loose on the ground round them hangs in the air.
        for (int i = 0; i < 16; i++) {
            float an = i * 2.39996f + time * 0.008f, out = 1.1f + 1.9f * Cubes.hash(i, 121);
            pen.cube((float) feet.x + Mth.cos(an) * out, (float) feet.y + 0.25f + 1.3f * Cubes.hash(i, 122) * (0.5f + s.focus) + 0.12f * Mth.sin(time * 0.11f + i), (float) feet.z + Mth.sin(an) * out, 0.06f + 0.07f * Cubes.hash(i, 123), Cubes.shade(s.body[i % s.body.length], 0.8f));
        }
    }

    /** Sparks off the knot, once a tick, never toward whoever is looking; a shower of the winner's when a hit lands. */
    private static void chips(int id, Vec3 knot, Vec3 away, Vec3 n, Side a, Side b, float heat, long now) {
        if (TICKED.getOrDefault(id, Long.MIN_VALUE) == now) return;
        if (TICKED.size() > 32) TICKED.clear();
        TICKED.put(id, now);
        Random r = new Random();
        for (int i = 0; i < 2; i++) {
            Side s = i == 0 ? a : b;
            boolean lands = s.pulse >= RUN && s.pulse < RUN + 1;
            int count = lands ? 34 : 1 + Math.round(heat / 2);
            for (int j = 0; j < count; j++) {
                Vec3 to = n.scale((i == 0 ? 1 : -1) * (lands ? 0.15 + 0.4 * r.nextDouble() : 0.1 - 0.2 * r.nextDouble())).add(away.scale(0.28 * r.nextDouble() - 0.03)).add(0, 0.1 + 0.3 * r.nextDouble(), 0);
                Voxels.loose(knot, to, 0.08f + 0.12f * r.nextFloat(), s.hot, s.edge, 12 + r.nextInt(12), 0.035f, null, 0);
            }
        }
    }
}
