package dev.rick.jjk.curse;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.hush.Hush;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Now and then, in the Hush, a few Fly Heads find you, or (once they have beaten it at home, {@link Lairs}) there are shop dummies standing where there were none: never where you are looking. */
public final class Swarms {
    /** How long after somebody has come there, and then from one lot to the next (ticks): at least, and how much more at most. */
    private static final int FIRST = 900, NEXT = 4800, MORE = 3600;
    private static final Map<UUID, Long> DUE = new HashMap<>();

    private Swarms() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Swarms::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> DUE.clear());
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!Hush.is(p.level())) {
                DUE.remove(p.getUUID());
                continue;
            }
            long now = p.level().getGameTime(), due = DUE.computeIfAbsent(p.getUUID(), k -> now + FIRST + p.getRandom().nextInt(FIRST));
            boolean flies = JJKConfig.get().progression.flyHeads, dummies = JJKConfig.get().mannequin.haunts && (!Lairs.on() || Lairs.beaten(p, "jjk:mannequin"));
            if (now < due || !flies && !dummies || p.isCreative() || p.isSpectator()) continue;
            DUE.put(p.getUUID(), now + (come(p, dummies && (!flies || p.getRandom().nextInt(3) == 0)) ? NEXT + p.getRandom().nextInt(MORE) : 200));
        }
    }

    public static boolean come(ServerPlayer p) {
        return come(p, false);
    }

    /** A swarm, or ({@code dummies}) the Mannequin and some dummies, somewhere behind them. False: there is no room, or something else is going on. */
    public static boolean come(ServerPlayer p, boolean dummies) {
        ServerLevel level = p.level();
        if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, AABB.ofSize(p.position(), 90, 60, 90), e -> e instanceof FlyHead || e instanceof KoGuy || e instanceof Mannequin || e instanceof dev.rick.jjk.bearer.FingerBearer || e instanceof dev.rick.jjk.disaster.Disaster).isEmpty()) return false;
        var r = p.getRandom();
        for (int i = 0; i < 12; i++) {
            double a = (p.getYRot() + 180 + 75 * (r.nextDouble() * 2 - 1)) * Mth.DEG_TO_RAD, d = 17 + 7 * r.nextDouble();
            int x = Mth.floor(p.getX() - Math.sin(a) * d), z = Mth.floor(p.getZ() + Math.cos(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(y - p.getY()) > 12) continue;
            if (dummies) {
                if (!Mannequin.room(level, new Vec3(x + 0.5, y, z + 0.5), 3 + r.nextInt(3), true).isEmpty()) return true;
                continue;
            }
            if (!FlyHead.swarm(level, new Vec3(x + 0.5, y + 0.5, z + 0.5), 4 + r.nextInt(3), true).isEmpty()) return true;
        }
        return false;
    }
}
