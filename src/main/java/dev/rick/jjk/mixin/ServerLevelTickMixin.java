package dev.rick.jjk.mixin;

import dev.rick.jjk.firstdeath.FirstDeath;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelTickMixin {
    /** What a first death holds still doesn't tick at all (the rest of the world never stops). */
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void jjk$held(Entity entity, CallbackInfo ci) {
        if (FirstDeath.stopped(entity)) ci.cancel();
    }
}
