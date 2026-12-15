package dev.rick.jjk.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The cinematic cameras' and the rifle scope's field of view (the world's, not the hand's). */
@Mixin(GameRenderer.class)
public abstract class CameraFovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void jjk$fov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
        if (!useFovSetting) return;
        float vanilla = cir.getReturnValue().floatValue();
        float f = dev.rick.jjk.client.camera.CameraDirector.fov(vanilla, partialTicks, dev.rick.jjk.client.rifle.RifleClient.zoom());
        if (f != vanilla) cir.setReturnValue((double) f);
    }
}
