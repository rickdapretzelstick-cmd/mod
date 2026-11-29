package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import static dev.rick.jjk.client.fx.ClientFx.*;

/**
 * The impact kit (docs/RIKA_ANIMS_AND_IMPACT_KIT_PROMPT.md): complete, layered impacts, standalone, for moves to adopt one
 * at a time. Each style reads as its kind of blow (a jab, a heavy hit, a ground slam, an uppercut, a crushing grip, a
 * flurry): built on direction and weight, with hard-edged alpha-blended shapes that stay visible on sky or snow, not
 * soft additive halos. Every style takes a palette, so one impact serves a plain punch, Rika, Yuji or Gojo.
 *
 * <p>Played as {@code kit:<style>:<palette>} through the ordinary fx payload ({@code dir}: the blow, {@code s}: its
 * size), and in game with {@code /jjk vfx <style> [palette] [scale]}. No move uses these yet.
 */
final class ImpactKit {
    private ImpactKit() {}

    /** One palette: the hot core, the spikes, the ink (dark lines and blots), the edges, the grit, and dust. */
    record Palette(float[] core, float[] spike, float[] ink, float[] rim, float[] grit, float[] dust) {}

    static final Palette WHITE = new Palette(new float[] {1f, 1f, 1f}, new float[] {0.97f, 0.97f, 1f}, new float[] {0.04f, 0.04f, 0.06f},
            new float[] {0.82f, 0.84f, 0.95f}, new float[] {1f, 0.92f, 0.75f}, new float[] {0.62f, 0.58f, 0.52f});
    static final Palette CURSED = new Palette(new float[] {1f, 0.95f, 1f}, new float[] {0.98f, 0.86f, 0.95f}, new float[] {0.02f, 0f, 0.03f},
            new float[] {0.92f, 0.38f, 0.72f}, new float[] {0.95f, 0.7f, 0.9f}, new float[] {0.3f, 0.26f, 0.32f});
    static final Palette CRIMSON = new Palette(new float[] {1f, 0.95f, 0.9f}, new float[] {1f, 0.86f, 0.82f}, new float[] {0.02f, 0.01f, 0.01f},
            new float[] {0.85f, 0.02f, 0.06f}, new float[] {1f, 0.3f, 0.2f}, new float[] {0.45f, 0.36f, 0.34f});
    static final Palette BLUE = new Palette(new float[] {0.95f, 0.98f, 1f}, new float[] {0.82f, 0.93f, 1f}, new float[] {0f, 0.02f, 0.06f},
            new float[] {0.22f, 0.56f, 1f}, new float[] {0.6f, 0.85f, 1f}, new float[] {0.5f, 0.55f, 0.62f});

    static final String[] STYLES = {"hit_light", "hit_heavy", "slam_ground", "uppercut", "crush", "rapid", "shockwave"};

    static Palette palette(String name) {
        return switch (name) {
            case "cursed" -> CURSED;
            case "crimson" -> CRIMSON;
            case "blue" -> BLUE;
            default -> WHITE;
        };
    }

    /** {@code id} is {@code kit:<style>[:<palette>]}. */
    static void play(String id, Minecraft mc, ClientLevel level, Vec3 pos, Vec3 dir, float s, long now) {
        String[] parts = id.split(":");
        String style = parts.length > 1 ? parts[1] : "";
        Palette p = palette(parts.length > 2 ? parts[2] : "white");
        Vec3 d = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        boolean drawn = lod > 0;
        double dist = mc.player == null ? 999 : mc.player.position().distanceTo(pos);
        float sc = Math.max(0.3f, s);
        // Each style's sound: three layers on one instant (tools/gen_impact_sounds.py), pitched a little each time.
        String snd = switch (style) {
            case "hit_light", "rapid" -> "kit_hit_light";
            case "hit_heavy" -> "kit_hit_heavy";
            case "slam_ground" -> "kit_slam";
            case "uppercut" -> "kit_uppercut";
            case "crush" -> "kit_crush";
            case "shockwave" -> "kit_shockwave";
            default -> null;
        };
        if (snd != null) sound(snd, pos, 0.8f + 0.4f * Math.min(2f, sc) / 2f, (0.92f + RNG.nextFloat() * 0.16f) / (float) Math.sqrt(Math.max(0.5f, sc)));
        switch (style) {
            case "hit_light" -> hitLight(level, pos, d, sc, p, now, drawn);
            case "hit_heavy" -> hitHeavy(level, pos, d, sc, p, now, drawn, dist);
            case "slam_ground" -> slam(level, pos, d, sc, p, now, drawn, dist);
            case "uppercut" -> uppercut(level, pos, d, sc, p, now, drawn, dist);
            case "crush" -> crush(level, pos, d, sc, p, now, drawn);
            case "rapid" -> rapid(level, pos, d, sc, p, now, drawn);
            case "shockwave" -> shockwave(level, pos, d, sc, p, now, drawn, dist);
            default -> {}
        }
    }

