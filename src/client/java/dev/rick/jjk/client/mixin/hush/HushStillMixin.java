package dev.rick.jjk.client.mixin.hush;

import dev.rick.jjk.client.hush.HushLook;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No leaf falls, nothing drips, no block hums. */
@Mixin(ClientLevel.class)
public abstract class HushStillMixin {
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void jjk$still(int x, int y, int z, CallbackInfo ci) {
        if (HushLook.on()) ci.cancel();
    }
}
