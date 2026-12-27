package dev.rick.jjk.hush;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Where curses come from: few, one at a time, never before anybody's eyes, and never in the first moments there. */
public final class HushCurses {
    /** How many there are round somebody at most, and how far round. */
    public static final int FEW = 2;
    public static final double ROUND = 90;
    /** How near and how far they come up, the peace on arriving (ticks), and how often it is tried after. */
    private static final int NEAR = 28, FAR = 46, PEACE = 600, EVERY = 40, ONE_IN = 6;

    private static final Map<UUID, Integer> THERE = new HashMap<>();

    private HushCurses() {}

    static void clear() {
        THERE.clear();
    }

    static void tick(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null) return;
        THERE.keySet().removeIf(id -> !(hush.getPlayerInAnyDimension(id) instanceof ServerPlayer p) || p.level() != hush);
        JJKConfig.TheHush cfg = JJKConfig.get().hush;
        if (hush.players().isEmpty() || !cfg.curses || hush.getDifficulty() == Difficulty.PEACEFUL) return;
        for (ServerPlayer p : hush.players()) {
            int t = THERE.merge(p.getUUID(), 1, Integer::sum);
            if (t < PEACE || t % EVERY != 0 || !HushCurse.there(p) || hush.getRandom().nextInt(ONE_IN) != 0) continue;
            if (hush.getEntitiesOfClass(HushCurse.class, AABB.ofSize(p.position(), ROUND * 2, ROUND * 2, ROUND * 2)).size() >= FEW) continue;
            BlockPos at = spot(hush, p);
            if (at != null) put(hush, at);
        }
    }

    /** Somewhere for one, near somebody. Null if this try found nowhere. */
    public static @Nullable BlockPos spot(ServerLevel l, ServerPlayer p) {
        RandomSource r = l.getRandom();
        double a = r.nextDouble() * Math.PI * 2, d = NEAR + r.nextDouble() * (FAR - NEAR);
        int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
        if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null || !HushBuilds.ready(l, x >> 4, z >> 4)) return null;
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        // Under the ground, for somebody who is: the first floor about their own height.
        boolean below = p.getY() < l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - 8;
        for (int i = 0; i <= (below ? 16 : 0); i++) {
            BlockPos at = new BlockPos(x, below ? p.getBlockY() + (i % 2 == 0 ? i / 2 : -(i + 1) / 2) : top, z);
            if (allowed(l, at)) return at;
        }
        return null;
    }

    /** Whether one may come up here. */
    public static boolean allowed(ServerLevel l, BlockPos at) {
        if (!Hush.is(l) || !Landing.safe(l, at) || HushPlaces.near(l, Vec3.atBottomCenterOf(at), 70) != null) return false;
        var gate = HushGates.find(l, at.getX(), at.getZ()).getNow(null);
        if (gate == null || gate.at().distSqr(at) < 24 * 24) return false;
        for (ServerPlayer p : l.players()) if (watched(l, p, at)) return false;
        return true;
    }

    /** Whether somebody could see it happen: it is before them with nothing between, or too near altogether. */
    public static boolean watched(ServerLevel l, ServerPlayer p, BlockPos at) {
        Vec3 eye = p.getEyePosition(), to = Vec3.atBottomCenterOf(at);
        double d = eye.distanceTo(to);
        if (d < 20) return true;
        if (d > Hush.sight(p.getY()) || to.subtract(eye).normalize().dot(p.getLookAngle()) < 0) return false;
        for (double up : new double[] {0.3, 1.8}) {
            if (l.clip(new ClipContext(eye, to.add(0, up, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** One there, whoever is looking. (Tests and commands.) */
    public static @Nullable Murmur put(ServerLevel l, BlockPos at) {
        Murmur m = ModEntities.MURMUR.create(l, EntitySpawnReason.EVENT);
        if (m == null) return null;
        m.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, l.getRandom().nextFloat() * 360, 0);
        m.strengthen(JJKConfig.get().hush.curseStrength);
        return l.addFreshEntity(m) ? m : null;
    }
}
