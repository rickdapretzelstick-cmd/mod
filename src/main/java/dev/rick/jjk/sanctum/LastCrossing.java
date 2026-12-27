package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Final Draw" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is the middle of the
 * crossing, the one they are up against comes down the avenue from +z, and the hall they remember is past its far end.
 */
public final class LastCrossing {
    /** The other one stops; they look at the sword; years ago; back; it is raised; everything stands still; it gathers; away, and down; the circle; off; it lands; it is let be seen; put back; it is looked at; let go of; on the ground. */
    public static final int THERE = 160, LOOK = 200, HALL = 244, BACK = 316, RAISE = 396, HUSHED = 440, GATHER = 476, SHEATHE = 640, RING = 716, GO = 796, MEET = 806,
            SEEN = 846, BROKEN = 930, FLUNG = 936, LANDS = 949, SIGHT = 984, LOOSE = 1088, FALLS = 1094, END = 1200;
    public static final Vec3 HALL_AT = new Vec3(0, 0, 44);
    /** Where the other one stops. */
    public static final double FAR = 9.4;

    private static final Track HERO = new Track().mark(0, 0, 0, 0).mark(HALL, 0, 0, 0).mark(HALL, 0, 44, 0).mark(BACK, 0, 44, 0).mark(BACK, 0, 0, 0)
            .mark(GO + 5, 0, 0, 0).mark(MEET, 0.05, FAR - 2.3, 0).mark(FLUNG, 0.05, FAR - 2.3, 0).mark(FLUNG + 6, 0, 0.6, 4.6, 0).mark(LANDS, 0, 0, 2.4, 0).mark(LANDS + 12, 0, 0, 1.6, 0).mark(END, 0, 0, 1.6, 0);
    private static final Track FOE = new Track().mark(0, 0, 21, 180).mark(THERE, 0, FAR, 180).mark(1010, 0, FAR, 180).mark(1022, 0, FAR, 360).mark(END, 0.4, FAR + 13, 360);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "cross_ready"), new Cue(LOOK, "cross_look"), new Cue(HALL, "cross_swing"), new Cue(HALL + 24, "cross_swing"), new Cue(HALL + 48, "cross_swing"),
                new Cue(BACK, "cross_grip"), new Cue(RAISE, "cross_raise"), new Cue(SHEATHE, "cross_noto"), new Cue(MEET - 10, "cross_go"), new Cue(FLUNG, "cross_flung"));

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

        /** On the avenue. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 4 && Math.abs(p.x) < 5.5 && p.z > -9 && p.z < 16;
        }

        @Override
        public int[] heart() {
            return new int[] {19, 5, 20};
        }
    };

    private LastCrossing() {}

    public static Vec3 foe(float t) {
        return FOE.at(t);
    }

    public static float foeYaw(float t) {
        return Mth.wrapDegrees(FOE.yaw(t));
    }
}