    // ---------------------------------------------------------------- the styles

    /** A jab: a pinpoint of white, a sharp lopsided star (longest along the blow), one thin ring off it, a few flecks. */
    static void hitLight(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn) {
        Flashes.flash(pos, 0.05f * s, 0.4f * s, p.core(), 1f, 2, now);
        star(pos, d, 5, 0.75 * s, 0.05f * s, 0.6, p.spike(), 3, now);
        star(pos, d, 3, 0.45 * s, 0.035f * s, 0.9, p.ink(), 3, now);
        Flashes.shock(pos, d, 0.08f * s, 0.65f * s, 0.025f * s, p.ink(), p.rim(), 0.8f, 0.09f, 4, now);
        if (drawn) sparks(level, pos, d, q(6), 0.3 * s, p.grit(), 0.07f * s, 6);
    }

    /**
     * A heavy blow: a contact flash there for a frame, a blot of dark pressure, a spiked star thrown along the blow, a
     * cone of pressure rings pushed out of the far side, dark speed lines driven through, grit and a short shake.
     */
    static void hitHeavy(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn, double dist) {
        Flashes.flash(pos, 0.1f * s, 0.9f * s, p.core(), 1f, 2, now);
        Flashes.ink(pos, 0.2f * s, 0.85f * s, p.ink(), 0.85f, 6, now);
        star(pos, d, 8, 1.5 * s, 0.09f * s, 0.55, p.spike(), 4, now);
        star(pos, d, 5, 1.0 * s, 0.06f * s, 0.8, p.ink(), 4, now);
        for (int k = 0; k < 3; k++) {
            Vec3 at = pos.add(d.scale(0.15 + 0.35 * k));
            Flashes.shock(at, d, (0.12f + 0.08f * k) * s, (0.55f + 0.3f * k) * s, (0.03f + 0.008f * k) * s, p.ink(), p.rim(), 0.85f - 0.12f * k,
                    0.1f + 0.05f * k, 4 + k, now + k / 2);
        }
        Vec3[] basis = basis(d);
        for (int i = 0; i < 8; i++) {
            double a = RNG.nextDouble() * Math.PI * 2, r = (0.1 + RNG.nextDouble() * 0.45) * s;
            Vec3 off = basis[0].scale(Math.cos(a) * r).add(basis[1].scale(Math.sin(a) * r));
            Vec3 from = pos.subtract(d.scale(0.4 * s)).add(off);
            Flashes.bolt(from, from.add(d.scale((1.6 + RNG.nextDouble() * 1.6) * s)).add(off.scale(0.6)), 0.02f * s, 0f, 0, p.ink(), null, 0.75f,
                    3 + RNG.nextInt(2), now);
        }
        if (drawn) {
            sparks(level, pos, d, q(14), 0.5 * s, p.grit(), 0.09f * s, 9);
            for (int i = 0; i < q(6); i++) {
                Vec3 v = d.scale(0.3).add(randomUnit().scale(0.25)).add(0, 0.12, 0);
                add(level, pos, v.scale(s), Sprite.SHARD, i % 2 == 0 ? p.ink() : p.spike(), 0.95f, 0.1f * s, 0.03f, 16 + RNG.nextInt(8)).gravity(0.7f).physics();
            }
        }
        if (dist < 14) ScreenEffects.shake(0.35f * (float) (1 - dist / 14), 6);
    }

