package dev.rick.jjk.client.curse;

import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.Voxels;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** What the shaggy curse does to the place, and what it sounds like. */
public final class ShaggyFx {
    private static final int[] FUR = {0x45302A, 0x5B3F37, 0x342521, 0x7B5145}, BLOOD = {0x4A1E66, 0x5B2A78, 0x2C123C, 0x6F4D9E};

    private ShaggyFx() {}

    private static void spray(Vec3 at, Vec3 way, int n, double fast, int[] of, RandomSource r, float size) {
        for (int i = 0; i < n; i++) Voxels.chip(at, KoGuyFx.any(r).scale(fast * (0.4 + r.nextDouble())).add(way.scale(fast * r.nextDouble() * 1.4)).add(0, fast * 0.7, 0), size * (0.4f + 0.9f * r.nextFloat() * r.nextFloat()), of[i % of.length], 45 + r.nextInt(50));
    }

    public static void play(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, int entity) {
        RandomSource r = level.getRandom();
        switch (id) {
            case "sh_hurt" -> {
                KoWounds.tell(entity, pos, dir, s);
                KoGuyFx.sound(level, pos, "mahito_squish", 0.5f + Math.min(0.5f, s * 0.05f), 0.75f);
                if (s > 2 && r.nextInt(3) > 0) KoGuyFx.sound(level, pos, "shaggy_grunt", 0.9f, 1.1f);
                // (Tufts of it, and they come down slowly.)
                for (int i = 0; i < 6 + s * 2; i++) Voxels.loose(pos, KoGuyFx.any(r).scale(0.10).subtract(dir.scale(0.06)).add(0, 0.05, 0), 0.05f + 0.07f * r.nextFloat(), FUR[i % 4], FUR[(i + 1) % 4], 22 + r.nextInt(20), 0.006f, null);
            }
            case "sh_hop" -> {
                KoGuyFx.dust(level, pos, new Vec3(0, 1, 0), 14, 0.13);
                KoGuyFx.sound(level, pos, "shaggy_grunt", 0.6f, 1.25f);
                KoGuyFx.sound(level, pos, "swing_heavy", 0.5f, 0.7f);
            }
            case "sh_land" -> {
                ShaggyRenderer.lands(entity, 1);
                KoGuyFx.dust(level, pos, dir, 24, 0.17);
                KoGuyFx.sound(level, pos, "surge_hit", 0.8f, 0.75f);
                ClientFx.distanceShake(pos, 9, 0.22f);
            }
            case "sh_swing" -> KoGuyFx.sound(level, pos, "swing_heavy", 0.9f, entity == 0 ? 0.95f : 0.8f);
            case "sh_squeeze" -> {
                KoGuyFx.sound(level, pos, "mahito_squish", 0.7f, 1.1f);
                KoGuyFx.sound(level, pos, "shaggy_chuckle", 0.9f, 1);
            }
            case "sh_chomp" -> {
                KoGuyFx.sound(level, pos, "miwa_bite", 1.1f, 0.6f);
                KoGuyFx.sound(level, pos, "ko_guy_chew", 1.1f, 0.8f);
                ClientFx.distanceShake(pos, 8, 0.25f);
                for (int i = 0; i < 12 * s; i++) Voxels.chip(pos, KoGuyFx.any(r).scale(0.12).add(0, 0.12, 0), 0.04f + 0.04f * r.nextFloat(), i % 3 == 0 ? 0xC9C6BE : 0x8E1626, 30 + r.nextInt(30));
            }
            case "sh_roll" -> {
                KoGuyFx.sound(level, pos, "surge_dash", 0.9f, 0.7f);
                KoGuyFx.sound(level, pos, "shaggy_chuckle", 1.1f, 1.15f);
                KoGuyFx.dust(level, pos, dir.scale(-1), 20, 0.18);
            }
            case "sh_bonk" -> {
                KoGuyFx.sound(level, pos, "kit_crush", 1.1f, 0.8f);
                KoGuyFx.sound(level, pos, "shaggy_grunt", 1.1f, 0.8f);
                spray(pos.add(dir.scale(0.6)), dir.scale(-1), 30, 0.13, FUR, r, 0.09f);
            }
            case "sh_sever" -> {
                KoGuyFx.sound(level, pos, "severing_hit_3", 1, 0.9f);
                KoGuyFx.sound(level, pos, "shaggy_scream", 1.4f, 1);
                KoGuyFx.sound(level, pos, "mahito_squish", 1.1f, 0.6f);
                spray(pos, dir, 90, 0.17, BLOOD, r, 0.10f);
            }
            case "sh_nail" -> {
                // (Right through it, and into what is left of the other end.)
                KoGuyFx.sound(level, pos, "kit_crush", 1.1f, 1.3f);
                KoGuyFx.sound(level, pos, "miwa_through", 0.9f, 1.2f);
                spray(pos, new Vec3(0, 1, 0), 40, 0.14, BLOOD, r, 0.08f);
                for (int i = 0; i < 26; i++) Voxels.loose(pos, KoGuyFx.any(r).scale(0.28), 0.05f + 0.08f * r.nextFloat(), i % 3 == 0 ? 0xFFFFFF : 0x46D8EE, 0x0B2E4A, 8 + r.nextInt(8), 0, null);
            }
            case "sh_spikes" -> {
                ShaggyRenderer.spikes(entity);
                KoGuyFx.sound(level, pos, "severing_hit_1", 1.3f, 0.7f);
                KoGuyFx.sound(level, pos, "shaggy_scream", 1.5f, 0.85f);
                spray(pos, new Vec3(0, 1, 0), 110, 0.22, BLOOD, r, 0.11f);
                for (int i = 0; i < 40; i++) Voxels.loose(pos, KoGuyFx.any(r).scale(0.4), 0.06f + 0.10f * r.nextFloat(), i % 3 == 0 ? 0xFFFFFF : 0x46D8EE, 0x0B2E4A, 9 + r.nextInt(8), 0, null);
            }
            case "sh_gone" -> {
                KoGuyFx.sound(level, pos, "shaggy_chuckle", 1.6f, 0.9f);
                for (int i = 0; i < 60; i++) Voxels.loose(pos.add(KoGuyFx.any(r).scale(0.7)), new Vec3(0, 0.05 + 0.07 * r.nextDouble(), 0), 0.12f + 0.16f * r.nextFloat(), BLOOD[i % 4], 0x120818, 20 + r.nextInt(20), -0.002f, null);
            }
            case "sh_near" -> {
                KoGuyFx.sound(level, pos, "shaggy_chuckle", 2.4f, 0.8f);
                KoGuyFx.sound(level, pos, "shaggy_grunt", 1.8f, 0.7f);
            }
            case "sh_ends" -> {
                ShaggyRenderer.ends(entity);
                KoGuyFx.sound(level, pos, "mahito_squish", 1.3f, 0.5f);
                KoGuyFx.sound(level, pos, "shaggy_grunt", 1.2f, 0.6f);
                ClientFx.distanceShake(pos, 16, 0.45f);
                for (int i = 0; i < 70; i++) Voxels.loose(pos.add(KoGuyFx.any(r).scale(0.8)).add(0, 0.9, 0), new Vec3(0, 0.06 + 0.10 * r.nextDouble(), 0), 0.12f + 0.2f * r.nextFloat(), BLOOD[i % 4], 0x120818, 24 + r.nextInt(24), -0.003f, null);
            }
            default -> {}
        }
    }
}
