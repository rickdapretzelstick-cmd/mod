package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No portal of any kind takes anything out of the Hush. */
@Mixin(Entity.class)
public abstract class HushPortalMixin {
    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void jjk$dead(boolean ignorePassenger, CallbackInfoReturnable<Boolean> cir) {
        if (Hush.is(((Entity) (Object) this).level())) cir.setReturnValue(false);
    }
}
