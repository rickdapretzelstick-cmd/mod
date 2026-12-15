package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * Stands in for 1.21.9+'s SubmitNodeCollector: on 1.20.1 there is no deferred submission, so each submit draws at
 * once into the frame's buffers (with the pose as it is now, which is what a deferred submit captured anyway).
 */
public final class SubmitNodeCollector {
    @FunctionalInterface
    public interface CustomGeometryRenderer {
        void render(PoseStack.Pose pose, VertexConsumer buffer);
    }

    private final MultiBufferSource buffers;

    public SubmitNodeCollector(MultiBufferSource buffers) {
        this.buffers = buffers;
    }

    public MultiBufferSource buffers() {
        return buffers;
    }

    /** A block model at the pose's origin, lit as the state says. */
    public void submitMovingBlock(PoseStack ps, MovingBlockRenderState s, int outlineColor) {
        if (s.blockState.isAir()) return;
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s.blockState, ps, buffers, s.packedLight(),
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    }

    public void submitCustomGeometry(PoseStack ps, RenderType type, CustomGeometryRenderer geo) {
        VertexConsumer.Emit e = VertexConsumer.of(buffers.getBuffer(type));
        geo.render(ps.last(), e);
        e.flush();
    }
}
