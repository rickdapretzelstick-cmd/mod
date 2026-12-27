package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Evening Line" (docs/SANCTUMS_PROMPT.md), as numbers both sides read: where everybody is and where the train is at any
 * tick of the minute. The place's own terms: feet on the platform are at y 0, the track runs along x at z 3..8, one comes in
 * from -z. A yaw of 0 looks across the track, 90 toward -x.
 */
public final class EveningLine {
    /** Its scenes: boarding; on the train; the courage; next morning; days pass (three); rain; the hand; away; the walk back; the numbers; all of them. */
    public static final int RIDE = 100, COURAGE = 236, MORNING = 340, DAYS = 440, RAIN = 560, HAND = 748, AWAY = 862, NIGHT = 940, TICKET = 1000,
            NUMBERS = 1040, WIN = 1118, END = 1200;
    /** The middles of the train's two doors, and of the bench. */
    public static final double DOOR = -3.5, DOOR2 = 3.4, BENCH = -4.9;
    /** Where the ticket lies. */
    public static final Vec3 FOUND = new Vec3(6.9, 0, -2.6);

    /** Where hips go on the carriage's bench and the platform's. */
    private static final double SEAT = 7.78, SAT = -3.72, WALK = 0.3;

    private static final Track HERO = new Track()
            .mark(0, -6.6, WALK, -90).mark(50, DOOR, WALK, 0).mark(RIDE, DOOR, 3.7, 0)
            .mark(RIDE, -2.2, 5.65, -90).mark(COURAGE, -2.2, 5.65, -90).mark(COURAGE + 30, 0.2, 5.65, -90).mark(MORNING, 0.2, 5.65, -90)
            .mark(MORNING, -4.2, WALK, -90).mark(DAYS, -4.2, WALK, -90)
            .mark(DAYS, -5.5, WALK, -90).mark(DAYS + 40, -5.5, WALK, -90)
            .mark(DAYS + 40, -0.85, WALK, -90).mark(DAYS + 80, -0.85, WALK, -90)
            .mark(DAYS + 80, -10.4, WALK, -90).mark(RAIN, -6.6, WALK, -90)
            .mark(RAIN, BENCH, SAT, 0).mark(HAND, BENCH, SAT, 0)
            .mark(HAND, -4.15, WALK, -90).mark(AWAY - 26, -4.15, WALK, 0).mark(AWAY - 18, -4.0, 1.4, 0).mark(AWAY, -4.0, 3.9, 0)
            .mark(AWAY, -1.74, 3.7, 180).mark(NIGHT, -1.74, 3.7, 180)
            .mark(NIGHT, 0.9, -2.0, -90).mark(TICKET - 8, FOUND.x - 0.75, -2.35, -75).mark(WIN + 30, FOUND.x - 0.75, -2.35, -75)
            // (Off the ground, and out from behind the post.)
            .mark(WIN + 40, 7.9, -1.9, -15).mark(END, 7.9, -1.9, -15);

    private static final Track HER = new Track()
            .mark(0, 3.62, SEAT, 90).mark(COURAGE + 38, 3.62, SEAT, 90)
            .mark(COURAGE + 46, 2.95, 7.1, 150).mark(COURAGE + 54, 3.4, 4.6, 180).mark(COURAGE + 68, 3.4, 1.0, 180).mark(MORNING, 16, WALK, -90)
            .mark(MORNING, 0.9, WALK, 0).mark(MORNING + 46, 0.9, WALK, 80).mark(DAYS, 0.9, WALK, 80)
            .mark(DAYS, 2.5, WALK, 90).mark(DAYS + 40, 2.5, WALK, 90)
            .mark(DAYS + 40, 0.85, WALK, 90).mark(DAYS + 80, 0.85, WALK, 90)
            .mark(DAYS + 80, -4.6, WALK, 90).mark(RAIN, -4.6, WALK, 90)
            .mark(RAIN, BENCH + 1.05, SAT, 0).mark(HAND, BENCH + 1.05, SAT, 0)
            .mark(HAND, -2.95, WALK, 90).mark(AWAY - 26, -2.95, WALK, 0).mark(AWAY - 18, -3.05, 1.4, 0).mark(AWAY, -3.05, 3.9, 0)
            .mark(AWAY, -0.86, 3.7, 180).mark(NIGHT, -0.86, 3.7, 180)
            .mark(NIGHT, 0, -40, 0, 0);

    /** How long after the first each gets up. */
    private static final int[] LATE = {0, 7, 15, 23, 31};

