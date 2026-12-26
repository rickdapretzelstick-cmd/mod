package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.client.anim.PoseKeys;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

import static dev.rick.jjk.client.render.YutaGear.*;

/**
 * Swordsmanship's cosmetics (JJS): the katana's sheath at his left hip and the katana in it, or drawn in his right hand
 * while he fights with it; the necklace with the cursed ring on his chest; and in True Love, the steel casing Rika wraps
 * around his right arm (the ring is on his finger then, the necklace gone). Driven by the synced statuses, so everyone
 * sees them.
 */
public class YutaGearLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    public YutaGearLayer(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        Integer flags = state.getData(PoseKeys.VISUAL);
        if (flags == null || (flags & (PoseKeys.CURSED_PARTNERS | PoseKeys.NEW_SHADOW)) == 0 || state.isInvisible) return;
        // While her clip has the sword back in the scabbard (hand on the hilt, the slide home) it is drawn sheathed, never
        // as a held blade a little off the scabbard's line.
        boolean drawn = (flags & PoseKeys.KATANA) != 0 && (flags & PoseKeys.SHEATHED_POSE) == 0;
        // New Shadow Style (Miwa): the same sword and sheath, no necklace; while the scabbard is thrown the hip is empty.
        boolean yuta = (flags & PoseKeys.CURSED_PARTNERS) != 0;
        boolean club = (flags & PoseKeys.SHEATH_HAND) != 0, sheathed = (flags & PoseKeys.SCABBARD_OUT) == 0 && !club;
        boolean steel = (flags & PoseKeys.STEEL_ARM) != 0;
        float slide = (flags >> PoseKeys.SLIDE_SHIFT & 255) / 255f;
        M model = getParentModel();

        // The sheath at the left hip, slanting back and down; the katana sits in it unless drawn.
        if (sheathed && yuta) {
            ps.pushPose();
            model.body.translateAndRotate(ps);
            ps.translate(4.6f / 16f, 10.5f / 16f, -2.5f / 16f);
            ps.rotate(Axis.XP.rotationDegrees(142f));
            ps.rotate(Axis.YP.rotationDegrees(8f));
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                sheath(pose, buf, light);
                if (!drawn) {
                    // Only the handle and guard show above the mouth.
                    PoseStack.Pose p2 = pose.copy();
                    p2.rotate(Axis.YP.rotationDegrees(180f));
                    katana(p2, buf, light, false);
                }
            });
            ps.popPose();
        } else if (sheathed) {
            // New Shadow Style wears it the way a katana is worn: through the sash at the front left, the hilt near the
            // navel within the right hand's reach, the scabbard running down and back past the left hip. (Her animations
            // are solved against exactly this place: tools/gen_miwa_anims.py, sheath().)
            ps.pushPose();
            model.body.translateAndRotate(ps);
            ps.translate(2.2f / 16f, 9.0f / 16f, -3.4f / 16f);
            ps.rotate(Axis.XP.rotationDegrees(177f));
            ps.rotate(Axis.YP.rotationDegrees(-28f));
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                // Drawing and sheathing, the sword slides along the scabbard's curve and her left hand draws the scabbard
                // back to meet it (sayabiki); at rest only the handle and guard stand out of the mouth.
                miwaSheathed(pose, buf, light, slide, !drawn);
            });
            ps.popPose();
        }

        if (yuta && !steel) {
            // The necklace and Rika's ring on his chest.
            ps.pushPose();
            model.body.translateAndRotate(ps);
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                box(pose, buf, -2.6f, 0.2f, -2.15f, -2.1f, 3.2f, -2.05f, CHAIN, light);
                box(pose, buf, 2.1f, 0.2f, -2.15f, 2.6f, 3.2f, -2.05f, CHAIN, light);
                box(pose, buf, -2.1f, 3.0f, -2.15f, 2.1f, 3.4f, -2.05f, CHAIN, light);
                box(pose, buf, -0.8f, 3.4f, -2.4f, 0.8f, 5.0f, -2.1f, RING, light);
                box(pose, buf, -0.35f, 3.85f, -2.45f, 0.35f, 4.55f, -2.05f, BLACK, light);
            });
            ps.popPose();
        }

        // (Mid-cut the drawn blade is too fast to see: only its slash shows. client/render/BladeTrail)
        if (drawn && (flags & PoseKeys.BLADE_HIDDEN) == 0) {
            ps.pushPose();
            model.translateToHand(state, HumanoidArm.RIGHT, ps);
            // In the fist, pointing forward out of it like a held item (the hand's own rotation angles the blade).
            ps.translate(-1f / 16f, 10f / 16f, -0.2f / 16f);
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                if (yuta) katana(pose, buf, light, true);
                else miwaKatana(pose, buf, light, (flags & PoseKeys.BLADE_BARE) == 0);
            });
            ps.popPose();
        }

        if (club) {
            // The sheathed sword, held by the hilt like the blade would be.
            ps.pushPose();
            model.translateToHand(state, HumanoidArm.RIGHT, ps);
            ps.translate(-1f / 16f, 10f / 16f, -0.2f / 16f);
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                PoseStack.Pose p = pose.copy();
                p.translate(0, 0, -1.2f / 16f);
                miwaSheath(p, buf, light);
                miwaKatana(pose, buf, light, false);
            });
            ps.popPose();
        }

        if (steel) {
            // True Love's steel casing over the right arm, banded, with the ring glinting on the hand.
            ps.pushPose();
            model.rightArm.translateAndRotate(ps);
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                box(pose, buf, -3.45f, -2.3f, -2.45f, 1.45f, 4.0f, 2.45f, CASING, light);
                box(pose, buf, -3.55f, 1.0f, -2.55f, 1.55f, 1.8f, 2.55f, CASING_DARK, light);
                box(pose, buf, -3.55f, -2.4f, -2.55f, 1.55f, -1.6f, 2.55f, CASING_LIGHT, light);
            });
            ps.popPose();
            ps.pushPose();
            model.translateToHand(state, HumanoidArm.RIGHT, ps);
            c.submitCustomGeometry(ps, TYPE, (pose, buf) -> {
                box(pose, buf, -3.4f, 4.0f, -2.4f, 1.4f, 10.4f, 2.4f, CASING, light);
                box(pose, buf, -3.5f, 6.5f, -2.5f, 1.5f, 7.3f, 2.5f, CASING_DARK, light);
                box(pose, buf, -3.5f, 9.3f, -2.5f, 1.5f, 10.1f, 2.5f, CASING_DARK, light);
                for (int i = 0; i < 3; i++) box(pose, buf, -1.6f + i * 0.0f, 4.6f + i * 1.8f, -2.6f, -0.8f, 5.2f + i * 1.8f, -2.45f, RIVET, light);
            });
            ps.popPose();
        }
    }
}
