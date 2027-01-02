package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The King Takes Over" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is in the middle of the
 * corridor, and the curse comes down it from +z. Behind where it started are two walls, and then the hall with its roof gone.
 */
public final class KingTakesOver {
    /** The fists go up; it rears; a hand is looked at; eyes shut; quiet; limp; the head comes up; marks; a head on one side; shoulders; hands; it has made up its mind; it is caught; it is pulled round; it is hit; two walls; it lies; on its feet again; a hand up; cut; apart; the camera; a finger. */
    public static final int FISTS = 118, REARS = 158, LOOK = 200, SHUT = 286, QUIET = 300, LIMP = 346, WAKES = 404, MARKS = 424, TILTS = 470, SHOULDERS = 506, HANDS = 560, LAUGH = 596,
            COMES = 650, CAUGHT = 678, PULLED = 718, HITS = 734, WALL_1 = 741, WALL_2 = 746, LIES = 755, STANDS = 826, RAISE = 926, CUT = 964, APART = 980, TURN = 1108, FINGER = 1150, END = 1230;
    /** Where the two walls across the corridor are. */
    public static final int NEAR = 20, NEXT = 27;

    /** Where it is, all at once, and when: three to be behind him; and, later, three more, and the last of those is as far as it gets. */
    public record Hop(int at, double x, double z) {}

    public static final List<Hop> HOPS = List.of(new Hop(CAUGHT - 16, 1.9, 5.2), new Hop(CAUGHT - 11, -1.8, 2.6), new Hop(CAUGHT - 6, 0.35, -1.3),
            new Hop(CUT - 21, 1.5, 27.5), new Hop(CUT - 14, -1.4, 22.6), new Hop(CUT - 7, 0, 18.4));

    private static final Track HERO = new Track().mark(0, 0, 0, 0).mark(HITS - 5, 0, 0, 0).mark(HITS, -0.5, 1.2, 0).mark(LIES + 45, -0.5, 1.2, 0)
            .mark(RAISE - 30, 0, 9.4, 0).mark(TURN, 0, 9.4, 0).mark(TURN + 20, 0, 9.4, 180).mark(END, 0, 9.4, 180);
    /** (It is never seen to go faster than a walk, but for when it is thrown.) */
    private static final Track CURSE = curse();

    private static Track curse() {
        Track t = new Track().mark(0, 0, 17.4, 180).mark(REARS, 0, 5.4, 180).mark(HANDS - 40, 0, 5.4, 180).mark(COMES, 0, 11.5, 180);
        double x = 0, z = 11.5;
        for (Hop h : HOPS) {
            if (h.at > PULLED && z < 30) {
                t.mark(PULLED, x, z, 0).mark(PULLED + 3, 1.5, 0, 180).mark(PULLED + 8, 0.1, 2.1, 180).mark(HITS, 0, 2.3, 180).mark(LIES, 0, 33, 180).mark(LIES + 5, 0, 34, 180);
                x = 0;
                z = 34;
            }
            t.mark(h.at - 0.001f, x, z, 180).mark(h.at, x = h.x, z = h.z, 180);
        }
        return t;
    }

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "king_hurt"), new Cue(FISTS, "king_fists"), new Cue(LOOK, "king_look"), new Cue(LIMP, "king_limp"), new Cue(WAKES, "king_wakes"), new Cue(SHOULDERS, "king_ease"),
                new Cue(CAUGHT - 4, "king_catch"), new Cue(HITS - 6, "king_punch"), new Cue(LIES + 45, "king_stroll"), new Cue(RAISE - 30, "king_stand"), new Cue(RAISE, "king_raise"), new Cue(TURN, "king_turn"));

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

    /** The curse. It goes through the air when it is hit, and a little when it is pulled, and not when it is anything else. */
    public static Vec3 curse(float t) {
        return CURSE.at(t).add(0, arc(t, HITS, LIES, 1.5) + arc(t, PULLED, PULLED + 8, 0.35), 0);
    }

    private static double arc(float t, float from, float to, double high) {
        double k = (t - from) / (to - from);
        return k <= 0 || k >= 1 ? 0 : high * 4 * k * (1 - k);
    }
}