    /**
     * A ground slam: a flat shock ring along the ground (a second behind it), radial cracks, a wall of dust rolling out,
     * a plume up the middle, debris thrown up and falling, a blot where it struck, and a heavy shake.
     */
    static void slam(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn, double dist) {
        Vec3 ground = groundBelow(level, pos).add(0, 0.05, 0);
        Vec3 up = new Vec3(0, 1, 0);
        Flashes.flash(ground.add(0, 0.3, 0), 0.15f * s, 1.3f * s, p.core(), 1f, 2, now);
        Flashes.ink(ground.add(0, 0.2, 0), 0.4f * s, 1.5f * s, p.ink(), 0.8f, 7, now);
        Flashes.shock(ground, up, 0.5f * s, 3.6f * s, 0.07f * s, p.ink(), p.rim(), 0.85f, 0f, 10, now);
        Flashes.shock(ground.add(0, 0.02, 0), up, 0.3f * s, 2.4f * s, 0.05f * s, p.dust(), p.ink(), 0.6f, 0f, 12, now + 2);
        ImpactFx.crack(level, ground, d, 1.25f * s, now, drawn);
        // Short spikes of grit thrown up and out round the rim.
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + RNG.nextDouble() * 0.4;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 from = ground.add(out.scale(0.5 * s));
            Flashes.spike(from, from.add(out.scale((0.9 + RNG.nextDouble() * 0.8) * s)).add(0, (0.5 + RNG.nextDouble() * 0.8) * s, 0), 0.07f * s,
                    i % 2 == 0 ? p.ink() : p.spike(), 0.9f, 5, now);
        }
        if (drawn) {
            int n = q(Math.round(26 * s));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + RNG.nextDouble() * 0.25;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                add(level, ground.add(out.scale(0.5 * s)).add(0, 0.15, 0), out.scale(0.2 * s).add(0, 0.02, 0), Sprite.SMOKE, i % 3 == 0 ? p.ink() : p.dust(),
                        0.6f, 0.45f * s, 1.3f * s, 20 + RNG.nextInt(10));
            }
            for (int i = 0; i < q(Math.round(8 * s)); i++) {
                add(level, ground.add(randomUnit().multiply(0.4, 0, 0.4).scale(s)), new Vec3(0, (0.12 + RNG.nextDouble() * 0.1) * s, 0), Sprite.SMOKE, p.dust(),
                        0.5f, 0.5f * s, 1.6f * s, 22 + RNG.nextInt(8));
            }
            debris(level, ground, q(Math.round(18 * s)), 0.45 * s);
            sparks(level, ground.add(0, 0.2, 0), up, q(12), 0.45 * s, p.grit(), 0.08f * s, 10);
        }
        if (dist < 22) ScreenEffects.shake(0.7f * (float) (1 - dist / 22), 10);
    }

    /**
     * A launcher: a column of pressure rings stacked up and rising, streaks shooting up, a dust disk at the feet and grit
     * flung up.
     */
    static void uppercut(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn, double dist) {
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 ground = groundBelow(level, pos).add(0, 0.05, 0);
        Flashes.flash(pos, 0.1f * s, 0.9f * s, p.core(), 1f, 2, now);
        star(pos, up, 6, 1.3 * s, 0.08f * s, 0.45, p.spike(), 4, now);
        for (int k = 0; k < 4; k++) {
            Vec3 at = pos.add(0, (0.1 + 0.45 * k) * s, 0);
            Flashes.shock(at, up, (0.15f + 0.05f * k) * s, (0.7f + 0.15f * k) * s, (0.035f - 0.004f * k) * s, p.ink(), p.rim(), 0.85f - 0.12f * k,
                    0.16f + 0.04f * k, 5 + k, now + k / 2);
        }
        Vec3[] basis = basis(up);
        for (int i = 0; i < 9; i++) {
            double a = RNG.nextDouble() * Math.PI * 2, r = (0.15 + RNG.nextDouble() * 0.5) * s;
            Vec3 off = basis[0].scale(Math.cos(a) * r).add(basis[1].scale(Math.sin(a) * r));
            Vec3 from = pos.add(off).subtract(0, 0.3 * s, 0);
            Flashes.bolt(from, from.add(0, (2.0 + RNG.nextDouble() * 1.8) * s, 0).add(off.scale(0.3)), 0.022f * s, 0f, 0, p.ink(), null, 0.75f,
                    4 + RNG.nextInt(2), now);
        }
        Flashes.shock(ground, up, 0.3f * s, 2.0f * s, 0.05f * s, p.dust(), p.ink(), 0.6f, 0f, 9, now);
        if (drawn) {
            int n = q(Math.round(14 * s));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                add(level, ground.add(out.scale(0.3 * s)).add(0, 0.1, 0), out.scale(0.12 * s).add(0, 0.03, 0), Sprite.SMOKE, p.dust(), 0.5f, 0.35f * s,
                        0.9f * s, 16 + RNG.nextInt(8));
            }
            sparks(level, pos, up, q(14), 0.6 * s, p.grit(), 0.08f * s, 10);
        }
        if (dist < 16) ScreenEffects.shake(0.4f * (float) (1 - dist / 16), 6);
    }

    /**
     * A crushing grip: lines and grit drawn inward and a ring closing for three ticks (the squeeze), then it bursts: a
     * flash, a ring and a star out of the grip.
     */
    static void crush(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn) {
        // The squeeze: spikes pointing in from all round, a ring tightening.
        for (int i = 0; i < 10; i++) {
            Vec3 u = randomUnit();
            Vec3 from = pos.add(u.scale(1.3 * s));
            Flashes.spike(from, pos.add(u.scale(0.25 * s)), 0.06f * s, i % 2 == 0 ? p.ink() : p.rim(), 0.85f, 3, now + i % 2);
        }
        Flashes.shock(pos, d, 1.2f * s, 0.25f * s, 0.035f * s, p.ink(), p.rim(), 0.8f, 0f, 3, now);
        Flashes.ink(pos, 0.6f * s, 0.25f * s, p.ink(), 0.7f, 3, now);
        if (drawn) {
            for (int i = 0; i < q(16); i++) {
                Vec3 from = pos.add(randomUnit().scale((1.0 + RNG.nextDouble() * 0.5) * s));
                add(level, from, Vec3.ZERO, Sprite.SPARK, i % 2 == 0 ? p.grit() : p.ink(), 0.9f, 0.08f * s, 0.03f, 6).attract(pos, 0.12);
            }
        }
        // The burst, three ticks on.
        long burst = now + 3;
        Flashes.flash(pos, 0.1f * s, 1.0f * s, p.core(), 1f, 2, burst);
        Flashes.shock(pos, d, 0.2f * s, 1.4f * s, 0.04f * s, p.ink(), p.rim(), 0.85f, 0.05f, 5, burst);
        Flashes.shock(pos, new Vec3(0, 1, 0), 0.2f * s, 1.2f * s, 0.035f * s, p.ink(), p.rim(), 0.7f, 0f, 5, burst);
        for (int i = 0; i < 8; i++) {
            Vec3 u = randomUnit();
            Flashes.spike(pos.add(u.scale(0.15 * s)), pos.add(u.scale((0.9 + RNG.nextDouble() * 0.6) * s)), 0.07f * s, i % 3 == 0 ? p.ink() : p.spike(),
                    0.95f, 4, burst);
        }
    }

    /** A flurry: {@code 6 + 3s} small hits scattered round the point, a tick apart (drawn shapes only after the first). */
    static void rapid(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn) {
        int n = 6 + Math.round(3 * s);
        Vec3[] basis = basis(d);
        for (int i = 0; i < n; i++) {
            Vec3 at = pos.add(basis[0].scale(gauss(0.35 * s))).add(basis[1].scale(gauss(0.3 * s))).add(d.scale(gauss(0.1)));
            long t = now + i;
            Flashes.flash(at, 0.04f * s, 0.3f * s, p.core(), 0.95f, 2, t);
            star(at, d, 4, 0.5 * s, 0.035f * s, 0.7, i % 2 == 0 ? p.spike() : p.rim(), 2, t);
            Flashes.shock(at, d, 0.06f * s, 0.4f * s, 0.018f * s, p.ink(), p.rim(), 0.7f, 0.08f, 3, t);
        }
        if (drawn) sparks(level, pos, d, q(10), 0.35 * s, p.grit(), 0.06f * s, 8);
    }

    /**
     * The shockwave: air pushed out of the way of a blow that fast. Rings of compressed air wrapped tight round the arm
     * behind the fist ({@code pos} is the fist, the arm runs back along {@code -d}), back to front; then rings rolling off
     * the fist one a tick, travelling on along the blow and widening only a little: a cone of sonic booms. A small hot
     * flash at the knuckles and a swirl of dust beneath; no slashes.
     */
    static void shockwave(ClientLevel level, Vec3 pos, Vec3 d, float s, Palette p, long now, boolean drawn, double dist) {
        Flashes.flash(pos, 0.08f * s, 0.6f * s, p.core(), 1f, 2, now);
        // Round the arm: tight, back to front.
        for (int k = 0; k < 4; k++) {
            Vec3 at = pos.subtract(d.scale((1.05 - 0.3 * k) * s));
            Flashes.airRing(at, d, 0.26f * s, 0.4f * s, 0.16f * s, p.spike(), 0.85f, 0.03f, 7, now + (k == 3 ? 1 : 0));
        }
        // Off the fist: launched one a tick, rolling forward, each a little wider.
        for (int k = 0; k < 5; k++) {
            float r0 = (0.3f + 0.06f * k) * s, r1 = (0.55f + 0.16f * k) * s;
            Flashes.airRing(pos.add(d.scale(0.1 * s)), d, r0, r1, (0.18f + 0.025f * k) * s, k % 2 == 0 ? p.spike() : p.rim(), 0.95f - 0.08f * k,
                    (0.26f + 0.04f * k) * s, 8 + k, now + k);
        }
        // A faint dark lip inside the first ring, so it reads against bright sky too.
        Flashes.shock(pos.add(d.scale(0.1 * s)), d, 0.2f * s, 0.5f * s, 0.02f * s, p.ink(), p.rim(), 0.5f, 0.22f * s, 6, now);
        Vec3 ground = groundBelow(level, pos).add(0, 0.05, 0);
        if (pos.y - ground.y < 2.5 && drawn) {
            int n = q(Math.round(12 * s));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                Vec3 v = out.scale(0.1 * s).add(d.multiply(1, 0, 1).scale(0.12 * s)).add(0, 0.012, 0);
                add(level, ground.add(out.scale(0.3 * s)).add(0, 0.1, 0), v, Sprite.SMOKE, p.dust(), 0.45f, 0.35f * s, 0.9f * s, 16 + RNG.nextInt(8));
            }
        }
        if (dist < 16) ScreenEffects.shake(0.3f * (float) (1 - dist / 16), 5);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * A lopsided star of {@code n} spikes round {@code d}: one straight along it (the longest), the rest spread by about
     * {@code spread} (0 all along it, 1 all round), shorter the further off the blow they point.
     */
    static void star(Vec3 pos, Vec3 d, int n, double length, float width, double spread, float[] c, int life, long now) {
        for (int i = 0; i < n; i++) {
            Vec3 dir = i == 0 ? d : d.add(randomUnit().scale(spread * 2)).normalize();
            double along = Math.max(0.2, dir.dot(d));
            double len = length * (0.45 + 0.55 * along) * (i == 0 ? 1.15 : 0.75 + RNG.nextDouble() * 0.4);
            Flashes.spike(pos, pos.add(dir.scale(len)), width * (float) (0.6 + 0.4 * along), c, 0.95f, life, now);
        }
    }

    /** Two unit vectors across {@code d}. */
    static Vec3[] basis(Vec3 d) {
        Vec3 a = d.cross(Math.abs(d.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
        return new Vec3[] {a, a.cross(d).normalize()};
    }
}
