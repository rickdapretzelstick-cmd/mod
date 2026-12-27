package dev.rick.jjk.mixin.hush;

import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.concurrent.CompletableFuture;

/** For hush/HushBuilds: a chunk asked for without waiting for it. */
@Mixin(ServerChunkCache.class)
public interface ChunkSourceAccess {
    @Invoker("getChunkFutureMainThread")
    CompletableFuture<ChunkResult<ChunkAccess>> jjk$future(int x, int z, ChunkStatus status, boolean make);
}
