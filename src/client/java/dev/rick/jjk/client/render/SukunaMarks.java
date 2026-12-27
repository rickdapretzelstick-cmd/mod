package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Sukuna's marks on whoever he has: they creep out over the face from between the brows, burning where they are still being drawn,
 * open a second pair of eyes under the first, go round the jaw and end at the wrists (tools/gen_sukuna_marks.py). When he goes they
 * draw back the way they came.
 */
public final class SukunaMarks {
    private static final int FRAMES = 8;
    /** Ticks they take to come, and to go. */
    private static final float COME = 26, GO = 12;
    private static final RenderType[] MARKS = types("marks_"), GLOW = types("glow_");
    private static final RenderType ARMS = RenderTypes.entityTranslucent(JJK.id("textures/entity/sukuna/arms.png")), GRIN = RenderTypes.entityTranslucent(JJK.id("textures/entity/sukuna/grin.png"));
    /** How far they are on each, and when that was. */
    private static final Map<Integer, float[]> ON = new HashMap<>();

    private SukunaMarks() {}

    private static RenderType[] types(String name) {
        RenderType[] r = new RenderType[FRAMES];
        Arrays.setAll(r, i -> RenderTypes.entityTranslucent(JJK.id("textures/entity/sukuna/" + name + i + ".png")));
        return r;
    }

    public static void clear() {
        ON.clear();
    }

    /** How far they are over {@code id} at {@code now} (0..1), who {@code has} him or hasn't. */
    public static float spread(int id, boolean has, float now) {
        float[] v = ON.get(id);
        if (v == null) {
            if (!has) return 0;
            if (ON.size() > 64) ON.clear();
            ON.put(id, v = new float[] {0, now});
        }
        float dt = now - v[1];
        // (Not looked at for a while, or another world's clock: there at once.)
        if (dt < 0 || dt > 60) v[0] = has ? 1 : 0;
        else v[0] = Mth.clamp(v[0] + (has ? dt / COME : -dt / GO), 0, 1);
        v[1] = now;
        if (!has && v[0] <= 0) ON.remove(id);
        return v[0];
    }

    static <S extends HumanoidRenderState, M extends HumanoidModel<S>> void draw(SubmitNodeCollector c, PoseStack ps, M model, S state, int light, float spread, float grin) {
        if (spread <= 0) return;
        int k = Mth.clamp((int) (spread * FRAMES), 0, FRAMES - 1);
        float arms = Mth.clamp((spread - 0.55f) / 0.45f, 0, 1);
        if (arms > 0) c.order(1).submitModel(model, state, ps, ARMS, light, OverlayTexture.NO_OVERLAY, Math.round(255 * arms) << 24 | 0xFFFFFF, null, 0);
        float pulse = spread < 1 ? 1 : 0.72f + 0.28f * Mth.sin(state.ageInTicks * 0.16f);
        ps.pushPose();
        model.head.translateAndRotate(ps);
        c.order(1).submitCustomGeometry(ps, MARKS[k], (p, b) -> head(p, b, 0.03f, light, -1));
        c.order(2).submitCustomGeometry(ps, GLOW[k], (p, b) -> head(p, b, 0.06f, 0xF000F0, Math.round(255 * pulse) << 24 | 0xFFFFFF));
        if (grin > 0.01f) c.order(1).submitCustomGeometry(ps, GRIN, (p, b) -> {
            // (It is drawn out of the middle of the face.)
            float w = 4 * Mth.lerp(grin, 0.35f, 1), y0 = -2.75f, y1 = y0 + 3 * Mth.lerp(grin, 0.4f, 1), z = -4.07f;
            quad(p, b, new float[][] {{-w, y1, z, 0, 1}, {w, y1, z, 1, 1}, {w, y0, z, 1, 0}, {-w, y0, z, 0, 0}}, 0, -1, light, Math.round(255 * Math.min(1, grin * 3)) << 24 | 0xFFFFFF);
        });
        ps.popPose();
    }

    /** The band round the head, from its right side over the face to its left, {@code out} off the skin. */
    private static void head(PoseStack.Pose p, VertexConsumer b, float out, int light, int color) {
        float s = 4 + out, t = 1 / 3f;
        quad(p, b, new float[][] {{-s, 0, 4, 0, 1}, {-s, 0, -4, t, 1}, {-s, -8, -4, t, 0}, {-s, -8, 4, 0, 0}}, -1, 0, light, color);
        quad(p, b, new float[][] {{-4, 0, -s, t, 1}, {4, 0, -s, 2 * t, 1}, {4, -8, -s, 2 * t, 0}, {-4, -8, -s, t, 0}}, 0, -1, light, color);
        quad(p, b, new float[][] {{s, 0, -4, 2 * t, 1}, {s, 0, 4, 1, 1}, {s, -8, 4, 1, 0}, {s, -8, -4, 2 * t, 0}}, 1, 0, light, color);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b, float[][] q, float nx, float nz, int light, int color) {
        for (float[] v : q) b.addVertex(p, v[0] / 16, v[1] / 16, v[2] / 16).setColor(color).setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, 0, nz);
    }
}
