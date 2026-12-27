package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.HushBuilds;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody is sent a chunk of the Hush whose ruins aren't standing yet: there is only fog there. */
@Mixin(ChunkMap.class)
public abstract class HushUnseenMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "getChunkToSend", at = @At("HEAD"), cancellable = true)
    private void jjk$notYet(long key, CallbackInfoReturnable<LevelChunk> cir) {
        if (HushBuilds.sending && !HushBuilds.ready(level, ChunkPos.getX(key), ChunkPos.getZ(key))) cir.setReturnValue(null);
    }
}
