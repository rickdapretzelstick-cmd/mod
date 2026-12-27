package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "The Sweetest Satisfaction" (docs/SANCTUM_SCRIPTS.md), as numbers both sides read. The place's own terms: the heart is in the
 * middle of an avenue; the one with the pompadour is down it (-z), and the two of them up it (+z).
 */
public final class SweetestSatisfaction {
    /** It gathers in the hair; goes; meets her; bursts. */
    public static final int DRAWS = 206, FIRES = 236, SHIELD = 241, BURSTS = 292, ROARS = 350;
    /** They come; an edge on two arms; hers across; his again; both of hers down; it is funny. */
    public static final int CHARGE = 404, CLASH = 446, SWEEP = 486, SLASH = 505, SLAM = 537, LAUGH = 552;
    /** Off the ground; on it; one foot, the other; everything; hands round it; let go of; theirs meets it; it all gives; the dust; it clears; hips; seconds? */
    public static final int LEAP = 608, LANDS = 628, STAMP = 653, STAMP2 = 661, POWER = 702, SPHERE = 724, LOOSE = 804, MEETS = 811, BREAKS = 874, DUST = 930, CLEARS = 990, HIPS = 1050, SECONDS = 1094, LAST = 1188, END = 1200;

    /** Where he stands for the last of it. */
    public static final double BACK = -20;

    private static final Track MEETING = new Track().mark(MEETS, 0, -7, 0).mark(818, 0, -7.5, 0).mark(825, 0, -11.5, 0).mark(844, 0, -11, 0).mark(850, 0, -5, 0).mark(860, 0, -5.6, 0).mark(866, 0, -8.6, 0)
            .mark(BREAKS, 0, -8, 0);
    private static final Track ME = new Track().mark(0, 0, -8, 0).mark(FIRES, 0, -8, 0).mark(BURSTS, 0, -8.3, 0).mark(CLASH, 0, -8.3, 0).mark(470, 0, -8.9, 0).mark(524, 0, -8.9, 0)
            .mark(534, -2.6, -8.4, 0).mark(544, -2.6, -8.4, -16).mark(LEAP, -2.6, -8.4, -12).mark(LANDS, 0, BACK, 0).mark(LOOSE, 0, BACK, 0).mark(DUST, 0, BACK - 0.9, 0);
    private static final Track YUTA = new Track().mark(0, 0.4, 8.5, 180).mark(CHARGE, 0.4, 8.5, 180).mark(CLASH - 1, 0, -6.3, 180).mark(470, 0, -7.0, 180).mark(482, 0.2, -5.0, 180).mark(498, 0.2, -5.4, 180)
            .mark(SLASH, 0, -7.2, 180).mark(512, 0, -7.2, 180).mark(522, 0.2, -4.6, 180).mark(530, 0, -3.8, 180).mark(560, -0.9, 1, 172).mark(788, -0.9, 1, 180).mark(802, 0, 2, 180)
            .mark(MEETS, 0, 2, 180).mark(DUST - 5, 0, 3.4, 180);
    private static final Track RIKA = new Track().mark(0, -0.3, 11.2, 180).mark(230, -0.3, 11.2, 180).mark(235, -1.9, 8.4, 180).mark(SHIELD, 0.2, 5.4, 180).mark(CHARGE, 0.2, 5.4, 180)
            .mark(414, -3.6, 2, 180).mark(430, -5.4, -6, 180).mark(446, -4.2, -14.2, 180).mark(456, -0.6, -14.8, 60).mark(464, -0.2, -14.6, 0).mark(484, 0, -11.5, 0).mark(546, 0, -11.4, 0)
            .mark(558, 1.9, -6, 0).mark(574, 2.5, 4.2, 0).mark(576, 2.5, 4.2, 180).mark(788, 2.5, 4.2, 180).mark(803, 1.5, 4.4, 180).mark(MEETS, 1.5, 4.4, 180).mark(DUST - 5, 1.5, 5.8, 180).mark(DUST + 12, 1.5, 5.8, 180).mark(CLEARS - 6, 2.3, 4.6, 180);

    public static final Script SCRIPT = new Script() {
        private final List<Cue> cues = List.of(new Cue(0, "sws_meet"), new Cue(DRAWS, "sws_shot"), new Cue(CHARGE, "sws_two"), new Cue(LAUGH, "sws_laugh"), new Cue(606, "sws_leap"), new Cue(636, "sws_full"),
                new Cue(802, "sws_beam"), new Cue(DUST, "sws_after"));

        @Override
        public Vec3 hero(float t) {
            Vec3 p = ME.at(t);
            double k = (t - LEAP) / (LANDS - LEAP);
            return k <= 0 || k >= 1 ? p : p.add(0, 13.6 * k * (1 - k), 0);
        }

        @Override
        public float yaw(float t) {
            return ME.yaw(t);
        }

        @Override
        public List<Cue> cues() {
            return cues;
        }

        /** In the road, between the fronts. */
        @Override
        public boolean inside(Vec3 p) {
            return p.y > -1.6 && p.y < 4 && Math.abs(p.x) < 8 && p.z > -18 && p.z < 16;
        }

        @Override
        public int[] heart() {
            return new int[] {22, 4, 36};
        }
    };

    private SweetestSatisfaction() {}

    /** Where his and theirs are up against each other: up the street and down it, as one shoves and the other does. */
    public static Vec3 meeting(float t) {
        return MEETING.at(t).add(0, 1.55, 0);
    }

    public static Vec3 yuta(float t) {
        return YUTA.at(t);
    }

    public static float yutaYaw(float t) {
        return YUTA.yaw(t);
    }

    public static Vec3 rika(float t) {
        return RIKA.at(t);
    }

    public static float rikaYaw(float t) {
        return RIKA.yaw(t);
    }
}
