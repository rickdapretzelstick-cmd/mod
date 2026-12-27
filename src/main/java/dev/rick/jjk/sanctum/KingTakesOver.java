package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The King Takes Over" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is in the middle of the
 * corridor, and the curse comes down it from +z. Behind where it started are two walls, and then the hall with its roof gone.
 */
public final class KingTakesOver {
    /** The fists go up; it rears; a hand is looked at; eyes shut; quiet; limp; the head comes up; marks; a head on one side; shoulders; hands; it comes; it misses; it is hit; two walls; it lies; on its feet again; a hand up; cut; apart; the camera; a finger. */
    public static final int FISTS = 118, REARS = 158, LOOK = 200, SHUT = 286, QUIET = 300, LIMP = 346, WAKES = 404, MARKS = 424, TILTS = 470, SHOULDERS = 506, HANDS = 560, LAUGH = 596,
            COMES = 650, MISSES = 676, HITS = 704, WALL_1 = 711, WALL_2 = 716, LIES = 725, STANDS = 796, RAISE = 896, CUT = 934, APART = 950, TURN = 1078, FINGER = 1120, END = 1200;
    /** Where the two walls across the corridor are. */
    public static final int NEAR = 20, NEXT = 27;

    private static final Track HERO = new Track().mark(0, 0, 0, 0).mark(MISSES - 6, 0, 0, 0).mark(MISSES + 2, -1.75, 0.5, -20).mark(HITS - 5, -1.75, 0.5, -20).mark(HITS, -0.5, 1.2, 0).mark(LIES + 45, -0.5, 1.2, 0)
            .mark(RAISE - 30, 0, 9.4, 0).mark(TURN, 0, 9.4, 0).mark(TURN + 20, 0, 9.4, 180).mark(END, 0, 9.4, 180);
    private static final Track CURSE = new Track().mark(0, 0, 17.4, 180).mark(REARS, 0, 5.4, 180).mark(HANDS - 40, 0, 5.4, 180).mark(COMES, 0, 11.5, 180).mark(MISSES, 0, 3.6, 180).mark(HITS, 0, 3.8, 180)
            .mark(LIES, 0, 33, 180).mark(LIES + 5, 0, 34, 180).mark(RAISE + 4, 0, 34, 180).mark(CUT, 0, 19.4, 180).mark(APART, 0, 18.4, 180).mark(END, 0, 18.4, 180);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "king_hurt"), new Cue(FISTS, "king_fists"), new Cue(LOOK, "king_look"), new Cue(LIMP, "king_limp"), new Cue(WAKES, "king_wakes"), new Cue(SHOULDERS, "king_ease"),
                new Cue(MISSES - 8, "king_slip"), new Cue(HITS - 6, "king_punch"), new Cue(LIES + 45, "king_stroll"), new Cue(RAISE - 30, "king_stand"), new Cue(RAISE, "king_raise"), new Cue(TURN, "king_turn"));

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

        /** In the corridor. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -0.6 && p.y < 5 && Math.abs(p.x) < 3.4 && p.z > -13 && p.z < 18;
        }

        @Override
        public int[] heart() {
            return new int[] {12, 5, 17};
        }
    };

    private KingTakesOver() {}

    /** The curse. It goes through the air when it is hit, and not when it is anything else. */
    public static Vec3 curse(float t) {
        Vec3 p = CURSE.at(t);
        float k = (t - HITS) / (LIES - HITS);
        return k <= 0 || k >= 1 ? p : p.add(0, 1.5 * 4 * k * (1 - k), 0);
    }
}
