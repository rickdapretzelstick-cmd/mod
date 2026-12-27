package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Hush's own air over everything else (both sides). */
@Mixin(EnvironmentAttributeSystem.Builder.class)
public abstract class HushAirMixin {
    @Inject(method = "addDefaultLayers", at = @At("TAIL"))
    private void jjk$air(Level level, CallbackInfoReturnable<EnvironmentAttributeSystem.Builder> cir) {
        if (!Hush.is(level)) return;
        Hush.air((EnvironmentAttributeSystem.Builder) (Object) this);
        if (level.isClientSide()) Hush.story((EnvironmentAttributeSystem.Builder) (Object) this);
    }
}
