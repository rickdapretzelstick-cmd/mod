package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.HushItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bucket or bottle brought to the Hush is still one's own once it is filled or emptied (hush/HushItems). */
@Mixin(ItemUtils.class)
public abstract class HushFilledMixin {
    @Inject(method = "createFilledResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"))
    private static void jjk$whose(ItemStack from, Player player, ItemStack to, boolean limit, CallbackInfoReturnable<ItemStack> cir) {
        HushItems.same(from, to);
    }
}
