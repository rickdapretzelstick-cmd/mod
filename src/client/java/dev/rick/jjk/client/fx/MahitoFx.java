package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.core.net.FxPayload;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import static dev.rick.jjk.client.fx.ClientFx.*;

/** Mahito's: a cold, thin blue where a soul is touched, and wet red where the body follows (the change itself is client/mahito/Flesh). */
final class MahitoFx {
    private static final float[] SOUL = {0.55f, 0.8f, 0.95f}, MEAT = {0.5f, 0.12f, 0.14f};

    private MahitoFx() {}

    static void play(FxPayload p, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now) {
        boolean drawn = lod > 0;
        switch (p.id()) {
            case "mahito_reach" -> sound("mahito_reach", pos, 0.8f, 0.96f + RNG.nextFloat() * 0.08f);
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

    /** Thin threads of it, rising. */
    private static void wisps(ClientLevel level, Vec3 pos, int n, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 at = pos.add(RNG.nextGaussian() * 0.22, RNG.nextGaussian() * 0.35, RNG.nextGaussian() * 0.22);
            add(level, at, new Vec3(RNG.nextGaussian() * speed * 0.5, speed * (0.5 + RNG.nextDouble()), RNG.nextGaussian() * speed * 0.5), Sprite.SMOKE, SOUL, 0.5f, 0.16f, 0.4f, 16);
        }
    }
}
