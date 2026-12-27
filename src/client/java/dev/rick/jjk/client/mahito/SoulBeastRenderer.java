package dev.rick.jjk.client.mahito;

import dev.rick.jjk.JJK;
import dev.rick.jjk.mahito.SoulBeast;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** A remade person: hunched under its own shoulder, one arm dragging on the ground, the head hung on sideways. (Skin: tools/gen_mahito_assets.py) */
public class SoulBeastRenderer extends MobRenderer<SoulBeast, SoulBeastRenderer.State, SoulBeastRenderer.Shape> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(JJK.id("soul_beast"), "main");
    private static final Identifier TEXTURE = JJK.id("textures/entity/soul_beast.png");

    public static class State extends LivingEntityRenderState {
        /** 0 to 1 through its swing (0: not swinging). */
        public float swing;
    }

    public SoulBeastRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Shape(ctx.bakeLayer(LAYER)), 0.75f);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SoulBeast e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.swing = e.swingLeft <= 0 ? 0 : 1 - (e.swingLeft - partial) / SoulBeast.SWING;
    }

    @Override
    public Identifier getTextureLocation(State s) {
        return TEXTURE;
    }

    /** The boxes here are the ones tools/gen_mahito_assets.py paints (same offsets and sizes). */
    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var hips = root.addOrReplaceChild("hips", CubeListBuilder.create().texOffs(0, 44).addBox(-5, -4, -4, 10, 6, 8), PartPose.offset(0, 13, 1));
        var chest = hips.addOrReplaceChild("chest", CubeListBuilder.create().texOffs(0, 0).addBox(-8, -13, -6, 16, 14, 11)
                .texOffs(54, 0).addBox(-9, -17, -4, 10, 6, 9), PartPose.offsetAndRotation(0, -3, 0, 0.42f, 0, 0.05f));
        var head = chest.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 25).addBox(-4.5f, -8, -8, 9, 9, 9),
                PartPose.offsetAndRotation(4, -11, -5, -0.3f, 0.1f, 0.42f));
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(36, 25).addBox(-4, 0, -8, 8, 4, 8), PartPose.offsetAndRotation(0.4f, 0.4f, 0.4f, 0.32f, 0, 0.12f));
        var big = chest.addOrReplaceChild("bigArm", CubeListBuilder.create().texOffs(72, 16).addBox(-6, -3, -4, 7, 13, 8),
                PartPose.offsetAndRotation(-8, -10, -1, -0.5f, 0, 0.12f));
        var fist = big.addOrReplaceChild("bigFore", CubeListBuilder.create().texOffs(68, 38).addBox(-5.5f, -1, -5, 10, 15, 10), PartPose.offsetAndRotation(-2.5f, 10, 0, -0.35f, 0, -0.1f));
        fist.addOrReplaceChild("claws", CubeListBuilder.create().texOffs(108, 38).addBox(-5, 0, -4.5f, 2, 5, 3).texOffs(108, 38).addBox(-1.5f, 0, -5, 2, 6, 3)
                .texOffs(108, 38).addBox(2, 0, -4.5f, 2, 5, 3).texOffs(108, 38).addBox(3, -2, 1, 2, 5, 3), PartPose.offsetAndRotation(0, 13.5f, 0, -0.25f, 0, 0));
        var thin = chest.addOrReplaceChild("thinArm", CubeListBuilder.create().texOffs(102, 0).addBox(-1, -1, -1.5f, 3, 10, 3), PartPose.offsetAndRotation(8, -8, -2, -0.7f, 0, -0.25f));
        thin.addOrReplaceChild("thinFore", CubeListBuilder.create().texOffs(114, 0).addBox(-1, 0, -1.5f, 3, 9, 3), PartPose.offsetAndRotation(0, 8.5f, 0, -0.95f, 0, 0.2f));
        root.addOrReplaceChild("rightLeg", CubeListBuilder.create().texOffs(36, 44).addBox(-3.5f, 0, -3.5f, 7, 10, 7), PartPose.offset(-4, 14, 1));
        root.addOrReplaceChild("leftLeg", CubeListBuilder.create().texOffs(36, 61).addBox(-2.5f, 0, -2.5f, 5, 10, 5), PartPose.offset(4, 14, 1));
        return LayerDefinition.create(mesh, 128, 96);
    }

    public static class Shape extends EntityModel<State> {
        private final ModelPart hips, chest, head, jaw, big, fore, thin, thinFore, right, left;

        public Shape(ModelPart root) {
            super(root);
            hips = root.getChild("hips");
            chest = hips.getChild("chest");
            head = chest.getChild("head");
            jaw = head.getChild("jaw");
            big = chest.getChild("bigArm");
            fore = big.getChild("bigFore");
            thin = chest.getChild("thinArm");
            thinFore = thin.getChild("thinFore");
            right = root.getChild("rightLeg");
            left = root.getChild("leftLeg");
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, walk = s.walkAnimationPos * 0.62f, k = Math.min(1, s.walkAnimationSpeed * 1.3f);
            float step = Mth.sin(walk), idle = Mth.sin(t * 0.09f);
            // It lurches: the thick leg stamps, the thin one catches up, and the weight goes over with the big arm.
            right.xRot = step * 0.75f * k;
            left.xRot = -step * 0.95f * k;
            hips.y += (1 - Math.abs(step)) * 0.9f * k;
            hips.zRot = (0.12f * step + 0.05f) * k;
            hips.yRot = 0.16f * step * k;
            chest.xRot += 0.03f * idle + 0.12f * k;
            chest.zRot -= 0.10f * step * k;
            chest.yRot = -0.22f * step * k;
            big.xRot += 0.04f * idle + 0.42f * step * k;
            thin.xRot += 0.10f * Mth.sin(t * 0.23f) - 0.55f * step * k;
            thinFore.xRot += 0.12f * Mth.sin(t * 0.31f + 1);
            jaw.xRot += 0.10f + 0.12f * Mth.sin(t * 0.13f) + 0.1f * k;
            head.xRot += s.xRot * Mth.DEG_TO_RAD * 0.7f - 0.1f * k;
            head.yRot += s.yRot * Mth.DEG_TO_RAD * 0.8f;
            // A twitch in the neck now and then.
            float tw = Mth.sin(t * 0.045f);
            if (tw > 0.9f) head.zRot += 0.18f * Mth.sin(t * 2.4f);
            if (s.swing > 0) {
                // Hauled up over its shoulder, and thrown down with the whole back.
                float up = Mth.sin(Mth.clamp(s.swing / 0.35f, 0, 1) * Mth.HALF_PI), down = Mth.clamp((s.swing - 0.35f) / 0.2f, 0, 1), back = Mth.clamp((s.swing - 0.65f) / 0.35f, 0, 1);
                down *= down;
                float a = (-2.5f * up + 2.35f * down) * (1 - back);
                big.xRot += a;
                fore.xRot += (-0.5f * up + 0.6f * down) * (1 - back);
                chest.xRot += (-0.35f * up + 0.8f * down) * (1 - back);
                chest.yRot += (0.45f * up - 0.75f * down) * (1 - back);
                head.xRot -= 0.3f * down * (1 - back);
                jaw.xRot += 0.5f * up * (1 - back);
            }
        }
    }
}
