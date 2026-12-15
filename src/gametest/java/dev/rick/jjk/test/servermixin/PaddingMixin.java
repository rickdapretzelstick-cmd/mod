package dev.rick.jjk.test.servermixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestBatchRunner;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Room between tests on 1.20.1, which lays them only 5 blocks apart. Every test gets {@link #BASE} blocks on each side
 * (a pull, a dash or a thrown body must not reach the test next door, as on 26.3), and a test in a batch named
 * {@code pad<N>_...} (26.3's padding) N more.
 */
@Mixin(GameTestBatchRunner.class)
public abstract class PaddingMixin {
    private static final int BASE = 16;
    private static final Pattern PAD = Pattern.compile("^pad(\\d+)_");

    private static int jjk$pad(GameTestInfo info) {
        Matcher m = PAD.matcher(info.getTestFunction().getBatchName());
        return BASE + (m.find() ? Integer.parseInt(m.group(1)) : 0);
    }

    @Shadow @Final private BlockPos.MutableBlockPos nextTestNorthWestCorner;

    /**
     * Room on its west side: the corner itself moves (the test is placed again, at the corner, when it starts, so only
     * moving this first placement would be undone).
     */
    @WrapOperation(method = "createStructuresForBatch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gametest/framework/StructureUtils;spawnStructure(Ljava/lang/String;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Rotation;ILnet/minecraft/server/level/ServerLevel;Z)Lnet/minecraft/world/level/block/entity/StructureBlockEntity;"))
    private StructureBlockEntity jjk$padBefore(String name, BlockPos pos, Rotation rotation, int clearPadding, ServerLevel level, boolean drop,
            Operation<StructureBlockEntity> op, @Local GameTestInfo info) {
        int pad = jjk$pad(info);
        nextTestNorthWestCorner.move(pad, 0, 0);
        return op.call(name, pos.offset(pad, 0, 0), rotation, clearPadding, level, drop);
    }

    @WrapOperation(method = "createStructuresForBatch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;move(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;", ordinal = 0))
    private BlockPos.MutableBlockPos jjk$padAfter(BlockPos.MutableBlockPos pos, int x, int y, int z, Operation<BlockPos.MutableBlockPos> op,
            @Local GameTestInfo info) {
        // And on its east side.
        return op.call(pos, x + jjk$pad(info), y, z);
    }

    /** A new row: past the padding of the row above. */
    @WrapOperation(method = "createStructuresForBatch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;move(III)Lnet/minecraft/core/BlockPos$MutableBlockPos;", ordinal = 1))
    private BlockPos.MutableBlockPos jjk$rowGap(BlockPos.MutableBlockPos pos, int x, int y, int z, Operation<BlockPos.MutableBlockPos> op) {
        return op.call(pos, x, y, z + 2 * BASE);
    }
}
