package dev.rick.jjk.progression.tool.rifle;

import dev.rick.jjk.progression.tool.ToolBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * The rifle in the hand: nothing to fire. It fights only from the Cursed Item slot (its moveset, {@link RifleServer});
 * use here just says so.
 */
public final class RifleBehavior implements ToolBehavior {
    @Override
    public boolean use(ServerLevel level, ServerPlayer player, ItemStack stack) {
        return RifleServer.use(level, player, stack);
    }

    @Override
    public void release(ServerLevel level, ServerPlayer player, ItemStack stack, int heldTicks) {}

    @Override
    public int useDuration(ItemStack stack) {
        return 0;
    }

    @Override
    public UseAnim useAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
