package dev.rick.jjk.client.mixin.hush;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.rick.jjk.client.hush.HushLook;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In the Hush the outline's pass always runs, whether or not anybody is in sight: it is the one that drains the colour. */
@Mixin(LevelRenderer.class)
public abstract class HushPassMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;hasAnyOutline()Z"))
    private boolean jjk$always(boolean any) {
        return any || HushLook.on();
    }
}
