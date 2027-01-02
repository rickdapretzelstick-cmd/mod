package dev.rick.jjk.bearer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The weight of a curse's blow ({@link Flung}), for the other curses: the stop, the flight, and the hole where they come down. */
public final class Blows {
    private Blows() {}

    /** The picture stops for them. {@code weight}: 0.5 a flick, 1 a fist, 2 all there is. */
    public static void frame(LivingEntity who, float weight) {
        Flung.frame(who, weight);
    }

    /** They have just been struck, and are going that way. */
    public static void off(ServerLevel level, LivingEntity by, LivingEntity who, Vec3 way, float weight) {
        Flung.off(level, by, who, way, weight);
    }

    /** Something came down there. */
    public static void ground(ServerLevel level, LivingEntity e, Vec3 at, Vec3 way, float weight) {
        Flung.ground(level, e, at, way, weight);
    }

    /** Something went into that, going {@code way}. */
    public static void wall(ServerLevel level, LivingEntity e, Vec3 at, Vec3 way, float weight) {
        Flung.wall(level, e, at, way, weight);
    }
}
