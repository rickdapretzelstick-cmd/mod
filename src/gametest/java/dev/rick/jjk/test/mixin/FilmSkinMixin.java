package dev.rick.jjk.test.mixin;

import dev.rick.jjk.test.FilmSkins;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The hero of a film wears the fighter's look (see {@link FilmSkins}). */
@Mixin(AbstractClientPlayer.class)
public abstract class FilmSkinMixin {
    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void jjkTest$look(CallbackInfoReturnable<PlayerSkin> cir) {
        String look = FilmSkins.hero;
        if (look != null) cir.setReturnValue(FilmSkins.skin(look));
    }
}
