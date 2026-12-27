package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.sanctum.SanctumClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The hour of the day in a sanctum's scene, for the one watching it: the scene's own (the world's goes on underneath). */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public abstract class ClientClockMixin {
    @Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
    private void jjk$hour(CallbackInfoReturnable<Long> cir) {
        long hour = SanctumClient.hour();
        if (hour >= 0) cir.setReturnValue(hour);
    }
}
