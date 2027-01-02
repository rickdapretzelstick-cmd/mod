package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Cursed energy about a thing: see-through cubes that climb it all round, thin out above it, and never stand still. */
public final class Veil {
    /** Half of one of its cubes: two pixels large. */
    private static final float HALF = 1 / 16f, EDGE = HALF * 2;
    /** How many cubes' height it climbs in a tick. */
    private static final float RISES = 0.11f;
    private static final RenderType SHAPE = RenderTypes.outline(Identifier.withDefaultNamespace("textures/misc/white.png"));

    private Veil() {}

    /**
     * Round the pose's origin, from there up: {@code wide} and {@code deep} (half of each) and {@code high} is what is in the middle of it;
     * {@code strong}, 0 to 1: how high it goes beyond that, and how much there is of it: never how fast, that is {@code t}'s business alone, so that
     * it flows on evenly whatever becomes of it. {@code mark}: what it goes into the silhouette buffer as besides (hush/HushLook.energy); 0: it doesn't.
     */
    public static void draw(SubmitNodeCollector c, PoseStack ps, int rgb, float wide, float deep, float high, float strong, float t, int mark) {
        if (strong <= 0.01f) return;
        c.order(2).submitCustomGeometry(ps, Glow.VEIL, (pose, buf) -> cubes(pose, buf, rgb, wide, deep, high, strong, t, 0));
        // (Before the thing itself: what that is marked as holds, where they are over one another.)
        if (mark != 0) c.order(-1).submitCustomGeometry(ps, SHAPE, (pose, buf) -> cubes(pose, buf, rgb, wide, deep, high, strong, t, mark));
    }

    private static void cubes(PoseStack.Pose pose, VertexConsumer buf, int rgb, float wide, float deep, float high, float strong, float t, int mark) {
        float rx = wide + HALF * 1.8f, rz = deep + HALF * 1.8f, top = high * (1 + 0.65f * strong) + EDGE, much = 0.2f + 0.4f * strong;
        int nx = Mth.ceil(rx / EDGE), nz = Mth.ceil(rz / EDGE), ny = Mth.ceil(top * 1.35f / EDGE), light = dev.rick.jjk.client.fx.Voxels.mix(rgb, 0xFFFFFF, 0.4f);
        for (int i = -nx; i <= nx; i++) for (int k = -nz; k <= nz; k++) {
            float x = i * EDGE, z = k * EDGE, d = Mth.sqrt(x * x / (rx * rx) + z * z / (rz * rz));
            // (A shell of it: what it is about stays to be seen.)
            if (d > 1.12f || d < 0.62f && nx > 1 && nz > 1) continue;
            int id = (i + 40) * 97 + k + 40;
            float tall = top * (0.55f + 0.8f * Cubes.hash(id, 211)), climbs = t * RISES + Cubes.hash(id, 212) * 9;
            int whole = Mth.floor(climbs);
            float step = climbs - whole;
            for (int j = 0; j <= ny; j++) {
                float y = (j + step) * EDGE, q = y / tall;
                if (q >= 1) break;
                // (One and the same cube all the way up. None of them is ever there or gone at once: they come and go by getting larger and smaller.)
                float v = Cubes.hash(id, j - whole + 50000), there = ease((v - 0.28f - 0.34f * q) * 5) * ease(j + step) * ease((1 - q) * 2.5f);
                if (there < 0.02f) continue;
                float h = HALF * (v > 0.9f ? 0.65f : 1) * (0.35f + 0.65f * there), a = much * there * (1 - 0.45f * q);
                int argb = Math.round(255 * a) << 24 | (v > 0.84f ? light : rgb) & 0xFFFFFF, sides = Sides.seen(pose, x, y, z, h);
                for (int s = 0; s < 6; s++) {
                    if ((sides >> s & 1) == 0) continue;
                    if (mark == 0) Sides.put(pose, buf, x, y, z, h, s, argb);
                    else Sides.mark(pose, buf, x, y, z, h, s, mark);
                }
            }
        }
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
