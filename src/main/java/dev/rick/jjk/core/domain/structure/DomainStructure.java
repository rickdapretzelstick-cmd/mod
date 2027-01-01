package dev.rick.jjk.core.domain.structure;

import dev.rick.jjk.JJK;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One physical domain structure and the exact snapshot of everything it replaced.
 *
 * Lifecycle: snapshot everything first (and persist it to disk), then place blocks over a few ticks, then later
 * restore every recorded position to its original state and block-entity data, move entities out of any restored
 * blocks, verify no structure blocks remain, and delete the persisted snapshot.
 */
public final class DomainStructure {
    public enum State { BUILDING, BUILT, RESTORING, DONE }

    /** Place/restore without drops, neighbour cascades, onPlace logic or container side effects. */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

    public final int id;
    public final ServerLevel level;
    public final BlockPos center;
    @Nullable public final StructureSpec spec;
    // Recorded positions (packed), what was there, and what the structure puts there. Ordered from the center out.
    final long[] positions;
    final BlockState[] originals;
    @Nullable final BlockState[] targets;
    final Map<Long, CompoundTag> blockEntities;
    /** Build time (0..1 of the formation) of each position, in placement order. Null once loaded from disk. */
    @Nullable final float[] times;
    /** Paintings and item frames taken down because they hung inside or on the structure, put back when it ends. */
    final List<CompoundTag> hanging = new ArrayList<>();
    long startTick;
    int formationTicks = 1;
    /** Originals taken over from another structure that collapsed while overlapping this one. */
    final Map<Long, Adopted> adopted = new HashMap<>();
    /**
     * Grass-type blocks just under the structure's blocks. Covered, they decay to dirt on a random tick (vanilla); they
     * are not positions the structure changed, so they are remembered here and put back if that happened.
     */
    final Map<Long, BlockState> covered = new HashMap<>();
    /** What to build instead of the target at each position while a clash splits this structure (see {@link ClashTerritory}). */
    @Nullable BlockState[] paint;
    private State state;
    private int cursor;

    record Adopted(BlockState original, @Nullable CompoundTag blockEntity) {}

    DomainStructure(int id, ServerLevel level, BlockPos center, @Nullable StructureSpec spec, long[] positions, BlockState[] originals,
                    @Nullable BlockState[] targets, Map<Long, CompoundTag> blockEntities, State state) {
        this(id, level, center, spec, positions, originals, targets, blockEntities, state, null);
    }

    DomainStructure(int id, ServerLevel level, BlockPos center, @Nullable StructureSpec spec, long[] positions, BlockState[] originals,
                    @Nullable BlockState[] targets, Map<Long, CompoundTag> blockEntities, State state, @Nullable float[] times) {
        this.times = times;
        this.id = id;
        this.level = level;
        this.center = center;
        this.spec = spec;
        this.positions = positions;
        this.originals = originals;
        this.targets = targets;
        this.blockEntities = blockEntities;
        this.state = state;
    }

    /** Captures everything the spec would replace. Positions claimed by {@code skip} (another structure) are left out. */
    static DomainStructure capture(int id, ServerLevel level, BlockPos center, StructureSpec spec, java.util.function.LongPredicate skip) {
        return capture(id, level, center, spec, skip, 1);
    }

