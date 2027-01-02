package dev.rick.jjk.hush;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.mixin.hush.ChunkMapAccess;
import dev.rick.jjk.mixin.hush.ChunkSourceAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidStructure;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutStructure;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionStructure;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;

/**
 * What players built, dug and heaped up in the world stands in the Hush too, in ruins (docs/THE_HUSH.md, 3). A chunk of the
 * Hush is what the seed alone makes, so the first time somebody comes near, the world's own chunk is compared with it (read,
 * never loaded or touched), aged ({@link Ruin}) and put down. Reading and thinking happen off the server's thread; putting
 * down has a few milliseconds a tick, nearest first. Until it is done the chunk isn't sent to anybody: only fog is there.
 */
public final class HushBuilds {
    /** The most of a tick this may take (ns), and how many chunks are worked out at once. */
    private static final long BUDGET = 1_500_000;
    private static final int AT_ONCE = 12, REMEMBER = 500;
    /** With more loose earth than this moved in one chunk, it wasn't by hand: the world was made by another version of the game. */
    private static final int BY_HAND = 16000;
    private static final int PUT = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Which chunks have been done, and when somebody was last there (ms). */
    public static final class Done extends SavedData {
        private static final Codec<Done> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.listOf().fieldOf("chunks").forGetter(d -> new LongArrayList(d.at.keySet())),
                Codec.LONG.listOf().fieldOf("seen").forGetter(d -> new LongArrayList(d.at.values()))).apply(i, Done::new));
        static final SavedDataType<Done> TYPE = new SavedDataType<>(JJK.id("hush_builds"), Done::new, CODEC, DataFixTypes.LEVEL);
        final Long2LongOpenHashMap at = new Long2LongOpenHashMap();

        Done() {}

        private Done(List<Long> chunks, List<Long> seen) {
            for (int i = 0; i < Math.min(chunks.size(), seen.size()); i++) at.put((long) chunks.get(i), (long) seen.get(i));
        }
    }

    /** One chunk of the world, and how it differs. {@code now} is null if it couldn't be read, or was never finished. */
    private record Raw(ChunkPos at, int minY, PalettedContainerRO<BlockState> @Nullable [] now, LongOpenHashSet made, LongOpenHashSet earth, LongOpenHashSet maybe, List<BoundingBox> rooms) {
        static Raw none(ChunkPos at) {
            return new Raw(at, 0, null, new LongOpenHashSet(0), new LongOpenHashSet(0), new LongOpenHashSet(0), List.of());
        }

        /** Nobody did anything there, that is known of. */
        boolean untouched() {
            return made.isEmpty() && earth.isEmpty() && maybe.isEmpty();
        }

        BlockState state(int x, int y, int z) {
            int i = (y - minY) >> 4;
            return now == null || i < 0 || i >= now.length || now[i] == null ? AIR : now[i].get(x & 15, y & 15, z & 15);
        }
    }

    /** The blocks of a chunk of the world, and whether the game was done making it. */
    private record Read(PalettedContainerRO<BlockState>[] now, boolean full) {}

    /** What is to be put down in one chunk. */
    private static final class Job {
        final ChunkPos at;
        CompletableFuture<List<Change>> plan;
        int next, second;

        Job(ChunkPos at) {
            this.at = at;
        }
    }

    /** ({@code down}: and on down through whatever isn't ground.) */
    record Change(BlockPos at, BlockState state, boolean down) {}

    private static final Long2ObjectLinkedOpenHashMap<CompletableFuture<Raw>> RAW = new Long2ObjectLinkedOpenHashMap<>();
    /** What the seed makes of a chunk, copied while there was no time left for the rest. */
    private static final Long2ObjectOpenHashMap<PalettedContainerRO<BlockState>[]> SEEDS = new Long2ObjectOpenHashMap<>();
    private static final Long2ObjectOpenHashMap<Job> JOBS = new Long2ObjectOpenHashMap<>();
    /** Asked for by a curtain or a crossing (until when), with nobody there yet. */
    private static final Long2LongOpenHashMap WANTED = new Long2LongOpenHashMap();
    private static final LongOpenHashSet EMPTY_LAST_TIME = new LongOpenHashSet();
    private static final List<int[]> ROUND = new ArrayList<>();
    /** The longest one tick's work took since it was last asked (ns), and how many blocks have been put down. */
    public static long longest, put;
    /** For a test: what was put down, for what. */
    public static @Nullable Map<String, Integer> counted;

    static {
        for (int x = -32; x <= 32; x++) for (int z = -32; z <= 32; z++) ROUND.add(new int[] {x, z});
        ROUND.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
    }

    private HushBuilds() {}

    static void clear() {
        RAW.clear();
        SEEDS.clear();
        JOBS.clear();
        WANTED.clear();
        EMPTY_LAST_TIME.clear();
    }

    private static Done done(ServerLevel hush) {
        return hush.getDataStorage().computeIfAbsent(Done.TYPE);
    }

    private static boolean on() {
        return JJKConfig.get().hush.copyBuilds;
    }

    /** Whether the chunk is as it is meant to be seen. (Always, in any other world.) */
    public static boolean ready(ServerLevel l, int cx, int cz) {
        return !Hush.is(l) || done(l).at.containsKey(ChunkPos.pack(cx, cz));
    }

    /** Somebody is about to arrive round there. */
    static void want(ServerLevel hush, ChunkPos c) {
        if (!Hush.is(hush)) return;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) WANTED.put(ChunkPos.pack(c.x() + x, c.z() + z), hush.getServer().getTickCount() + 300L);
    }

    /** Has the nine chunks round {@code c} done now, however long it takes (an operator's crossing, or a test). */
    public static void now(ServerLevel hush, ChunkPos c) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) hush.getChunk(c.x() + x, c.z() + z);
        if (!Hush.is(hush)) return;
        long until = System.nanoTime() + 15_000_000_000L;
        want(hush, c);
        hush.getServer().managedBlock(() -> {
            work(hush);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!ready(hush, c.x() + x, c.z() + z)) return System.nanoTime() > until;
            return true;
        });
    }

    // ---------------------------------------------------------------- every tick

    static void tick(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null) return;
        int t = server.getTickCount();
        if (t % 100 == 0) seen(hush);
        if (t % 1200 == 0) sweep(hush);
        WANTED.long2LongEntrySet().removeIf(e -> e.getLongValue() < t);
        if (!hush.players().isEmpty() || !WANTED.isEmpty() || !JOBS.isEmpty()) work(hush);
        // (What was read is not kept once nobody is there: the world goes on being built.)
        else {
            RAW.clear();
            SEEDS.clear();
        }
    }

    private static void work(ServerLevel hush) {
        long from = System.nanoTime(), until = from + BUDGET;
        Done done = done(hush);
        for (long k : WANTED.keySet().toLongArray()) if (!done.at.containsKey(k)) begin(hush, k, until);
        for (ServerPlayer p : hush.players()) {
            int far = hush.getServer().getPlayerList().getViewDistance() + 1;
            for (int[] o : ROUND) {
                if (JOBS.size() >= AT_ONCE || o[0] * o[0] + o[1] * o[1] > far * far || System.nanoTime() > until) break;
                long k = ChunkPos.pack(p.chunkPosition().x() + o[0], p.chunkPosition().z() + o[1]);
                if (!done.at.containsKey(k)) begin(hush, k, until);
            }
        }
        if (!JOBS.isEmpty()) {
            List<Job> ready = new ArrayList<>();
            for (Job j : JOBS.values()) if (j.plan.isDone()) ready.add(j);
            ready.sort(Comparator.comparingInt(j -> nearest(hush, j.at)));
            for (Job j : ready) {
                if (System.nanoTime() > until) break;
                if (!put(hush, j, until)) break;
                JOBS.remove(j.at.pack());
                WANTED.remove(j.at.pack());
            }
        }
        while (RAW.size() > REMEMBER) RAW.removeFirst();
        longest = Math.max(longest, System.nanoTime() - from);
    }

    private static int nearest(ServerLevel hush, ChunkPos c) {
        int d = WANTED.containsKey(c.pack()) ? 0 : Integer.MAX_VALUE;
        for (ServerPlayer p : hush.players()) d = Math.min(d, p.chunkPosition().distanceSquared(c));
        return d;
    }

    private static void begin(ServerLevel hush, long k, long until) {
        if (JOBS.containsKey(k)) return;
        ChunkPos c = ChunkPos.unpack(k);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (hush.getChunkSource().getChunkNow(c.x() + x, c.z() + z) == null) return;
        List<CompletableFuture<Raw>> nine = new ArrayList<>(9);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            // (What has been read is remembered: the rest of the nine next time.)
            CompletableFuture<Raw> one = System.nanoTime() > until ? null : raw(hush, new ChunkPos(c.x() + x, c.z() + z), until);
            if (one == null) return;
            nine.add(one);
        }
        Job j = new Job(c);
        // (A gate stands in the middle of its square: no other square's can reach in here.)
        CompletableFuture<HushGates.Gate> gate = HushGates.find(hush, c.getMiddleBlockX(), c.getMiddleBlockZ());
        CompletableFuture<List<HushPlaces.Place>> places = HushPlaces.all(hush);
        List<CompletableFuture<?>> all = new ArrayList<>(nine);
        all.add(gate);
        CompletableFuture<List<HushLairs.Place>> lairs = HushLairs.all(hush);
        all.add(places);
        all.add(lairs);
        MinecraftServer server = hush.getServer();
        j.plan = CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).thenApplyAsync(v -> {
            List<BoundingBox> taken = new ArrayList<>(List.of(new BoundingBox(gate.join().at()).inflatedBy(5, 11, 5)));
            for (HushPlaces.Place p : places.join()) taken.add(HushPlaces.box(server, p));
            for (HushLairs.Place p : lairs.join()) taken.add(HushLairs.box(server, p));
            List<Change> what = new ArrayList<>(plan(c, nine.stream().map(CompletableFuture::join).toList(), taken));
            for (HushPlaces.Place p : places.join()) what.addAll(HushPlaces.in(hush, p, c));
            for (HushLairs.Place p : lairs.join()) what.addAll(HushLairs.in(hush, p, c));
            return what;
        }, Util.backgroundExecutor());
        JOBS.put(k, j);
    }

    /** Puts down some of it. True once it is all there. */
    private static boolean put(ServerLevel hush, Job j, long until) {
        if (j.plan.isCompletedExceptionally()) {
            JJK.LOGGER.error("What was built at {} could not be copied into the Hush", j.at, j.plan.exceptionNow());
            finish(hush, j);
            return true;
        }
        LevelChunk chunk = hush.getChunkSource().getChunkNow(j.at.x(), j.at.z());
        // (Everybody left meanwhile: from the start next time. Putting the same things down twice does no harm.)
        if (chunk == null) return true;
        List<Change> all = j.plan.join();
        for (; j.next < all.size(); j.next++) {
            if ((j.next & 7) == 0 && System.nanoTime() > until) return false;
            Change c = all.get(j.next);
            hush.setBlock(c.at, c.state, PUT);
            if (c.down) for (BlockPos.MutableBlockPos d = c.at.mutable().move(Direction.DOWN); d.getY() > c.at.getY() - 40; d.move(Direction.DOWN)) {
                BlockState under = hush.getBlockState(d);
                if (!under.canBeReplaced() && under.isSolid()) break;
                hush.setBlock(d, c.state, PUT);
            }
            put++;
            if (counted != null) counted.merge((counted.size() < 3 ? c.at.toShortString() + " " : "") + c.state.getBlock() + " for " + hush.getServer().overworld().getBlockState(c.at).getBlock(), 1, Integer::sum);
        }
        // Then what hung on something that is gone: no half beds, no ladders on nothing.
        for (; j.second < all.size(); j.second++) {
            if ((j.second & 7) == 0 && System.nanoTime() > until) return false;
            BlockPos p = all.get(j.second).at;
            BlockState s = hush.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty()) continue;
            BlockState fits = s.canSurvive(hush, p) ? joined(s, hush, p) : AIR;
            if (fits != s) hush.setBlock(p, fits, PUT);
        }
        finish(hush, j);
        return true;
    }

    /** {@code s} joined to what is still beside it. (Not across into a chunk that isn't there.) */
    private static BlockState joined(BlockState s, ServerLevel l, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos o = p.relative(d);
            if (l.getChunkSource().getChunkNow(o.getX() >> 4, o.getZ() >> 4) == null) continue;
            s = s.updateShape(l, l, p, d, o, l.getBlockState(o), l.getRandom());
            if (s.isAir()) break;
        }
        return s;
    }

    private static void finish(ServerLevel hush, Job j) {
        Done d = done(hush);
        d.at.put(j.at.pack(), System.currentTimeMillis());
        d.setDirty();
    }

    // ---------------------------------------------------------------- what is different

    /** Reads one chunk of the world and compares it. */
    private static @Nullable CompletableFuture<Raw> raw(ServerLevel hush, ChunkPos c, long until) {
        CompletableFuture<Raw> known = RAW.getAndMoveToLast(c.pack());
        if (known != null) return known;
        if (!on()) return CompletableFuture.completedFuture(Raw.none(c));
        ServerLevel over = hush.getServer().overworld();
        LevelChunk seed = hush.getChunkSource().getChunkNow(c.x(), c.z());
        // (One that is done already no longer shows what the seed makes; then only what is plainly somebody's counts.)
        PalettedContainerRO<BlockState>[] was = done(hush).at.containsKey(c.pack()) ? null : SEEDS.computeIfAbsent(c.pack(), k -> copy(seed.getSections()));
        // (Its other half next time.)
        if (System.nanoTime() > until) return null;
        SEEDS.remove(c.pack());
        CompletableFuture<List<BoundingBox>> built = structures(hush, seed);
        LevelChunk loaded = over.getChunkSource().getChunkNow(c.x(), c.z());
        CompletableFuture<@Nullable Read> now;
        if (loaded != null) now = CompletableFuture.completedFuture(new Read(copy(loaded.getSections()), true));
        else now = ((ChunkMapAccess) over.getChunkSource().chunkMap).jjk$read(c).thenApplyAsync(tag -> {
            if (tag.isEmpty()) return null;
            SerializableChunkData data = SerializableChunkData.parse(over, over.palettedContainerFactory(), tag.get());
            if (data == null) return null;
            PalettedContainerRO<BlockState>[] s = none(over.getSectionsCount());
            for (var d : data.sectionData()) {
                int i = d.y() - over.getMinSectionY();
                if (d.chunkSection() != null && i >= 0 && i < s.length) s[i] = blocks(d.chunkSection());
            }
            return new Read(s, data.chunkStatus().isOrAfter(ChunkStatus.FULL));
        }, Util.backgroundExecutor());
        CompletableFuture<Raw> f = now.thenCombineAsync(built, (n, b) -> n == null ? Raw.none(c) : n.full ? compare(c, over.getMinY(), n.now, was, b) : unfinished(c, over.getMinY(), n.now), Util.backgroundExecutor());
        RAW.put(c.pack(), f);
        return f;
    }

    @SuppressWarnings("unchecked")
    private static PalettedContainerRO<BlockState>[] none(int n) {
        return new PalettedContainerRO[n];
    }

    /** The blocks of a section by themselves; none if it is empty. */
    private static @Nullable PalettedContainerRO<BlockState> blocks(@Nullable LevelChunkSection s) {
        return s == null || s.hasOnlyAir() ? null : s.getStates();
    }

    private static PalettedContainerRO<BlockState>[] copy(LevelChunkSection[] s) {
        PalettedContainerRO<BlockState>[] o = none(s.length);
        for (int i = 0; i < s.length; i++) o[i] = blocks(s[i]) == null ? null : s[i].getStates().copy();
        return o;
    }

    /** The boxes of whatever the game itself built there. The Hush knows them: it has all but their blocks. */
    private static CompletableFuture<List<BoundingBox>> structures(ServerLevel hush, LevelChunk chunk) {
        List<CompletableFuture<StructureStart>> starts = new ArrayList<>();
        chunk.getAllReferences().forEach((structure, refs) -> refs.forEach(r -> {
            ChunkPos at = ChunkPos.unpack(r);
            // (It is there already as a rule, held by the chunk that refers to it. Asking for it anew costs a whole round of chunk loading.)
            var there = ((ChunkSourceAccess) hush.getChunkSource()).jjk$future(at.x(), at.z(), ChunkStatus.STRUCTURE_STARTS, false);
            if (there.isDone() && there.join().orElse(null) == null) there = ((ChunkSourceAccess) hush.getChunkSource()).jjk$future(at.x(), at.z(), ChunkStatus.STRUCTURE_STARTS, true);
            starts.add(there
                    .thenApply(res -> res.orElse(null) == null ? null : res.orElse(null).getStartForStructure(structure)));
        }));
        ChunkPos c = chunk.getPos();
        return CompletableFuture.allOf(starts.toArray(CompletableFuture[]::new)).thenApply(v -> {
            List<BoundingBox> out = new ArrayList<>();
            for (var f : starts) {
                StructureStart s = f.join();
                if (s == null || !s.isValid()) continue;
                for (StructurePiece p : s.getPieces()) if (p.getBoundingBox().intersects(c.getMinBlockX() - 1, c.getMinBlockZ() - 1, c.getMaxBlockX() + 1, c.getMaxBlockZ() + 1)) {
                    BoundingBox b = p.getBoundingBox().inflatedBy(1);
                    out.add(b);
                    // (These go on down to the ground, a mansion on a whole hill of cobblestone.)
                    if (s.getStructure() instanceof WoodlandMansionStructure || s.getStructure() instanceof DesertPyramidStructure || s.getStructure() instanceof SwampHutStructure || s.getStructure() instanceof OceanMonumentStructure) out.add(new BoundingBox(b.minX(), hush.getMinY(), b.minZ(), b.maxX(), b.minY(), b.maxZ()));
                }
            }
            return out;
        });
    }

    /**
     * A chunk at the edge of explored land, that the game never finished. What it lacks says nothing about players (the chunks round
     * it aren't decorated yet), so it isn't compared; but a monster room in it may reach over into one that is.
     */
    private static Raw unfinished(ChunkPos c, int minY, PalettedContainerRO<BlockState>[] now) {
        List<BoundingBox> rooms = new ArrayList<>();
        for (int i = 0; i < now.length; i++) if (now[i] != null) monsterRooms(now[i], c.getMinBlockX(), minY + i * 16, c.getMinBlockZ(), rooms);
        Raw none = Raw.none(c);
        return rooms.isEmpty() ? none : new Raw(c, minY, null, none.made, none.earth, none.maybe, rooms);
    }

    /** A box round every spawner in the section whose lowest corner is given. */
    private static void monsterRooms(PalettedContainerRO<BlockState> a, int x0, int y0, int z0, List<BoundingBox> out) {
        if (!a.maybeHas(s -> s.is(Blocks.SPAWNER))) return;
        for (int n = 0; n < 4096; n++) if (a.get(n & 15, n >> 8, n >> 4 & 15).is(Blocks.SPAWNER)) {
            out.add(new BoundingBox(new BlockPos(x0 + (n & 15), y0 + (n >> 8), z0 + (n >> 4 & 15))).inflatedBy(6));
        }
    }

    private static Raw compare(ChunkPos c, int minY, PalettedContainerRO<BlockState>[] now, PalettedContainerRO<BlockState> @Nullable [] was, List<BoundingBox> built) {
        Raw r = new Raw(c, minY, now, new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet(), new ArrayList<>());
        List<BoundingBox> not = r.rooms;
        int x0 = c.getMinBlockX(), z0 = c.getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < now.length; i++) {
            PalettedContainerRO<BlockState> a = now[i], b = was == null || i >= was.length ? null : was[i];
            if (a == null && (b == null || was == null)) continue;
            // A monster room, and the little well of the desert, are the game's own as well, though it keeps no list of them.
            if (a != null) monsterRooms(a, x0, minY + i * 16, z0, not);
            if (a != null && a.maybeHas(s -> s.is(Blocks.SANDSTONE_SLAB)) && a.maybeHas(s -> s.is(Blocks.WATER))) for (int n = 0; n < 4096; n++) {
                int x = n & 15, y = n >> 8, z = n >> 4 & 15;
                if (x < 1 || x > 14 || z < 1 || z > 14 || y > 14 || !a.get(x, y, z).is(Blocks.WATER)) continue;
                boolean posts = true;
                for (int d = 0; d < 4; d++) posts &= a.get(x + (d & 1) * 2 - 1, y + 1, z + (d & 2) - 1).is(Blocks.SANDSTONE);
                if (posts) not.add(new BoundingBox(new BlockPos(x0 + x, minY + i * 16 + y, z0 + z)).inflatedBy(4));
            }
            for (int n = 0; n < 4096; n++) {
                int x = n & 15, z = n >> 4 & 15, y = n >> 8;
                BlockState here = a == null ? AIR : a.get(x, y, z);
                Ruin.Kind k;
                if (was == null) k = here.isAir() || Ruin.compare(here, AIR) != Ruin.Kind.MADE ? Ruin.Kind.NONE : Ruin.Kind.MADE;
                else {
                    BlockState seed = b == null ? AIR : b.get(x, y, z);
                    if (here == seed) continue;
                    k = Ruin.compare(here, seed);
                }
                if (k == Ruin.Kind.NONE) continue;
                p.set(x0 + x, minY + i * 16 + y, z0 + z);
                // (A village's paths follow the ground, out of the boxes it is listed by.)
                boolean theirs = built.isEmpty() || !here.is(Blocks.DIRT_PATH);
                for (BoundingBox box : built) if (box.isInside(p)) {
                    theirs = false;
                    break;
                }
                if (theirs) (k == Ruin.Kind.MADE ? r.made : k == Ruin.Kind.MAYBE ? r.maybe : r.earth).add(p.asLong());
            }
        }
        if (r.earth.size() > BY_HAND) {
            r.maybe.addAll(r.earth);
            r.earth.clear();
        }
        // (Its blocks are kept even if nobody did anything there: what was built beside it may lean on them, or on nothing.)
        return r;
    }

    // ---------------------------------------------------------------- what is left of it

    /** What to put down in {@code c}, from it and the eight chunks round it. */
    private static List<Change> plan(ChunkPos c, List<Raw> nine, List<BoundingBox> gates) {
        Raw mid = nine.get(4);
        if (mid.untouched() && nine.stream().allMatch(r -> r.made.isEmpty())) return List.of();
        // Trees and water count only close to something made.
        LongOpenHashSet close = new LongOpenHashSet();
        for (Raw r : nine) for (long k : r.made) {
            close.add(BlockPos.asLong(BlockPos.getX(k) >> 2, BlockPos.getY(k) >> 2, BlockPos.getZ(k) >> 2));
        }
        LongOpenHashSet theirs = new LongOpenHashSet();
        for (Raw r : nine) {
            theirs.addAll(r.made);
            theirs.addAll(r.earth);
            for (long k : r.maybe) if (near(close, k)) theirs.add(k);
        }
        // (A room may reach over into the next chunk, which has no spawner to tell it by.)
        List<BoundingBox> rooms = nine.stream().flatMap(r -> r.rooms.stream()).toList();
        if (!rooms.isEmpty()) theirs.removeIf((long k) -> rooms.stream().anyMatch(b -> b.isInside(BlockPos.of(k))));
        // What the years leave.
        Map<Long, BlockState> left = new HashMap<>();
        for (long k : theirs) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            BlockState s = at(nine, c, x, y, z), old = s.isAir() || Ruin.plant(s) ? AIR : Ruin.age(s, x, y, z);
            left.put(k, old);
        }
        drop(nine, c, theirs, left);
        Map<BlockPos, BlockState> put = new HashMap<>();
        for (long k : theirs) {
            if (BlockPos.getX(k) >> 4 != c.x() || BlockPos.getZ(k) >> 4 != c.z()) continue;
            BlockPos p = BlockPos.of(k);
            if (gates.stream().noneMatch(g -> g.isInside(p))) put.put(p, left.get(k));
        }
        webs(nine, c, theirs, left, put);
        List<Change> out = new ArrayList<>(put.size());
        put.forEach((p, s) -> out.add(new Change(p, s, false)));
        // (From the ground up, so that what stands on something finds it there.)
        out.sort(Comparator.<Change>comparingInt(o -> o.at.getY()).thenComparingLong(o -> o.at.asLong()));
        return out;
    }

    private static boolean near(LongOpenHashSet close, long k) {
        int x = BlockPos.getX(k) >> 2, y = BlockPos.getY(k) >> 2, z = BlockPos.getZ(k) >> 2;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int d = -1; d <= 1; d++) if (close.contains(BlockPos.asLong(x + a, y + b, z + d))) return true;
        return false;
    }

    private static @Nullable Raw raw(List<Raw> nine, ChunkPos c, int x, int z) {
        int cx = (x >> 4) - c.x() + 1, cz = (z >> 4) - c.z() + 1;
        return cx < 0 || cx > 2 || cz < 0 || cz > 2 ? null : nine.get(cx * 3 + cz);
    }

    private static BlockState at(List<Raw> nine, ChunkPos c, int x, int y, int z) {
        Raw r = raw(nine, c, x, z);
        return r == null ? AIR : r.state(x, y, z);
    }

    /**
     * No scraps in the air: whatever no longer holds on to the ground, by any way round, is gone. But what never did, as it was
     * built (an island in the sky), stays up: all but the pieces come off it.
     */
    private static void drop(List<Raw> nine, ChunkPos c, LongOpenHashSet theirs, Map<Long, BlockState> left) {
        List<LongArrayList> loose = loose(nine, c, theirs, k -> holds(left.get(k)));
        if (loose.isEmpty()) return;
        Long2IntOpenHashMap whole = new Long2IntOpenHashMap();
        for (LongArrayList body : loose(nine, c, theirs, k -> {
            BlockState s = at(nine, c, BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
            return holds(s) && !Ruin.plant(s);
        })) for (long k : body) whole.put(k, body.size());
        for (LongArrayList part : loose) {
            int was = whole.get(part.getLong(0));
            if (was == 0 || part.size() * 2 < was) for (long k : part) left.put(k, AIR);
        }
    }

    /** The pieces of what is theirs that hold on to nothing. */
    private static List<LongArrayList> loose(List<Raw> nine, ChunkPos c, LongOpenHashSet theirs, LongPredicate solid) {
        List<LongArrayList> loose = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (long from : theirs) {
            if (!solid.test(from) || !seen.add(from)) continue;
            LongArrayList part = new LongArrayList();
            part.add(from);
            boolean held = false;
            for (int i = 0; i < part.size(); i++) {
                long k = part.getLong(i);
                for (Direction d : Direction.values()) {
                    long o = BlockPos.offset(k, d);
                    if (theirs.contains(o)) {
                        if (solid.test(o) && seen.add(o)) part.add(o);
                        continue;
                    }
                    int x = BlockPos.getX(o), z = BlockPos.getZ(o);
                    Raw r = raw(nine, c, x, z);
                    // (Beyond what is looked at here, or could be read, it is taken to go on.)
                    if (r == null || r.now == null && d.getAxis().isHorizontal()) held = true;
                    else {
                        BlockState s = r.state(x, BlockPos.getY(o), z);
                        if (!s.isAir() && s.getFluidState().isEmpty() && !Ruin.plant(s)) held = true;
                    }
                }
            }
            if (!held) loose.add(part);
        }
        return loose;
    }

    /** Whether other blocks can hang on to it. (Not on to what falls itself, when what it stands on is gone.) */
    private static boolean holds(@Nullable BlockState s) {
        return solid(s) && s.isSolid() && !(s.getBlock() instanceof DoorBlock || s.getBlock() instanceof BedBlock || s.getBlock() instanceof LanternBlock);
    }

    private static boolean solid(@Nullable BlockState s) {
        return s != null && !s.isAir() && s.getFluidState().isEmpty();
    }

    /** Cobwebs, where two walls and a ceiling or a floor meet. */
    private static void webs(List<Raw> nine, ChunkPos c, LongOpenHashSet theirs, Map<Long, BlockState> left, Map<BlockPos, BlockState> put) {
        LongOpenHashSet tried = new LongOpenHashSet();
        for (long k : theirs) {
            if (!wall(left, k)) continue;
            for (Direction d : Direction.values()) {
                long o = BlockPos.offset(k, d);
                int x = BlockPos.getX(o), y = BlockPos.getY(o), z = BlockPos.getZ(o);
                if (x >> 4 != c.x() || z >> 4 != c.z() || !tried.add(o) || theirs.contains(o) && !left.get(o).isAir() || !at(nine, c, x, y, z).isAir()) continue;
                boolean ew = wall(left, BlockPos.offset(o, Direction.EAST)) || wall(left, BlockPos.offset(o, Direction.WEST));
                boolean ns = wall(left, BlockPos.offset(o, Direction.NORTH)) || wall(left, BlockPos.offset(o, Direction.SOUTH));
                boolean up = wall(left, BlockPos.offset(o, Direction.UP)), down = wall(left, BlockPos.offset(o, Direction.DOWN));
                if (!ew || !ns || !up && !down || Ruin.chance(x, y, z, 5) > (up ? 0.4f : 0.12f)) continue;
                put.put(BlockPos.of(o), Blocks.COBWEB.defaultBlockState());
            }
        }
    }

    private static boolean wall(Map<Long, BlockState> left, long k) {
        BlockState s = left.get(k);
        return s != null && s.canOcclude();
    }

    // ---------------------------------------------------------------- made anew

    private static void seen(ServerLevel hush) {
        if (hush.players().isEmpty()) return;
        Done done = done(hush);
        long now = System.currentTimeMillis();
        int far = hush.getServer().getPlayerList().getViewDistance() + 1;
        for (ServerPlayer p : hush.players()) for (int[] o : ROUND) {
            if (o[0] * o[0] + o[1] * o[1] > far * far) break;
            long k = ChunkPos.pack(p.chunkPosition().x() + o[0], p.chunkPosition().z() + o[1]);
            // (0: an operator wants it made anew, whoever is there now.)
            if (done.at.getOrDefault(k, 0L) != 0) done.at.put(k, now);
        }
        done.setDirty();
    }

    /** Chunks nobody has been in for {@code hush.refreshDays} days are forgotten: the next to come finds them made again, from the seed and the world as it is by then. */
    public static int sweep(ServerLevel hush) {
        Done done = done(hush);
        long old = System.currentTimeMillis() - (long) (Math.max(0.0, JJKConfig.get().hush.refreshDays) * 86_400_000L);
        LongOpenHashSet empty = new LongOpenHashSet();
        IntArrayList n = new IntArrayList();
        for (var it = done.at.long2LongEntrySet().fastIterator(); it.hasNext() && n.size() < 400; ) {
            var e = it.next();
            long k = e.getLongKey();
            if (e.getLongValue() > old || ((ChunkMapAccess) hush.getChunkSource().chunkMap).jjk$holder(k) != null) continue;
            // (Twice in a row, so that whatever was still being saved is.)
            if (!EMPTY_LAST_TIME.contains(k)) {
                empty.add(k);
                continue;
            }
            hush.getChunkSource().chunkMap.write(ChunkPos.unpack(k), () -> null);
            RAW.remove(k);
            SEEDS.remove(k);
            it.remove();
            n.add(1);
        }
        EMPTY_LAST_TIME.clear();
        EMPTY_LAST_TIME.addAll(empty);
        if (!n.isEmpty()) done.setDirty();
        return n.size();
    }

    /** An operator's word: every chunk within {@code r} blocks is made anew as soon as nobody is there. How many. */
    public static int forget(ServerLevel hush, BlockPos at, int r) {
        Done done = done(hush);
        int n = 0;
        for (long k : done.at.keySet().toLongArray()) {
            ChunkPos c = ChunkPos.unpack(k);
            if (Math.abs(c.getMiddleBlockX() - at.getX()) > r + 8 || Math.abs(c.getMiddleBlockZ() - at.getZ()) > r + 8) continue;
            done.at.put(k, 0L);
            n++;
        }
        done.setDirty();
        return n;
    }

    /** Whether chunks are being gathered up to send (mixin/hush/HushUnseenMixin). */
    public static boolean sending;
}
