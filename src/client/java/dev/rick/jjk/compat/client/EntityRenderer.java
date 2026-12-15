package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 1.21.2+'s state-based entity renderer (createRenderState / extractRenderState / submit) on 1.20.1's immediate one:
 * each frame render() extracts a fresh state and submits it straight into the frame's buffers.
 */
public abstract class EntityRenderer<E extends Entity, S extends EntityRenderState> extends net.minecraft.client.renderer.entity.EntityRenderer<E> {
    protected EntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public abstract S createRenderState();

    public void extractRenderState(E e, S s, float partial) {
        s.entityType = e.getType();
        s.x = net.minecraft.util.Mth.lerp(partial, e.xOld, e.getX());
        s.y = net.minecraft.util.Mth.lerp(partial, e.yOld, e.getY());
        s.z = net.minecraft.util.Mth.lerp(partial, e.zOld, e.getZ());
        s.ageInTicks = e.tickCount + partial;
        s.partialTick = partial;
        s.boundingBoxWidth = e.getBbWidth();
        s.boundingBoxHeight = e.getBbHeight();
        s.eyeHeight = e.getEyeHeight();
        s.distanceToCameraSq = entityRenderDispatcher.distanceToSqr(e);
        s.isInvisible = e.isInvisible();
        s.isDiscrete = e.isDiscrete();
        s.outlineColor = e.isCurrentlyGlowing() ? e.getTeamColor() : 0;
        s.nameTag = shouldShowName(e) ? getNameTag(e) : null;
    }

    public void submit(S s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {}

    @Override
    public void render(E e, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        S s = createRenderState();
        extractRenderState(e, s, partial);
        s.lightCoords = light;
        submit(s, ps, new SubmitNodeCollector(buffers), CameraRenderState.current());
        if (s.nameTag != null) renderNameTag(e, s.nameTag, ps, buffers, light);
    }

    @Override
    protected boolean shouldShowName(E e) {
        return shouldShowName(e, entityRenderDispatcher.distanceToSqr(e));
    }

    protected boolean shouldShowName(E e, double distSq) {
        return super.shouldShowName(e);
    }

    protected Component getNameTag(E e) {
        return e.getDisplayName();
    }

    @Override
    public ResourceLocation getTextureLocation(E e) {
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
    }

    protected static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
