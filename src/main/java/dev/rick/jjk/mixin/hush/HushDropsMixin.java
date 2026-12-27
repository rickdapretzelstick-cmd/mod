package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushItems;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * No block in the Hush drops anything, however it is broken. Only a chest or box somebody brought and put down there is
 * given back (hush/HushItems): it keeps their mark while it stands, and may have all they own in it.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class HushDropsMixin {
    @Inject(method = "getDrops", at = @At("RETURN"), cancellable = true)
    private void jjk$nothing(LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> cir) {
        if (!Hush.is(params.getLevel())) return;
        List<ItemStack> theirs = new ArrayList<>();
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be != null && be.components().has(HushItems.BROUGHT)) for (ItemStack s : cir.getReturnValue()) {
            if (!s.is(be.getBlockState().getBlock().asItem())) continue;
            s.set(HushItems.BROUGHT, Unit.INSTANCE);
            theirs.add(s);
        }
        cir.setReturnValue(theirs);
    }
}
