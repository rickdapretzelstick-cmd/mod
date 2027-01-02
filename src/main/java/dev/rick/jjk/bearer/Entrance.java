package dev.rick.jjk.bearer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How the curses that have one make their entrance, the first time anybody sees them ({@link Bout}, {@code disaster/Act.ARRIVE}; filmed by {@code client/camera/Entrances}).
 * It was there all along, its back to them. It hears them; looks over its shoulder; is round, all at once; comes a few steps nearer, in no hurry at all; stops, and has a
 * look at them; shows them what it is; and then they have their own eyes back. (Ticks.)
 */
public final class Entrance {
    public static final int HEARS = 34, TURNS = 60, WALKS = 74, STANDS = 106, SHOWS = 122, LEAVES = 164, OVER = 180;
    /** From {@link #TURNS} on: it winds up for it, and then it is round before anybody has seen it turn. */
    public static final int WINDS = 5, WHIPS = 3, ROUND = TURNS + WINDS + WHIPS;
    /** How fast it comes (blocks a tick), and how far that is in all. */
    public static final double PACE = 0.085, COMES = PACE * (STANDS - WALKS);

    private Entrance() {}

    /** Which way it looks, {@code t} ticks in, having looked {@code was} way until now: {@code to} is at them. */
    public static float yaw(int t, float was, float to) {
        return t < TURNS ? was : to;
    }

    /** How much of its turn is behind it, as it is seen (0 to 1, a little less before and a little more after). */
    public static float turned(float t) {
        float a = t - TURNS;
        if (a <= 0) return 0;
        if (a < WINDS) return -0.07f * ease(a / WINDS);
        if (a < WINDS + WHIPS) return Mth.lerp(ease((a - WINDS) / WHIPS), -0.07f, 1.05f);
        return 1 + 0.05f * (1 - ease(Math.min(1, (a - WINDS - WHIPS) / 4)));
    }

    private static float ease(float k) {
        return k * k * (3 - 2 * k);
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
