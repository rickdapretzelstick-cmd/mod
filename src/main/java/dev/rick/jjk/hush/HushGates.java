package dev.rick.jjk.hush;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.JJK;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The standing gates (docs/THE_HUSH.md): a way home that costs nothing. One to a square of {@link #CELL} blocks, near its
 * middle, so there is always one within 300 blocks; where exactly comes from the world's seed, so they need no saving, and
 * each is built the first time somebody comes near. Nothing breaks them. Standing in one's veil takes you home.
 */
public final class HushGates {
    /** (A corner of a square is 190 + 14 off its gate each way: 289 blocks at the very most.) */
    public static final int CELL = 380, STRAY = 14;
    /** The light over a gate, above its floor. */
    public static final double LIGHT = 7.5;
    /** Ticks in the veil before it takes you. */
    public static final int VEIL = 30;
    private static final int BUILD_WITHIN = 144;

    public static final Block BLOCK = register();

    /** One gate: the block in the middle of its opening, on its floor, and which way its beam runs. */
    public record Gate(BlockPos at, Direction.Axis axis) {
        public Vec3 light() {
            return Vec3.atBottomCenterOf(at).add(0, LIGHT, 0);
        }
    }

    private static final Map<Long, CompletableFuture<Gate>> FOUND = new HashMap<>();
    private static final Map<UUID, List<Vec3>> TOLD = new HashMap<>();
    /** Who stands in a veil: for how long, and when last. */
    private static final Map<UUID, int[]> IN_VEIL = new HashMap<>();

    private HushGates() {}

    private static Block register() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id("hush_gate"));
        return Blocks.register(key, HushGateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f).noLootTable()
                .noOcclusion().sound(SoundType.DEEPSLATE_TILES).pushReaction(PushReaction.IMMOVEABLE).isValidSpawn((s, l, p, t) -> false)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, b) -> false)
                .lightLevel(s -> s.getValue(HushGateBlock.PART) == HushGateBlock.Part.RING ? 13 : 0));
    }

    static void init() {}

    static void clear() {
        FOUND.clear();
        TOLD.clear();
        IN_VEIL.clear();
    }

    // ---------------------------------------------------------------- where they are

    /** The gate of the square that {@code x, z} is in. */
    public static Gate in(ServerLevel hush, int x, int z) {
        return find(hush, x, z).join();
    }

    /** The same, without waiting for it: finding one asks a lot of the generator (20 ms), so that is done beside the tick. */
    public static CompletableFuture<Gate> find(ServerLevel hush, int x, int z) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        return FOUND.computeIfAbsent(ChunkPos.pack(cx, cz), k -> CompletableFuture.supplyAsync(() -> place(hush, cx, cz), Util.backgroundExecutor()));
    }

    /** The flattest dry spot of a few near the middle of the square. */
    private static Gate place(ServerLevel hush, int cx, int cz) {
        RandomSource rnd = RandomSource.create(hush.getSeed() ^ cx * 341873128712L ^ cz * 132897987541L ^ 0x4855534847415445L);
        BlockPos best = null;
        int bestBad = Integer.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            int x = cx * CELL + CELL / 2 + rnd.nextInt(STRAY * 2 + 1) - STRAY, z = cz * CELL + CELL / 2 + rnd.nextInt(STRAY * 2 + 1) - STRAY;
            int y = height(hush, x, z, Heightmap.Types.WORLD_SURFACE_WG), low = y, high = y;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int h = height(hush, x + d.getStepX() * 4, z + d.getStepZ() * 4, Heightmap.Types.WORLD_SURFACE_WG);
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
            int bad = (high - low) * 2 + (height(hush, x, z, Heightmap.Types.OCEAN_FLOOR_WG) < y ? 100 : 0);
            if (bad < bestBad) {
                bestBad = bad;
                best = new BlockPos(x, Math.clamp(y, hush.getMinY() + 2, hush.getMaxY() - 12), z);
            }
        }
        return new Gate(best, rnd.nextBoolean() ? Direction.Axis.X : Direction.Axis.Z);
    }

    static int height(ServerLevel l, int x, int z, Heightmap.Types t) {
        return l.getChunkSource().getGenerator().getBaseHeight(x, z, t, l, l.getChunkSource().randomState());
    }

    /** The gates of the nine squares round a spot, nearest first. */
    public static List<Gate> near(ServerLevel hush, Vec3 at) {
        List<Gate> out = new ArrayList<>(9);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) out.add(in(hush, (int) Math.floor(at.x) + x * CELL, (int) Math.floor(at.z) + z * CELL));
        out.sort(Comparator.comparingDouble(g -> flat(g, at)));
        return out;
    }

    private static double flat(Gate g, Vec3 at) {
        double x = g.at.getX() + 0.5 - at.x, z = g.at.getZ() + 0.5 - at.z;
        return x * x + z * z;
    }

    // ---------------------------------------------------------------- every tick

    static void tick(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null) return;
        long now = hush.getGameTime();
        TOLD.keySet().removeIf(id -> !(server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) || p.level() != hush);
        for (ServerPlayer p : List.copyOf(hush.players())) {
            if ((now + p.getId()) % 10 != 0) continue;
            List<Gate> known = new ArrayList<>(9);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                Gate g = find(hush, p.getBlockX() + x * CELL, p.getBlockZ() + z * CELL).getNow(null);
                if (g != null) known.add(g);
            }
            known.sort(Comparator.comparingDouble(g -> flat(g, p.position())));
            for (Gate g : known) if (flat(g, p.position()) < BUILD_WITHIN * BUILD_WITHIN) build(hush, g);
            List<Vec3> lights = known.stream().limit(4).map(Gate::light).toList();
            if (!lights.equals(TOLD.put(p.getUUID(), lights))) ServerPlayNetworking.send(p, new HushPayload.Gates(lights));
        }
        for (Iterator<Map.Entry<UUID, int[]>> it = IN_VEIL.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (server.getTickCount() - e.getValue()[1] <= 3) continue;
            it.remove();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) ServerPlayNetworking.send(p, new HushPayload(HushPayload.NO_VEIL, 0, p.position()));
        }
    }

    /** From the veil's own block, every tick somebody is in it. */
    static void inVeil(ServerPlayer p) {
        ServerLevel level = p.level();
        if (!Hush.is(level) || !p.isAlive() || p.isSpectator()) return;
        ServerLevel home = level.getServer().overworld();
        int now = level.getServer().getTickCount();
        int[] been = IN_VEIL.get(p.getUUID());
        if (been == null) {
            IN_VEIL.put(p.getUUID(), been = new int[] {0, now});
            Landing.ask(home, p.position());
            ServerPlayNetworking.send(p, new HushPayload(HushPayload.VEIL, 0, p.position()));
            level.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.get("real_step_soft"), SoundSource.PLAYERS, 1f, 0.5f);
        } else if (been[1] == now) return;
        been[0]++;
        been[1] = now;
        if (been[0] % 100 == 0) Landing.ask(home, p.position());
        if (been[0] < VEIL || !Landing.ready(home, p.position())) return;
        IN_VEIL.remove(p.getUUID());
        // (Not while the world is still working out what they stand in.)
        level.getServer().execute(() -> {
            if (Hush.is(p.level()) && p.isAlive() && !p.hasDisconnected()) Curtain.take(p.level(), home, p.position(), List.of(p), 0);
        });
    }

    // ---------------------------------------------------------------- building one

    /** Builds {@code g} if it isn't there and everything round it is loaded. */
    public static boolean build(ServerLevel l, Gate g) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (l.getChunkSource().getChunkNow((g.at.getX() >> 4) + x, (g.at.getZ() >> 4) + z) == null) return false;
        if (l.getBlockState(g.at.above(7)).is(BLOCK) && l.getBlockState(g.at).is(BLOCK)) return true;
        RandomSource rnd = RandomSource.create(g.at.asLong());
        for (int a = -4; a <= 4; a++) for (int b = -3; b <= 3; b++) {
            BlockPos floor = off(g, a, -1, b);
            for (int y = 0; y <= 9; y++) set(l, floor.above(y + 1), Blocks.AIR.defaultBlockState());
            // Old paving, broken off at the corners; under it stone, down to the ground.
            if (Math.abs(a) == 4 && Math.abs(b) >= 2 || Math.abs(a) + Math.abs(b) == 6 && rnd.nextBoolean()) continue;
            set(l, floor, paving(rnd));
            for (int y = 1; y <= 24; y++) {
                BlockPos p = floor.below(y);
                BlockState s = l.getBlockState(p);
                if (s.getFluidState().isEmpty() && s.isFaceSturdy(l, p, Direction.UP)) break;
                // (Out at sea it stands on its two feet and floats otherwise.)
                if (y > 2 && !(Math.abs(a) == 2 && b == 0)) break;
                set(l, p, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            part(l, g, side * 2, 0, HushGateBlock.Part.FOOT);
            for (int y = 1; y <= 5; y++) part(l, g, side * 2, y, y == 4 ? HushGateBlock.Part.JOINT : HushGateBlock.Part.POST);
            part(l, g, side, 4, HushGateBlock.Part.TIE);
            part(l, g, side, 6, HushGateBlock.Part.BEAM);
            part(l, g, side * 2, 6, HushGateBlock.Part.BEAM);
            part(l, g, side * 3, 6, side < 0 ? HushGateBlock.Part.END_LEFT : HushGateBlock.Part.END_RIGHT);
        }
        part(l, g, 0, 4, HushGateBlock.Part.TIE);
        part(l, g, 0, 5, HushGateBlock.Part.STRUT);
        part(l, g, 0, 6, HushGateBlock.Part.BEAM);
        for (int a = -1; a <= 1; a++) for (int y = 0; y <= 3; y++) part(l, g, a, y, y == 0 ? HushGateBlock.Part.HEM : HushGateBlock.Part.VEIL);
        part(l, g, 0, 7, HushGateBlock.Part.RING);
        return true;
    }

    private static BlockPos off(Gate g, int along, int up, int across) {
        return g.axis == Direction.Axis.X ? g.at.offset(along, up, across) : g.at.offset(-across, up, along);
    }

    private static void part(ServerLevel l, Gate g, int along, int up, HushGateBlock.Part part) {
        set(l, off(g, along, up, 0), BLOCK.defaultBlockState().setValue(HushGateBlock.PART, part).setValue(HushGateBlock.AXIS, g.axis));
    }

    private static BlockState paving(RandomSource rnd) {
        return switch (rnd.nextInt(7)) {
            case 0, 1 -> Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
            case 2 -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
            case 3 -> Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
            default -> Blocks.DEEPSLATE_TILES.defaultBlockState();
        };
    }

    private static void set(ServerLevel l, BlockPos p, BlockState s) {
        if (l.getBlockState(p) != s) l.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
    }
}
