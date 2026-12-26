package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.firstdeath.FirstDeathClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelTickMixin {
    /** What a first death holds still doesn't move on this side either: no limb, no bobbing, no arrow creeping on. */
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void jjk$held(Entity entity, CallbackInfo ci) {
        if (FirstDeathClient.stopped(entity)) ci.cancel();
    }
}
