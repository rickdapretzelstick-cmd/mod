package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * "The Fever" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is in the open floor of a
 * container yard; stacks on either side, the quay's edge at +z 21, a sunk slipway below it and deep water beside that (+x).
 */
public final class TheFever {
    /** Off the crane; down; the first blow; it lands in the wall. */
    public static final int DROPS = 62, LANDS = 76, STRIKES = 100, WALL = 118;
    /** Hands together; three of a kind; he comes back; blow after blow; enough of that; one back. */
    public static final int SIGN = 140, JACKPOT = 168, BACK = 184, BLOWS = 200, SMILES = 250, COUNTER = 276;
    /** The kick is caught; the elbow; through the lane; a door; a bolt; and where that comes out again. */
    public static final int CAUGHT = 316, ELBOW = 336, LANE = 352, DOOR = 396, BOLT = 424, HEALS = 450, NOSE = 470;
    /** All of it in one place; the arm goes; he comes in after it; it grows; and there it is. */
    public static final int GATHERS = 480, TORN = 516, RUSH = 540, GROWS = 556, LEFT = 598;
    /** The song stops; what was left in him; knees; once more. */
    public static final int STOPS = 644, SNAPS = 680, KNEES = 698, AGAIN = 752, EXPANDS = 776, FIRST = 800, SECOND = 812, ALIGNS = 850;
    /** Into him; off the quay; in the water; it doesn't take. */
    public static final int RUNS = 876, LEAPS = 890, SPLASH = 906, SHORTED = 918;
    /** Hands in the water; it's in the throat; under; and up. */
    public static final int GAS = 946, CHOKES = 972, UNDER = 998, UP = 1034, HITS = 1046;
    /** The arm; the vow; the blast; nothing; somebody; a head on one side; one more. */
    public static final int GRIPS = 1062, VOW = 1074, BLAST = 1092, QUIET = 1118, OUT = 1140, STOPSHORT = 1166, LAST = 1190, END = 1200;

    /** Blow after blow of his, from BLOWS on: the tick; and whether it is got out of the way of (0), stopped (1) or let in (2). (The clips are made from the same list: tools/gen_sanctum_anims.py.) */
    public static final int[][] FLURRY = {{2, 0}, {6, 0}, {10, 1}, {14, 1}, {18, 0}, {22, 2}, {26, 0}, {29, 1}, {32, 2}, {35, 0}, {38, 1}, {41, 0}, {44, 2}};

