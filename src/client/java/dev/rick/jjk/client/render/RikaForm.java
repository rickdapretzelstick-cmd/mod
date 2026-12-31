package dev.rick.jjk.client.render;

import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.yuta.RikaEntity;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What happens to Rika when all of her is there (True Love), on her voxel model (tools/voxel_rika.py: the {@code bare},
 * {@code eye}, {@code iris}, {@code _face} and {@code _mane_} bones). As an apparition her face is a blind mask. It splits
 * down the middle and folds back off a red eye, her thin hair goes and a thick mane curls out in its place, her chest and
 * shoulders swell and her jaw hangs lower. Going back is the same the other way.
 */
final class RikaForm {
    private static final float OPEN = 26, SHUT = 14;
    private static final Map<Integer, float[]> ALL = new HashMap<>();

    private RikaForm() {}

    /** 0 the apparition, 1 all of her. */
    private static float at(RikaEntity e, float now) {
        if (ALL.size() > 32) ALL.clear();
        boolean full = e.has(RikaEntity.FULL);
        float[] s = ALL.computeIfAbsent(e.getId(), k -> new float[] {0, now});
        float dt = Mth.clamp(now - s[1], 0, 3), was = s[0];
        s[1] = now;
        s[0] = Mth.clamp(was + (full ? dt / OPEN : -dt / SHUT), 0, 1);
        if (was < 0.14f && s[0] >= 0.14f) ClientFx.sound("rika_move", e.position().add(0, 2.6, 0), 0.8f, 0.6f);
        return s[0];
    }

    /** Whether all of her is still on its way out. */
    static boolean changing(RikaEntity e) {
        float[] s = ALL.get(e.getId());
        return RikaRenderer.voxel && e.has(RikaEntity.FULL) && s != null && s[0] < 1;
    }

    private static float step(float a, float b, float x) {
        float k = Mth.clamp((x - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 0 to 1, a little past it on the way. */
    private static float back(float a, float b, float x) {
        float k = Mth.clamp((x - a) / (b - a), 0, 1) - 1;
        return 1 + 2.2f * k * k * k + 1.2f * k * k;
    }

    static BbModel.Posing over(RikaEntity e, BbModel.Posing under, float now, float lookYaw, float lookPitch) {
        float u = at(e, now);
        if (!RikaRenderer.voxel) return under;
        float part = step(0.12f, 0.5f, u), gone = 1 - step(0.45f, 0.75f, u), thin = 1 - step(0.15f, 0.4f, u), up = back(0.4f, 0.95f, u), grown = back(0.3f, 0.9f, u);
        float bare = u <= 0 ? 0 : 0.72f + 0.28f * back(0.2f, 0.55f, u), eye = 0.5f + 0.5f * back(0.4f, 0.7f, u);
        // Her eye goes where she looks, in jumps, and never quite stops.
        int beat = Mth.floor(now / 23f);
        float to = step(0, 0.16f, now / 23f - beat);
        float ex = Mth.clamp(lookPitch * 0.5f, -12, 12) + Mth.lerp(to, dart(e, beat - 1, 0), dart(e, beat, 0)) + Mth.sin(now * 2.1f) * 0.6f;
        float ey = Mth.clamp(lookYaw * 0.5f, -14, 14) + Mth.lerp(to, dart(e, beat - 1, 1), dart(e, beat, 1));
        return new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String bone) {
                float[] base = under.rot(bone);
                float x = 0, y = 0, z = 0;
                if (bone.endsWith("_face")) {
                    int m = bone.startsWith("right") ? 1 : -1;
                    x = -14 * part;
                    y = -78 * m * part;
                    z = 24 * m * part;
                } else if (bone.contains("_mane_")) {
                    int m = bone.startsWith("right") ? 1 : -1, at = bone.indexOf("_mane_") + 6, i = bone.charAt(at) - '0', k = bone.length() > at + 1 ? bone.charAt(at + 2) - '0' : 0;
                    // Coiled up tight, and it unrolls; then it never lies still.
                    float w = now * 0.11f + i * 1.7f + (m > 0 ? 2.4f : 0) - k * 0.9f;
                    z = m * ((1 - up) * (k == 0 ? -20 : 62) + (4 + 4 * k) * Mth.sin(w));
                    x = (3 + 2 * k) * Mth.sin(w * 0.8f + 1);
                } else if (bone.equals("eye")) {
                    x = ex;
                    y = ey;
                } else if (bone.equals("jaw")) {
                    x = 11 * grown;
                } else {
                    return base;
                }
                x *= Mth.DEG_TO_RAD;
                y *= Mth.DEG_TO_RAD;
                z *= Mth.DEG_TO_RAD;
                return base == null ? new float[] {x, y, z} : new float[] {base[0] + x, base[1] + y, base[2] + z};
            }

            @Override
            public float @Nullable [] pos(String bone) {
                return under.pos(bone);
            }

            @Override
            public float @Nullable [] scale(String bone) {
                float[] base = under.scale(bone);
                if (bone.endsWith("_face")) return new float[] {gone, gone, gone};
                if (bone.contains("_mane_")) return bone.length() == bone.indexOf("_mane_") + 7 ? new float[] {up, up, up} : base;
                if (bone.contains("_crest_")) return new float[] {thin, thin, thin};
                float g;
                switch (bone) {
                    case "bare" -> g = bare;
                    case "eye" -> g = eye;
                    case "chest" -> g = 1 + 0.10f * grown;
                    case "left_shoulder", "right_shoulder" -> g = 1 + 0.10f * grown;
                    default -> {
                        return base;
                    }
                }
                return base == null ? new float[] {g, g, g} : new float[] {base[0] * g, base[1] * g, base[2] * g};
            }
        };
    }

    private static float dart(RikaEntity e, int beat, int axis) {
        int h = (e.getId() * 31 + beat) * 0x9E3779B1 + axis * 0x5F356495;
        h ^= h >>> 15;
        // (Mostly straight ahead.)
        return (h & 3) != 0 ? 0 : ((h >>> 8 & 255) / 255f - 0.5f) * 26;
    }
}
