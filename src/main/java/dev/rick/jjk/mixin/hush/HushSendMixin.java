package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.HushBuilds;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** With {@link HushUnseenMixin}: a chunk of the Hush waits its turn until its ruins stand. */
@Mixin(PlayerChunkSender.class)
public abstract class HushSendMixin {
    @Inject(method = "collectChunksToSend", at = @At("HEAD"))
    private void jjk$gather(ChunkMap map, ChunkPos at, CallbackInfoReturnable<List<LevelChunk>> cir) {
        HushBuilds.sending = true;
    }

    @Inject(method = "collectChunksToSend", at = @At("RETURN"))
    private void jjk$gathered(ChunkMap map, ChunkPos at, CallbackInfoReturnable<List<LevelChunk>> cir) {
        HushBuilds.sending = false;
    }
}
