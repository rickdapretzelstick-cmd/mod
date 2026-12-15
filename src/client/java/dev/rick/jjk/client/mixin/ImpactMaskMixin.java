package dev.rick.jjk.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Impact frames ink figures, not the ground ({@link dev.rick.jjk.client.fx.ImpactFrames}): for those few frames every
 * body near the camera is drawn into the game's silhouette buffer (as if glowing), and the level's outline pass draws
 * the inked frame from it instead of the glowing outlines.
 */
public final class ImpactMaskMixin {
    private ImpactMaskMixin() {}

    @Mixin(Minecraft.class)
    public abstract static class Figures {
        @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
        private void jjk$inkFigures(Entity entity, CallbackInfoReturnable<Boolean> cir) {
            if (!(entity instanceof LivingEntity) || entity.isInvisible() || !dev.rick.jjk.client.fx.ImpactFrames.inking()) return;
            var cam = ((Minecraft) (Object) this).gameRenderer.getMainCamera().getPosition();
            double r = dev.rick.jjk.client.fx.ImpactFrames.FIGURE_RANGE;
            if (entity.position().distanceToSqr(cam) < r * r) cir.setReturnValue(true);
        }
    }

    @Mixin(LevelRenderer.class)
    public abstract static class Outline {
        @org.spongepowered.asm.mixin.Shadow private net.minecraft.client.renderer.PostChain entityEffect;
        @org.spongepowered.asm.mixin.Shadow private com.mojang.blaze3d.pipeline.RenderTarget entityTarget;

        /** Keeps the solid silhouettes for the inked look before the game blurs them into outlines. */
        @org.spongepowered.asm.mixin.injection.Redirect(method = "renderLevel", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"))
        private void jjk$captureFigures(net.minecraft.client.renderer.PostChain chain, float partialTick) {
            if (chain == entityEffect && entityTarget != null) dev.rick.jjk.client.fx.PostFx.captureFigures(entityTarget);
            chain.process(partialTick);
        }
    }
}
