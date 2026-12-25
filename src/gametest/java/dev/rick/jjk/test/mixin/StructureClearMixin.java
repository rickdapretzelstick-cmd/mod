package dev.rick.jjk.test.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/**
 * Clearing a test's space before it runs sets every block in the area to air (or stone below the floor), then wakes
 * the six neighbours of each one. Nearly all of them were air already, so nothing changed and the wake-up does nothing,
 * yet it was about a third of the whole gametest run (profiled, docs/FAST_TEST_PROMPT.md). Only skip the wake-up when
 * the block didn't change; every real change still updates its neighbours exactly as before.
 */
@Mixin(StructureUtils.class)
public abstract class StructureClearMixin {
    @WrapOperation(method = "clearBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/arguments/blocks/BlockInput;place(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)Z"))
    private static boolean jjk$rememberChange(BlockInput input, ServerLevel level, BlockPos pos, int flags,
                                              Operation<Boolean> original, @Share("changed") LocalBooleanRef changed) {
        boolean result = original.call(input, level, pos, flags);
        changed.set(result);
        return result;
    }

    @WrapWithCondition(method = "clearBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private static boolean jjk$onlyIfChanged(ServerLevel level, BlockPos pos, Block block,
                                             @Share("changed") LocalBooleanRef changed) {
        return changed.get();
    }
}
