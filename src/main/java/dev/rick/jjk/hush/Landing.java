package dev.rick.jjk.hush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** The nearest safe ground to a spot in the other world. */
final class Landing {
    /** How far round the same spot is looked at (blocks): never past the chunks asked for. */
    private static final int REACH = 15;

    private Landing() {}

    /** Has the ground round {@code at} made ready (again and again until it is {@link #ready}; it lapses by itself). */
    static void ask(ServerLevel to, Vec3 at) {
        to.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(at)), 2);
        HushBuilds.want(to, ChunkPos.containing(BlockPos.containing(at)));
    }

    static boolean ready(ServerLevel to, Vec3 at) {
        ChunkPos c = ChunkPos.containing(BlockPos.containing(at));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (to.getChunkSource().getChunkNow(c.x() + x, c.z() + z) == null || !HushBuilds.ready(to, c.x() + x, c.z() + z)) return false;
        }
        return true;
    }

    /**
     * Where somebody meant for {@code want} stands instead: as near as can be at about the same height if there is open sky
     * (or they come from under the ground themselves), else on the surface, else floating with their head above water.
     * Nobody is given a spot in {@code taken} while there is another.
     */
    static Vec3 find(ServerLevel to, Vec3 want, boolean fromBelow, Set<BlockPos> taken) {
        BlockPos w = BlockPos.containing(want);
        BlockPos spot = search(to, w, fromBelow, taken);
        if (spot == null) spot = search(to, w, fromBelow, Set.of());
        if (spot != null) {
            taken.add(spot);
            boolean same = spot.getX() == w.getX() && spot.getZ() == w.getZ();
            return new Vec3(same ? want.x : spot.getX() + 0.5, spot.getY(), same ? want.z : spot.getZ() + 0.5);
        }
        // (Open sea: at the top of it.)
        int y = to.getHeight(Heightmap.Types.MOTION_BLOCKING, w.getX(), w.getZ());
        if (y <= to.getMinY()) y = Math.clamp(w.getY(), to.getMinY() + 1, to.getMaxY() - 2);
        return new Vec3(want.x, y - (to.getFluidState(new BlockPos(w.getX(), y - 1, w.getZ())).isEmpty() ? 0 : 0.6), want.z);
    }

    @Nullable
    private static BlockPos search(ServerLevel to, BlockPos w, boolean fromBelow, Set<BlockPos> taken) {
        for (int r = 0; r <= REACH; r++) {
            BlockPos best = null;
            int bestOff = Integer.MAX_VALUE;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
                int cx = w.getX() + x, cz = w.getZ() + z;
                if (!to.hasChunk(cx >> 4, cz >> 4)) continue;
                if (r <= 4) for (int dy = 0; dy <= 8; dy++) for (int s = -1; s <= 1; s += 2) {
                    BlockPos p = new BlockPos(cx, w.getY() + dy * s, cz);
                    if (dy + r < bestOff && !taken.contains(p) && safe(to, p) && (fromBelow || to.canSeeSky(p))) {
                        best = p;
                        bestOff = dy + r;
                    }
                }
                BlockPos top = new BlockPos(cx, to.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz), cz);
                int off = 9 + r + Math.min(500, Math.abs(top.getY() - w.getY()));
                if (off < bestOff && !taken.contains(top) && safe(to, top)) {
                    best = top;
                    bestOff = off;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** Whether a person can stand with their feet at {@code p}: solid ground that doesn't hurt, and room. */
    static boolean safe(ServerLevel l, BlockPos p) {
        if (p.getY() <= l.getMinY() || p.getY() + 1 > l.getMaxY() || !l.getWorldBorder().isWithinBounds(p)) return false;
        BlockState under = l.getBlockState(p.below());
        if (!under.isFaceSturdy(l, p.below(), Direction.UP) || under.is(Blocks.MAGMA_BLOCK) || under.is(BlockTags.CAMPFIRES) || under.is(Blocks.CACTUS)) return false;
        return open(l, p) && open(l, p.above());
    }

    private static boolean open(ServerLevel l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return s.getCollisionShape(l, p).isEmpty() && s.getFluidState().isEmpty() && !s.is(BlockTags.FIRE) && !s.is(BlockTags.PORTALS) && !s.is(Blocks.SWEET_BERRY_BUSH)
                && !s.is(Blocks.POWDER_SNOW) && !s.is(Blocks.WITHER_ROSE) && !s.is(Blocks.COBWEB) && !s.is(HushGates.BLOCK);
    }
}