    /** Everybody else on their way somewhere, in the way for just long enough. */
    private static final Track[] CROWD = {
            passer(LATE[0], 6.5, 5.11, 1.7, 6.2, 3.2, 9), passer(LATE[1], 7.4, 6.35, 1.6, 4.9, 3.7, -6), passer(LATE[2], 8.4, 5.11, 5.4, 4.8, 3.3, 11),
            passer(LATE[3], -6.6, 5.69, 1.4, 5.6, 3.6, -9), passer(LATE[4], -7.7, 4.5, 5.8, 6.0, 3.5, 14)};

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "line_trudge"), new Cue(RIDE, "line_strap"), new Cue(COURAGE, "line_brave"),
            new Cue(COURAGE + 30, "line_lost"), new Cue(MORNING, "line_wait"), new Cue(MORNING + 62, "line_bow"),
            new Cue(DAYS, "line_wave"), new Cue(DAYS + 40, "line_talk"), new Cue(DAYS + 80, "line_stroll"),
            new Cue(RAIN, "line_sit"), new Cue(RAIN + 62, "line_sit_talk"), new Cue(RAIN + 128, "line_sit"),
            new Cue(HAND, "line_wait"), new Cue(HAND + 28, "line_offer"), new Cue(AWAY - 26, "line_lead"),
            new Cue(AWAY, "line_window"), new Cue(NIGHT, "line_stroll"), new Cue(TICKET - 8, "line_pick"),
            new Cue(NUMBERS, "line_check"), new Cue(WIN, "line_laugh"));

        @Override
        public Vec3 hero(float t) {
            return EveningLine.hero(t);
        }

        @Override
        public float yaw(float t) {
            return HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** Out on the platform. */
        @Override
        public boolean inside(Vec3 p) {
            return Math.abs(p.x) < 21 && p.z > -5 && p.z < 2.4 && p.y > -0.6 && p.y < 4;
        }

        @Override
        public int[] heart() {
            return new int[] {27, 5, 17};
        }
    };

    private EveningLine() {}

    private static Track passer(int late, double from, double side, double x, double z, double door, double to) {
        int t = COURAGE + 40 + late;
        // (Riding along quietly until then, further down the car.)
        return new Track().mark(0, x + 1, -40, 0, 0).mark(RIDE, x + 1, -40, 0, 0).mark(RIDE, from, side, from > 0 ? 90 : -90)
                .mark(COURAGE, from, side, from > 0 ? 90 : -90).mark(COURAGE, x, z, to > 0 ? -90 : 90)
                .mark(t, x, z, 180).mark(t + 9, door, 4.2, 180).mark(t + 22, door, 0.2, to > 0 ? -90 : 90)
                .mark(t + 58, to, 0.2 + late * 0.03, to > 0 ? -90 : 90).mark(MORNING, to, 0.6, 0).mark(MORNING, 0, -40, 0, 0);
    }

    public static int crowd() {
        return CROWD.length;
    }

    public static int late(int i) {
        return LATE[i];
    }

    public static Vec3 passer(int i, float t) {
        return CROWD[i].at(t);
    }

    public static float passerYaw(int i, float t) {
        return CROWD[i].yaw(t);
    }

    public static Vec3 hero(float t) {
        Vec3 at = HERO.at(t);
        return t >= AWAY && t < NIGHT ? at.add(train(t), 0, 0) : at;
    }

    public static Vec3 her(float t) {
        Vec3 at = HER.at(t);
        return t >= AWAY && t < NIGHT ? at.add(train(t), 0, 0) : at;
    }

    public static float herYaw(float t) {
        return HER.yaw(t);
    }

    /** How far along the line the carriage's middle is (0: at the platform), or NaN while there is none. */
    public static double train(float t) {
        if (t < MORNING) return 0;
        if (t < HAND - 30) return Double.NaN;
        if (t < HAND + 34) {
            double k = 1 - (t - (HAND - 30)) / 64;
            return -48 * k * k;
        }
        if (t < AWAY + 8) return 0;
        if (t < NIGHT) return 0.0088 * (t - AWAY - 8) * (t - AWAY - 8);
        return Double.NaN;
    }

    /** How open its doors stand, 0 to 1. */
    public static float doors(float t) {
        if (t < RIDE) return 1;
        if (t < COURAGE) return 0;
        if (t < MORNING) return Mth.clamp((t - COURAGE - 26) / 10, 0, 1);
        return Mth.clamp((t - HAND - 38) / 10, 0, 1) * (1 - Mth.clamp((t - AWAY + 2) / 9, 0, 1));
    }

    /** Whether the train is between stations: what is outside goes by. */
    public static float speed(float t) {
        return t < RIDE || t >= MORNING ? 0 : 1 - Mth.clamp((t - COURAGE - 4) / 20, 0, 1);
    }
}
