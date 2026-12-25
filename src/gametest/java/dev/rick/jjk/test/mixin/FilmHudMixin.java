package dev.rick.jjk.test.mixin;

import dev.rick.jjk.test.FilmSkins;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A film can hide the vanilla bars and still draw the overlays. */
@Mixin(Hud.class)
public abstract class FilmHudMixin {
    @Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
    private void jjkTest$noBars(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        if (FilmSkins.hideBars) ci.cancel();
    }
}
