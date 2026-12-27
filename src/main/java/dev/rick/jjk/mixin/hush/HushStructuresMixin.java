package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Map;

/**
 * Where the overworld has a structure, the Hush has only the ground that was shaped for it (so the land still matches): none
 * of its blocks, and none of what would spawn in it.
 */
@Mixin(StructureManager.class)
public abstract class HushStructuresMixin {
    @Shadow @Final private LevelAccessor level;

    @Inject(method = "shouldGenerateStructures", at = @At("HEAD"), cancellable = true)
    private void jjk$noneBuilt(CallbackInfoReturnable<Boolean> cir) {
        if (jjk$hush()) cir.setReturnValue(false);
    }

    @Inject(method = "getAllStructuresAt", at = @At("HEAD"), cancellable = true)
    private void jjk$noneThere(BlockPos pos, CallbackInfoReturnable<Map<Structure, LongSet>> cir) {
        if (jjk$hush()) cir.setReturnValue(Map.of());
    }

    private boolean jjk$hush() {
        return level instanceof ServerLevelAccessor s && Hush.is(s.getLevel());
    }
}
