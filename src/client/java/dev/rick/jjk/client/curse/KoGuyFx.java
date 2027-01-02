package dev.rick.jjk.client.curse;

import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.curse.KoGuy;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** What Ko-Guy does to the place, and what it sounds like: dust where he pushes off, what he spits, and what comes off him. */
public final class KoGuyFx {
    /** What he is full of. */
    private static final int[] SLIME = {0xA8A43A, 0x8A8A2C, 0xC9C766, 0x6B7A2A}, FLESH = {0x5B2A78, 0x8E8450, 0x2F6B43, 0x2C123C};

    private KoGuyFx() {}

    static void sound(ClientLevel level, Vec3 at, String name, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.HOSTILE, volume, pitch * (0.94f + 0.12f * level.getRandom().nextFloat()), false);
    }

    static Vec3 any(RandomSource r) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
    }

    public static void play(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, int entity) {
        RandomSource r = level.getRandom();
        switch (id) {
            case "ko_hurt" -> {
                KoWounds.tell(entity, pos, dir, s);
                sound(level, pos, s > 2.5f ? "mahito_squish" : "ko_guy_splat", 0.5f + Math.min(0.5f, s * 0.05f), s > 6 ? 0.85f : 1.1f);
                if (s > 2) sound(level, pos, "ko_guy_hurt", 0.9f, 1);
            }
            case "ko_kick" -> {
                KoGuyRenderer.kicks(entity, s);
                dust(level, pos, dir.scale(-1), 16, 0.16);
                sound(level, pos, "surge_dash", 0.7f, 1.25f);
                sound(level, pos, "ko_guy_buzz", 0.9f, 1.25f);
            }
            case "ko_land" -> {
                dust(level, pos, dir, 12, 0.12);
                sound(level, pos, "surge_hit", 0.5f, 1.35f);
                if (r.nextInt(2) == 0) sound(level, pos, "ko_guy_chitter", 0.9f, 1);
            }
            case "ko_crash" -> {
                dust(level, pos, dir, 46, 0.24);
                sound(level, pos, "kit_crush", 1.2f, 0.9f);
                sound(level, pos, "ko_guy_hurt", 1.2f, 0.8f);
                ClientFx.distanceShake(pos, 16, 0.45f);
            }
            case "ko_beat" -> {
                sound(level, pos, "ko_guy_buzz", 1.0f, 0.9f + 0.25f * s);
                // (What lies on the floor under him is blown out from there.)
                Vec3 foot = below(level, pos);
                if (pos.y - foot.y < 6) for (int i = 0; i < 10; i++) {
                    double a = r.nextDouble() * Mth.TWO_PI;
                    Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a));
                    blockDust(level, foot.add(o.scale(0.6 + 0.5 * r.nextDouble())), o.scale(0.18), foot);
                }
            }
            case "ko_bite" -> {
                sound(level, pos, "miwa_bite", 1.0f, 0.75f);
                sound(level, pos, "ko_guy_chew", 1.1f, 0.9f);
                for (int i = 0; i < 9 * s; i++) Voxels.chip(pos, any(r).scale(0.12).add(0, 0.12, 0), 0.03f + 0.04f * r.nextFloat(), i % 3 == 0 ? 0xC79A3A : i % 2 == 0 ? 0x8E1626 : SLIME[i % 4], 30 + r.nextInt(30));
            }
            case "ko_swing" -> sound(level, pos, entity >= 4 ? "swing_heavy" : "swing", entity >= 4 ? 1 : 0.7f, entity >= 4 ? 0.8f : 0.95f + 0.05f * entity);
            case "ko_spit" -> spat(level, pos, dir, r);
            case "ko_puddle" -> puddle(level, pos, r);
            case "ko_stab" -> {
                KoGuyRenderer.stabs(entity, pos);
                sound(level, pos, "swing_heavy", 1, 1.3f);
                sound(level, pos, "kit_crush", s > 1.2f ? 1 : 0.6f, 1.2f);
                if (s > 1.2f) dust(level, pos, new Vec3(0, 1, 0), 22, 0.18);
            }
            case "ko_tail" -> {
                KoGuyRenderer.severs(entity, pos, dir);
                sound(level, pos, "ko_guy_scream", 1.3f, 1.1f);
                sound(level, pos, "mahito_squish", 1, 0.8f);
                for (int i = 0; i < 70; i++) Voxels.chip(pos, any(r).scale(0.10 + 0.14 * r.nextDouble()).add(0, 0.16, 0), 0.03f + 0.07f * r.nextFloat() * r.nextFloat(), FLESH[i % 4 == 3 ? 2 : i % 2 == 0 ? 0 : 3], 50 + r.nextInt(50));
            }
            case "ko_free" -> {
                dust(level, pos, dir.scale(-1), 14, 0.2);
                sound(level, pos, "ko_guy_buzz", 1.1f, 1.2f);
                sound(level, pos, "ko_guy_rasp", 0.9f, 1.1f);
            }
            case "ko_swat" -> {
                sound(level, pos, "ko_guy_scream", 1, 1.3f);
                ClientFx.distanceShake(pos, 12, 0.3f);
            }
            case "stake_holds" -> {
                sound(level, pos, "kit_crush", 0.5f, 1.7f);
                for (int i = 0; i < 10; i++) Voxels.loose(pos, any(r).scale(0.12), 0.05f + 0.05f * r.nextFloat(), i % 2 == 0 ? 0x2A2430 : 0x6E5A96, 0x0A0810, 12 + r.nextInt(8), 0, null);
            }
            case "stake_breaks" -> {
                sound(level, pos, "kit_crush", 1.3f, 0.7f);
                sound(level, pos, "severing_hit_1", 1.1f, 0.8f);
                ClientFx.distanceShake(pos, 24, 0.5f);
                for (int i = 0; i < 60; i++) Voxels.chip(pos, any(r).scale(0.16).add(dir.scale(0.14)).add(0, 0.13, 0), 0.04f + 0.09f * r.nextFloat(), i % 4 == 0 ? 0xC9BFA6 : i % 2 == 0 ? 0x2B2028 : 0x3B2C30, 50 + r.nextInt(40));
                // (What it held goes up, and out by the ceiling.)
                for (int i = 0; i < 70; i++) Voxels.loose(pos.add(any(r).scale(0.5)), new Vec3(0, 0.12 + 0.25 * r.nextDouble(), 0), 0.08f + 0.16f * r.nextFloat(), 0x15101C, 0x050308, 26 + r.nextInt(24), -0.004f, null);
            }
            case "ko_near" -> {
                sound(level, pos, "ko_guy_rasp", 2.2f, 0.9f);
                sound(level, pos, "ko_guy_chitter", 2.0f, 0.8f);
            }
            case "ko_ends" -> {
                KoGuyRenderer.ends(entity);
                sound(level, pos, "ko_guy_scream", 1.3f, 0.7f);
                sound(level, pos, "mahito_squish", 1.2f, 0.6f);
                ClientFx.distanceShake(pos, 18, 0.5f);
            }
            default -> {}
        }
    }

    static Vec3 below(ClientLevel level, Vec3 at) {
        var hit = level.clip(new ClipContext(at, at.add(0, -12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? at.add(0, -12, 0) : hit.getLocation();
    }

    private static void blockDust(ClientLevel level, Vec3 at, Vec3 vel, Vec3 off) {
        var state = level.getBlockState(BlockPos.containing(off.x, off.y - 0.1, off.z));
        if (!state.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.1, at.z, vel.x, vel.y + 0.05, vel.z);
    }

    /** Off whatever is there, out of it ({@code out}) and to all sides. */
    static void dust(ClientLevel level, Vec3 at, Vec3 out, int n, double fast) {
        RandomSource r = level.getRandom();
        Vec3 in = at;
        for (Vec3 d : new Vec3[] {out.scale(-0.4), new Vec3(0, -0.3, 0), out.scale(-0.9)}) if (!level.getBlockState(BlockPos.containing(at.add(d))).isAir()) {
            in = at.add(d);
            break;
        }
        var state = level.getBlockState(BlockPos.containing(in));
        if (state.isAir()) return;
        for (int i = 0; i < n; i++) {
            Vec3 o = any(r);
            o = o.subtract(out.scale(o.dot(out) * 0.7)).scale(fast * (0.6 + r.nextDouble())).add(out.scale(fast * 0.6));
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + o.x * 2, at.y + o.y * 2, at.z + o.z * 2, o.x, o.y, o.z);
            if (i % 3 == 0) Voxels.loose(at.add(o), o.scale(0.7), 0.10f + 0.12f * r.nextFloat(), 0xB8B0A4, 0x7C766C, 10 + r.nextInt(8), -0.002f, null);
        }
    }

    /** A lump of it, with more coming after: long in the air, and wobbling. (How fast it goes is the server's too: {@link KoGuy#SPITS}.) */
    private static void spat(ClientLevel level, Vec3 at, Vec3 dir, RandomSource r) {
        sound(level, at, "ko_guy_spit", 1.2f, 1);
        var hit = level.clip(new ClipContext(at, at.add(dir.scale(KoGuy.SPITS * 18)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        double far = hit.getType() == HitResult.Type.MISS ? KoGuy.SPITS * 18 : hit.getLocation().distanceTo(at);
        int life = Math.max(2, (int) Math.ceil(far / KoGuy.SPITS));
        for (int i = 0; i < 46; i++) {
            // (The head of it is big and round; what follows is drawn out and comes to drops.)
            double back = i < 20 ? 0 : 0.10 + 1.5 * Math.pow((i - 20) / 26.0, 1.3), wide = i < 20 ? 0.17 : 0.10 * (1 - (i - 20) / 30.0);
            Vec3 o = any(r).scale(wide).subtract(dir.scale(back));
            Voxels.loose(at.add(o), dir.scale(KoGuy.SPITS), i < 20 ? 0.11f + 0.09f * r.nextFloat() : 0.05f + 0.07f * r.nextFloat(), SLIME[i % 4], SLIME[(i + 1) % 4], life, 0, null);
        }
        for (int i = 0; i < 14; i++) Voxels.chip(at, dir.scale(0.2 + 0.3 * r.nextDouble()).add(any(r).scale(0.06)), 0.03f + 0.04f * r.nextFloat(), SLIME[i % 4], 26 + r.nextInt(20));
    }

    /** It lies there, in lumps, and dries up from the edge. */
    private static void puddle(ClientLevel level, Vec3 at, RandomSource r) {
        sound(level, at, "ko_guy_splat", 1.1f, 0.9f);
        for (int i = 0; i < 150; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = 1.45 * Math.sqrt(r.nextDouble()) * (0.8 + 0.25 * Math.sin(a * 5 + at.x * 3));
            Voxels.chip(at.add(Math.cos(a) * d * 0.5, 0.10, Math.sin(a) * d * 0.5), new Vec3(Math.cos(a) * d * 0.13, 0.05 + 0.03 * r.nextDouble(), Math.sin(a) * d * 0.13), 0.09f + 0.13f * r.nextFloat() * (float) (1.4 - d / 1.5), SLIME[i % 4], 70 + (int) (60 * (1.3 - d / 1.5)));
        }
        for (int i = 0; i < 20; i++) Voxels.chip(at.add(0, 0.1, 0), any(r).scale(0.13).add(0, 0.2, 0), 0.04f + 0.05f * r.nextFloat(), SLIME[i % 4], 50);
    }
}
