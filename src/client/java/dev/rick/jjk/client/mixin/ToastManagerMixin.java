package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.firstdeath.FirstDeathClient;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pop-ups wait until one's own first death is over. */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
    @Inject(method = {"update", "extractRenderState"}, at = @At("HEAD"), cancellable = true)
    private void jjk$wait(CallbackInfo ci) {
        if (FirstDeathClient.mine()) ci.cancel();
    }
}
