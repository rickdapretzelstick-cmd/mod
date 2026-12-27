package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.sanctum.SanctumClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** What a sanctum's scene puts on its hero, over whatever skin they have: hurts, the light they mend in, shut eyes, sunglasses. */
public class LessonLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType HURT = RenderTypes.entityTranslucent(JJK.id("textures/entity/sanctum/lesson_wounds.png")),
            LIGHT = RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/sanctum/lesson_mending.png"));

    /** How much of each there is just now (0..1); {@code left} and {@code right} are how far shut that eye is. */
    public record Marks(float hurt, float light, float left, float right, boolean shades) {}

    public LessonLayer(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        Integer id = state.getData(PoseKeys.ENTITY);
        Marks m = id == null || state.isInvisible ? null : SanctumClient.marks(id);
        if (m == null) return;
        if (m.hurt > 0.01f) c.order(1).submitModel(getParentModel(), state, ps, HURT, light, OverlayTexture.NO_OVERLAY, tint(m.hurt), null, 0);
        if (m.light > 0.01f) c.order(2).submitModel(getParentModel(), state, ps, LIGHT, 0xF000F0, OverlayTexture.NO_OVERLAY, tint(m.light), null, 0);
        if (m.left <= 0 && m.right <= 0 && !m.shades) return;
        ps.pushPose();
        getParentModel().head.translateAndRotate(ps);
        if (m.shades) c.order(1).submitCustomGeometry(ps, RenderTypes.debugQuads(), LessonLayer::shades);
        else c.order(1).submitCustomGeometry(ps, RenderTypes.debugQuads(), (pose, b) -> {
            lid(pose, b, -3, m.right);
            lid(pose, b, 1, m.left);
        });
        ps.popPose();
    }

    private static int tint(float a) {
        return Math.round(255 * Math.min(1, a)) << 24 | 0xFFFFFF;
    }

    /** An eye shut: the lid's shadow over it, a dark line of lashes under that. */
    private static void lid(PoseStack.Pose p, VertexConsumer b, float x, float shut) {
        if (shut <= 0) return;
        float z = -4.62f, y1 = -4.1f + 1.15f * shut;
        face(p, b, x, -4.1f, x + 2, y1, z, 0xD0483428);
        face(p, b, x, y1 - 0.3f, x + 2, y1, z - 0.01f, 0xFF2A1A16);
    }

    /** Round dark glasses: two lenses, the bridge, the arms back over the ears. */
    private static void shades(PoseStack.Pose p, VertexConsumer b) {
        float z = -4.75f;
        for (float x : new float[] {-3.55f, 0.55f}) {
            face(p, b, x + 0.4f, -4.95f, x + 2.6f, -2.45f, z, 0xFF101218);
            face(p, b, x, -4.55f, x + 3, -2.85f, z, 0xFF101218);
            face(p, b, x + 0.5f, -4.5f, x + 1.2f, -3.9f, z - 0.02f, 0xFF4A5A78);
        }
        face(p, b, -0.6f, -4.35f, 0.6f, -4.0f, z, 0xFF2A2C34);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 4.62f;
            float[][] q = {{x, -4.4f, z}, {x, -4.4f, 1}, {x, -4.0f, 1}, {x, -4.0f, z}};
            for (int i = 0; i < 8; i++) {
                float[] v = q[i < 4 ? i : 7 - i];
                b.addVertex(p, v[0] / 16, v[1] / 16, v[2] / 16).setColor(0xFF2A2C34);
            }
            face(p, b, side < 0 ? x : 3.5f, -4.4f, side < 0 ? -3.5f : x, -4.0f, z, 0xFF2A2C34);
        }
    }

    private static void face(PoseStack.Pose p, VertexConsumer b, float x0, float y0, float x1, float y1, float z, int color) {
        b.addVertex(p, x0 / 16, y1 / 16, z / 16).setColor(color);
        b.addVertex(p, x1 / 16, y1 / 16, z / 16).setColor(color);
        b.addVertex(p, x1 / 16, y0 / 16, z / 16).setColor(color);
        b.addVertex(p, x0 / 16, y0 / 16, z / 16).setColor(color);
    }
}
