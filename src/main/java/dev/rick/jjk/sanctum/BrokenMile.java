package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "Lamps for the Bend" (docs/SANCTUMS_PROMPT.md), as numbers both sides read. The place's own terms: the road runs along x with
 * its middle at z 4.5, and from x 8 on bends away toward +z; the kerb with the lanterns is at z 0, one comes in from -z.
 */
public final class BrokenMile {
    /** Its scenes: the ring; the last lantern; the bend; the light; nothing; the ring rolls; to it; what waits; its hand; all the lanterns; two shadows. */
    public static final int GIVE = 96, RUN = 205, BEND = 252, CROSS = 276, GLARE = 300, HIT = 345, ROLL = 420, KNEEL = 580, FOUND = 716, WAITS = 760,
            OPEN = 880, TAKEN = 960, SHADOWS = 1066, END = 1200;
    /** Where the ring comes to rest, where they kneel, and the van once it has stopped. */
    public static final Vec3 RING = new Vec3(-5.95, 0, 3.1), KNEES = new Vec3(-5.1, 0, 3.1), WRECK = new Vec3(-13.6, 0, 2.2);
    public static final float WRECK_TURN = 10;

    private static final double PATH = -1.3;

    private static final Track HERO = new Track()
            .mark(0, -11.6, PATH, -90).mark(26, -9.35, PATH, 0).mark(52, -9.35, PATH, -90).mark(78, -6.3, PATH, -90)
            .mark(RUN, -6.3, PATH, -25).mark(CROSS, -6.3, PATH, -50).mark(CROSS + 12, -6.3, PATH, -20).mark(CROSS + 24, -5.3, 0.8, -20).mark(ROLL, -5.3, 0.8, -20)
            .mark(ROLL, -2.4, -0.8, 40).mark(KNEEL, -2.4, -0.8, 40).mark(KNEEL + 16, KNEES.x, KNEES.z, 90)
            .mark(SHADOWS, KNEES.x, KNEES.z, 0).mark(END, KNEES.x, KNEES.z, 0);

    private static final Track HER = new Track()
            .mark(0, -6.2, PATH, -90).mark(26, -3.4, PATH, 0).mark(54, -3.4, PATH, 90).mark(74, -4.95, PATH, 90)
            .mark(RUN, -4.95, PATH, -15).mark(RUN + 34, -3.2, 7.7, 0).mark(CROSS, -3.2, 7.7, 180).mark(CROSS + 18, -3.8, 5.1, -90).mark(HIT, -3.8, 5.1, -90)
            .mark(HIT, 0, -40, 0, 0);

    /** Rika: up out of the road behind them, and down into it again. */
    private static final Track RIKA = new Track()
            .mark(0, 0, -40, 0, 0).mark(WAITS + 14, 0, -40, 0, 0).mark(WAITS + 14, -3.8, -3.6, 3.9, 90).mark(WAITS + 92, -3.8, 0, 3.9, 90)
            .mark(SHADOWS - 34, -3.8, 0, 3.9, 90).mark(SHADOWS, -3.8, -3.6, 3.9, 90).mark(SHADOWS, 0, -40, 0, 0);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "line_stroll"), new Cue(26, "mile_light"), new Cue(52, "line_stroll"), new Cue(78, "line_wait"),
                new Cue(GIVE, "mile_give"), new Cue(RUN, "mile_watch"), new Cue(CROSS + 6, "mile_shout"), new Cue(ROLL, "mile_still"),
                new Cue(KNEEL, "mile_run"), new Cue(KNEEL + 16, "mile_kneel"), new Cue(WAITS, "mile_hold"), new Cue(OPEN, "mile_reach"),
                new Cue(TAKEN, "mile_taken"), new Cue(SHADOWS, "mile_rise"));

        @Override
        public Vec3 hero(float t) {
            return HERO.at(t);
        }

        @Override
        public float yaw(float t) {
            return HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** Out by the lanterns, or on the road. */
        @Override
        public boolean inside(Vec3 p) {
            return p.x > -11 && p.x < 12 && p.z > -3 && p.z < 8.5 && p.y > -0.6 && p.y < 4;
        }

        @Override
        public int[] heart() {
            return new int[] {27, 5, 14};
        }
    };

    private BrokenMile() {}

    public static Vec3 her(float t) {
        return HER.at(t);
    }

    public static float herYaw(float t) {
        return HER.yaw(t);
    }

    public static Vec3 rika(float t) {
        return RIKA.at(t);
    }

    public static float rikaYaw(float t) {
        return RIKA.yaw(t);
    }

    /** The middle of the road at {@code x}. (tools/gen_sanctums.py has the same.) */
    public static double road(double x) {
        return x <= 8 ? 4.5 : 4.5 + (x - 8) * (x - 8) / 22;
    }

    /** Where the van is, or null while there is none to be seen. */
    public static Vec3 van(float t) {
        if (t >= ROLL) return WRECK;
        if (t < BEND || t >= GLARE + 18) return null;
        double x = 27 - 0.375 * (t - BEND);
        return new Vec3(x, 0, road(x));
    }

    /** Which way its nose points: degrees from +x toward +z. */
    public static float vanTurn(float t) {
        if (t >= ROLL) return WRECK_TURN;
        double x = 27 - 0.375 * (t - BEND);
        return (float) Math.toDegrees(Math.atan2(road(x - 0.5) - road(x + 0.5), -1));
    }

    /** The ring, on its edge, until it falls over. */
    public static Vec3 ring(float t) {
        double in = Mth.clamp((t - ROLL - 8) / 74, 0, 1), e = 1 - (1 - in) * (1 - in);
        Vec3 way = new Vec3(-11.2, 0, 6.6).lerp(RING.add(0.75, 0, 0), e);
        if (in < 1) return way;
        // Round and round, tighter each time.
        double u = Mth.clamp((t - ROLL - 82) / 58, 0, 1), r = 0.75 * (1 - u) * (1 - u * 0.3), a = 13 * Math.pow(u, 0.8);
        return RING.add(r * Math.cos(a), 0, r * Math.sin(a));
    }

    /** How far over it lies (1: flat). */
    public static float flat(float t) {
        return (float) Math.pow(Mth.clamp((t - ROLL - 100) / 46, 0, 1), 2.2);
    }
}
