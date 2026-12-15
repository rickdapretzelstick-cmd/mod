package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/** 1.21.2+'s state-based render layer (submit from a render state) on 1.20.1's entity-based RenderLayer. */
public abstract class StateLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    protected StateLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    public abstract void submit(PoseStack ps, SubmitNodeCollector c, int light, HumanoidRenderState state, float yRot, float xRot);

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partial,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        submit(ps, new SubmitNodeCollector(buffers), light, HumanoidRenderState.of(entity), netHeadYaw, headPitch);
    }
}
