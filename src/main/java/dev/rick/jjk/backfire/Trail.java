package dev.rick.jjk.backfire;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The way to the scene, once the awakening has gone wrong ({@link Backfire}): small blue flames along the ground in front of whoever
 * it is for, seen by nobody else, always a little further on, to the detention centre in the Hush ({@link dev.rick.jjk.bearer.Chamber}). In the Hush they
 * are always there (lit by {@code client/hush/HushGuide}, unless {@code hush.guide} is off); in the world only at night, and there they come to a ring where nothing stands: it is on the other side.
 */
public final class Trail {
    private static final int EVERY = 8, AHEAD = 26;
    /** How close they lead. */
    private static final double THERE = 34;

    private Trail() {}

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) return;
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Sanctum s = p.isSpectator() ? null : Lessons.called(p);
            if (s == null) continue;
            // (Asking puts it there, the first time. It isn't waited for.)
            HushPlaces.Place scene = HushPlaces.call(hush, s).getNow(null);
            BlockPos at = dev.rick.jjk.config.JJKConfig.get().sanctums.bearerFight ? dev.rick.jjk.bearer.Chamber.heart(hush) : scene == null ? null : scene.heart();
            if (at == null) continue;
            ServerLevel level = p.level();
            if (level == hush && !dev.rick.jjk.config.JJKConfig.get().hush.guide || level.dimension() == net.minecraft.world.level.Level.OVERWORLD && level.isDarkOutside()) show(level, p, at, level == hush);
        }
    }

    private static void show(ServerLevel level, ServerPlayer p, BlockPos at, boolean here) {
        Vec3 to = Vec3.atCenterOf(at).subtract(p.position()).multiply(1, 0, 1);
        double far = to.length();
        long beat = level.getGameTime() / EVERY;
        if (far < THERE) {
            if (here) return;
            // Nothing to be seen on this side but where it is.
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5 + beat * 0.07;
                flame(level, p, at.getX() + 0.5 + Math.cos(a) * 6, at.getZ() + 0.5 + Math.sin(a) * 6);
            }
            if (beat % 25 == 0) p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("It is here, on the other side."));
            return;
        }
        Vec3 dir = to.scale(1 / far), side = new Vec3(-dir.z, 0, dir.x);
        // They run on ahead, one after another, and not quite straight.
        for (int i = 0; i < 4; i++) {
            double d = 3 + (beat * 1.6 + i * AHEAD / 4.0) % AHEAD;
            if (d > far) continue;
            double sway = Math.sin(d * 0.35 + beat * 0.05) * 0.8;
            flame(level, p, p.getX() + dir.x * d + side.x * sway, p.getZ() + dir.z * d + side.z * sway);
        }
        // And now and then their bell.
        if (beat % 75 == 0) {
            Vec3 from = p.getEyePosition().add(dir.scale(14));
            p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModSounds.get("real_bell_rings")), SoundSource.AMBIENT, from.x, from.y, from.z, 0.5f, 0.7f, Util.getMillis()));
        }
    }

    private static boolean stands(ServerLevel level, BlockPos at) {
        var s = level.getBlockState(at);
        return !s.getFluidState().isEmpty() || !s.getCollisionShape(level, at).isEmpty();
    }

    /** One, on the ground there. */
    private static void flame(ServerLevel level, ServerPlayer p, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!level.hasChunk(bx >> 4, bz >> 4)) return;
        // The ground nearest their own height, not the top of the cliff they stand under.
        double y = Double.NaN;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int feet = p.getBlockY();
        for (int i = 0; i < 24 && Double.isNaN(y); i++) {
            int up = (i & 1) == 0 ? -i / 2 : i / 2 + 1;
            if (stands(level, at.set(bx, feet + up - 1, bz)) && !stands(level, at.set(bx, feet + up, bz))) y = feet + up;
        }
        if (Double.isNaN(y)) y = Math.min(p.getY(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz));
        dev.rick.jjk.core.fx.Fx.puff(level, p, ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.35, z, 3, 0.06, 0.1);
        dev.rick.jjk.core.fx.Fx.puff(level, p, ParticleTypes.SOUL, x, y + 0.2, z, 1, 0.1, 0.05);
    }
}
