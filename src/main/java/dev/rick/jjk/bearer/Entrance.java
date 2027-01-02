package dev.rick.jjk.bearer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How the curses that have one make their entrance, the first time anybody sees them ({@link Bout}, {@code disaster/Act.ARRIVE}; filmed by {@code client/camera/Entrances}).
 * It was there all along, its back to them. It hears them; looks over its shoulder; turns round; comes a few steps nearer, in no hurry at all; stops, and has a
 * look at them; shows them what it is; and then they have their own eyes back. (Ticks.)
 */
public final class Entrance {
    public static final int HEARS = 34, TURNS = 60, WALKS = 74, STANDS = 106, SHOWS = 122, LEAVES = 164, OVER = 180;
    /** How fast it comes (blocks a tick), and how far that is in all. */
    public static final double PACE = 0.085, COMES = PACE * (STANDS - WALKS);

    private Entrance() {}

    /** Which way it looks, {@code t} ticks in, having looked {@code was} way until now: {@code to} is at them. */
    public static float yaw(int t, float was, float to) {
        return t < TURNS ? was : Mth.approachDegrees(was, to, 11);
    }

    /** With its back to somebody in that direction: not quite, so that it can see them over its shoulder. */
    public static float away(float to) {
        return Mth.wrapDegrees(to + 142);
    }

    public static boolean walks(int t) {
        return t >= WALKS && t < STANDS;
    }

    public static float yawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }
}
