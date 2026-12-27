package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Simple Swordswoman" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: one comes in through the
 * gate on -z; the yard with its dummies is round the heart; the dojo is on +z, and before it a log hangs on a frame.
 */
public final class StillYard {
    /** The five cuts; out of breath; back, and the sword away; down; the circle; what comes at them; it is cut; home; the circle goes; up again; the last one. */
    public static final int[] CUTS = {212, 234, 258, 290, 328};
    public static final int SPENT = 362, BACK = 462, SINK = 550, RING = 580, LAUNCH = 707, MEET = 716, HOME = 744, FADE = 806, AGAIN = 868, LENS = 1140, STILL = 1144, END = 1200;
    /** Where the dummies are cut, and those nobody gets to. */
    public static final int[][] DUMMIES = {{0, 3}, {-2, 5}, {1, 6}, {-1, 8}, {1, 10}}, REST = {{-6, 9}, {6, 8}, {5, 2}};
    /** How far the circle goes, and where the log hangs. */
    public static final double CIRCLE = 2.5;
    public static final Vec3 LOG = new Vec3(0.3, 1.32, 12);

    private static final Track HERO = new Track().mark(0, 0, -0.6, 0).mark(203, 0, -0.6, 0).mark(209, 0.1, 1.25, 0)
            .mark(216, 0.1, 1.35, 0).mark(217, 0.1, 1.35, 31).mark(231, -1.05, 3.45, 31).mark(240, -1.05, 3.5, 31).mark(241, -1.05, 3.5, -52).mark(255, -0.4, 4.9, -52)
            .mark(265, -0.38, 4.92, -52).mark(266, -0.38, 4.92, 17).mark(287, -0.5, 6.4, 17).mark(298, -0.5, 6.45, 17).mark(299, -0.5, 6.45, -13).mark(325, 0.6, 8.3, -13)
            .mark(BACK, 0.6, 8.35, -13).mark(BACK + 3, 0.6, 8.35, 0).mark(BACK + 24, 0.3, 6.7, 0).mark(LENS - 2, 0.3, 6.7, 0).mark(LENS, 0.3, 7.0, 0).mark(END, 0.3, 7.0, 0);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "yard_ready"), new Cue(CUTS[0] - 6, "yard_cut_1"), new Cue(CUTS[1] - 5, "yard_cut_2"), new Cue(CUTS[2] - 6, "yard_cut_3"),
                new Cue(CUTS[3] - 8, "yard_cut_4"), new Cue(CUTS[4] - 11, "yard_cut_5"), new Cue(SPENT, "yard_spent"), new Cue(BACK, "yard_noto"), new Cue(SINK, "yard_sink"),
                new Cue(MEET - 6, "yard_draw"), new Cue(AGAIN, "yard_again"), new Cue(LENS - 14, "yard_last"));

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

        /** In the yard. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 4 && Math.abs(p.x) < 7.5 && p.z > -7 && p.z < 13;
        }

        @Override
        public int[] heart() {
            return new int[] {17, 6, 14};
        }
    };

    private StillYard() {}
}