    private static final Track HERO = new Track().mark(0, -2.9, 17, 6, -90).mark(DROPS, -2.9, 17, 6, -90).mark(LANDS, -2.2, 0, 6, -90).mark(STRIKES - 5, -2.2, 0, 6, -90).mark(STRIKES, -0.9, 0, 6, -90)
            .mark(SMILES + 10, -0.9, 0, 6, -90).mark(COUNTER - 6, -0.9, 0, 6, 180).mark(COUNTER + 24, -0.9, 0, 6, 180).mark(CAUGHT - 6, -0.9, 0, -3.4, 180).mark(ELBOW, -0.9, 0, -3.4, 180).mark(ELBOW + 6, -0.9, 0, -2.0, 180)
            .mark(LANE, -0.9, 0, -2.0, 180).mark(LANE, 6.4, 0, -13.5, 0).mark(DOOR - 10, 6.4, 0, -6.6, 0).mark(BOLT - 8, 6.4, 0, -6.6, 0).mark(GATHERS, 6.4, 0, -6.6, 0)
            .mark(GATHERS, -0.9, 0, -4, 0).mark(TORN, -0.9, 0, -4, 0).mark(TORN + 6, -0.9, 0, -5.4, 0).mark(LEFT - 6, -0.9, 0, -5.4, 0).mark(LEFT, -0.9, 0, -4.4, 0).mark(LEFT + 34, -0.9, 0, -4.4, 0)
            .mark(STOPS, -0.9, 0, -4.4, 0).mark(RUNS - 8, -0.9, 0, -4.4, 0).mark(RUNS, -0.9, 0, 2.6, 0).mark(LEAPS, -0.7, 0, 18.4, 0).mark(SPLASH, -0.4, -3, 25.4, 0).mark(CHOKES + 4, -0.4, -3, 25.4, 0)
            .mark(UNDER, 6.6, -3, 25.4, 0).mark(UNDER + 22, 8, -7.4, 25.6, 0).mark(UP, 8, -6.6, 25.6, 90).mark(HITS, 1.2, -2.6, 26.6, 90).mark(HITS + 3, 1.2, -3, 26.6, 90).mark(GRIPS - 5, 1.2, -3, 26.6, 90)
            .mark(GRIPS, 0.2, -3, 26.6, 90).mark(QUIET, 0.2, -3, 26.6, 90).mark(QUIET, -0.9, -3, 30.8, 180).mark(OUT, -0.9, -3, 30.8, 180).mark(STOPSHORT, -0.9, -3, 25.0, 180).mark(LAST - 5, -0.9, -3, 25.0, 180)
            .mark(LAST, -0.9, -3, 23.9, 180).mark(END, -0.9, -3, 23.9, 180);
    private static final Track FOE = new Track().mark(0, 6.4, 0, 6, 90).mark(44, 0.4, 0, 6, 90).mark(STRIKES, 0.4, 0, 6, 90).mark(WALL, 20.2, 0, 6, 90).mark(BACK + 7, 20.2, 0, 6, 90).mark(BLOWS - 2, 0.35, 0, 6, 90)
            .mark(SMILES, 0.35, 0, 6, 90).mark(SMILES + 6, 1.6, 0, 6, 90).mark(SMILES + 14, 1.6, 0, 6, 90).mark(SMILES + 18, -0.9, 0, 4.7, 0).mark(COUNTER, -0.9, 0, 4.7, 0).mark(COUNTER + 18, -0.9, 0, -9.4, 0)
            .mark(CAUGHT - 10, -0.9, 0, -9.4, 0).mark(CAUGHT - 4, -0.9, 0, -5.0, 0).mark(ELBOW - 5, -0.9, 0, -5.0, 0).mark(ELBOW, -0.9, 0, -4.5, 0).mark(LANE, -0.9, 0, -4.5, 0)
            .mark(LANE, 6.4, 0, -12.1, 180).mark(DOOR - 10, 6.4, 0, -4.9, 180).mark(BOLT - 12, 6.4, 0, -4.9, 180).mark(BOLT - 4, 6.4, 0, -2.6, 180).mark(GATHERS, 6.4, 0, -2.6, 180)
            .mark(GATHERS, -0.9, 0, 9, 180).mark(RUSH + 7, -0.9, 0, 9, 180).mark(RUSH + 12, -0.9, 0, -3.6, 180).mark(LEFT - 4, -0.9, 0, -3.8, 180).mark(LEFT, -0.9, 0, -3.1, 180).mark(LEFT + 16, -0.6, 0, 15, 180)
            .mark(700, -0.6, 0, 15, 180).mark(AGAIN - 4, -0.9, 0, 4, 180).mark(RUNS, -0.9, 0, 4, 180).mark(LEAPS, -0.7, 0, 19.7, 180).mark(SPLASH, -0.4, -3, 27.0, 180).mark(HITS, -0.4, -3, 27.0, 180)
            .mark(HITS + 6, -1.3, -3, 26.6, -90).mark(QUIET, -1.3, -3, 26.6, -90).mark(QUIET, -0.9, -3, 22.6, 0).mark(END, -0.9, -3, 22.6, 0);

