package dev.rick.jjk.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.rick.jjk.core.combat.Duel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    /** A full stomach doesn't heal through a fight with another fighter (golden apples and potions still do). */
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isHurt()Z"))
    private boolean jjk$noRegenInADuel(boolean hurt, @Local(argsOnly = true) ServerPlayer player) {
        return hurt && !Duel.fighting(player);
    }
}
