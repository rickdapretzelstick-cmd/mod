package dev.rick.jjk.mixin.hush;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** For hush/HushBuilds: a chunk as it is saved, without loading it; and whether one is loaded. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccess {
    @Invoker("readChunk")
    CompletableFuture<Optional<CompoundTag>> jjk$read(ChunkPos pos);

    @Invoker("getUpdatingChunkIfPresent")
    ChunkHolder jjk$holder(long pos);
}
