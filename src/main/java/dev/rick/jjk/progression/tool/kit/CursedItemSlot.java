package dev.rick.jjk.progression.tool.kit;

import dev.rick.jjk.JJK;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The inventory screen's Cursed Item slot (beside the offhand): one cursed tool, whose moveset it gives. */
public final class CursedItemSlot extends Slot {
    public static final ResourceLocation EMPTY_ICON = JJK.id("item/empty_slot_cursed_item");
    /** Where it sits in the survival inventory (just above the offhand slot). */
    public static final int X = 77, Y = 44;

    public CursedItemSlot(CursedSlot container) {
        super(container, 0, X, Y);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return CursedSlot.fits(stack);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public @Nullable com.mojang.datafixers.util.Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        // 1.20.1: the icon is a sprite in the block atlas (textures/item is stitched into it).
        return com.mojang.datafixers.util.Pair.of(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS, EMPTY_ICON);
    }
}
