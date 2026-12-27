package dev.rick.jjk.mixin.hush;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Made in the Hush: it comes home only if all it was made of did come from there (hush/HushItems). */
@Mixin(CraftingMenu.class)
public abstract class HushCraftingMixin {
    @ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack jjk$whose(ItemStack made, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) CraftingContainer grid) {
        if (!Hush.is(level) || made.isEmpty()) return made;
        boolean theirs = true;
        for (int i = 0; i < grid.getContainerSize(); i++) theirs &= grid.getItem(i).isEmpty() || HushItems.brought(grid.getItem(i));
        if (theirs) made.set(HushItems.BROUGHT, Unit.INSTANCE);
        else made.remove(HushItems.BROUGHT);
        return made;
    }
}
