package dev.rick.jjk.util;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.world.WorldRestoration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Controlled terrain destruction. Every technique that breaks blocks goes through here so the rules are uniform:
 * config switch + mobGriefing gamerule, hardness cap, never unbreakable or domain blocks or the places the mod builds
 * (the archived survival system's), only loaded chunks, and (by default) temporary: {@link WorldRestoration} puts every
 * destroyed block back exactly a few minutes later.
 *
 * <p>Built to stay a light load however big the destruction:
 * <ul>
 *   <li><b>A light removal.</b> A block is set straight to air (or the fluid it held) and sent to clients, without
 *   vanilla's per-block break effects, drops or neighbour cascade.</li>
 *   <li><b>Neighbours once, at the edge.</b> At the end of the tick, only blocks on the surface of what was destroyed
 *   tell their remaining neighbours (torches pop, sand falls, water flows in), inside restoration's scope so those knock-on
 *   changes are recorded too: the cost follows the destruction's surface, not its volume.</li>
 *   <li><b>Sampled effects.</b> Break particles and sounds for at most {@code destructionEffectsPerTick} blocks a tick,
 *   picked evenly from all of them, not one packet and a burst of particles per block.</li>
 *   <li><b>Budgets.</b> At most {@code maxBlocksPerTick} blocks and {@code maxDestructionMillis} of server time a tick;
 *   a sphere that runs out goes on carving over the next ticks ({@link Crater}) instead of being cut short.</li>
 *   <li><b>Cheap scans.</b> Sphere and crater scans skip all-air chunk sections and read straight from the sections.</li>
 * </ul>
 */
public final class Destruction {
    private static long budgetTick = -1;
    private static int budgetUsed;
    private static long budgetStartNanos;

    /** What was destroyed this tick in a level: for the edge's neighbour updates and the sampled effects. */
    private static final class Batch {
        final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<String> removed = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        final long[] effectPos = new long[64];
        final BlockState[] effectState = new BlockState[64];
        int effects, seen;
    }

    private static final java.util.Map<ServerLevel, Batch> BATCHES = new java.util.WeakHashMap<>();
    private static final net.minecraft.util.RandomSource RNG = net.minecraft.util.RandomSource.create();

    /**
     * Blocks thrown out of the ground whole instead of breaking where they stood: this {@code share} of what a move
     * destroys flies away from {@code from} at about {@code speed} blocks a tick. Clients only draw them (they land, lie a
     * moment and are gone); the block itself is recorded and restored like any other destroyed one.
     */
    public record Fling(@Nullable Vec3 from, double speed, float share) {}

    /** Moves that throw a few blocks among the ones they break. Erasing moves (Hollow Purple) and clean cuts throw none. */
    private static final java.util.Map<String, Fling> SPRINKLED = java.util.Map.ofEntries(
            java.util.Map.entry("jjk:open", new Fling(null, 0.95, 0.06f)),
            java.util.Map.entry("jjk:red", new Fling(null, 0.7, 0.2f)),
            java.util.Map.entry("jjk:max_red", new Fling(null, 0.95, 0.14f)),
            java.util.Map.entry("beam_clash", new Fling(null, 0.8, 0.14f)),
            java.util.Map.entry("every_last_drop", new Fling(null, 0.7, 0.04f)),
            java.util.Map.entry("true_love_beam", new Fling(null, 0.7, 0.04f)),
            java.util.Map.entry("jjk:rough_energy", new Fling(null, 0.6, 0.4f)),
            java.util.Map.entry("jjk:crushing_blow", new Fling(null, 0.55, 0.35f)),
            java.util.Map.entry("jjk:what_are_you_after", new Fling(null, 0.6, 0.45f)),
            java.util.Map.entry("jjk:not_invited", new Fling(null, 0.75, 0.45f)));

    /** The throw in force while a sphere or crater is being carved. */
    @Nullable private static Fling fling;
    private static long flungTick = -1;
    private static int flung;

    private Destruction() {}

    @Nullable
    static Fling flingFor(String source, Vec3 center) {
        if (fling != null) return fling;
        Fling f = SPRINKLED.get(source);
        return f == null ? null : new Fling(center, f.speed, f.share);
    }

    /** Runs {@code r} with everything it destroys thrown as {@code f} says (null: as the source's own entry says). */
    public static void flinging(@Nullable Fling f, Runnable r) {
        Fling before = fling;
        fling = f;
        try {
            r.run();
        } finally {
            fling = before;
        }
    }

    /** Whether this destroyed block flies off whole (sent to the clients); it then shows no break effect. */
    private static boolean flung(ServerLevel level, BlockPos pos, BlockState state, String source, @Nullable Entity breaker) {
        Fling f = fling != null ? fling : SPRINKLED.get(source);
        if (f == null || RNG.nextFloat() >= f.share || !state.isCollisionShapeFullBlock(level, pos)) return false;
        if (flungTick != level.getGameTime()) {
            flungTick = level.getGameTime();
            flung = 0;
        }
        if (flung >= JJKConfig.get().general.flungBlocksPerTick) return false;
        flung++;
        Vec3 at = Vec3.atCenterOf(pos);
        Vec3 from = f.from != null ? f.from : breaker != null ? breaker.position() : at;
        Vec3 out = new Vec3(at.x - from.x, 0, at.z - from.z);
        double a = RNG.nextDouble() * Math.PI * 2;
        out = (out.lengthSqr() < 0.05 ? Vec3.ZERO : out.normalize()).add(Math.cos(a) * 0.35, 0, Math.sin(a) * 0.35);
        double power = f.speed * (0.7 + 0.6 * RNG.nextDouble());
        dev.rick.jjk.core.fx.Fx.play(level, "block_flung", at, new Vec3(out.x * power * 0.45, power * (0.55 + 0.3 * RNG.nextDouble()), out.z * power * 0.45),
                1f, net.minecraft.world.level.block.Block.getId(state));
        return true;
    }

    public static boolean allowed(ServerLevel level) {
        return JJKConfig.get().general.allowBlockDestruction && level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    /** Whether this block may be destroyed by a technique at all. */
    public static boolean destructible(ServerLevel level, BlockPos pos, BlockState state, float maxHardness) {
        if (state.isAir() || !state.getFluidState().isEmpty() && state.getBlock() == state.getFluidState().createLegacyBlock().getBlock()) return false;
        // Containers and other block entities are only touched when their data is kept and restored.
        if (state.hasBlockEntity() && !(WorldRestoration.enabled() && JJKConfig.get().restoration.destroyBlockEntities)) return false;
        if (dev.rick.jjk.registry.ModBlocks.isDomainBlock(state)) return false;
        if (state.is(BlockTags.WITHER_IMMUNE) || state.is(Blocks.BEDROCK)) return false;
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= Math.min(maxHardness, JJKConfig.get().general.maxDestructibleHardness);
    }

    /** Tries to destroy one block; returns true if it was removed. */
    public static boolean destroy(ServerLevel level, BlockPos pos, float maxHardness, @Nullable Entity breaker) {
        return destroy(level, pos, maxHardness, breaker, sourceOf(breaker));
    }

    /**
     * Tries to destroy one block as damage from {@code source} (a technique id); returns true if it was removed. With
     * world restoration on, the block is recorded and comes back later exactly as it was.
     */
    public static boolean destroy(ServerLevel level, BlockPos pos, float maxHardness, @Nullable Entity breaker, String source) {
        if (!level.isLoaded(pos) || !takeBudget(level)) return false;
        BlockState state = level.getBlockState(pos);
        if (!destructible(level, pos, state, maxHardness)) {
            refund();
            return false;
        }
        if (WorldRestoration.enabled()) return WorldRestoration.destroy(level, pos, state, breaker, source);
        return remove(level, pos, state, JJKConfig.get().general.destroyedBlocksDropItems, breaker, source);
    }

    /**
     * The light removal: straight to air (or the fluid it held), sent to clients, no per-block effects and no neighbour
     * cascade (that happens once at the edge, at the end of the tick: {@link #flush}). Drops only if asked for.
     */
    public static boolean remove(ServerLevel level, BlockPos pos, BlockState state, boolean drops, @Nullable Entity breaker, String source) {
        if (drops) {
            net.minecraft.world.level.block.entity.BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            net.minecraft.world.level.block.Block.dropResources(state, level, pos, be, breaker, net.minecraft.world.item.ItemStack.EMPTY);
        }
        BlockState after = state.getFluidState().createLegacyBlock();
        int flags = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        if (!level.setBlock(pos, after, flags, 512)) return false;
        note(level, pos, state, source, !flung(level, pos, state, source, breaker));
        return true;
    }

    private static void note(ServerLevel level, BlockPos pos, BlockState state, String source, boolean effect) {
        Batch b = BATCHES.computeIfAbsent(level, k -> new Batch());
        b.removed.put(pos.asLong(), source);
        if (!effect) return;
        int cap = Math.min(b.effectPos.length, Math.max(0, JJKConfig.get().general.destructionEffectsPerTick));
        // Reservoir sampling: every destroyed block equally likely to show its break effect.
        int i = b.seen++;
        if (i < cap) {
            b.effectPos[i] = pos.asLong();
            b.effectState[i] = state;
            b.effects = i + 1;
        } else if (cap > 0) {
            int j = RNG.nextInt(i + 1);
            if (j < cap) {
                b.effectPos[j] = pos.asLong();
                b.effectState[j] = state;
            }
        }
    }

    /**
     * The end of a level's tick: blocks on the surface of what was destroyed tell their remaining neighbours (shape and
     * neighbour updates, inside restoration's scope so knock-on changes are recorded), and the sampled break effects play.
     */
    public static void flush(ServerLevel level) {
        Batch b = BATCHES.remove(level);
        if (b == null || b.removed.isEmpty()) return;
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (var e : b.removed.long2ObjectEntrySet()) {
            long p = e.getLongKey();
            at.set(p);
            boolean edge = false;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                n.setWithOffset(at, d);
                if (!b.removed.containsKey(n.asLong()) && !level.getBlockState(n).isAir()) {
                    edge = true;
                    break;
                }
            }
            if (!edge || !level.isLoaded(at)) continue;
            BlockPos pos = at.immutable();
            BlockState now = level.getBlockState(pos);
            WorldRestoration.scoped(level, e.getValue(), () -> {
                now.updateNeighbourShapes(level, pos, net.minecraft.world.level.block.Block.UPDATE_ALL, 511);
                level.updateNeighborsAt(pos, now.getBlock(), null);
            });
        }
        for (int i = 0; i < b.effects; i++) {
            BlockPos pos = BlockPos.of(b.effectPos[i]);
            level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(b.effectState[i]));
        }
    }

    private static String sourceOf(@Nullable Entity breaker) {
        return breaker == null ? "unknown" : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(breaker.getType()).toString();
    }

    /** Destroys blocks inside a sphere (nearest first); returns the number destroyed. */
    public static int sphere(ServerLevel level, Vec3 center, double radius, float maxHardness, int limit, @Nullable Entity breaker,
                             @Nullable Predicate<BlockState> filter) {
        return sphere(level, center, radius, maxHardness, limit, breaker, filter, sourceOf(breaker));
    }

    public static int sphere(ServerLevel level, Vec3 center, double radius, float maxHardness, int limit, @Nullable Entity breaker,
                             @Nullable Predicate<BlockState> filter, String source) {
        if (!allowed(level) || limit <= 0) return 0;
        int[] n = {0};
        flinging(flingFor(source, center), () -> n[0] = carveSphere(level, center, radius, maxHardness, limit, breaker, filter, source));
        return n[0];
    }

    private static int carveSphere(ServerLevel level, Vec3 center, double radius, float maxHardness, int limit, @Nullable Entity breaker,
                                   @Nullable Predicate<BlockState> filter, String source) {
        int count = 0;
        int r = (int) Math.ceil(radius);
        BlockPos c = BlockPos.containing(center);
        double r2 = radius * radius;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Scan scan = new Scan(level);
        for (int y = r; y >= -r && count < limit; y--) {
            for (int x = -r; x <= r && count < limit; x++) {
                for (int z = -r; z <= r && count < limit; z++) {
                    double dx = x + 0.5 + c.getX() - center.x, dy = y + 0.5 + c.getY() - center.y, dz = z + 0.5 + c.getZ() - center.z;
                    if (dx * dx + dy * dy + dz * dz > r2) continue;
                    p.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    BlockState s = scan.state(p);
                    if (s == null || s.isAir() || filter != null && !filter.test(s)) continue;
                    if (destroy(level, p.immutable(), maxHardness, breaker, source)) count++;
                    if (budgetExhausted(level)) {
                        // Out of budget this tick: the rest goes on carving over the next ticks instead of being cut short.
                        if (filter == null && count < limit) Crater.start(level, breaker, center, radius, maxHardness, limit - count, source);
                        return count;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Cheap block reads for scans: straight from the chunk section, the last chunk and section kept; null where the
     * chunk isn't loaded, air for a whole all-air section without looking further.
     */
    public static final class Scan {
        private final ServerLevel level;
        private long chunkKey = Long.MIN_VALUE;
        @Nullable private net.minecraft.world.level.chunk.LevelChunk chunk;
        private int sectionIndex = Integer.MIN_VALUE;
        @Nullable private net.minecraft.world.level.chunk.LevelChunkSection section;

        public Scan(ServerLevel level) {
            this.level = level;
        }

        @Nullable
        public BlockState state(BlockPos p) {
            int cx = p.getX() >> 4, cz = p.getZ() >> 4;
            long key = net.minecraft.world.level.ChunkPos.pack(cx, cz);
            if (key != chunkKey) {
                chunkKey = key;
                chunk = level.getChunkSource().getChunkNow(cx, cz);
                sectionIndex = Integer.MIN_VALUE;
            }
            if (chunk == null) return null;
            if (p.getY() < level.getMinY() || p.getY() > level.getMaxY()) return Blocks.AIR.defaultBlockState();
            int si = level.getSectionIndex(p.getY());
            if (si != sectionIndex) {
                sectionIndex = si;
                section = chunk.getSection(si);
            }
            if (section == null || section.hasOnlyAir()) return Blocks.AIR.defaultBlockState();
            return section.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
        }
    }

    private static boolean takeBudget(ServerLevel level) {
        long now = level.getGameTime();
        if (now != budgetTick) {
            budgetTick = now;
            budgetUsed = 0;
            budgetStartNanos = System.nanoTime();
        }
        if (budgetUsed >= JJKConfig.get().general.maxBlocksPerTick) return false;
        // The time cap too, looked at every 32 blocks.
        if ((budgetUsed & 31) == 31 && System.nanoTime() - budgetStartNanos > JJKConfig.get().general.maxDestructionMillis * 1_000_000L) {
            budgetUsed = JJKConfig.get().general.maxBlocksPerTick;
            return false;
        }
        budgetUsed++;
        return true;
    }

    private static void refund() {
        budgetUsed = Math.max(0, budgetUsed - 1);
    }

    public static boolean budgetExhausted(ServerLevel level) {
        return level.getGameTime() == budgetTick && budgetUsed >= JJKConfig.get().general.maxBlocksPerTick;
    }
}