    /**
     * Captures everything the spec would replace, scheduled to build over {@code formationTicks}: from the feet
     * outward along the ground, up the walls to the ceiling, then the underground seal (see {@link DomainFormation}).
     */
    static DomainStructure capture(int id, ServerLevel level, BlockPos center, StructureSpec spec, java.util.function.LongPredicate skip,
                                   int formationTicks) {
        int r = (int) Math.ceil(spec.radius()) + 1;
        record Entry(long pos, BlockState original, BlockState target, double dist, float time) {}
        List<Entry> entries = new ArrayList<>();
        Map<Long, CompoundTag> bes = new HashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int minY = level.getMinY(), maxY = level.getMaxY();
        for (int dy = -r; dy <= r; dy++) {
            int y = center.getY() + dy;
            if (y < minY || y > maxY) continue;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockState target = spec.targetAt(dx, dy, dz);
                    if (target == null) continue;
                    p.set(center.getX() + dx, y, center.getZ() + dz);
                    long packed = p.asLong();
                    if (skip.test(packed)) continue;
                    BlockState original = level.getBlockState(p);
                    if (original == target) continue;
                    entries.add(new Entry(packed, original, target, Math.sqrt(dx * dx + dy * dy + dz * dz), spec.buildTime(dx, dy, dz)));
                    if (original.hasBlockEntity()) {
                        BlockEntity be = level.getBlockEntity(p);
                        if (be != null) bes.put(packed, be.saveWithFullMetadata(level.registryAccess()));
                    }
                }
            }
        }
        // Placement order follows the formation schedule (ties: nearest the sorcerer first).
        entries.sort((a, b) -> a.time != b.time ? Float.compare(a.time, b.time) : Double.compare(a.dist, b.dist));
        long[] pos = new long[entries.size()];
        BlockState[] orig = new BlockState[entries.size()];
        BlockState[] tgt = new BlockState[entries.size()];
        float[] times = new float[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            pos[i] = entries.get(i).pos;
            orig[i] = entries.get(i).original;
            tgt[i] = entries.get(i).target;
            times[i] = entries.get(i).time;
        }
        DomainStructure s = new DomainStructure(id, level, center, spec, pos, orig, tgt, bes, State.BUILDING, times);
        java.util.Set<Long> mine = new java.util.HashSet<>();
        for (long l : pos) mine.add(l);
        for (int i = 0; i < pos.length; i++) {
            if (tgt[i].isAir()) continue;
            long below = BlockPos.of(pos[i]).below().asLong();
            if (mine.contains(below) || skip.test(below)) continue;
            BlockState under = level.getBlockState(BlockPos.of(below));
            if (under.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyBlock) s.covered.put(below, under);
        }
        s.startTick = level.getGameTime();
        s.formationTicks = Math.max(1, formationTicks);
        return s;
    }

    /** Takes down, whole and without drops, every painting or item frame hanging inside or on the structure. */
    void captureHanging() {
        if (spec == null) return;
        double r = spec.radius() + 1.5;
        Vec3 c = Vec3.atBottomCenterOf(center);
        for (HangingEntity e : level.getEntitiesOfClass(HangingEntity.class, new AABB(center).inflate(r), Entity::isAlive)) {
            if (e.position().distanceTo(c) > r) continue;
            TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            if (!e.save(out)) continue;
            hanging.add(out.buildResult());
            e.discard();
        }
    }

    public State state() {
        return state;
    }

    public int size() {
        return positions.length;
    }

    /** Formation progress (0..1) at the current tick. */
    public float progress() {
        if (state != State.BUILDING) return 1f;
        return Math.min(1f, (level.getGameTime() - startTick + 1) / (float) formationTicks);
    }

    /**
     * Places every block whose build time has come (at most {@code budget} per tick, catching up next tick if a huge
     * structure needs more). Returns true when fully built.
     */
    boolean buildStep(int budget) {
        if (state != State.BUILDING || targets == null) return state != State.BUILDING;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        float progress = progress();
        int end = Math.min(positions.length, cursor + budget);
        for (; cursor < end; cursor++) {
            if (times != null && times[cursor] > progress) break;
            p.set(positions[cursor]);
            BlockState painted = paint != null ? paint[cursor] : null;
            level.setBlock(p, painted != null ? painted : targets[cursor], FLAGS);
        }
        if (cursor >= positions.length) {
            state = State.BUILT;
            return true;
        }
        return false;
    }

    /** Starts restoring (from the outside in, so the barrier opens first). */
    void beginRestore() {
        if (state == State.RESTORING || state == State.DONE) return;
        state = State.RESTORING;
        // Only positions actually placed need restoring; unplaced ones still hold their originals.
        cursor = Math.min(cursor, positions.length) - 1;
        if (targets == null) cursor = positions.length - 1;
    }

    /**
     * Restores up to {@code budget} blocks. {@code adopt} lets another live structure claim a position it also covers
     * (it then records the original instead of it being restored here). Returns true when fully restored.
     */
    boolean restoreStep(int budget, Adopter adopt) {
        if (state != State.RESTORING) return state == State.DONE;
        // This tick's batch goes back supports first, then the blocks that rest on or hang off them (bottom up).
        List<Integer> dependents = new ArrayList<>();
        int done = 0;
        for (; cursor >= 0 && done < budget; cursor--, done++) {
            long packed = positions[cursor];
            if (dev.rick.jjk.core.world.BlockSnapshots.dependsOnSupport(originals[cursor])) {
                dependents.add(cursor);
                continue;
            }
            restoreAt(cursor, adopt);
        }
        dependents.sort((a, b) -> Integer.compare(BlockPos.getY(positions[a]), BlockPos.getY(positions[b])));
        for (int i : dependents) restoreAt(i, adopt);
        if (cursor < 0) {
            for (Map.Entry<Long, Adopted> e : new ArrayList<>(adopted.entrySet())) {
                if (adopt.adopt(this, e.getKey(), e.getValue().original(), e.getValue().blockEntity())) continue;
                restoreOne(BlockPos.of(e.getKey()), e.getValue().original(), e.getValue().blockEntity());
            }
            adopted.clear();
            finish();
            return true;
        }
        return false;
    }

    private void restoreAt(int i, Adopter adopt) {
        long packed = positions[i];
        CompoundTag be = blockEntities.get(packed);
        if (adopt.adopt(this, packed, originals[i], be)) return;
        restoreOne(BlockPos.of(packed), originals[i], be);
    }

    /** Restores everything immediately (server stopping, crash recovery). */
    void restoreAll(Adopter adopt) {
        if (state == State.DONE) return;
        if (state != State.RESTORING) beginRestore();
        restoreStep(Integer.MAX_VALUE, adopt);
    }

    void restoreOne(BlockPos pos, BlockState original, @Nullable CompoundTag beTag) {
        level.setBlock(pos, original, FLAGS);
        if (beTag != null) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be != null) {
                be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), beTag));
                be.setChanged();
                level.sendBlockUpdated(pos, original, original, Block.UPDATE_CLIENTS);
            }
        }
        FluidState fluid = original.getFluidState();
        if (!fluid.isEmpty()) level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
    }

    private void finish() {
        state = State.DONE;
        for (CompoundTag tag : hanging) {
            EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag), level,
                    new EntitySpawnRequest(EntitySpawnReason.LOAD, true)).ifPresent(level::addFreshEntity);
        }
        hanging.clear();
        // Anyone left standing where a block came back is lifted to the nearest free space.
        double r = spec != null ? spec.radius() + 2 : 32;
        AABB box = new AABB(center).inflate(r);
        for (Entity e : level.getEntities((Entity) null, box, e -> !e.isSpectator())) {
            if (!level.noCollision(e)) liftToFreeSpace(e);
        }
        // Verification: nothing of the structure may survive.
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int leftovers = 0;
        for (int i = 0; i < positions.length; i++) {
            p.set(positions[i]);
            if (dev.rick.jjk.registry.ModBlocks.isDomainBlock(level.getBlockState(p)) && !dev.rick.jjk.registry.ModBlocks.isDomainBlock(originals[i])) {
                if (DomainStructures.ownerOf(level, positions[i]) == null) {
                    restoreOne(p.immutable(), originals[i], blockEntities.get(positions[i]));
                    leftovers++;
                }
            }
        }
        if (leftovers > 0) JJK.LOGGER.warn("Domain structure {} had {} leftover blocks after restore; fixed", id, leftovers);
        // Grass that died under the structure comes back.
        for (Map.Entry<Long, BlockState> e : covered.entrySet()) {
            p.set(e.getKey());
            if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.DIRT)) level.setBlock(p, e.getValue(), FLAGS);
        }
        covered.clear();
    }

    /** Whoever stood where something now stands inside (it rose there, or a clash gave it back) is put down beside it. */
    void freeTrapped() {
        if (spec == null || spec.prop() == null) return;
        for (Entity e : level.getEntities((Entity) null, new AABB(center).inflate(spec.radius()), e -> e.isAlive() && !e.isSpectator() && !e.noPhysics)) {
            BlockPos at = e.blockPosition();
            if (!stands(at) && !stands(at.above())) continue;
            if (e.getBoundingBox().getSize() <= 0 || level.noCollision(e)) continue;
            beside(e);
        }
    }

    private boolean stands(BlockPos p) {
        BlockState prop = spec.propAt(p.getX() - center.getX(), p.getY() - center.getY(), p.getZ() - center.getZ());
        return prop != null && level.getBlockState(p) == prop;
    }

    private void beside(Entity e) {
        double inner = spec.radius() - spec.thickness() - 1;
        Vec3 c = Vec3.atBottomCenterOf(center);
        for (int out = 1; out <= 2 * spec.radius(); out++) {
            Vec3 best = null;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                Vec3 to = new Vec3(e.getX() + Math.cos(a) * out, c.y, e.getZ() + Math.sin(a) * out);
                if (to.distanceTo(c) > inner || !level.noCollision(e, e.getBoundingBox().move(to.subtract(e.position())))) continue;
                if (best == null || to.distanceToSqr(c) < best.distanceToSqr(c)) best = to;
            }
            if (best == null) continue;
            e.teleportTo(best.x, best.y, best.z);
            e.resetFallDistance();
            return;
        }
    }

    static void liftToFreeSpace(Entity e) {
        dev.rick.jjk.core.world.BlockSnapshots.liftToFreeSpace(e);
    }

    public boolean isActive() {
        return state == State.BUILDING || state == State.BUILT;
    }

    /** Whether the block at index {@code i} (placement order) is standing. */
    boolean placed(int i) {
        return state == State.BUILT || state == State.BUILDING && i < cursor;
    }

    /** Whether this structure currently holds its block at {@code packed}. */
    boolean holds(long packed) {
        if (!isActive() && state != State.RESTORING) return false;
        if (adopted.containsKey(packed)) return true;
        int idx = indexOf(packed);
        if (idx < 0) return false;
        return state == State.RESTORING ? idx <= cursor : (state == State.BUILT || idx < cursor);
    }

    private long[] sortedPositions;
    private int[] sortedIndex;

    int indexOf(long packed) {
        if (sortedPositions == null) {
            Integer[] order = new Integer[positions.length];
            for (int i = 0; i < order.length; i++) order[i] = i;
            Arrays.sort(order, (a, b) -> Long.compare(positions[a], positions[b]));
            sortedPositions = new long[positions.length];
            sortedIndex = new int[positions.length];
            for (int i = 0; i < order.length; i++) {
                sortedPositions[i] = positions[order[i]];
                sortedIndex[i] = order[i];
            }
        }
        int k = Arrays.binarySearch(sortedPositions, packed);
        return k < 0 ? -1 : sortedIndex[k];
    }

    // --- Persistence ---

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putString("Dimension", level.dimension().identifier().toString());
        tag.putLong("Center", center.asLong());
        List<BlockState> palette = new ArrayList<>();
        Map<BlockState, Integer> index = new HashMap<>();
        int[] states = new int[originals.length];
        for (int i = 0; i < originals.length; i++) {
            states[i] = index.computeIfAbsent(originals[i], s -> {
                palette.add(s);
                return palette.size() - 1;
            });
        }
        ListTag pal = new ListTag();
        for (BlockState s : palette) pal.add(NbtUtils.writeBlockState(s));
        tag.put("Palette", pal);
        tag.putLongArray("Positions", positions);
        tag.putIntArray("States", states);
        ListTag bes = new ListTag();
        for (Map.Entry<Long, CompoundTag> e : blockEntities.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", e.getKey());
            t.put("Data", e.getValue());
            bes.add(t);
        }
        tag.put("BlockEntities", bes);
        ListTag ad = new ListTag();
        for (Map.Entry<Long, Adopted> e : adopted.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", e.getKey());
            t.put("State", NbtUtils.writeBlockState(e.getValue().original()));
            if (e.getValue().blockEntity() != null) t.put("Data", e.getValue().blockEntity());
            ad.add(t);
        }
        tag.put("Adopted", ad);
        ListTag cov = new ListTag();
        for (Map.Entry<Long, BlockState> e : covered.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", e.getKey());
            t.put("State", NbtUtils.writeBlockState(e.getValue()));
            cov.add(t);
        }
        tag.put("Covered", cov);
        ListTag hang = new ListTag();
        hang.addAll(hanging);
        tag.put("Hanging", hang);
        return tag;
    }

    /** Rebuilds a structure from disk, in the RESTORING state (only restoration is possible after a restart). */
    static DomainStructure load(ServerLevel level, CompoundTag tag) {
        var blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        ListTag pal = tag.getListOrEmpty("Palette");
        BlockState[] palette = new BlockState[pal.size()];
        for (int i = 0; i < pal.size(); i++) palette[i] = NbtUtils.readBlockState(blocks, pal.getCompoundOrEmpty(i));
        long[] pos = tag.getLongArray("Positions").orElse(new long[0]);
        int[] st = tag.getIntArray("States").orElse(new int[0]);
        BlockState[] orig = new BlockState[pos.length];
        for (int i = 0; i < pos.length; i++) orig[i] = palette[st[i]];
        Map<Long, CompoundTag> bes = new HashMap<>();
        for (net.minecraft.nbt.Tag t : tag.getListOrEmpty("BlockEntities")) {
            if (t instanceof CompoundTag c) bes.put(c.getLongOr("Pos", 0L), c.getCompoundOrEmpty("Data"));
        }
        DomainStructure s = new DomainStructure(tag.getIntOr("Id", -1), level, BlockPos.of(tag.getLongOr("Center", 0L)), null, pos, orig, null, bes,
                State.RESTORING);
        s.cursor = pos.length - 1;
        for (net.minecraft.nbt.Tag t : tag.getListOrEmpty("Hanging")) if (t instanceof CompoundTag c) s.hanging.add(c);
        for (net.minecraft.nbt.Tag t : tag.getListOrEmpty("Covered")) {
            if (t instanceof CompoundTag c) s.covered.put(c.getLongOr("Pos", 0L), NbtUtils.readBlockState(blocks, c.getCompoundOrEmpty("State")));
        }
        for (net.minecraft.nbt.Tag t : tag.getListOrEmpty("Adopted")) {
            if (t instanceof CompoundTag c) {
                s.adopted.put(c.getLongOr("Pos", 0L), new Adopted(NbtUtils.readBlockState(blocks, c.getCompoundOrEmpty("State")),
                        c.getCompound("Data").orElse(null)));
            }
        }
        return s;
    }

    @FunctionalInterface
    interface Adopter {
        boolean adopt(DomainStructure from, long pos, BlockState original, @Nullable CompoundTag blockEntity);
    }
}
