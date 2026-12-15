package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.fx.PostFx;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws this frame's impact frame / slowed-time post effects ({@link dev.rick.jjk.client.fx.ImpactFrames}) over the level. */
@Mixin(GameRenderer.class)
public abstract class GameRendererPostMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
    private void jjk$impactFrames(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {
        PostFx.render(partialTick);
    }

    @Inject(method = "resize", at = @At("TAIL"))
    private void jjk$resize(int width, int height, CallbackInfo ci) {
        PostFx.resize(width, height);
    }
}
