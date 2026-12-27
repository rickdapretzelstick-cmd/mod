package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.core.net.FxPayload;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import static dev.rick.jjk.client.fx.ClientFx.*;

/** Mahito's: a cold, thin blue where a soul is touched, and wet red where the body follows (the change itself is client/mahito/Flesh). */
final class MahitoFx {
    private static final float[] SOUL = {0.55f, 0.8f, 0.95f}, MEAT = {0.5f, 0.12f, 0.14f}, DEEP = {0.16f, 0.45f, 1f}, BLOOD = {0.85f, 0.08f, 0.14f};

    private MahitoFx() {}

    static void play(FxPayload p, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now) {
        boolean drawn = lod > 0;
        switch (p.id()) {
            // The hand drawn back: cold light runs together in the open palm.
            case "mahito_reach" -> {
                sound("mahito_reach", pos, 0.8f, 0.96f + RNG.nextFloat() * 0.08f);
                Vec3 palm = palm(pos, dir);
                if (drawn) {
                    implode(level, palm, 0.9, q(20), DEEP, 0.13f, 7);
                    implode(level, palm, 0.55, q(12), SOUL, 0.09f, 7);
                }
                Flashes.flash(palm, 0.05f, 0.45f, DEEP, 0.8f, 8, now);
            }
            // And off the back foot, all at once.
            case "mahito_step" -> {
                if (!drawn) return;
                kickOff(level, pos, dir, 0.45f, now);
                Vec3 d = dir.normalize(), palm = pos.add(d.scale(mine ? 1.3 : 0.5)).add(0, mine ? -0.1 : 0.3, 0);
                for (int i = 0; i < q(9); i++) {
                    Vec3 at = palm.add(RNG.nextGaussian() * 0.12, RNG.nextGaussian() * 0.12, RNG.nextGaussian() * 0.12);
                    add(level, at, d.scale(0.28 + 0.2 * RNG.nextDouble()), Sprite.SPARK, i % 3 == 0 ? SOUL : DEEP, 0.9f, mine ? 0.05f : 0.13f, 0.02f, 8);
                }
            }
            // The soul knocked out of their back (client/mahito/LooseSoul), and what tears off it.
            case "mahito_soul" -> {
                dev.rick.jjk.client.mahito.LooseSoul.start(level, p.entityId(), dir, s);
                Vec3 d = dir.normalize(), out = pos.add(d.scale(0.35));
                if (drawn) {
                    sparks(level, out, d, q(14 + Math.round(8 * s)), 0.36 + 0.07 * s, DEEP, 0.14f, 10);
                    sparks(level, out, d, q(8 + Math.round(4 * s)), 0.3 + 0.07 * s, SOUL, 0.09f, 8);
                    // Under the palm the flesh gives: wet red, back towards him and down.
                    Vec3 hand = pos.subtract(d.scale(0.45));
                    sparks(level, hand, d.scale(-1), q(8 + Math.round(4 * s)), 0.22, BLOOD, 0.1f, 8);
                    for (int i = 0; i < q(14 + Math.round(7 * s)); i++) {
                        Vec3 v = d.scale(-0.05 - 0.1 * RNG.nextDouble()).add(gauss(0.09), 0.04 + 0.14 * RNG.nextDouble(), gauss(0.09));
                        add(level, hand.add(gauss(0.1), gauss(0.12), gauss(0.1)), v, Sprite.SHARD, i % 3 == 0 ? MEAT : BLOOD, 0.95f, 0.13f, 0.04f, 14);
                    }
                    Flashes.flash(out, 0.2f, 1.1f + 0.25f * (float) s, DEEP, 0.7f, 6, now);
                    impactStar(pos.subtract(d.scale(0.4)), d.scale(-1), 5 + Math.round(2 * s), 0.7f + 0.2f * s, 0.03f, SOUL, now);
                    for (int i = 0; i < q(5 + Math.round(3 * s)); i++) add(level, out, d.scale(0.1 + 0.14 * RNG.nextDouble()).add(gauss(0.04), 0.03 + gauss(0.04), gauss(0.04)), Sprite.SMOKE, SOUL, 0.45f, 0.2f, 0.6f, 14);
                }
                if (s >= 3) sound("mahito_burst", pos, 0.6f, 1.35f);
                distanceShake(pos, 10, 0.12f + 0.06f * s);
            }
            case "mahito_touch" -> {
                sound("mahito_touch", pos, 1f, 0.95f + RNG.nextFloat() * 0.08f);
                Flashes.flash(pos, 0.15f, 0.9f, SOUL, 0.7f, 5, now);
                if (drawn) wisps(level, pos, q(10), 0.09);
                victimFeedback(p, 0.5f);
            }
            // Each mark a little higher than the last.
            case "mahito_mark" -> {
                sound("mahito_mark", pos, 0.5f, 0.85f + 0.14f * s);
                if (drawn) wisps(level, pos, q(3 + Math.round(3 * s)), 0.05);
            }
            case "mahito_keep" -> {
                if (mine) sound("mahito_keep", pos, 0.9f, 1f);
            }
            case "mahito_burst" -> {
                sound("mahito_burst", pos, 1f, 0.95f + RNG.nextFloat() * 0.1f);
                if (drawn) for (int i = 0; i < q(26); i++) {
                    Vec3 v = new Vec3(RNG.nextGaussian() * 0.12, 0.05 + RNG.nextDouble() * 0.16, RNG.nextGaussian() * 0.12);
                    add(level, pos.add(RNG.nextGaussian() * 0.25, (RNG.nextDouble() - 0.5) * s * 0.8, RNG.nextGaussian() * 0.25), v, Sprite.SHARD, MEAT, 0.95f, 0.16f, 0.05f, 18);
                }
            }
            default -> { }
        }
    }

    /** Where his drawn-back hand is, from the middle of him. */
    private static Vec3 palm(Vec3 pos, Vec3 dir) {
        Vec3 d = new Vec3(dir.x, 0, dir.z).normalize();
        return pos.add(-d.z * 0.45 - d.x * 0.3, 0.35, d.x * 0.45 - d.z * 0.3);
    }

    /** Thin threads of it, rising. */
    private static void wisps(ClientLevel level, Vec3 pos, int n, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 at = pos.add(RNG.nextGaussian() * 0.22, RNG.nextGaussian() * 0.35, RNG.nextGaussian() * 0.22);
            add(level, at, new Vec3(RNG.nextGaussian() * speed * 0.5, speed * (0.5 + RNG.nextDouble()), RNG.nextGaussian() * speed * 0.5), Sprite.SMOKE, SOUL, 0.5f, 0.16f, 0.4f, 16);
        }
    }
}
