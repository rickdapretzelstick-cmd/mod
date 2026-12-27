package dev.rick.jjk.client.mixin.hush;

import dev.rick.jjk.client.hush.HushCurtains;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Behind the curtain it is dark: no waiting screen between the world and the Hush, only black. */
@Mixin(LevelLoadingScreen.class)
public abstract class HushCrossingMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void jjk$dark(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        if (HushCurtains.crossing()) ci.cancel();
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void jjk$black(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        if (!HushCurtains.crossing()) return;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
        ci.cancel();
    }
}
