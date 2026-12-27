package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No rain, no thunder. */
@Mixin(Level.class)
public abstract class HushWeatherMixin {
    @Inject(method = "canHaveWeather", at = @At("HEAD"), cancellable = true)
    private void jjk$still(CallbackInfoReturnable<Boolean> cir) {
        if (Hush.is((Level) (Object) this)) cir.setReturnValue(false);
    }
}
