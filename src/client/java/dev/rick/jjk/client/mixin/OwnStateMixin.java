package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.mahito.WornClient;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game keeps our own body's state for the hands in first person: that one stays a player's, whatever we are now. */
@Mixin(LevelExtractor.class)
public abstract class OwnStateMixin {
    @Inject(method = "extractPlayerState", at = @At("HEAD"))
    private void jjk$own(CallbackInfo ci) {
        WornClient.asPlayer = true;
    }

    @Inject(method = "extractPlayerState", at = @At("RETURN"))
    private void jjk$done(CallbackInfo ci) {
        WornClient.asPlayer = false;
    }
}
