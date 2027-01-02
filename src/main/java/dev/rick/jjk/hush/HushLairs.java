package dev.rick.jjk.hush;

import dev.rick.jjk.curse.Lair;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Where the curses' places ({@link Lair}) stand in the Hush: put there the way the fighters' places are ({@link HushPlaces}), but nearer
 * to the spawn, since they come before anybody is ready for those. A world that had none yet gets them too.
 */
public final class HushLairs {
    /** How far from the spawn (blocks). */
    public static final int NEAR = 380, FAR = 900;
    /** The disasters'. */
    public static final int LATE_NEAR = 800, LATE_FAR = 1700;

    public record Place(Lair lair, BlockPos heart) {
        public Vec3 at(double[] p) {
            return new Vec3(heart.getX() + p[0], heart.getY() + p[1], heart.getZ() + p[2]);
        }

        public BlockPos door() {
            return heart.offset(lair.door[0], lair.door[1], lair.door[2]);
        }
    }

    private static @Nullable CompletableFuture<List<Place>> found;

    private HushLairs() {}

    static void clear() {
        found = null;
    }

    /** All of them; as {@link HushPlaces#all}, not to be waited for in a tick, and asked on the server's thread. */
    public static CompletableFuture<List<Place>> all(ServerLevel hush) {
        if (found != null) return found;
        MinecraftServer server = hush.getServer();
        BlockPos spawn = HushPlaces.from(server);
        Map<Lair, BlockPos> was = new HashMap<>();
        for (Lair l : Lair.values()) {
            BlockPos at = HushPlaces.settled(server, l.id);
            if (at != null) was.put(l, at);
        }
        CompletableFuture<List<Place>> now = HushPlaces.all(hush).thenApplyAsync(places -> {
            List<Vec3> clear = new ArrayList<>();
            for (HushPlaces.Place p : places) clear.add(Vec3.atCenterOf(p.heart()));
            was.values().forEach(p -> clear.add(Vec3.atCenterOf(p)));
            List<Place> out = new ArrayList<>();
            for (Lair l : Lair.values()) {
                BlockPos at = was.get(l);
                if (at == null) {
                    RandomSource rnd = RandomSource.create(hush.getSeed() ^ 0x4C41_4952L * (l.ordinal() + 1));
                    // (On two sides of the spawn, for choice.)
                    double turn = RandomSource.create(hush.getSeed() ^ 0x4C41_4952L).nextDouble() * 360 + 140 * l.ordinal();
                    at = HushPlaces.look(hush, l.id, l.heart, rnd, turn, spawn, clear, l.late() ? LATE_NEAR : NEAR, l.late() ? LATE_FAR : FAR);
                    clear.add(Vec3.atCenterOf(at));
                }
                out.add(new Place(l, at));
            }
            return List.copyOf(out);
        }, Util.backgroundExecutor());
        found = now;
        now.thenAccept(l -> server.execute(() -> l.forEach(p -> HushPlaces.settle(hush, p.lair.id, p.heart))));
        return now;
    }

    public static Place find(ServerLevel hush, Lair lair) {
        return all(hush).join().get(lair.ordinal());
    }

    static BoundingBox box(MinecraftServer server, Place p) {
        return HushPlaces.box(server, p.lair.id, p.lair.heart, p.heart);
    }

    static List<HushBuilds.Change> in(ServerLevel hush, Place p, ChunkPos c) {
        return HushPlaces.in(hush, p.lair.id, p.lair.heart, p.heart, c);
    }
}
