package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.anim.rig.MeshSplit;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Rounds the elbows off. A jointed arm ({@link MeshSplit}) is a box either side of the elbow, and bent they stand open at the back
 * with their cut ends showing: this is the curve between them, in the arm's own texture, and in the sleeve's over it.
 */
public class ElbowLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private final LivingEntityRenderer<?, S, ?> renderer;

    public ElbowLayer(RenderLayerParent<S, M> parent, LivingEntityRenderer<?, S, ?> renderer) {
        super(parent);
        this.renderer = renderer;
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        if (state.isInvisible) return;
        for (HumanoidArm side : HumanoidArm.values()) {
            boolean right = side == HumanoidArm.RIGHT;
            ModelPart arm = right ? getParentModel().rightArm : getParentModel().leftArm;
            if (!arm.visible || !arm.hasChild(MeshSplit.LOWER)) continue;
            ModelPart fore = arm.getChild(MeshSplit.LOWER);
            Quaternionf turn = new Quaternionf().rotationZYX(fore.zRot, fore.yRot, fore.xRot);
            if (!fore.visible || Math.abs(fore.xRot) < 0.12f) continue;
            boolean slim = state instanceof AvatarRenderState a && a.skin.model() == PlayerModelType.SLIM;
            boolean sleeve = state instanceof AvatarRenderState a && (right ? a.showRightSleeve : a.showLeftSleeve);
            Identifier texture = renderer.getTextureLocation(state);
            RenderType type = RenderTypes.entityCutout(texture);
            int over = LivingEntityRenderer.getOverlayCoords(state, 0), wide = slim ? 3 : 4;
            // (Bent the way an elbow goes it opens behind, and the other way in front.)
            int out = fore.xRot < 0 ? 1 : -1, steps = Math.max(2, Mth.ceil(Math.abs(fore.xRot) / 0.25f));
            ps.pushPose();
            arm.translateAndRotate(ps);
            ps.translate(fore.x / 16, fore.y / 16, fore.z / 16);
            // (Where each arm is on a skin: its corner there, and its sleeve's.)
            c.submitCustomGeometry(ps, type, (pose, b) -> {
                curve(pose, b, turn, steps, out, wide, 0, right ? 40 : 32, right ? 16 : 48, light, over);
                if (sleeve) curve(pose, b, turn, steps, out, wide, 0.25f, right ? 40 : 48, right ? 32 : 48, light, over);
            });
            ps.popPose();
        }
    }

    /** From the cut end of the upper arm round to the forearm's; u, v: the corner of the arm's texture. */
    private static void curve(PoseStack.Pose p, VertexConsumer b, Quaternionf turn, int steps, int out, int wide, float grow, int u, int v, int light, int over) {
        float x = wide / 2f + grow, far = (2 + grow) * out;
        // (The elbow is six pixels down the arm. Of its texture, left to right: its right side, front, left side and back.)
        float row = v + 4 + 6, face = out > 0 ? u + 4 + wide + 4 : u + 4, e = 0.01f;
        Vector3f l0 = new Vector3f(-x, 0, far), r0 = new Vector3f(x, 0, far), n0 = new Vector3f(0, 0, out);
        for (int i = 1; i <= steps; i++) {
            Quaternionf q = new Quaternionf().slerp(turn, i / (float) steps);
            Vector3f l1 = q.transform(new Vector3f(-x, 0, far)), r1 = q.transform(new Vector3f(x, 0, far)), n1 = q.transform(new Vector3f(0, 0, out));
            float v0 = row - 1 + 2f * (i - 1) / steps, v1 = row - 1 + 2f * i / steps - e;
            float ul = out > 0 ? face + wide - e : face + e, ur = out > 0 ? face + e : face + wide - e;
            if (out < 0) quad(p, b, l0, l1, r1, r0, ul, ul, ur, ur, v0, v1, n0, n1, light, over);
            else quad(p, b, r0, r1, l1, l0, ur, ur, ul, ul, v0, v1, n0, n1, light, over);
            for (int side = -1; side <= 1; side += 2) {
                Vector3f mid = new Vector3f(side * x, 0, 0), a = side < 0 ? l0 : r0, d = side < 0 ? l1 : r1;
                float um = side < 0 ? u + 2 : u + 4 + wide + 2, uo = um + 1.99f * (side < 0 ? -out : out);
                boolean flip = side * out < 0;
                quad(p, b, mid, flip ? a : d, flip ? d : a, mid, um, uo, uo, um, v0, v1, new Vector3f(side, 0, 0), new Vector3f(side, 0, 0), light, over);
            }
            l0 = l1;
            r0 = r1;
            n0 = n1;
        }
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b, Vector3f a, Vector3f c, Vector3f d, Vector3f e, float ua, float uc, float ud, float ue, float v0, float v1, Vector3f n0, Vector3f n1,
                             int light, int over) {
        put(p, b, a, ua, v0, n0, light, over);
        put(p, b, c, uc, v1, n1, light, over);
        put(p, b, d, ud, v1, n1, light, over);
        put(p, b, e, ue, v0, n0, light, over);
    }

    private static void put(PoseStack.Pose p, VertexConsumer b, Vector3f at, float u, float v, Vector3f n, int light, int over) {
        b.addVertex(p, at.x / 16, at.y / 16, at.z / 16).setColor(-1).setUv(u / 64, v / 64).setOverlay(over).setLight(light).setNormal(p, n.x, n.y, n.z);
    }
}
