package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Last Course" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the shore and the pier are on
 * -z, the diner stands round the heart, and on +z is its terrace, one table on it, and then nothing but the sea.
 */
public final class LastCourse {
    /** Up to the door; in; the first tube goes; the last one inside; turned round; at the door again; the last plank; run; out of the other door. */
    public static final int DOOR = 188, INSIDE = 222, FIRST = 234, ROUND = 332, BACK = 342, SILL = 396, PLANK = 458, RUN = 474, OUT = 526;
    /** The barber's chair: it comes; it has them; it has stopped; down comes the dryer; it has too much; what that does to somebody's hair; and out. */
    public static final int CHAIR = 240, SCOOP = 258, STILL = 282, DRYER = 276, ZAP = 286, POMF = 306, THROW = 326;
    /** Where it stops. */
    public static final double CHAIR_Z = -0.6;
    /** Feet, one and the other; a look at a hand; it is raised; not a sound; everything; seen from a long way off; white; and clear. */
    public static final int LEFT = 604, RIGHT = 616, HAND = 646, RAISE = 694, HUSH = 742, SHOT = 784, FAR = 824, WHITE = 890, CLEAR = 932;
    /** The last sign; to the table; a hand on the lid; it has turned; it is off; the comb; through their hair; done. */
    public static final int LAST = 1006, TABLE = 1018, SIT = 1052, TOUCH = 1066, TURNED = 1082, OFF = 1092, HELD = 1102, COMB = 1128, END = 1200;
    /** The wave begins to stand up, and stands. */
    public static final int RISE = 420, STANDS = 700;
    /** The table, the jar on it (the middle of its foot), and which way everything they had went. */
    public static final Vec3 SET = new Vec3(2, 0, 13), JAR = new Vec3(2, 0.86, 12.98), AIM = new Vec3(0, Math.sin(Math.toRadians(17)), Math.cos(Math.toRadians(17)));
    public static final double AT_TABLE = 12.27;

    private static final Track HERO = new Track().mark(0, 0, -16.4, 0).mark(DOOR, 0, -7.9, 0).mark(INSIDE, 0, -5.4, 0).mark(FIRST, 0, -5.0, 0).mark(SCOOP, 0, -4.5, 0)
            .mark(STILL, 0, CHAIR_Z, 0).mark(THROW, 0, CHAIR_Z, 0).mark(ROUND, 0, 0.25, 0).mark(ROUND, 0, 0.25, 180).mark(BACK, 0, 0.25, 180).mark(SILL, 0, -6.15, 180).mark(PLANK, 0, -6.15, 180).mark(PLANK + 9, 0, -5.3, 180)
            .mark(RUN, 0, -5.3, 0).mark(OUT, 0, 8.0, 0).mark(LEFT, 0, 14.2, 0).mark(TABLE, 0, 14.2, 0).mark(TABLE, 0, 14.2, -158).mark(TABLE + 18, 0.72, 12.45, -158)
            .mark(TABLE + 18, 0.72, 12.45, -102).mark(SIT, 2, AT_TABLE, -102).mark(SIT, 2, AT_TABLE, 0).mark(END, 2, AT_TABLE, 0);

    /** Twice round, and it stops the way it started. */
    public static float spin(float t) {
        float k = Math.clamp((t - SCOOP) / (STILL - SCOOP), 0, 1);
        return 720 * (1 - (1 - k) * (1 - k));
    }

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "course_walk"), new Cue(84, "course_shade"), new Cue(170, "course_walk"), new Cue(INSIDE, "course_look"), new Cue(FIRST, "course_flinch"),
                new Cue(SCOOP, "course_seat"), new Cue(THROW, "course_round"), new Cue(BACK, "course_hurry"), new Cue(SILL, "course_sill"), new Cue(PLANK, "course_start"),
                new Cue(RUN, "course_run"), new Cue(OUT, "course_wind"), new Cue(LEFT - 6, "course_plant"), new Cue(SHOT - 2, "course_shot"), new Cue(CLEAR - 30, "course_spent"),
                new Cue(TABLE, "course_walk"), new Cue(SIT, "course_open"), new Cue(COMB, "course_comb"));

        @Override
        public Vec3 hero(float t) {
            return HERO.at(t);
        }

        @Override
        public float yaw(float t) {
            return t >= SCOOP && t < STILL ? spin(t) : HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** Well along the pier, in the diner, or out on its terrace. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 4 && (Math.abs(p.x) < 2.6 && p.z > -17 && p.z < -7 || Math.abs(p.x) < 7 && p.z >= -7 && p.z < 7 || Math.abs(p.x) < 5.4 && p.z >= 7 && p.z < 15.6);
        }

        @Override
        public int[] heart() {
            return new int[] {27, 9, 25};
        }
    };

    private LastCourse() {}
}
