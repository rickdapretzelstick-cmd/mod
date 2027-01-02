package dev.rick.jjk.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Smoke, dust, steam, sparks, petals: what Minecraft draws as soft little pictures, in cubes like everything else. Called where
 * {@code level.addParticle} would be, with the same arguments; what it has no cubes for (bits of blocks are fine as they are) goes on to that,
 * as all of it does with the cubes turned off.
 */
public final class Puffs {
    private static final Random R = new Random();

    private Puffs() {}

    public static void add(ClientLevel level, ParticleOptions what, double x, double y, double z, double vx, double vy, double vz) {
        if (!Voxels.on() || !cubes(what, new Vec3(x, y, z), new Vec3(vx, vy, vz))) level.addParticle(what, x, y, z, vx, vy, vz);
    }

    /** What the server sends some of ({@link dev.rick.jjk.core.fx.Fx#puff}): {@code about} is how wide, and how high. */
    static void some(ClientLevel level, String what, Vec3 at, Vec3 about, int n) {
        if (!(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(what)) instanceof ParticleOptions p)) return;
        double out = 0.02 + 0.12 * Math.min(1, n / 60.0);
        for (int i = 0; i < n; i++) add(level, p, at.x + R.nextGaussian() * about.x, at.y + R.nextGaussian() * about.y, at.z + R.nextGaussian() * about.x, R.nextGaussian() * out * 0.3, 0.01 + Math.abs(R.nextGaussian()) * out * 0.3, R.nextGaussian() * out * 0.3);
    }

    private static boolean cubes(ParticleOptions what, Vec3 at, Vec3 v) {
        ParticleType<?> t = what.getType();
        if (t == ParticleTypes.CLOUD || t == ParticleTypes.POOF) smoke(at, v, 2, 0.10f, 0xF6F4EE, 0xB9B7B2, 22, -0.002f);
        else if (t == ParticleTypes.CAMPFIRE_COSY_SMOKE) smoke(at, v, 2, 0.15f, 0x9C9894, 0x5A5654, 60, -0.0012f);
        else if (t == ParticleTypes.SMOKE) smoke(at, v, 1, 0.06f, 0x4A4644, 0x1C1A19, 20, -0.003f);
        else if (t == ParticleTypes.LARGE_SMOKE) smoke(at, v, 2, 0.12f, 0x45403E, 0x181615, 28, -0.003f);
        else if (t == ParticleTypes.SQUID_INK) smoke(at, v, 2, 0.11f, 0x1A1420, 0x08060A, 26, 0.001f);
        else if (t == ParticleTypes.GLOW_SQUID_INK) smoke(at, v, 2, 0.11f, 0x3CE0C0, 0x0E5A58, 26, 0.001f);
        else if (t == ParticleTypes.EXPLOSION) smoke(at, v, 9, 0.24f, 0xFFF3D0, 0x6A625C, 14, 0);
        else if (t == ParticleTypes.FLAME || t == ParticleTypes.SMALL_FLAME) smoke(at, v, 1, t == ParticleTypes.FLAME ? 0.07f : 0.035f, 0xFFE28A, 0xE0461A, 16, -0.002f);
        else if (t == ParticleTypes.SOUL_FIRE_FLAME || t == ParticleTypes.SOUL) smoke(at, v, 1, 0.055f, 0xC8FFFA, 0x1E8C9C, 20, -0.002f);
        else if (t == ParticleTypes.CRIT) smoke(at, v.scale(0.8), 1, 0.045f, 0xFFF6DC, 0xC8862E, 9, 0.02f);
        else if (t == ParticleTypes.SPLASH || t == ParticleTypes.FALLING_WATER) smoke(at, v, 1, 0.04f, 0xCDEBFF, 0x4C9AE0, 16, 0.03f);
        else if (t == ParticleTypes.BUBBLE || t == ParticleTypes.BUBBLE_POP) smoke(at, v, 1, 0.03f, 0xFFFFFF, 0xA8DCFF, 10, -0.004f);
        else if (t == ParticleTypes.CHERRY_LEAVES) smoke(at, v.add(spread(0.02)), 1, 0.045f, 0xFFD3E4, 0xF09ABB, 90, 0.0006f);
        else if (t == ParticleTypes.WHITE_ASH) smoke(at, v.add(spread(0.012)), 1, 0.018f, 0xE8E4DC, 0x9C9890, 70, 0.0003f);
        else if (t == ParticleTypes.CRIMSON_SPORE) smoke(at, v.add(spread(0.012)), 1, 0.022f, 0xD02838, 0x5A0810, 60, 0);
        else if (t == ParticleTypes.NOTE) smoke(at, new Vec3(0, 0.06, 0), 1, 0.07f, Mth.hsvToRgb((float) Mth.positiveModulo(v.x, 1), 0.7f, 1f) & 0xFFFFFF, 0xFFFFFF, 18, 0);
        else if (what instanceof DustParticleOptions d) {
            org.joml.Vector3f c = d.getColor();
            int rgb = Math.round(c.x * 255) << 16 | Math.round(c.y * 255) << 8 | Math.round(c.z * 255);
            smoke(at, v.scale(0.3), 1, 0.05f * d.getScale(), rgb, Voxels.mix(rgb, 0x000000, 0.35f), 24, 0);
        } else if (t == ParticleTypes.FALLING_DUST && what instanceof BlockParticleOption b) {
            int rgb = b.getState().getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).col;
            smoke(at, v, 1, 0.04f, rgb, Voxels.mix(rgb, 0x000000, 0.3f), 30, 0.008f);
        } else return false;
        return true;
    }

    private static Vec3 spread(double by) {
        return new Vec3(R.nextGaussian() * by, R.nextGaussian() * by, R.nextGaussian() * by);
    }

    private static void smoke(Vec3 at, Vec3 v, int n, float size, int from, int to, int life, float gravity) {
        for (int i = 0; i < n; i++) {
            float k = 0.65f + 0.6f * R.nextFloat();
            Voxels.loose(n == 1 ? at : at.add(spread(size * 0.9)), n == 1 ? v : v.add(spread(size * 0.09)), size * k, Voxels.mix(from, to, 0.25f * R.nextFloat()), to, Math.max(4, Math.round(life * (0.7f + 0.6f * R.nextFloat()))), gravity, null);
        }
    }
}
