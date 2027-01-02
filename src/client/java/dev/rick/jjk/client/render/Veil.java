package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Cursed energy about a thing: see-through cubes that climb it all round, thin out above it, and never stand still. */
public final class Veil {
    /** Half of one of its cubes: two pixels large. */
    private static final float HALF = 1 / 16f, EDGE = HALF * 2;
    private static final RenderType SHAPE = RenderTypes.outline(Identifier.withDefaultNamespace("textures/misc/white.png"));

    private Veil() {}

    /**
     * Round the pose's origin, from there up: {@code wide} and {@code deep} (half of each) and {@code high} is what is in the middle of it;
     * {@code strong}, 0 to 1: how far it goes beyond that, and how much there is of it. {@code mark}: what it goes into the silhouette buffer as
     * besides (hush/HushLook.mark); 0: it doesn't.
     */
    public static void draw(OrderedSubmitNodeCollector c, PoseStack ps, int rgb, float wide, float deep, float high, float strong, float t, int mark) {
        if (strong <= 0.01f) return;
        c.submitCustomGeometry(ps, Glow.VEIL, (pose, buf) -> cubes(pose, buf, rgb, wide, deep, high, strong, t, 0));
        if (mark != 0) c.submitCustomGeometry(ps, SHAPE, (pose, buf) -> cubes(pose, buf, rgb, wide, deep, high, strong, t, mark));
    }

    private static void cubes(PoseStack.Pose pose, VertexConsumer buf, int rgb, float wide, float deep, float high, float strong, float t, int mark) {
        float rx = wide + HALF * (1.2f + strong), rz = deep + HALF * (1.2f + strong), top = high * (1 + 0.65f * strong) + EDGE, climbing = t * (0.10f + 0.10f * strong);
        int nx = Mth.ceil(rx / EDGE), nz = Mth.ceil(rz / EDGE), ny = Mth.ceil(top * 1.35f / EDGE), light = dev.rick.jjk.client.fx.Voxels.mix(rgb, 0xFFFFFF, 0.45f);
        for (int i = -nx; i <= nx; i++) for (int k = -nz; k <= nz; k++) {
            float x = i * EDGE, z = k * EDGE, d = Mth.sqrt(x * x / (rx * rx) + z * z / (rz * rz));
            // (A shell of it: what it is about stays to be seen.)
            if (d > 1.12f || d < 0.62f && nx > 1 && nz > 1) continue;
            int id = (i + 40) * 97 + k + 40;
            float tall = top * (0.55f + 0.8f * Cubes.hash(id, 211) * (0.75f + 0.25f * Mth.sin(t * 0.13f + id))), climbs = climbing + Cubes.hash(id, 212) * 9, step = climbs - Mth.floor(climbs);
            for (int j = 0; j <= ny; j++) {
                float y = (j + step) * EDGE, q = y / tall;
                if (q > 1) break;
                float v = Cubes.hash(id, j - Mth.floor(climbs) + 50000);
                if (v < 0.30f + 0.35f * q) continue;
                float h = HALF * (1 - 0.6f * q * q) * (v > 0.9f ? 0.6f : 1), a = (0.16f + 0.34f * strong) * (1 - 0.7f * q) * Math.min(1, j + step + 0.2f);
                int argb = Math.round(255 * a) << 24 | (v > 0.84f ? light : rgb) & 0xFFFFFF, sides = Sides.seen(pose, x, y, z, h);
                for (int s = 0; s < 6; s++) {
                    if ((sides >> s & 1) == 0) continue;
                    if (mark == 0) Sides.put(pose, buf, x, y, z, h, s, argb);
                    else Sides.mark(pose, buf, x, y, z, h, s, mark);
                }
            }
        }
    }
}
