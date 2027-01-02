package dev.rick.jjk.curse;

import dev.rick.jjk.bearer.Bout;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.StarCall;
import dev.rick.jjk.registry.ModEntities;
import dev.rick.jjk.sanctum.Sanctums;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What lives in the Hush: not much, and it finds you. A Survival fighter who has been there for a while is come for by a curse; they
 * hear it before they see it. (Whoever is nobody yet is left in peace: they have nothing to answer it with.)
 */
public final class Haunts {
    private static final Map<UUID, Long> DUE = new HashMap<>();
    /** How far off it is when it comes, and how near another one is enough. */
    private static final int FROM = 20, TO = 30, ENOUGH = 90;

    private Haunts() {}

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        ServerLevel hush = server.getLevel(Hush.KEY);
        var cfg = JJKConfig.get().koGuy;
        if (hush == null || !cfg.haunts) return;
        long now = hush.getGameTime();
        DUE.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null || server.getPlayerList().getPlayer(id).level() != hush);
        for (ServerPlayer p : hush.players()) {
            if (!p.gameMode.isSurvival() || !p.isAlive() || FirstDeath.isNobody(p)) continue;
            long due = DUE.computeIfAbsent(p.getUUID(), id -> now + cfg.firstSeconds * 20L);
            if (now < due) continue;
            // (Not in the middle of something else; a little later, then.)
            DUE.put(p.getUUID(), now + 200);
            if (Sanctums.playing(p) || StarCall.away(p) || Bout.of(p) != null || !hush.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(ENOUGH), e -> e instanceof KoGuy || e instanceof Shaggy).isEmpty()) continue;
            if (comes(hush, p, !met(p) || p.getRandom().nextInt(5) < 2)) DUE.put(p.getUUID(), now + cfg.againSeconds * 20L);
        }
    }

    /** Whether they have beaten the shaggy one, as the fighter they are: until then it is that one that comes. */
    private static boolean met(ServerPlayer p) {
        String who = p.getAttached(dev.rick.jjk.registry.ModAttachments.CHARACTER);
        return who != null && dev.rick.jjk.progression.tree.Trees.progress(p, who).beaten().contains("jjk:shaggy");
    }

    /** Puts one somewhere out of the way of {@code p}, on the ground. */
    public static boolean comes(ServerLevel level, ServerPlayer p, boolean shaggy) {
        for (int i = 0; i < 16; i++) {
            // (Behind them for choice.)
            float a = (p.getYRot() + 180 + (i < 8 ? 120 : 360) * (p.getRandom().nextFloat() - 0.5f)) * Mth.DEG_TO_RAD;
            double far = FROM + (TO - FROM) * p.getRandom().nextDouble();
            int x = Mth.floor(p.getX() - Mth.sin(a) * far), z = Mth.floor(p.getZ() + Mth.cos(a) * far);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - p.getY()) > 12 || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) continue;
            var it = shaggy ? ModEntities.SHAGGY.create(level, EntitySpawnReason.EVENT) : ModEntities.KO_GUY.create(level, EntitySpawnReason.EVENT);
            if (it == null) return false;
            it.snapTo(x + 0.5, y, z + 0.5, p.getYRot(), 0);
            if (!level.noCollision(it)) continue;
            if (it instanceof Shaggy s) s.setHaunts();
            else if (it instanceof KoGuy k) k.setHaunts();
            level.addFreshEntity(it);
            Fx.play(level, shaggy ? "sh_near" : "ko_near", new Vec3(x + 0.5, y + 1, z + 0.5), Vec3.ZERO, 1, it.getId());
            return true;
        }
        return false;
    }

    public static void clear() {
        DUE.clear();
    }
}