    /** Up, over and down between two instants, {@code h} high at the most. */
    private static double arc(float t, float from, float to, double h) {
        double k = (t - from) / (to - from);
        return k <= 0 || k >= 1 ? 0 : 4 * h * k * (1 - k);
    }

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "fvr_perch"), new Cue(DROPS - 6, "fvr_drop"), new Cue(LANDS - 1, "fvr_land"), new Cue(STRIKES - 9, "fvr_first"), new Cue(WALL + 8, "fvr_easy"),
                new Cue(SIGN, "fvr_sign"), new Cue(JACKPOT, "fvr_win"), new Cue(BLOWS, "fvr_takes"), new Cue(SMILES, "fvr_roll"), new Cue(COUNTER - 9, "fvr_counter"),
                new Cue(COUNTER + 24, "fvr_swagger"), new Cue(CAUGHT - 9, "fvr_kick"), new Cue(ELBOW - 1, "fvr_elbowed"), new Cue(LANE, "fvr_trade"), new Cue(DOOR - 10, "fvr_door"), new Cue(BOLT - 1, "fvr_fried"), new Cue(NOSE - 10, "fvr_nose"),
                new Cue(GATHERS, "fvr_ready"), new Cue(TORN, "fvr_torn"), new Cue(GROWS, "fvr_grown"), new Cue(LEFT + 18, "fvr_admire"),
                new Cue(STOPS, "fvr_listen"), new Cue(SNAPS, "fvr_burst"), new Cue(AGAIN - 8, "fvr_again"), new Cue(ALIGNS, "fvr_whole"), new Cue(RUNS - 9, "fvr_first"), new Cue(RUNS + 3, "fvr_drive"), new Cue(SPLASH, "fvr_wade"),
                new Cue(SHORTED - 1, "fvr_shrug"), new Cue(CHOKES, "fvr_choke"), new Cue(UNDER, "fvr_sink"), new Cue(UP, "fvr_up"), new Cue(GRIPS - 7, "fvr_held"), new Cue(BLAST, "fvr_blown"),
                new Cue(QUIET, "fvr_out"), new Cue(STOPSHORT, "fvr_last"));

        @Override
        public Vec3 hero(float t) {
            Vec3 p = HERO.at(t);
            // (Falling is slow first and fast after.)
            if (t > DROPS && t < LANDS) return new Vec3(p.x, 17 * (1 - Math.pow((t - DROPS) / (LANDS - DROPS), 2)), p.z);
            return p.add(0, arc(t, LEAPS, SPLASH, 1.4) + arc(t, UP, HITS, 3.2), 0);
        }

        @Override
        public float yaw(float t) {
            return HERO.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** Out on the open floor. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 5 && p.x > -8 && p.x < 8 && p.z > -14 && p.z < 20;
        }

        @Override
        public int[] heart() {
            return new int[] {24, 12, 26};
        }
    };

    /** What the other one does: a clip each. */
    public static final List<Script.Cue> FOES = foes();

    private static List<Script.Cue> foes() {
        List<Script.Cue> out = new ArrayList<>();
        Object[][] all = {{0, "ksh_walk"}, {42, "ksh_raise"}, {LANDS + 1, "ksh_turn"}, {STRIKES, "ksh_flung"}, {WALL, "ksh_wall"}, {BACK + 4, "ksh_run"}, {BLOWS - 2, "ksh_flurry"}, {SMILES, "ksh_wary"}, {COUNTER, "ksh_flung"}, {COUNTER + 17, "ksh_slid"},
                {CAUGHT - 10, "ksh_catch"}, {LANE, "ksh_trade"}, {DOOR - 11, "ksh_door"}, {BOLT - 12, "ksh_palm"}, {GATHERS, "ksh_gather"}, {RUSH + 5, "ksh_run"}, {RUSH + 12, "ksh_hook"}, {LEFT, "ksh_flung"}, {LEFT + 16, "ksh_wall"},
                {STOPS + 4, "ksh_rise"}, {SNAPS - 14, "ksh_snap"}, {700, "ksh_walk"}, {AGAIN - 4, "ksh_look"}, {EXPANDS - 2, "ksh_shield"}, {RUNS, "ksh_carried"}, {SPLASH, "ksh_wade"}, {SHORTED - 8, "ksh_jab"},
                {GAS - 8, "ksh_plunge"}, {HITS, "ksh_struck"}, {GRIPS - 4, "ksh_grip"}, {QUIET, "ksh_kneel"}};
        for (Object[] c : all) out.add(new Script.Cue((int) c[0], (String) c[1]));
        return List.copyOf(out);
    }

    private TheFever() {}

    public static Vec3 foe(float t) {
        return FOE.at(t).add(0, arc(t, STRIKES, WALL, 0.7) + arc(t, COUNTER, COUNTER + 18, 1.6) + arc(t, LEFT, LEFT + 16, 1.1) + arc(t, LEAPS, SPLASH, 1.2), 0);
    }

    public static float foeYaw(float t) {
        return FOE.yaw(t);
    }
}
