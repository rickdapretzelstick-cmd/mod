package dev.rick.jjk.test.mixin;

import dev.rick.jjk.test.Recorder;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a film is taken, only its own pictures are drawn (see {@link Recorder}). */
@Mixin(GameRenderer.class)
public abstract class NoWastedFramesMixin {
    @Inject(method = {"extract", "render"}, at = @At("HEAD"), cancellable = true)
    private void jjkTest$skip(CallbackInfo ci) {
        if (Recorder.idle) ci.cancel();
    }
}
