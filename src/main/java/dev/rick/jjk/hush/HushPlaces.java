package dev.rick.jjk.hush;

import dev.rick.jjk.registry.ModSounds;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.rest.Rest;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The fighters' places (docs/SANCTUMS_PROMPT.md) that stand in the Hush by themselves, and only there: nothing marks the spot
 * in the world. There is one of each in a world, {@link #NEAR} to {@link #FAR} blocks from the spawn, each off in a direction
 * of its own, on the flattest dry ground to be found there. What each keeps, it gives once ({@link #give}). They go up chunk by
 * chunk as the ruins do ({@link HushBuilds}), before anybody can see them.
 */
public final class HushPlaces {
    public static final int NEAR = 1000, FAR = 2500;
    /** How far out the sets are, which nobody is meant to come across ({@link Place#set}). */
    private static final int OUT_NEAR = 8000, OUT_FAR = 9500;
    private static final int STRAY = 90, FOOT = 24, APART = 280;
    /** How far out the land round it is brought to its height. */
    private static final int SLOPE = 18;
    /** Those that are finished. */
    private static final Sanctum[] KINDS = {Sanctum.OLD_COLLECTION, Sanctum.EVENING_LINE, Sanctum.BROKEN_MILE, Sanctum.SEVEN_PALMS, Sanctum.STILL_YARD, Sanctum.LAST_COURSE};
    /** How often its bell goes (ticks), and how often when it is a long way off. */
    private static final int TOLL = 500, SELDOM = 1200, LONG_WAY = 600;

    /** One place: which, and where its heart is. They all face north. {@code rest}: it is where {@code sanctum}'s item rests; null: that place itself. */
    public record Place(Sanctum sanctum, BlockPos heart, @Nullable Rest rest) {
        Place(Sanctum sanctum, BlockPos heart) {
            this(sanctum, heart, null);
        }

        /** Its template, and what it is known by. */
        public String id() {
            return rest == null ? sanctum.id : rest.id;
        }

        public String title() {
            return rest == null ? sanctum.title : rest.title;
        }

        int[] middle() {
            return rest == null ? sanctum.script.heart() : rest.heart;
        }

        /** Whether it is only where something is remembered: nobody is led there. */
        public boolean set() {
            return rest == null && Rest.of(sanctum) != null;
        }

        public Stage stage() {
            return new Stage(sanctum, Vec3.atBottomCenterOf(heart), 0);
        }
    }

    /** A template, by chunk-high columns of nothing in particular: its blocks from its lowest corner. */
    private record Plan(int[] size, List<BlockPos> at, List<BlockState> state) {}

    /** Where they are, once that has been worked out (never again: they don't move if the spawn does), and what has been given. */
    public static final class Known extends SavedData {
        private static final Codec<Known> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, BlockPos.CODEC).fieldOf("places").forGetter(k -> k.at),
                Codec.STRING.listOf().fieldOf("given").forGetter(k -> List.copyOf(k.given)),
                BlockPos.CODEC.optionalFieldOf("from").forGetter(k -> Optional.ofNullable(k.from))).apply(i, Known::new));
        static final SavedDataType<Known> TYPE = new SavedDataType<>(JJK.id("hush_places"), Known::new, CODEC, DataFixTypes.LEVEL);
        final Map<String, BlockPos> at = new HashMap<>();
        final Set<String> given = new HashSet<>();
        /** Where the spawn was when the first of them was placed: they all lie round that. */
        @Nullable BlockPos from;

        Known() {}

        private Known(Map<String, BlockPos> at, List<String> given, Optional<BlockPos> from) {
            this.from = from.orElse(null);
            this.at.putAll(at);
            this.given.addAll(given);
        }
    }

    private static @Nullable CompletableFuture<List<Place>> found;
    private static final Map<String, Plan> PLANS = new HashMap<>();
    private static final Map<Sanctum, CompletableFuture<Place>> CALLED = new HashMap<>();

    private HushPlaces() {}

    static void clear() {
        found = null;
        CALLED.clear();
        synchronized (PLANS) {
            PLANS.clear();
        }
    }

    // ---------------------------------------------------------------- where they are

    private static @Nullable Known known(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        return hush == null ? null : hush.getDataStorage().computeIfAbsent(Known.TYPE);
    }

    /** All of them. The first time in a world that takes a moment: not to be waited for in a tick. (Asked on the server's thread.) */
    public static CompletableFuture<List<Place>> all(ServerLevel hush) {
        if (found != null) return found;
        MinecraftServer server = hush.getServer();
        Map<String, BlockPos> was = Map.copyOf(known(server).at);
        BlockPos spawn = from(server);
        CompletableFuture<List<Place>> now = CompletableFuture.supplyAsync(() -> {
            List<Place> out = new ArrayList<>();
            for (Sanctum k : KINDS) {
                Rest r = Rest.of(k);
                BlockPos at = was.get(r == null ? k.id : r.id);
                out.add(at == null ? look(hush, k, r, spawn, List.of()) : new Place(k, at, r));
            }
            // And those somebody has been called to.
            for (Sanctum k : Sanctum.values()) if ((k.teaches || Rest.of(k) != null) && was.containsKey(k.id)) out.add(new Place(k, was.get(k.id)));
            return List.copyOf(out);
        }, Util.backgroundExecutor());
        found = now;
        now.thenAccept(l -> server.execute(() -> {
            Known known = known(server);
            for (Place p : l) if (known.at.putIfAbsent(p.id(), p.heart) == null) {
                known.setDirty();
                // (Somebody may have been there before there was such a place.)
                HushBuilds.forget(hush, p.heart, 80);
            }
        }));
        return now;
    }

    /**
     * Puts {@code kind}, a place that teaches and so doesn't stand anywhere by itself, into the Hush, for good: one of each in a world
     * too, no further off than the others and well clear of them and of everybody who is in there ({@link Place#set}: a very long way off). If
     * it stands there already, that one. (Asked on the server's thread, as {@link #all}.)
     */
    public static CompletableFuture<Place> call(ServerLevel hush, Sanctum kind) {
        CompletableFuture<Place> asked = CALLED.get(kind);
        if (asked == null || asked.isCompletedExceptionally()) CALLED.put(kind, asked = called(hush, kind));
        return asked;
    }

    private static CompletableFuture<Place> called(ServerLevel hush, Sanctum kind) {
        MinecraftServer server = hush.getServer();
        BlockPos spawn = from(server);
        List<Vec3> clear = new ArrayList<>();
        for (ServerPlayer p : hush.players()) clear.add(p.position());
        return all(hush).thenCompose(l -> {
            for (Place p : l) if (p.sanctum == kind && p.rest == null) return CompletableFuture.completedFuture(p);
            for (Place p : l) clear.add(Vec3.atCenterOf(p.heart));
            return CompletableFuture.supplyAsync(() -> look(hush, kind, null, spawn, clear), Util.backgroundExecutor()).thenApplyAsync(p -> settle(hush, p), server);
        });
    }

    private static Place settle(ServerLevel hush, Place p) {
        List<Place> now = new ArrayList<>(all(hush).join());
        for (Place o : now) if (o.id().equals(p.id())) return o;
        now.add(p);
        found = CompletableFuture.completedFuture(List.copyOf(now));
        Known known = known(hush.getServer());
        known.at.put(p.id(), p.heart);
        known.setDirty();
        HushBuilds.forget(hush, p.heart, 80);
        return p;
    }

    /** Whether {@code s} stands in the Hush without anybody having been called to it. */
    public static boolean natural(Sanctum s) {
        return Arrays.asList(KINDS).contains(s);
    }

    /** What they lie round: the world's spawn, as it was when they were first looked for. */
    public static BlockPos from(MinecraftServer server) {
        Known known = known(server);
        if (known.from == null) {
            known.from = server.overworld().getRespawnData().pos();
            known.setDirty();
        }
        return known.from;
    }

    /** The one of {@code kind} that one is led to. */
    public static Place find(ServerLevel hush, Sanctum kind) {
        for (Place p : all(hush).join()) if (p.sanctum == kind && !p.set()) return p;
        throw new IllegalArgumentException(kind.id + " doesn't stand in the Hush yet");
    }

    /** The one nearest to {@code at}; null if none is known by now. */
    public static @Nullable Place nearest(ServerLevel hush, Vec3 at, boolean stillFull) {
        Place best = null;
        for (Place p : all(hush).getNow(List.of())) {
            if (stillFull && (p.sanctum.teaches || p.set() || given(hush.getServer(), p.sanctum))) continue;
            if (best == null || p.heart.distToCenterSqr(at) < best.heart.distToCenterSqr(at)) best = p;
        }
        return best;
    }

    /** The first ones to try are in its own sixth of the way round; if that is all sea, anywhere round, and a little further.
     * ({@code clear}: what it has to keep {@link #APART} from. One that teaches is looked for between its fighter's sixth and the next.) */
    private static Place look(ServerLevel hush, Sanctum kind, @Nullable Rest rest, BlockPos spawn, List<Vec3> clear) {
        RandomSource rnd = RandomSource.create(hush.getSeed() ^ 0x5341_4E43_5455_4DL);
        double turn = rnd.nextDouble() * 360 + (kind.teaches ? 30 : 0);
        for (int i = 0; i < kind.gives.ordinal() * 97; i++) rnd.nextInt();
        Place p = new Place(kind, spawn, rest);
        // (As far out as this world goes, if it doesn't go that far.)
        int most = (int) Math.min(OUT_FAR, hush.getWorldBorder().getSize() / 2 - 300);
        // (What an awakening is remembered in is a set too, where the Finger Bearer comes first: one gets there through its hall.)
        boolean out = (p.set() || kind.teaches && JJKConfig.get().sanctums.bearerFight) && most > FAR + OUT_FAR - OUT_NEAR;
        return new Place(kind, look(hush, p.id(), p.middle(), rnd, turn + 60 * kind.gives.ordinal(), spawn, clear, out ? most - (OUT_FAR - OUT_NEAR) : NEAR, out ? most : FAR), rest);
    }

    /** Where the heart of {@code id} goes: on the flattest dry ground {@code near} to {@code most} blocks from the spawn, for choice in the direction {@code turn}. */
    static BlockPos look(ServerLevel hush, String id, int[] heart, RandomSource rnd, double turn, BlockPos spawn, List<Vec3> clear, int near, int most) {
        int[] size = plan(hush.getServer(), id).size;
        BlockPos best = null;
        int bestBad = Integer.MAX_VALUE;
        for (int i = 0; i < 120 && (i < 45 || bestBad >= 40); i++) {
            double a = Math.toRadians(i < 45 ? turn + rnd.nextInt(41) - 20 : rnd.nextInt(360)), d = near + (most - near) * 2 / 15 + rnd.nextInt((most - near) * 11 / 15);
            // (The middle of what stands there, not its heart. And round where four gates' squares meet: as far from a gate as can be.)
            int x = Math.round((float) (spawn.getX() + d * Math.cos(a)) / HushGates.CELL) * HushGates.CELL + rnd.nextInt(STRAY * 2 + 1) - STRAY;
            int z = Math.round((float) (spawn.getZ() + d * Math.sin(a)) / HushGates.CELL) * HushGates.CELL + rnd.nextInt(STRAY * 2 + 1) - STRAY;
            double far = Math.hypot(x - spawn.getX(), z - spawn.getZ());
            if (far < near || far > most) continue;
            if (clear.stream().anyMatch(o -> Math.hypot(o.x - x, o.z - z) < APART)) continue;
            int wet = 0;
            int[] h = new int[9];
            for (int k = 0; k < 9; k++) {
                int px = x + (k % 3 - 1) * FOOT, pz = z + (k / 3 - 1) * FOOT;
                h[k] = HushGates.height(hush, px, pz, Heightmap.Types.WORLD_SURFACE_WG);
                if (k % 2 == 0 && HushGates.height(hush, px, pz, Heightmap.Types.OCEAN_FLOOR_WG) < h[k]) wet++;
            }
            Arrays.sort(h);
            int bad = h[8] - h[0] + (h[7] - h[1]) + wet * 60;
            if (bad >= bestBad) continue;
            bestBad = bad;
            best = new BlockPos(x - size[0] / 2 + heart[0], Math.min(h[4], hush.getMaxY() - 40), z - size[2] / 2 + heart[2]);
        }
        // (None tried was within reach: cannot be, but nobody should be without one.)
        if (best == null) best = spawn.offset(near + HushGates.CELL / 2, 0, 0).atY(HushGates.height(hush, spawn.getX() + near + HushGates.CELL / 2, spawn.getZ(), Heightmap.Types.WORLD_SURFACE_WG));
        return best;
    }

    /** The place whose heart is within {@code range}, if it has been found by now. (No {@link Rest}: nothing plays there.) */
    public static @Nullable Place near(ServerLevel hush, Vec3 at, double range) {
        Place p = null;
        for (Place o : all(hush).getNow(List.of())) if (o.rest == null && (p == null || o.heart.distToCenterSqr(at) < p.heart.distToCenterSqr(at))) p = o;
        return p != null && Vec3.atBottomCenterOf(p.heart).distanceTo(at) <= range ? p : null;
    }

    /** Where {@code id} stands, if that is settled; and settles it. (The lairs keep theirs here too: {@link HushLairs}.) */
    static @Nullable BlockPos settled(MinecraftServer server, String id) {
        return known(server).at.get(id);
    }

    static void settle(ServerLevel hush, String id, BlockPos heart) {
        Known known = known(hush.getServer());
        if (known.at.putIfAbsent(id, heart) != null) return;
        known.setDirty();
        HushBuilds.forget(hush, heart, 80);
    }

    /** Something that is so in this world from now on, or no longer. */
    public static boolean so(MinecraftServer server, String what) {
        Known k = known(server);
        return k != null && k.given.contains(what);
    }

    public static void so(MinecraftServer server, String what, boolean is) {
        Known k = known(server);
        if (k != null && (is ? k.given.add(what) : k.given.remove(what))) k.setDirty();
    }

    // ---------------------------------------------------------------- what they keep: one of each in a world

    public static boolean given(MinecraftServer server, Sanctum s) {
        Known k = known(server);
        return k != null && JJKConfig.get().sanctums.oneItemEach && k.given.contains(s.id);
    }

    /** Whether there was still one to give. There isn't any more. */
    public static boolean give(MinecraftServer server, Sanctum s) {
        if (given(server, s)) return false;
        Known k = known(server);
        if (k != null && k.given.add(s.id)) k.setDirty();
        return true;
    }

    /** It is back where it was kept. */
    public static void giveBack(MinecraftServer server, Sanctum s) {
        Known k = known(server);
        if (k != null && k.given.remove(s.id)) k.setDirty();
    }

    /** One that burned, fell out of the world or was left lying until it went is where it came from again. */
    static void init() {
        ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (!(e instanceof ItemEntity i) || e.getRemovalReason() == null || !e.getRemovalReason().shouldDestroy() || i.getItem().isEmpty()) return;
            for (Sanctum s : Sanctum.values()) if (Keepsakes.kept(i.getItem(), s.gives)) giveBack(level.getServer(), s);
        });
    }

    // ---------------------------------------------------------------- what stands there

    private static Plan plan(MinecraftServer server, String id) {
        synchronized (PLANS) {
            return PLANS.computeIfAbsent(id, k -> read(server, k));
        }
    }

    private static Plan read(MinecraftServer server, String id) {
        try (InputStream in = server.getResourceManager().open(JJK.id("structure/" + id + ".nbt"))) {
            CompoundTag t = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            ListTag size = t.getListOrEmpty("size"), blocks = t.getListOrEmpty("blocks");
            List<BlockState> palette = new ArrayList<>();
            for (var p : t.getListOrEmpty("palette")) {
                BlockState b = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) p);
                if (b.isAir() && !((CompoundTag) p).getStringOr("id", "").equals("minecraft:air")) JJK.LOGGER.error("{} has a block there is none of: {}", id, p);
                palette.add(b);
            }
            List<BlockPos> at = new ArrayList<>(blocks.size());
            List<BlockState> state = new ArrayList<>(blocks.size());
            for (var b : blocks) {
                CompoundTag c = (CompoundTag) b;
                ListTag p = c.getListOrEmpty("pos");
                at.add(new BlockPos(p.getIntOr(0, 0), p.getIntOr(1, 0), p.getIntOr(2, 0)));
                state.add(palette.get(c.getIntOr("state", 0)));
            }
            return new Plan(new int[] {size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0)}, at, state);
        } catch (IOException e) {
            throw new IllegalStateException("No template for " + id, e);
        }
    }

    /** Level for a few steps outside the wall, then a block every other step. */
    private static int rise(int far) {
        return Math.max(0, (far - 3) / 2);
    }

    static BoundingBox box(MinecraftServer server, Place p) {
        return box(server, p.id(), p.middle(), p.heart);
    }

    static BoundingBox box(MinecraftServer server, String id, int[] h, BlockPos heart) {
        int[] n = plan(server, id).size;
        BlockPos c = heart.offset(-h[0], -h[1], -h[2]);
        return new BoundingBox(c.getX(), c.getY(), c.getZ(), c.getX() + n[0] - 1, c.getY() + n[1] - 1, c.getZ() + n[2] - 1);
    }

    /** What of it is in chunk {@code c}, from the ground up. Its lowest layer goes on down to whatever is under it. */
    static List<HushBuilds.Change> in(ServerLevel hush, Place p, ChunkPos c) {
        return in(hush, p.id(), p.middle(), p.heart, c);
    }

    static List<HushBuilds.Change> in(ServerLevel hush, String id, int[] middle, BlockPos heart, ChunkPos c) {
        MinecraftServer server = hush.getServer();
        BoundingBox box = box(server, id, middle, heart);
        if (!box.intersects(c.getMinBlockX() - SLOPE, c.getMinBlockZ() - SLOPE, c.getMaxBlockX() + SLOPE, c.getMaxBlockZ() + SLOPE)) return List.of();
        Plan plan = plan(server, id);
        List<HushBuilds.Change> out = new ArrayList<>();
        // The land round it, up or down to it by a block a step.
        for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++) for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ(); z++) {
            int dx = Math.max(0, Math.max(box.minX() - x, x - box.maxX())), dz = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
            int far = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            if (far == 0 || far > SLOPE) continue;
            int is = HushGates.height(hush, x, z, Heightmap.Types.OCEAN_FLOOR_WG), to = Math.clamp(is, heart.getY() - rise(far), heart.getY() + rise(far));
            // (All the way down to what is there: the generator's word for its height leaves out what was dug by water and caves.)
            out.add(new HushBuilds.Change(new BlockPos(x, to - 2, z), Blocks.DIRT.defaultBlockState(), true));
            out.add(new HushBuilds.Change(new BlockPos(x, to - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), false));
            // (And no tree so near that half of it would be gone.)
            if (to != is || far < 6) for (int y = to; y < Math.max(is, to) + 26; y++) out.add(new HushBuilds.Change(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), false));
        }
        // (The template is written layer by layer, from the bottom.)
        for (int i = 0; i < plan.at.size(); i++) {
            BlockPos at = plan.at.get(i).offset(box.minX(), box.minY(), box.minZ());
            if (at.getX() >> 4 == c.x() && at.getZ() >> 4 == c.z()) out.add(new HushBuilds.Change(at, plan.state.get(i), at.getY() == box.minY()));
        }
        return out;
    }

    // ---------------------------------------------------------------- how one finds them

    /** A bell, now and then: from the place they are going to, for whoever is nobody yet ({@link Seek}). */
    static void tick(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null || server.getTickCount() % 20 != 0) return;
        for (ServerPlayer p : hush.players()) {
            Place at = JJKConfig.get().hush.guide ? Seek.place(hush, p) : FirstDeath.isNobody(p) ? nearest(hush, p.position(), true) : null;
            if (at == null) continue;
            Vec3 to = Vec3.atCenterOf(at.heart).subtract(p.position());
            double far = to.length();
            if (far < 40 || (hush.getGameTime() / 20) % ((far > LONG_WAY ? SELDOM : TOLL) / 20) != 0) continue;
            Vec3 from = p.getEyePosition().add(to.normalize().scale(14));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModSounds.get("real_bell")), SoundSource.AMBIENT,
                    from.x, from.y, from.z, (float) Math.max(0.35, 0.9 - 0.55 * far / LONG_WAY), 0.5f, p.getRandom().nextLong()));
        }
    }
}
