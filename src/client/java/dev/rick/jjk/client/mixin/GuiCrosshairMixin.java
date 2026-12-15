package dev.rick.jjk.client.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the mod's crosshair replacement (compat HudElementRegistry) hide vanilla's crosshair, e.g. under the scope. */
@Mixin(Gui.class)
public abstract class GuiCrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void jjk$crosshair(GuiGraphics g, CallbackInfo ci) {
        if (!dev.rick.jjk.compat.client.HudElementRegistry.crosshairAllowed(g, net.minecraft.client.Minecraft.getInstance().getFrameTime())) ci.cancel();
    }
}
