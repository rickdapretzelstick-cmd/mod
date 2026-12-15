package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * 1.20.1 sends a key to only one binding (the last registered on it), so the moves on 1-4, R, F and Q, which share keys
 * with the hotbar, offhand swap and drop, would never fire. As on 26.3, every binding on the key gets it; the combat
 * keys still hold the vanilla ones back while a character is in combat mode (InputHandler.beforeVanillaKeys).
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingSharedMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;
    @Shadow private InputConstants.Key key;
    @Shadow private int clickCount;

    @Inject(method = "click", at = @At("TAIL"))
    private static void jjk$clickShared(InputConstants.Key pressed, CallbackInfo ci) {
        KeyMapping primary = MAP.get(pressed);
        for (KeyMapping m : ALL.values()) {
            KeyMappingSharedMixin self = (KeyMappingSharedMixin) (Object) m;
            if (m != primary && pressed.equals(self.key)) self.clickCount++;
        }
    }

    @Inject(method = "set", at = @At("TAIL"))
    private static void jjk$setShared(InputConstants.Key pressed, boolean down, CallbackInfo ci) {
        KeyMapping primary = MAP.get(pressed);
        for (KeyMapping m : ALL.values()) {
            if (m != primary && pressed.equals(((KeyMappingSharedMixin) (Object) m).key)) m.setDown(down);
        }
    }
}
